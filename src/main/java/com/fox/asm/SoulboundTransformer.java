package com.fox.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 灵魂绑定署名的 tooltip 注入器。
 *
 * <p>需要覆盖两条<b>互不相通</b>的 tooltip 组装路径：
 * <ul>
 *   <li>匠魂【工具】：{@code TinkersItem.getTooltip} → 静态
 *       {@code slimeknights.tconstruct.library.utils.TooltipBuilder.addModifierTooltips(ItemStack, List)}；</li>
 *   <li>匠魂盔甲（conarm）：{@code TinkersArmor.getTooltip} → 静态
 *       {@code c4.conarm.lib.tinkering.ArmorTooltipBuilder.addModifierTooltips(ItemStack, List)}。
 *       <b>盔甲不走匠魂的 TooltipBuilder</b>，这就是只注入匠魂那个类时盔甲不显示署名的原因。</li>
 * </ul>
 *
 * <p>另外顺带注入 {@code TooltipBuilder.addModifierInfo()}（实例方法），
 * 它被「Shift 详细面板」与「盔甲台 GUI」使用，内部持有 private 字段 stack / tips。
 *
 * <h3>为什么用 ASM 而不是 Mixin</h3>
 * 注入匠魂的类（如 {@code ToolBuilder}）会与其它 coremod（tt2 的 {@code ASMTinkerAnimate}
 * 也处理 {@code ToolBuilder}）的 transformer 冲突，导致 {@code ClassReader} 收到 {@code null}
 * 而崩溃。这里选的两个目标类经逐个 jar 扫描确认<b>不被任何其它 transformer 处理</b>，
 * 因此走 ASM 是安全的；同时 ASM 也天然不受"类已提前加载"影响。
 *
 * <h3>两个版本的一致性</h3>
 * 编译期依赖（TConstruct 2.13.0.183 / conarm 1.2.5.10）与运行期实际加载的
 * 怀古版（TinkersAntique 2.13.0.209 / AntiqueArmory 1.3.0）中，这两个静态方法的
 * 名字与描述符完全一致（已用 javap 核对），因此同一份注入对两者都有效。
 */
public class SoulboundTransformer implements IClassTransformer {

    /** 匠魂工具 tooltip 的静态入口。 */
    private static final String TARGET_TOOL = "slimeknights.tconstruct.library.utils.TooltipBuilder";
    /** conarm 盔甲 tooltip 的静态入口。 */
    private static final String TARGET_ARMOR = "c4.conarm.lib.tinkering.ArmorTooltipBuilder";

    /** 本 transformer 会改写的类（点号名）。离线校验工具通过反射读取此表。 */
    public static final String[] TARGETS = {
            TARGET_TOOL,
            TARGET_ARMOR
    };

    /**
     * {@link #TARGET_TOOL} 的内部名（斜杠分隔）。
     *
     * <p>ASM 里凡是“类名”操作数（字段/方法 owner、类型描述符等）都必须是内部名。
     * 误传点分隔的名字会被原样写进常量池的 CONSTANT_Class，JDK 在 defineClass 时直接抛
     * {@code ClassFormatError: Illegal class name}。这里单独维护一份内部名。
     */
    private static final String TARGET_TOOL_INTERNAL = TARGET_TOOL.replace('.', '/');

    private static final String HOOK = "com/fox/asm/SoulboundHook";

    private static final String STATIC_METHOD = "addModifierTooltips";
    private static final String STATIC_DESC =
            "(Lnet/minecraft/item/ItemStack;Ljava/util/List;)V";

    private static final String INSTANCE_METHOD = "addModifierInfo";
    private static final String INSTANCE_DESC =
            "()Lslimeknights/tconstruct/library/utils/TooltipBuilder;";

    /** TooltipBuilder 的私有字段。 */
    private static final String FIELD_STACK = "stack";
    private static final String FIELD_TIPS = "tips";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        String target = transformedName != null ? transformedName : name;
        if (TARGET_TOOL.equals(target)) {
            return transformTooltipBuilder(basicClass);
        }
        if (TARGET_ARMOR.equals(target)) {
            return transformArmorTooltipBuilder(basicClass);
        }
        return basicClass;
    }

    /**
     * 匠魂工具路径：
     * <ul>
     *   <li>静态 {@code addModifierTooltips(ItemStack, List)} —— 常显 tooltip；</li>
     *   <li>实例 {@code addModifierInfo()} —— Shift 详细面板 / 盔甲台 GUI。</li>
     * </ul>
     */
    private byte[] transformTooltipBuilder(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (STATIC_METHOD.equals(name) && STATIC_DESC.equals(desc)) {
                    return new MethodVisitor(Opcodes.ASM5, mv) {
                        @Override
                        public void visitCode() {
                            super.visitCode();
                            // SoulboundHook.appendSignatureLine(stack, tooltips);
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "appendSignatureLine",
                                    "(Lnet/minecraft/item/ItemStack;Ljava/util/List;)V", false);
                        }
                    };
                }
                if (INSTANCE_METHOD.equals(name) && INSTANCE_DESC.equals(desc)) {
                    return new MethodVisitor(Opcodes.ASM5, mv) {
                        @Override
                        public void visitCode() {
                            super.visitCode();
                            // SoulboundHook.appendSignatureLineInstance(this.stack, this.tips);
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitFieldInsn(Opcodes.GETFIELD, TARGET_TOOL_INTERNAL, FIELD_STACK,
                                    "Lnet/minecraft/item/ItemStack;");
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitFieldInsn(Opcodes.GETFIELD, TARGET_TOOL_INTERNAL, FIELD_TIPS,
                                    "Ljava/util/List;");
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "appendSignatureLineInstance",
                                    "(Lnet/minecraft/item/ItemStack;Ljava/util/List;)V", false);
                        }
                    };
                }
                return mv;
            }
        };
        reader.accept(visitor, ClassReader.EXPAND_FRAMES);
        return writer.toByteArray();
    }

    /**
     * conarm 盔甲路径：静态 {@code ArmorTooltipBuilder.addModifierTooltips(ItemStack, List)}。
     *
     * <p>这是 {@code TinkersArmor.getTooltip} 唯一调用的方法，也是盔甲常显 tooltip 的入口。
     * 注入签名与匠魂工具那个方法一致，直接复用同一个 hook。
     */
    private byte[] transformArmorTooltipBuilder(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (STATIC_METHOD.equals(name) && STATIC_DESC.equals(desc)) {
                    return new MethodVisitor(Opcodes.ASM5, mv) {
                        @Override
                        public void visitCode() {
                            super.visitCode();
                            // SoulboundHook.appendSignatureLine(stack, tooltips);
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "appendSignatureLine",
                                    "(Lnet/minecraft/item/ItemStack;Ljava/util/List;)V", false);
                        }
                    };
                }
                return mv;
            }
        };
        reader.accept(visitor, ClassReader.EXPAND_FRAMES);
        return writer.toByteArray();
    }
}
