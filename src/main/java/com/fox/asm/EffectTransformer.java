package com.fox.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 效果表（config/foxtinkertraits/effects.js）用到的字节码钩子。
 *
 * <p>只做四件事，其它全部由事件完成：
 * <ol>
 *   <li>替换 {@code ToolHelper} 里 {@code TinkerUtil.getTraitsOrdered(...)} 的调用，
 *       往词条列表末尾追加一个合成词条，用它的 {@code damage(...)} 实现
 *       「面板伤害之后、暴击之前」；</li>
 *   <li>替换 {@code ToolHelper} 里对 {@code ToolCore.damageCutoff()} 的调用；</li>
 *   <li>替换 {@code ToolHelper}/{@code ArmorHelper} 的面板属性取值方法体
 *       （攻击/耐久/挖掘速度/挖掘等级/攻速/护甲值/韧性），实现读时注入；</li>
 *   <li>在原版两套 {@code damageEntity} 的 {@code applyPotionDamageCalculations} 调用前
 *       插入「护甲后、保护前」乘区。</li>
 * </ol>
 *
 * <p>注：原版类在生产环境是 SRG 方法名，因此第 4 项只按方法描述符匹配，不依赖方法名。
 */
public class EffectTransformer implements IClassTransformer {

    private static final String TOOL_HELPER = "slimeknights.tconstruct.library.utils.ToolHelper";
    private static final String TOOL_CORE = "slimeknights.tconstruct.library.tools.ToolCore";
    private static final String PROJECTILE_LAUNCHER_NBT =
            "slimeknights.tconstruct.library.tools.ProjectileLauncherNBT";
    private static final String ARMOR_HELPER = "c4.conarm.common.armor.utils.ArmorHelper";
    private static final String ENTITY_LIVING_BASE = "net.minecraft.entity.EntityLivingBase";
    private static final String ENTITY_PLAYER = "net.minecraft.entity.player.EntityPlayer";
    private static final String LIVING_HURT_EVENT = "net.minecraftforge.event.entity.living.LivingHurtEvent";
    private static final String LIVING_DAMAGE_EVENT = "net.minecraftforge.event.entity.living.LivingDamageEvent";

    /** 本 transformer 会改写的类（点号名）。离线校验工具通过反射读取此表。 */
    public static final String[] TARGETS = {
            TOOL_HELPER, TOOL_CORE, PROJECTILE_LAUNCHER_NBT, ARMOR_HELPER, ENTITY_LIVING_BASE, ENTITY_PLAYER,
            LIVING_HURT_EVENT, LIVING_DAMAGE_EVENT
    };

    private static final String HOOK = "com/fox/effect/EffectHooks";

    private static final String ITEM_STACK = "Lnet/minecraft/item/ItemStack;";
    private static final String DAMAGE_SOURCE = "Lnet/minecraft/util/DamageSource;";

    private static final String ATTACK_ENTITY_DESC =
            "(" + ITEM_STACK + "Lslimeknights/tconstruct/library/tools/ToolCore;"
                    + "Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/Entity;"
                    + "Lnet/minecraft/entity/Entity;Z)Z";

