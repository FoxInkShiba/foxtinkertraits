package com.fox.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 把 {@code PlayerList} 创建玩家实体的两处 {@code new EntityPlayerMP(...)}
 * 换成 {@code com.fox.undying.EntityUndyingPlayerMP}。
 *
 * <p>为什么必须同时改 {@code NEW} 和 {@code INVOKESPECIAL}：只把 {@code NEW} 的类型换掉，
 * 后面仍在调用父类构造器，JVM 校验会看到 {@code uninitialized} 类型不匹配。
 * 子类提供同描述符的构造器：
 * {@code (MinecraftServer, WorldServer, GameProfile, PlayerInteractionManager)V}。
 *
 * <p>不按方法名匹配，因此不依赖 {@code createPlayerForUser} / {@code recreatePlayerEntity}
 * 的 SRG 映射；只要 {@code PlayerList} 里出现 {@code NEW EntityPlayerMP} 就替换。
 * 当前 1.12.2 只有这两处。
 *
 * <p>子类是 {@code EntityPlayerMP} 的子类型，原有 StackMapTable 帧仍然成立，
 * 因此只需 {@code COMPUTE_MAXS}，不重算帧。
 */
public class PlayerListTransformer implements IClassTransformer {

    private static final String TARGET = "net.minecraft.server.management.PlayerList";
    private static final String ENTITY_PLAYER_MP = "net/minecraft/entity/player/EntityPlayerMP";
    private static final String REPLACEMENT = "com/fox/undying/EntityUndyingPlayerMP";

    /** 本 transformer 会改写的类（点号名）。离线校验工具通过反射读取此表。 */
    public static final String[] TARGETS = { TARGET };

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        String target = transformedName != null ? transformedName : name;
        if (!TARGET.equals(target)) {
            return basicClass;
        }

        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        final boolean[] changed = { false };

        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    /** 刚执行过 NEW EntityPlayerMP，等待它的 INVOKESPECIAL。 */
                    private boolean pendingEntityPlayer = false;

                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        if (opcode == Opcodes.NEW && ENTITY_PLAYER_MP.equals(type)) {
                            pendingEntityPlayer = true;
                            changed[0] = true;
                            super.visitTypeInsn(opcode, REPLACEMENT);
                            return;
                        }
                        if (opcode == Opcodes.NEW) {
                            // 嵌套 new 会打乱单个布尔标志的配对，但 1.12.2 这两处没有嵌套；
                            // 保守起见遇到其它 new 就放弃本次配对。
                            pendingEntityPlayer = false;
                        }
                        super.visitTypeInsn(opcode, type);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String methodName,
                                                String desc, boolean itf) {
                        // 参数表达式里会有 invokevirtual（getGameProfile / getServerWorld 等），
                        // 不能因为这些调用就丢掉 pending；只在遇到真正的 <init> 时配对。
                        if (pendingEntityPlayer
                                && opcode == Opcodes.INVOKESPECIAL
                                && "<init>".equals(methodName)) {
                            pendingEntityPlayer = false;
                            if (ENTITY_PLAYER_MP.equals(owner)) {
                                super.visitMethodInsn(opcode, REPLACEMENT, methodName, desc, itf);
                                return;
                            }
                            super.visitMethodInsn(opcode, owner, methodName, desc, itf);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, methodName, desc, itf);
                    }
                };
            }
        };

        reader.accept(visitor, 0);
        return changed[0] ? writer.toByteArray() : basicClass;
    }
}