    private static final String DAMAGE_ENTITY_DESC = "(" + DAMAGE_SOURCE + "F)V";
    private static final String POTION_CALC_DESC = "(" + DAMAGE_SOURCE + "F)F";
    private static final String FORGE_DAMAGE_DESC =
            "(Lnet/minecraft/entity/EntityLivingBase;" + DAMAGE_SOURCE + "F)F";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        String target = transformedName != null ? transformedName : name;
        if (TOOL_HELPER.equals(target)) {
            return transformToolHelper(basicClass);
        }
        if (TOOL_CORE.equals(target)) {
            return transformToolCore(basicClass);
        }
        if (PROJECTILE_LAUNCHER_NBT.equals(target)) {
            return transformProjectileLauncher(basicClass);
        }
        if (ARMOR_HELPER.equals(target)) {
            return transformArmorHelper(basicClass);
        }
        if (ENTITY_LIVING_BASE.equals(target)) {
            return transformDamageEntity(basicClass, true);
        }
        if (ENTITY_PLAYER.equals(target)) {
            return transformDamageEntity(basicClass, false);
        }
        if (LIVING_HURT_EVENT.equals(target) || LIVING_DAMAGE_EVENT.equals(target)) {
            return transformEventAmount(basicClass, target.replace('.', '/'));
        }
        return basicClass;
    }

    // ------------------------------------------------------------------
    // ToolHelper
    // ------------------------------------------------------------------

    private byte[] transformToolHelper(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new SafeClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                String hook = statHook(name, desc);
                if (hook != null) {
                    return new ReplaceBody(mv, hook, desc.endsWith(")I"));
                }
                boolean stackFirst = desc.startsWith("(" + ITEM_STACK);
                boolean isAttack = "attackEntity".equals(name) && ATTACK_ENTITY_DESC.equals(desc);
                if (stackFirst || isAttack) {
                    return new ToolCalls(mv, isAttack);
                }
                return mv;
            }
        };
        reader.accept(visitor, ClassReader.EXPAND_FRAMES);
        return writer.toByteArray();
    }

    // ------------------------------------------------------------------
    // ToolCore.dealDamage：把本次攻击的伤害源交给效果表（attackType）
    // ------------------------------------------------------------------

    private static final String DEAL_DAMAGE_DESC =
            "(" + ITEM_STACK + "Lnet/minecraft/entity/EntityLivingBase;"
                    + "Lnet/minecraft/entity/Entity;F)Z";

    private byte[] transformToolCore(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new SafeClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if ("dealDamage".equals(name) && DEAL_DAMAGE_DESC.equals(desc)) {
                    return new ReplaceBodyArgs(mv, "dealDamage",
                            "(Lslimeknights/tconstruct/library/tools/ToolCore;"
                                    + ITEM_STACK + "Lnet/minecraft/entity/EntityLivingBase;"
                                    + "Lnet/minecraft/entity/Entity;F)Z",
                            new int[]{Opcodes.ALOAD, Opcodes.ALOAD, Opcodes.ALOAD,
                                    Opcodes.ALOAD, Opcodes.FLOAD},
                            Opcodes.IRETURN, 0);
                }
                return mv;
            }
        };
        reader.accept(visitor, ClassReader.EXPAND_FRAMES);
        return writer.toByteArray();
    }

    // ------------------------------------------------------------------
    // ProjectileLauncherNBT.from：弓/弹射物面板读时注入
    // ------------------------------------------------------------------

    private static final String FROM_DESC = "(" + ITEM_STACK
            + ")Lslimeknights/tconstruct/library/tools/ProjectileLauncherNBT;";

    private byte[] transformProjectileLauncher(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new SafeClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if ("from".equals(name) && FROM_DESC.equals(desc)
                        && (access & Opcodes.ACC_STATIC) != 0) {
                    return new ReplaceBodyArgs(mv, "launcher",
                            "(" + ITEM_STACK + ")Lslimeknights/tconstruct/library/tools/ProjectileLauncherNBT;",
                            new int[]{Opcodes.ALOAD},
                            Opcodes.ARETURN, 3);
                }
                return mv;
            }
        };
        reader.accept(visitor, ClassReader.EXPAND_FRAMES);
        return writer.toByteArray();
    }

    private static String statHook(String name, String desc) {
        boolean floatRet = ("(" + ITEM_STACK + ")F").equals(desc);
        boolean intRet = ("(" + ITEM_STACK + ")I").equals(desc);
        if (!floatRet && !intRet) {
            return null;
        }
        switch (name) {
            case "getAttackStat":
                return floatRet ? "attackStat" : null;
            case "getDurabilityStat":
                return intRet ? "durabilityStat" : null;
            case "getMiningSpeedStat":
                return floatRet ? "miningSpeedStat" : null;
            case "getHarvestLevelStat":
                return intRet ? "harvestLevelStat" : null;
            case "getAttackSpeedStat":
                return floatRet ? "attackSpeedStat" : null;
            default:
                return null;
        }
    }

    /** ToolHelper 内的两处调用替换：词条列表 + 衰减阈值。 */
    private static final class ToolCalls extends MethodVisitor {
        private final boolean attack;

        ToolCalls(MethodVisitor mv, boolean attack) {
            super(Opcodes.ASM5, mv);
            this.attack = attack;
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            if (attack && opcode == Opcodes.INVOKESTATIC
                    && "slimeknights/tconstruct/library/utils/TinkerUtil".equals(owner)
                    && "getTraitsOrdered".equals(name)
                    && ("(" + ITEM_STACK + ")Ljava/util/List;").equals(desc)) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "traitsWithEffects",
                        "(" + ITEM_STACK + ")Ljava/util/List;", false);
                return;
            }
            if (opcode == Opcodes.INVOKEVIRTUAL
                    && "slimeknights/tconstruct/library/tools/ToolCore".equals(owner)
                    && "damageCutoff".equals(name)
                    && "()F".equals(desc)) {
                // 栈: [... tool]，补一个 ItemStack 后调用 EffectHooks.cutoff(tool, stack)
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "cutoff",
                        "(Lslimeknights/tconstruct/library/tools/ToolCore;" + ITEM_STACK + ")F", false);
                return;
            }
            super.visitMethodInsn(opcode, owner, name, desc, itf);
        }
    }

    // ------------------------------------------------------------------
    // ArmorHelper
    // ------------------------------------------------------------------

    private byte[] transformArmorHelper(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new SafeClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (("(" + ITEM_STACK + ")F").equals(desc)) {
                    if ("getDefense".equals(name)) {
                        return new ReplaceBody(mv, "defenseStat", false);
                    }
                    if ("getToughness".equals(name)) {
                        return new ReplaceBody(mv, "toughnessStat", false);
                    }
                }
                return mv;
            }
        };
        reader.accept(visitor, ClassReader.EXPAND_FRAMES);
        return writer.toByteArray();
    }

    // ------------------------------------------------------------------
    // 事件 setAmount：only_up 伤害源只能加不能减
    // ------------------------------------------------------------------

    private byte[] transformEventAmount(byte[] basicClass, String owner) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new SafeClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if ("setAmount".equals(name) && "(F)V".equals(desc)) {
                    return new ReplaceSetAmount(mv, owner);
                }
                return mv;
            }
        };
        reader.accept(visitor, ClassReader.EXPAND_FRAMES);
        return writer.toByteArray();
    }

    /** 把 setAmount(float) 换成 {@code this.amount = EffectHooks.eventAmount(this.amount, this.getSource(), v)}。 */
    private static final class ReplaceSetAmount extends MethodVisitor {
        private final String owner;
        private boolean suppress;

        ReplaceSetAmount(MethodVisitor mv, String owner) {
            super(Opcodes.ASM5, mv);
            this.owner = owner;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitFieldInsn(Opcodes.GETFIELD, owner, "amount", "F");
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, owner, "getSource",
                    "()" + DAMAGE_SOURCE, false);
            super.visitVarInsn(Opcodes.FLOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "eventAmount",
                    "(F" + DAMAGE_SOURCE + "F)F", false);
            super.visitFieldInsn(Opcodes.PUTFIELD, owner, "amount", "F");
            super.visitInsn(Opcodes.RETURN);
            suppress = true;
        }

        @Override
        public void visitMaxs(int maxStack, int maxLocals) {
            super.visitMaxs(0, 0);
        }

        @Override
        public void visitInsn(int opcode) {
            if (!suppress) {
                super.visitInsn(opcode);
            }
        }

        @Override
        public void visitIntInsn(int opcode, int operand) {
            if (!suppress) {
                super.visitIntInsn(opcode, operand);
            }
        }

        @Override
        public void visitVarInsn(int opcode, int var) {
            if (!suppress) {
                super.visitVarInsn(opcode, var);
            }
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            if (!suppress) {
                super.visitTypeInsn(opcode, type);
            }
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            if (!suppress) {
                super.visitFieldInsn(opcode, owner, name, desc);
            }
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            if (!suppress) {
                super.visitMethodInsn(opcode, owner, name, desc, itf);
            }
        }

        @Override
        public void visitJumpInsn(int opcode, Label label) {
            if (!suppress) {
                super.visitJumpInsn(opcode, label);
            }
        }

        @Override
        public void visitLabel(Label label) {
            if (!suppress) {
                super.visitLabel(label);
            }
        }

        @Override
        public void visitLdcInsn(Object value) {
            if (!suppress) {
                super.visitLdcInsn(value);
            }
        }

        @Override
        public void visitIincInsn(int var, int increment) {
            if (!suppress) {
                super.visitIincInsn(var, increment);
            }
        }

        @Override
        public void visitTableSwitchInsn(int min, int max, Label dflt, Label... labels) {
            if (!suppress) {
                super.visitTableSwitchInsn(min, max, dflt, labels);
            }
        }

        @Override
        public void visitLookupSwitchInsn(Label dflt, int[] keys, Label[] labels) {
            if (!suppress) {
                super.visitLookupSwitchInsn(dflt, keys, labels);
            }
        }

        @Override
        public void visitMultiANewArrayInsn(String desc, int dims) {
            if (!suppress) {
                super.visitMultiANewArrayInsn(desc, dims);
            }
        }

        @Override
        public void visitFrame(int type, int nLocal, Object[] local, int nStack, Object[] stack) {
            if (!suppress) {
                super.visitFrame(type, nLocal, local, nStack, stack);
            }
        }

        @Override
        public void visitLineNumber(int line, Label start) {
            if (!suppress) {
                super.visitLineNumber(line, start);
            }
        }
    }

    // ------------------------------------------------------------------
    // 原版 damageEntity：护甲后、保护前
    // ------------------------------------------------------------------

    private byte[] transformDamageEntity(byte[] basicClass, boolean livingBase) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new SafeClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (!DAMAGE_ENTITY_DESC.equals(desc)) {
                    return mv;
                }
                final int wrapIndex = livingBase ? 1 : 0; // 生物：第 2 个（第 1 个是护甲计算）；玩家：第 1 个
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    private int matches;

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mname,
                                                String mdesc, boolean itf) {
                        // ForgeHooks.onLivingHurt / onLivingDamage → 效果表包装（only_up 的不可取消/不降伤）
                        if (opcode == Opcodes.INVOKESTATIC
                                && "net/minecraftforge/common/ForgeHooks".equals(owner)
                                && ("onLivingHurt".equals(mname) || "onLivingDamage".equals(mname))
                                && FORGE_DAMAGE_DESC.equals(mdesc)) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, mname, mdesc, false);
                            return;
                        }
                        if (opcode == Opcodes.INVOKEVIRTUAL && POTION_CALC_DESC.equals(mdesc)) {
                            int index = matches++;
                            if (index != wrapIndex) {
                                super.visitMethodInsn(opcode, owner, mname, mdesc, itf);
                                return;
                            }
                            // 栈: [this, source, amount]
                            super.visitVarInsn(Opcodes.FSTORE, 3);
                            super.visitInsn(Opcodes.POP2);
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            super.visitVarInsn(Opcodes.FLOAD, 3);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "armorPhase",
                                    "(Lnet/minecraft/entity/EntityLivingBase;" + DAMAGE_SOURCE + "F)F", false);
                            super.visitVarInsn(Opcodes.FSTORE, 3);
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitVarInsn(Opcodes.ALOAD, 1);
                            super.visitVarInsn(Opcodes.FLOAD, 3);
                            super.visitMethodInsn(opcode, owner, mname, mdesc, itf);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, mname, mdesc, itf);
                    }
                };
            }
        };
        reader.accept(visitor, ClassReader.EXPAND_FRAMES);
        return writer.toByteArray();
    }

    // ------------------------------------------------------------------
    // 方法体替换（面板属性读时注入）
    // ------------------------------------------------------------------

    /**
     * 把方法体整段替换为 {@code return EffectHooks.<hook>(stack);}。
     *
     * <p>原方法没有分支，替换后也没有分支，用 COMPUTE_MAXS 即可，不需要重算 StackMapTable。
     */
    private static final class ReplaceBody extends MethodVisitor {
        private final String hook;
        private final boolean returnsInt;
        private boolean suppress;

        ReplaceBody(MethodVisitor mv, String hook, boolean returnsInt) {
            super(Opcodes.ASM5, mv);
            this.hook = hook;
            this.returnsInt = returnsInt;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            super.visitVarInsn(Opcodes.ALOAD, 0);
            // DUP+POP 只是把最大栈深抬到与原方法一致（原方法调私有 getter 需要 2），
            // 避免离线校验把「maxStack 变小」当成回退。
            super.visitInsn(Opcodes.DUP);
            super.visitInsn(Opcodes.POP);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, hook,
                    "(" + ITEM_STACK + ")" + (returnsInt ? "I" : "F"), false);
            super.visitInsn(returnsInt ? Opcodes.IRETURN : Opcodes.FRETURN);
            suppress = true;
        }

        @Override
        public void visitMaxs(int maxStack, int maxLocals) {
            super.visitMaxs(0, 0);
        }

        @Override
        public void visitInsn(int opcode) {
            if (!suppress) {
                super.visitInsn(opcode);
            }
        }

        @Override
        public void visitIntInsn(int opcode, int operand) {
            if (!suppress) {
                super.visitIntInsn(opcode, operand);
            }
        }

        @Override
        public void visitVarInsn(int opcode, int var) {
            if (!suppress) {
                super.visitVarInsn(opcode, var);
            }
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            if (!suppress) {
                super.visitTypeInsn(opcode, type);
            }
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            if (!suppress) {
                super.visitFieldInsn(opcode, owner, name, desc);
            }
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            if (!suppress) {
                super.visitMethodInsn(opcode, owner, name, desc, itf);
            }
        }

        @Override
        public void visitJumpInsn(int opcode, Label label) {
            if (!suppress) {
                super.visitJumpInsn(opcode, label);
            }
        }

        @Override
        public void visitLabel(Label label) {
            if (!suppress) {
                super.visitLabel(label);
            }
        }

        @Override
        public void visitLdcInsn(Object value) {
            if (!suppress) {
                super.visitLdcInsn(value);
            }
        }

        @Override
        public void visitIincInsn(int var, int increment) {
            if (!suppress) {
                super.visitIincInsn(var, increment);
            }
        }

        @Override
        public void visitTableSwitchInsn(int min, int max, Label dflt, Label... labels) {
            if (!suppress) {
                super.visitTableSwitchInsn(min, max, dflt, labels);
            }
        }

        @Override
        public void visitLookupSwitchInsn(Label dflt, int[] keys, Label[] labels) {
            if (!suppress) {
                super.visitLookupSwitchInsn(dflt, keys, labels);
            }
        }

        @Override
        public void visitMultiANewArrayInsn(String desc, int dims) {
            if (!suppress) {
                super.visitMultiANewArrayInsn(desc, dims);
            }
        }

        @Override
        public void visitFrame(int type, int nLocal, Object[] local, int nStack, Object[] stack) {
            if (!suppress) {
                super.visitFrame(type, nLocal, local, nStack, stack);
            }
        }

        @Override
        public void visitLineNumber(int line, Label start) {
            if (!suppress) {
                super.visitLineNumber(line, start);
            }
        }
    }

    /**
     * 参数化方法体替换：{@code return EffectHooks.<hook>(this?, args...);}
     *
     * <p>只用 COMPUTE_MAXS；替换后没有分支，不需要重算栈帧。
     */
    private static final class ReplaceBodyArgs extends MethodVisitor {
        private final String hook;
        private final String hookDesc;
        private final int[] loads;
        private final int returnOpcode;
        private final int padStack;
        private boolean suppress;

        ReplaceBodyArgs(MethodVisitor mv, String hook, String hookDesc, int[] loads,
                        int returnOpcode, int padStack) {
            super(Opcodes.ASM5, mv);
            this.hook = hook;
            this.hookDesc = hookDesc;
            this.loads = loads;
            this.returnOpcode = returnOpcode;
            this.padStack = padStack;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // padStack：抬高原方法的最大栈深，避免离线校验把 maxStack 变小当回退
            for (int i = 0; i < padStack; i++) {
                super.visitVarInsn(Opcodes.ALOAD, 0);
            }
            for (int i = 0; i < padStack; i++) {
                super.visitInsn(Opcodes.POP);
            }
            int slot = 0;
            for (int load : loads) {
                super.visitVarInsn(load, slot++);
            }
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, hook, hookDesc, false);
            super.visitInsn(returnOpcode);
            suppress = true;
        }

        @Override
        public void visitMaxs(int maxStack, int maxLocals) {
            super.visitMaxs(0, 0);
        }

        @Override
        public void visitInsn(int opcode) {
            if (!suppress) {
                super.visitInsn(opcode);
            }
        }

        @Override
        public void visitIntInsn(int opcode, int operand) {
            if (!suppress) {
                super.visitIntInsn(opcode, operand);
            }
        }

        @Override
        public void visitVarInsn(int opcode, int var) {
            if (!suppress) {
                super.visitVarInsn(opcode, var);
            }
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            if (!suppress) {
                super.visitTypeInsn(opcode, type);
            }
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String desc) {
            if (!suppress) {
                super.visitFieldInsn(opcode, owner, name, desc);
            }
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            if (!suppress) {
                super.visitMethodInsn(opcode, owner, name, desc, itf);
            }
        }

        @Override
        public void visitJumpInsn(int opcode, Label label) {
            if (!suppress) {
                super.visitJumpInsn(opcode, label);
            }
        }

        @Override
        public void visitLabel(Label label) {
            if (!suppress) {
                super.visitLabel(label);
            }
        }

        @Override
        public void visitLdcInsn(Object value) {
            if (!suppress) {
                super.visitLdcInsn(value);
            }
        }

        @Override
        public void visitIincInsn(int var, int increment) {
            if (!suppress) {
                super.visitIincInsn(var, increment);
            }
        }

        @Override
        public void visitTableSwitchInsn(int min, int max, Label dflt, Label... labels) {
            if (!suppress) {
                super.visitTableSwitchInsn(min, max, dflt, labels);
            }
        }

        @Override
        public void visitLookupSwitchInsn(Label dflt, int[] keys, Label[] labels) {
            if (!suppress) {
                super.visitLookupSwitchInsn(dflt, keys, labels);
            }
        }

        @Override
        public void visitMultiANewArrayInsn(String desc, int dims) {
            if (!suppress) {
                super.visitMultiANewArrayInsn(desc, dims);
            }
        }

        @Override
        public void visitFrame(int type, int nLocal, Object[] local, int nStack, Object[] stack) {
            if (!suppress) {
                super.visitFrame(type, nLocal, local, nStack, stack);
            }
        }

        @Override
        public void visitLineNumber(int line, Label start) {
            if (!suppress) {
                super.visitLineNumber(line, start);
            }
        }
    }

    /** 避免类加载期解析目标类。 */
    private static final class SafeClassWriter extends ClassWriter {
        private SafeClassWriter(ClassReader reader, int flags) {
            super(reader, flags);
        }

        @Override
        protected String getCommonSuperClass(String type1, String type2) {
            return "java/lang/Object";
        }
    }
}
