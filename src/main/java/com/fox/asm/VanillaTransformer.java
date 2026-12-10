package com.fox.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 原版类的字节码改写器（全面取代本项目原先的 Mixin）。
 *
 * <p>目标与改动（生产环境 SRG 名）：
 * <ul>
 *   <li>{@code EntityLivingBase#func_70097_a}（attackEntityFrom）：头部压入“本质”判定帧、
 *       改写 {@code amount} 参数、把 {@code ForgeHooks.onLivingAttack} 换成放行钩子、
 *       每个返回前弹出判定帧；</li>
 *   <li>{@code EntityLivingBase#func_70606_j}（setHealth）：参数记录原始目标值、返回前清理；</li>
 *   <li>{@code EntityLivingBase#func_110143_aJ}（getHealth）：返回值抬到不死下限；</li>
 *   <li>{@code EntityLivingBase#func_70636_d}（onLivingUpdate）：让死亡动画的 deathTime 随时间衰减；</li>
 *   <li>{@code EntityLivingBase#func_70645_a} / {@code EntityPlayer#func_70645_a} /
 *       {@code EntityPlayerMP#func_70645_a}（onDeath）：换成 no_death_cancel 死亡事件钩子。
 *       玩家子类自己重写了 onDeath 并直接调用 ForgeHooks，只改基类对玩家无效；
 *       {@code EntityPlayerMP} 还在方法最开头注入「有血死亡兜底」入口钩子（假死时直接 return）；</li>
 *   <li>{@code EntityDataManager#func_187227_b}（set）：血量写入拦截；</li>
 *   <li>{@code Entity#func_180431_b}（isEntityInvulnerable）：本质放行；</li>
 *   <li>{@code EntityPlayer#func_70097_a}（attackEntityFrom）：本质的玩家侧放行（含创造免伤）；</li>
 *   <li>{@code EntityPlayer#func_184201_a}（setItemStackToSlot）：灵魂绑定防缴械；</li>
 *   <li>{@code World#func_72838_d} / {@code WorldClient#func_72838_d}（spawnEntity）：
 *       灵魂绑定掉落物拦截；</li>
 *   <li>{@code World#func_72900_e}（removeEntity）/ {@code World#func_72973_f}
 *       （removeEntityDangerously）：不死玩家存在性拦截；</li>
 *   <li>{@code WorldServer#func_72847_b}（onEntityRemoved）：不死玩家存在性拦截的
 *       “最后一公里”。{@code World#updateEntities} 的死亡清理块会直接对
 *       {@code isDead} 的实体调用 {@code chunk.removeEntity + loadedEntityList.remove +
 *       onEntityRemoved}，完全绕开 {@code World#removeEntity}；而
 *       {@code onEntityRemoved} 正是 {@code EntityTracker#untrack}（给客户端发 destroy 包）
 *       和 {@code entitiesById} 删除的唯一入口，不拦这里就会出现
 *       “客户端只剩一个不动的假模型、没有装备、左键点不到”。</li>
 * </ul>
 *
 * <h3>只写 SRG 名</h3>
 * 本项目只在 reobf 后的发布包上运行/测试（ForgeGradle 开发环境不是验收目标），
 * 因此常量里只保留 SRG 名。开发环境下这些方法名对不上，transformer 会原样返回字节码，
 * 不会崩溃，但功能不生效。
 *
 * <h3>帧（StackMapTable）</h3>
 * 只在“头部条件返回”的注入点新增分支；这些注入点位于方法最开头，局部变量表与参数
 * 完全一致，因此只需在 join 标签处写一个 {@code F_SAME} 帧。其余注入点不新增跳转。
 * 不使用 {@code COMPUTE_FRAMES}：原版大类的栈帧合并点很多，重算会让
 * {@code getCommonSuperClass} 在类加载期解析类型，风险和开销都更高。
 */
public class VanillaTransformer implements IClassTransformer {

    private static final String ENTITY_LIVING_BASE = "net.minecraft.entity.EntityLivingBase";
    private static final String ENTITY_PLAYER = "net.minecraft.entity.player.EntityPlayer";
    private static final String ENTITY_PLAYER_MP = "net.minecraft.entity.player.EntityPlayerMP";
    private static final String ENTITY = "net.minecraft.entity.Entity";
    private static final String DATA_MANAGER = "net.minecraft.network.datasync.EntityDataManager";
    private static final String WORLD = "net.minecraft.world.World";
    private static final String WORLD_SERVER = "net.minecraft.world.WorldServer";
    private static final String WORLD_CLIENT = "net.minecraft.client.multiplayer.WorldClient";
    private static final String CHUNK = "net.minecraft.world.chunk.Chunk";
    private static final String NET_HANDLER_PLAY_SERVER = "net.minecraft.network.NetHandlerPlayServer";

    private static final String HOOK = "com/fox/asm/VanillaHooks";

    /** 本 transformer 会改写的类（点号名）。离线校验工具通过反射读取此表。 */
    public static final String[] TARGETS = {
            ENTITY_LIVING_BASE,
            ENTITY_PLAYER,
            ENTITY_PLAYER_MP,
            ENTITY,
            DATA_MANAGER,
            WORLD,
            WORLD_SERVER,
            WORLD_CLIENT,
            CHUNK,
            NET_HANDLER_PLAY_SERVER
    };

    // SRG 方法名（与 Forge 1.12.2 的 SRG 映射一致）
    private static final String M_ATTACK_ENTITY_FROM = "func_70097_a";
    private static final String M_SET_HEALTH = "func_70606_j";
    private static final String M_GET_HEALTH = "func_110143_aJ";
    private static final String M_ON_LIVING_UPDATE = "func_70636_d";
    private static final String M_ON_DEATH = "func_70645_a";
    private static final String M_DATA_MANAGER_SET = "func_187227_b";
    private static final String M_IS_ENTITY_INVULNERABLE = "func_180431_b";
    private static final String M_SET_ITEM_STACK_TO_SLOT = "func_184201_a";
    private static final String M_SPAWN_ENTITY = "func_72838_d";
    private static final String M_REMOVE_ENTITY = "func_72900_e";
    private static final String M_REMOVE_ENTITY_DANGEROUSLY = "func_72973_f";
    private static final String M_ON_ENTITY_REMOVED = "func_72847_b";
    private static final String M_CHUNK_REMOVE_ENTITY = "func_76622_b";
    private static final String M_CHUNK_REMOVE_ENTITY_AT_INDEX = "func_76608_a";
    /** 1.12.2 的 {@code EntityLivingBase#travel(float,float,float)}。 */
    private static final String M_TRAVEL = "func_191986_a";
    private static final String D_TRAVEL = "(FFF)V";
    /** 1.12.2 的 {@code Entity#turn(float,float)}（客户端鼠标视角）。 */
    private static final String M_TURN = "func_70082_c";
    private static final String D_TURN = "(FF)V";
    /** 1.12.2 的 {@code Entity#setPositionAndRotation(double,double,double,float,float)}。 */
    private static final String M_SET_POS_ROT = "func_70080_a";
    private static final String D_SET_POS_ROT = "(DDDFF)V";
    /** 1.12.2 的 {@code Entity#getVectorForRotation(float,float)}。 */
    private static final String M_VECTOR_FOR_ROTATION = "func_174806_f";
    private static final String D_VECTOR_FOR_ROTATION = "(FF)Lnet/minecraft/util/math/Vec3d;";
    /** 1.12.2 的 {@code NetHandlerPlayServer#processPlayer(CPacketPlayer)}。 */
    private static final String M_PROCESS_PLAYER = "func_147347_a";
    private static final String D_PROCESS_PLAYER = "(Lnet/minecraft/network/play/client/CPacketPlayer;)V";
    /** 1.12.2 的 {@code NetHandlerPlayServer#processEntityAction(CPacketEntityAction)}。 */
    private static final String M_PROCESS_ENTITY_ACTION = "func_147357_a";
    private static final String D_PROCESS_ENTITY_ACTION =
            "(Lnet/minecraft/network/play/client/CPacketEntityAction;)V";
    /** 1.12.2 的 {@code EntityPlayerMP#setElytraFlying()}。 */
    private static final String M_SET_ELYTRA_FLYING = "func_184847_M";
    /** 1.12.2 的 {@code EntityPlayerMP#isInvulnerableDimensionChange()}。 */
    private static final String M_IS_INVULNERABLE_DIM_CHANGE = "func_184850_K";

    // 方法描述符
    private static final String D_ATTACK_ENTITY_FROM =
            "(Lnet/minecraft/util/DamageSource;F)Z";
    private static final String D_ON_DEATH =
            "(Lnet/minecraft/util/DamageSource;)V";
    private static final String D_SET_HEALTH = "(F)V";
    private static final String D_GET_HEALTH = "()F";
    private static final String D_ON_LIVING_UPDATE = "()V";
    private static final String D_DATA_MANAGER_SET =
            "(Lnet/minecraft/network/datasync/DataParameter;Ljava/lang/Object;)V";
    private static final String D_IS_ENTITY_INVULNERABLE =
            "(Lnet/minecraft/util/DamageSource;)Z";
    private static final String D_DAMAGE_SOURCE_BOOL =
            "(Lnet/minecraft/util/DamageSource;)Z";
    private static final String D_SET_ITEM_STACK_TO_SLOT =
            "(Lnet/minecraft/inventory/EntityEquipmentSlot;Lnet/minecraft/item/ItemStack;)V";
    private static final String D_SPAWN_ENTITY = "(Lnet/minecraft/entity/Entity;)Z";
    private static final String D_REMOVE_ENTITY = "(Lnet/minecraft/entity/Entity;)V";
    private static final String D_CHUNK_REMOVE_ENTITY_AT_INDEX =
            "(Lnet/minecraft/entity/Entity;I)V";

    // Forge 钩子的描述符（ForgeHooks 自身不会被重映射）
    private static final String D_FORGE_LIVING_ATTACK =
            "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;F)Z";
    private static final String D_FORGE_PLAYER_ATTACK =
            "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;F)Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        String target = transformedName != null ? transformedName : name;
        if (ENTITY_LIVING_BASE.equals(target)) {
            return transformEntityLivingBase(basicClass);
        }
        if (ENTITY_PLAYER.equals(target)) {
            return transformEntityPlayer(basicClass);
        }
        if (ENTITY_PLAYER_MP.equals(target)) {
            return transformEntityPlayerMP(basicClass);
        }
        if (ENTITY.equals(target)) {
            return transformEntity(basicClass);
        }
        if (DATA_MANAGER.equals(target)) {
            return transformDataManager(basicClass);
        }
        if (WORLD.equals(target)) {
            return transformWorld(basicClass);
        }
        if (WORLD_SERVER.equals(target)) {
            return transformWorldServer(basicClass);
        }
        if (WORLD_CLIENT.equals(target)) {
            return transformWorldClient(basicClass);
        }
        if (CHUNK.equals(target)) {
            return transformChunk(basicClass);
        }
        if (NET_HANDLER_PLAY_SERVER.equals(target)) {
            return transformNetHandlerPlayServer(basicClass);
        }
        return basicClass;
    }

    // ------------------------------------------------------------------
    // EntityLivingBase
    // ------------------------------------------------------------------

    private byte[] transformEntityLivingBase(byte[] basicClass) {
        // updateElytra 是 private 且名字不便硬编码：先扫一遍，找出含 ItemElytra.isUsable 的方法。
        final java.util.Set<String> elytraMethods = findElytraMethods(basicClass);
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (elytraMethods.contains(methodName + desc)) {
                    return new ElytraUpdateVisitor(mv);
                }
                if (M_TRAVEL.equals(methodName) && D_TRAVEL.equals(desc)) {
                    return new ElytraTravelVisitor(mv);
                }
                if (M_ATTACK_ENTITY_FROM.equals(methodName) && D_ATTACK_ENTITY_FROM.equals(desc)) {
                    return new AttackEntityFromVisitor(mv);
                }
                if (M_SET_HEALTH.equals(methodName) && D_SET_HEALTH.equals(desc)) {
                    return new SetHealthVisitor(mv);
                }
                if (M_GET_HEALTH.equals(methodName) && D_GET_HEALTH.equals(desc)) {
                    return new GetHealthVisitor(mv);
                }
                if (M_ON_LIVING_UPDATE.equals(methodName) && D_ON_LIVING_UPDATE.equals(desc)) {
                    return new LivingUpdateVisitor(mv);
                }
                if (M_ON_DEATH.equals(methodName) && D_ON_DEATH.equals(desc)) {
                    return new OnDeathVisitor(mv);
                }
                return mv;
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    /** 找出 EntityLivingBase 里调用 {@code ItemElytra.isUsable(ItemStack)} 的方法（即 updateElytra）。 */
    private static java.util.Set<String> findElytraMethods(byte[] basicClass) {
        final java.util.Set<String> result = new java.util.HashSet<>();
        ClassReader reader = new ClassReader(basicClass);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                final String key = methodName + desc;
                return new MethodVisitor(Opcodes.ASM5) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name,
                                                String methodDesc, boolean itf) {
                        if (opcode == Opcodes.INVOKESTATIC
                                && "net/minecraft/item/ItemElytra".equals(owner)
                                && "(Lnet/minecraft/item/ItemStack;)Z".equals(methodDesc)) {
                            result.add(key);
                        }
                    }
                };
            }
        };
        reader.accept(visitor, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return result;
    }

    /** {@code updateElytra}：把写死的 {@code Items.ELYTRA} 判定换成“鞘翅或带词条胸甲”。 */
    private static final class ElytraUpdateVisitor extends MethodVisitor {

        ElytraUpdateVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String methodName,
                                    String desc, boolean itf) {
            // itemstack.getItem() -> flightItem(itemstack)
            if (opcode == Opcodes.INVOKEVIRTUAL
                    && "net/minecraft/item/ItemStack".equals(owner)
                    && "()Lnet/minecraft/item/Item;".equals(desc)) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "flightItem",
                        "(Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/Item;", false);
                return;
            }
            // ItemElytra.isUsable(itemstack) -> isFlightUsable(itemstack)
            if (opcode == Opcodes.INVOKESTATIC
                    && "net/minecraft/item/ItemElytra".equals(owner)
                    && "(Lnet/minecraft/item/ItemStack;)Z".equals(desc)) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "isFlightUsable",
                        "(Lnet/minecraft/item/ItemStack;)Z", false);
                return;
            }
            super.visitMethodInsn(opcode, owner, methodName, desc, itf);
        }
    }

    /**
     * {@code travel(FFF)V}：在鞘翅分支的三次阻力乘法（0.99 / 0.98 / 0.99）之后，
     * 追加一次按词条等级计算的补偿乘法。
     *
     * <p>只新增一条无分支的静态调用，不改栈帧；通过“0.99 常量第 2 次出现的 DMUL”定位
     * {@code motionZ *= 0.99} 之后的位置。
     */
    private static final class ElytraTravelVisitor extends MethodVisitor {

        private int drag99Count;
        private boolean pendingDrag99;

        ElytraTravelVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitLdcInsn(Object value) {
            if (value instanceof Double
                    && ((Double) value).doubleValue() == 0.9900000095367432D) {
                ++drag99Count;
                pendingDrag99 = true;
            }
            super.visitLdcInsn(value);
        }

        @Override
        public void visitInsn(int opcode) {
            super.visitInsn(opcode);
            if (opcode == Opcodes.DMUL && pendingDrag99) {
                pendingDrag99 = false;
                if (drag99Count == 2) {
                    super.visitVarInsn(Opcodes.ALOAD, 0);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "applyElytraDrag",
                            "(Lnet/minecraft/entity/EntityLivingBase;)V", false);
                }
            }
        }
    }

    /** {@code attackEntityFrom}：入口帧 + 参数减伤 + 本质放行 + 穿甲/穿盾分离 + 出口帧。 */
    private static final class AttackEntityFromVisitor extends MethodVisitor {

        /** 0 = 还没替换过；1 = 已经替换过 canBlockDamageSource（后面图腾判定不能再动）。 */
        private int shieldChecks;

        AttackEntityFromVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // EssenceHandler.enterAttack(this)
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "enterAttack",
                    "(Lnet/minecraft/entity/EntityLivingBase;)V", false);
            // amount = reduceRawDamage(this, source, amount)
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitVarInsn(Opcodes.FLOAD, 2);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "reduceRawDamage",
                    "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;F)F", false);
            super.visitVarInsn(Opcodes.FSTORE, 2);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String methodName,
                                    String desc, boolean itf) {
            // 原：ForgeHooks.onLivingAttack(this, source, amount)
            // 改：VanillaHooks.onLivingAttack(this, source, amount)（同栈形）
            if (opcode == Opcodes.INVOKESTATIC
                    && "net/minecraftforge/common/ForgeHooks".equals(owner)
                    && "onLivingAttack".equals(methodName)
                    && D_FORGE_LIVING_ATTACK.equals(desc)) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "onLivingAttack", desc, false);
                return;
            }
            // 原：this.canBlockDamageSource(source)（private → invokespecial，同一个方法里后面还有
            // checkTotemDeathProtection(DamageSource)Z 也是 invokespecial；只替换第一次出现的）
            // 注意：ASM 的 owner 是内部名（斜杠），不是点号名
            if (opcode == Opcodes.INVOKESPECIAL
                    && "net/minecraft/entity/EntityLivingBase".equals(owner)
                    && D_DAMAGE_SOURCE_BOOL.equals(desc)
                    && shieldChecks++ == 0) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "canBlockDamageSource",
                        "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;)Z",
                        false);
                return;
            }
            super.visitMethodInsn(opcode, owner, methodName, desc, itf);
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.IRETURN) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "exitAttack", "()V", false);
            }
            super.visitInsn(opcode);
        }
    }

    /** {@code setHealth}：参数记录原始目标值 + 每个返回前清理。 */
    private static final class SetHealthVisitor extends MethodVisitor {

        SetHealthVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // health = captureRawHealthTarget(this, health)
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.FLOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "captureRawHealthTarget",
                    "(Lnet/minecraft/entity/EntityLivingBase;F)F", false);
            super.visitVarInsn(Opcodes.FSTORE, 1);
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN) {
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "clearRawHealthTarget",
                        "(Lnet/minecraft/entity/EntityLivingBase;)V", false);
            }
            super.visitInsn(opcode);
        }
    }

    /** {@code getHealth}：返回值抬到不死下限。 */
    private static final class GetHealthVisitor extends MethodVisitor {

        GetHealthVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.FRETURN) {
                // 栈：[float] -> ALOAD 0 后：[float, this]
                // 调 clampHealthRead(float, EntityLivingBase) -> [float]
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "clampHealthRead",
                        "(FLnet/minecraft/entity/EntityLivingBase;)F", false);
            }
            super.visitInsn(opcode);
        }
    }

    /**
     * {@code onLivingUpdate}：死亡动画的 {@code deathTime} 衰减。
     *
     * <p>与不死词条无关的独立修正：实体已经脱离死亡（血量 &gt; 0）但死亡动画计时还残留时，
     * 每 20 tick 递减一次，避免尸体姿势/动画长期卡住。逻辑在
     * {@link VanillaHooks#decayDeathTime(EntityLivingBase)}。
     */
    private static final class LivingUpdateVisitor extends MethodVisitor {

        LivingUpdateVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "decayDeathTime",
                    "(Lnet/minecraft/entity/EntityLivingBase;)V", false);
        }
    }

    /**
     * {@code onDeath}：把 ForgeHooks.onLivingDeath 换成可使 no_death_cancel 伤害源免疫取消的版本；
     * 玩家侧（{@link #transformEntityPlayerMP}）额外在方法入口注入有血死亡兜底。
     */
    private static final class OnDeathVisitor extends GuardMethodVisitor {

        /** 是否在方法最开头注入「有血死亡兜底」入口钩子（只有 EntityPlayerMP 需要）。 */
        private final boolean guardEntry;

        OnDeathVisitor(MethodVisitor mv) {
            this(mv, false);
        }

        OnDeathVisitor(MethodVisitor mv, boolean guardEntry) {
            super(mv);
            this.guardEntry = guardEntry;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            if (guardEntry) {
                // if (VanillaHooks.blockPlayerDeath(this, cause)) return;
                // 位置在 ForgeHooks.onLivingDeath 之前：假死时连 LivingDeathEvent 都不会发出，
                // 不依赖其它模组事件监听的优先级/注册顺序。
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "blockPlayerDeath",
                        "(Lnet/minecraft/entity/player/EntityPlayerMP;Lnet/minecraft/util/DamageSource;)Z",
                        false);
                emitVoidGuardReturn();
            }
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String methodName,
                                    String desc, boolean itf) {
            if (opcode == Opcodes.INVOKESTATIC
                    && "net/minecraftforge/common/ForgeHooks".equals(owner)
                    && "onLivingDeath".equals(methodName)
                    && "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;)Z".equals(desc)) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "onLivingDeath", desc, false);
                return;
            }
            super.visitMethodInsn(opcode, owner, methodName, desc, itf);
        }
    }

    // ------------------------------------------------------------------
    // EntityPlayer
    // ------------------------------------------------------------------
    private byte[] transformEntityPlayer(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (M_ATTACK_ENTITY_FROM.equals(methodName) && D_ATTACK_ENTITY_FROM.equals(desc)) {
                    return new PlayerAttackVisitor(mv);
                }
                if (M_ON_DEATH.equals(methodName) && D_ON_DEATH.equals(desc)) {
                    return new OnDeathVisitor(mv);
                }
                if (M_SET_ITEM_STACK_TO_SLOT.equals(methodName)
                        && D_SET_ITEM_STACK_TO_SLOT.equals(desc)) {
                    return new SlotGuardVisitor(mv);
                }
                return mv;
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    /**
     * {@code EntityPlayerMP#onDeath}：服务端玩家死亡入口。
     *
     * <ul>
     *   <li>开头依次：有血死亡兜底入口钩子（假死时整个死亡流程直接 return，
     *       连 {@code LivingDeathEvent} 都不发）；</li>
     *   <li>再把 {@code ForgeHooks.onLivingDeath} 换成 no_death_cancel 钩子。</li>
     * </ul>
     */
    private byte[] transformEntityPlayerMP(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (M_ON_DEATH.equals(methodName) && D_ON_DEATH.equals(desc)) {
                    return new OnDeathVisitor(mv, true);
                }
                return mv;
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    /** {@code EntityPlayer#attackEntityFrom}：本质放行（事件 + 创造免伤）。 */
    private static final class PlayerAttackVisitor extends MethodVisitor {

        PlayerAttackVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // enterPlayerAttack(this, source)
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "enterPlayerAttack",
                    "(Lnet/minecraft/entity/player/EntityPlayer;"
                            + "Lnet/minecraft/util/DamageSource;)V", false);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String methodName,
                                    String desc, boolean itf) {
            if (opcode == Opcodes.INVOKESTATIC
                    && "net/minecraftforge/common/ForgeHooks".equals(owner)
                    && "onPlayerAttack".equals(methodName)
                    && D_FORGE_PLAYER_ATTACK.equals(desc)) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "onPlayerAttack", desc, false);
                return;
            }
            super.visitMethodInsn(opcode, owner, methodName, desc, itf);
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String fieldName, String desc) {
            // 原：this.capabilities.disableDamage
            // 改：VanillaHooks.isDisableDamage(capabilities)
            if (opcode == Opcodes.GETFIELD
                    && "net/minecraft/entity/player/PlayerCapabilities".equals(owner)
                    && "field_75102_a".equals(fieldName)
                    && "Z".equals(desc)) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "isDisableDamage",
                        "(Lnet/minecraft/entity/player/PlayerCapabilities;)Z", false);
                return;
            }
            super.visitFieldInsn(opcode, owner, fieldName, desc);
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.IRETURN) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "exitPlayerAttack", "()V", false);
            }
            super.visitInsn(opcode);
        }
    }

    /** {@code EntityPlayer#setItemStackToSlot}：灵魂绑定防缴械（栏位清空拦截）。 */
    private static final class SlotGuardVisitor extends GuardMethodVisitor {

        SlotGuardVisitor(MethodVisitor mv) {
            super(mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // if (shouldBlockSlotClear(this, slot, stack)) return;
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitVarInsn(Opcodes.ALOAD, 2);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "shouldBlockSlotClear",
                    "(Lnet/minecraft/entity/player/EntityPlayer;"
                            + "Lnet/minecraft/inventory/EntityEquipmentSlot;"
                            + "Lnet/minecraft/item/ItemStack;)Z", false);
            emitVoidGuardReturn();
        }
    }

    // ------------------------------------------------------------------
    // Entity
    // ------------------------------------------------------------------

    private byte[] transformEntity(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (M_IS_ENTITY_INVULNERABLE.equals(methodName)
                        && D_IS_ENTITY_INVULNERABLE.equals(desc)) {
                    return new InvulnerableVisitor(mv);
                }
                if (M_TURN.equals(methodName) && D_TURN.equals(desc)) {
                    return new TurnPitchVisitor(mv);
                }
                if (M_SET_POS_ROT.equals(methodName) && D_SET_POS_ROT.equals(desc)) {
                    return new PositionRotationPitchVisitor(mv);
                }
                if (M_VECTOR_FOR_ROTATION.equals(methodName) && D_VECTOR_FOR_ROTATION.equals(desc)) {
                    return new RotationVectorVisitor(mv);
                }
                return mv;
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    /** {@code Entity#isEntityInvulnerable}：本质放行。 */
    private static final class InvulnerableVisitor extends GuardMethodVisitor {

        InvulnerableVisitor(MethodVisitor mv) {
            super(mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // if (bypassInvulnerable(this, source)) return false;
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "bypassInvulnerable",
                    "(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/DamageSource;)Z", false);
            emitBooleanGuardReturn(false);
        }
    }

    /**
     * {@code Entity#turn(float yaw, float pitch)}：把
     * {@code MathHelper.clamp(rotationPitch, -90.0F, 90.0F)} 换成可配置的
     * {@code adjustTurnPitch(value, min, max)}；本词条滑翔时返回原值（放开采取），
     * 其余情况保持原版 -90~90 夹取。
     *
     * <p>只替换一次同栈形的静态调用，不改变栈帧。
     */
    private static final class TurnPitchVisitor extends MethodVisitor {

        private float lastLdc = Float.NaN;
        private float secondLastLdc = Float.NaN;

        TurnPitchVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "beginTurn",
                    "(Lnet/minecraft/entity/Entity;)V", false);
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN) {
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "endTurn",
                        "(Lnet/minecraft/entity/Entity;)V", false);
            }
            super.visitInsn(opcode);
        }

        @Override
        public void visitLdcInsn(Object value) {
            if (value instanceof Float) {
                secondLastLdc = lastLdc;
                lastLdc = (Float) value;
            } else {
                secondLastLdc = Float.NaN;
                lastLdc = Float.NaN;
            }
            super.visitLdcInsn(value);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String methodName,
                                    String desc, boolean itf) {
            if (opcode == Opcodes.INVOKESTATIC
                    && "(FFF)F".equals(desc)
                    && lastLdc == 90.0F
                    && secondLastLdc == -90.0F) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "adjustTurnPitch",
                        "(FFF)F", false);
                lastLdc = Float.NaN;
                secondLastLdc = Float.NaN;
                return;
            }
            super.visitMethodInsn(opcode, owner, methodName, desc, itf);
        }
    }

    /**
     * {@code Entity#setPositionAndRotation}：入口记录实体，并把 ±90 的俯仰夹取换成
     * 实体感知版本（服务端处理滑翔玩家的移动包时保持真实俯仰）。
     */
    private static final class PositionRotationPitchVisitor extends MethodVisitor {

        private float lastLdc = Float.NaN;
        private float secondLastLdc = Float.NaN;

        PositionRotationPitchVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "enterPositionSet",
                    "(Lnet/minecraft/entity/Entity;)V", false);
        }

        @Override
        public void visitLdcInsn(Object value) {
            if (value instanceof Float) {
                secondLastLdc = lastLdc;
                lastLdc = (Float) value;
            } else {
                secondLastLdc = Float.NaN;
                lastLdc = Float.NaN;
            }
            super.visitLdcInsn(value);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String methodName,
                                    String desc, boolean itf) {
            if (opcode == Opcodes.INVOKESTATIC
                    && "(FFF)F".equals(desc)
                    && lastLdc == 90.0F
                    && secondLastLdc == -90.0F) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "adjustPositionPitch",
                        "(FFF)F", false);
                lastLdc = Float.NaN;
                secondLastLdc = Float.NaN;
                return;
            }
            super.visitMethodInsn(opcode, owner, methodName, desc, itf);
        }
    }

    /**
     * {@code Entity#getVectorForRotation(float pitch, float yaw)}：方法入口先问一次
     * “本词条滑翔解锁俯仰时是否要改用 double 精度”。返回非 null 就直接 return 该向量。
     *
     * <p>原版 1.12.2 的 {@code MathHelper.cos/sin} 是查找表，{@code cos} 在索引回绕到 0 时
     * 返回精确 0.0F；解锁俯仰后 {@code travel} 的鞘翅分支会出现 {@code 0/0} 除零，位置 X/Z
     * 变成 NaN → 下一个移动包非法 → 被服务端踢。修复只在“本词条滑翔 + unlockPitch”时生效。
     */
    private static final class RotationVectorVisitor extends MethodVisitor {

        RotationVectorVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // Vec3d v = fixedRotationVector(this, pitch, yaw);
            // if (v != null) return v;
            Label skip = new Label();
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.FLOAD, 1);
            super.visitVarInsn(Opcodes.FLOAD, 2);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "fixedRotationVector",
                    "(Lnet/minecraft/entity/Entity;FF)Lnet/minecraft/util/math/Vec3d;", false);
            super.visitInsn(Opcodes.DUP);
            super.visitJumpInsn(Opcodes.IFNULL, skip);
            super.visitInsn(Opcodes.ARETURN);
            super.visitLabel(skip);
            super.visitFrame(Opcodes.F_SAME1, 0, null, 1,
                    new Object[]{"net/minecraft/util/math/Vec3d"});
            super.visitInsn(Opcodes.POP);
        }
    }

    // ------------------------------------------------------------------
    // NetHandlerPlayServer
    // ------------------------------------------------------------------

    private byte[] transformNetHandlerPlayServer(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (M_PROCESS_PLAYER.equals(methodName) && D_PROCESS_PLAYER.equals(desc)) {
                    return new ProcessPlayerVisitor(mv);
                }
                if (M_PROCESS_ENTITY_ACTION.equals(methodName)
                        && D_PROCESS_ENTITY_ACTION.equals(desc)) {
                    return new EntityActionVisitor(mv);
                }
                return mv;
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    /**
     * {@code processPlayer}：把“moved wrongly”判定里的第二个
     * {@code isInvulnerableDimensionChange()} 换成“本词条滑翔中则跳过”。
     *
     * <p>该方法里这个调用出现两次：第一次在“moved too quickly”分支，第二次才是
     * “moved wrongly”分支（`d11 > 0.0625` 那段）。只替换第二次，不动原版反作弊。
     */
    private static final class ProcessPlayerVisitor extends MethodVisitor {

        private int invulnerableCalls;

        ProcessPlayerVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String methodName,
                                    String desc, boolean itf) {
            if (opcode == Opcodes.INVOKEVIRTUAL
                    && "net/minecraft/entity/player/EntityPlayerMP".equals(owner)
                    && M_IS_INVULNERABLE_DIM_CHANGE.equals(methodName)
                    && "()Z".equals(desc)
                    && ++invulnerableCalls == 2) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "skipPositionCorrection",
                        "(Lnet/minecraft/entity/player/EntityPlayerMP;)Z", false);
                return;
            }
            super.visitMethodInsn(opcode, owner, methodName, desc, itf);
        }
    }

    /**
     * {@code processEntityAction}：把 {@code START_FALL_FLYING} 分支里的
     * {@code setElytraFlying()} 换成带推进器判定的钩子。
     *
     * <p>鞘翅飞行仍按原版触发（空中按住跳跃）；只有穿推进器靴子并蹲下时跳过设置，
     * 把蹲下留给「蹲 + 双击跳跃」的纯垂直推进手势。
     */
    private static final class EntityActionVisitor extends MethodVisitor {

        EntityActionVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String methodName,
                                    String desc, boolean itf) {
            if (opcode == Opcodes.INVOKEVIRTUAL
                    && "net/minecraft/entity/player/EntityPlayerMP".equals(owner)
                    && "()V".equals(desc)
                    && M_SET_ELYTRA_FLYING.equals(methodName)) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "maybeSetElytraFlying",
                        "(Lnet/minecraft/entity/player/EntityPlayerMP;)V", false);
                return;
            }
            super.visitMethodInsn(opcode, owner, methodName, desc, itf);
        }
    }

    // ------------------------------------------------------------------
    // EntityDataManager
    // ------------------------------------------------------------------
    private byte[] transformDataManager(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (M_DATA_MANAGER_SET.equals(methodName) && D_DATA_MANAGER_SET.equals(desc)) {
                    return new DataManagerSetVisitor(mv);
                }
                return mv;
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    /** {@code EntityDataManager#set}：血量写入拦截。 */
    private static final class DataManagerSetVisitor extends GuardMethodVisitor {

        DataManagerSetVisitor(MethodVisitor mv) {
            super(mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // if (handleHealthWrite(this, key, value)) return;
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitVarInsn(Opcodes.ALOAD, 2);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "handleHealthWrite",
                    "(Lnet/minecraft/network/datasync/EntityDataManager;"
                            + "Lnet/minecraft/network/datasync/DataParameter;"
                            + "Ljava/lang/Object;)Z", false);
            emitVoidGuardReturn();
        }
    }

    // ------------------------------------------------------------------
    // World / WorldClient
    // ------------------------------------------------------------------

    private byte[] transformWorld(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (M_SPAWN_ENTITY.equals(methodName) && D_SPAWN_ENTITY.equals(desc)) {
                    return new WorldSpawnVisitor(mv);
                }
                if (M_REMOVE_ENTITY.equals(methodName) && D_REMOVE_ENTITY.equals(desc)) {
                    return new WorldRemoveEntityVisitor(mv);
                }
                if (M_REMOVE_ENTITY_DANGEROUSLY.equals(methodName) && D_REMOVE_ENTITY.equals(desc)) {
                    return new WorldRemoveEntityDangerouslyVisitor(mv);
                }
                return mv;
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    /** {@code World#spawnEntity}：服务端掉落物拦截。 */
    private static final class WorldSpawnVisitor extends GuardMethodVisitor {

        WorldSpawnVisitor(MethodVisitor mv) {
            super(mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // if (shouldBlockWorldSpawn(this, entity)) return false;
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "shouldBlockWorldSpawn",
                    "(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;)Z", false);
            emitBooleanGuardReturn(false);
        }
    }

    /**
     * {@code World#removeEntity}：不死玩家的主防线。
     *
     * <p>原版对玩家只做 {@code setDead + playerEntities.remove + onEntityRemoved}，
     * 子类 {@code setDead} 空实现阻止不了后两步，所以必须在 World 入口拦。
     */
    private static final class WorldRemoveEntityVisitor extends GuardMethodVisitor {

        WorldRemoveEntityVisitor(MethodVisitor mv) {
            super(mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // if (blockEntityRemoval(entity)) return;
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "blockEntityRemoval",
                    "(Lnet/minecraft/entity/Entity;)Z", false);
            emitVoidGuardReturn();
        }
    }

    /** {@code World#removeEntityDangerously}：会额外删区块表/loaded 表，必须拦。 */
    private static final class WorldRemoveEntityDangerouslyVisitor extends GuardMethodVisitor {

        WorldRemoveEntityDangerouslyVisitor(MethodVisitor mv) {
            super(mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // if (blockEntityRemoval(entity)) return;
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "blockEntityRemoval",
                    "(Lnet/minecraft/entity/Entity;)Z", false);
            emitVoidGuardReturn();
        }
    }

    /**
     * {@code WorldServer#onEntityRemoved}：死亡清理的最后一道关口。
     *
     * <p>{@code World#updateEntities} 的收尾代码是：
     * <pre>
     *   if (entity.isDead) {
     *       chunk.removeEntity(entity);
     *       loadedEntityList.remove(entity);
     *       onEntityRemoved(entity);   // &lt;-- 虚拟分派到 WorldServer 的覆写
     *   }
     * </pre>
     * 这条路径不经过 {@code World#removeEntity}，所以只拦 removeEntity 不够。
     * {@code onEntityRemoved} 会做两件致命的事：
     * <ol>
     *   <li>{@code World#onEntityRemoved} 触发 {@code ServerWorldEventHandler}，
     *       进而 {@code EntityTracker#untrack}——向所有观察者发 destroy 包，
     *       此后不再有任何位置/装备/元数据同步；</li>
     *   <li>{@code WorldServer#onEntityRemoved} 把玩家从 {@code entitiesById} /
     *       {@code entitiesByUuid} 删掉——之后 {@code CPacketUseEntity} 按 id 找不到目标，
     *       左键攻击直接被丢弃。</li>
     * </ol>
     *
     * <p>只要拦在这里，实体就一直留在 tracker 和 id 表里，客户端看到的就是真实位置、
     * 真实装备、可被选中的玩家。
     */
    private byte[] transformWorldServer(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (M_ON_ENTITY_REMOVED.equals(methodName) && D_REMOVE_ENTITY.equals(desc)) {
                    return new WorldOnEntityRemovedVisitor(mv);
                }
                return mv;
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    /** {@code WorldServer#onEntityRemoved}：不死玩家不从 id 表/tracker 里消失。 */
    private static final class WorldOnEntityRemovedVisitor extends GuardMethodVisitor {

        WorldOnEntityRemovedVisitor(MethodVisitor mv) {
            super(mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // if (blockEntityRemoval(entity)) return;
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "blockEntityRemoval",
                    "(Lnet/minecraft/entity/Entity;)Z", false);
            emitVoidGuardReturn();
        }
    }

    private byte[] transformWorldClient(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                if (M_SPAWN_ENTITY.equals(methodName) && D_SPAWN_ENTITY.equals(desc)) {
                    // 与 World 的区别：客户端必须整个跳过方法体，返回 true，
                    // 否则实体会被塞进 entitySpawnQueue 反复重试（物品喷泉）。
                    return new WorldClientSpawnVisitor(mv);
                }
                return mv;
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    /** {@code WorldClient#spawnEntity}：客户端掉落物拦截（跳过整个方法体）。 */
    private static final class WorldClientSpawnVisitor extends GuardMethodVisitor {

        WorldClientSpawnVisitor(MethodVisitor mv) {
            super(mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // if (shouldBlockClientSpawn(this, entity)) return true;
            super.visitVarInsn(Opcodes.ALOAD, 0);
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "shouldBlockClientSpawn",
                    "(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;)Z", false);
            emitBooleanGuardReturn(true);
        }
    }

    /** {@code Chunk#removeEntity} / {@code removeEntityAtIndex}：防止绕过 World 直接删区块表。 */
    private byte[] transformChunk(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        ClassVisitor visitor = new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, methodName, desc, signature, exceptions);
                if (mv == null) {
                    return null;
                }
                boolean remove = (M_CHUNK_REMOVE_ENTITY.equals(methodName)
                        && D_REMOVE_ENTITY.equals(desc))
                        || (M_CHUNK_REMOVE_ENTITY_AT_INDEX.equals(methodName)
                        && D_CHUNK_REMOVE_ENTITY_AT_INDEX.equals(desc));
                if (remove) {
                    return new ChunkRemoveEntityVisitor(mv);
                }
                return mv;
            }
        };
        reader.accept(visitor, 0);
        return writer.toByteArray();
    }

    /** 区块表删除入口的通用守卫；参数 1 是 Entity。 */
    private static final class ChunkRemoveEntityVisitor extends GuardMethodVisitor {

        ChunkRemoveEntityVisitor(MethodVisitor mv) {
            super(mv);
        }

        @Override
        public void visitCode() {
            super.visitCode();
            // if (blockChunkRemoval(entity)) return;
            super.visitVarInsn(Opcodes.ALOAD, 1);
            super.visitMethodInsn(Opcodes.INVOKESTATIC, HOOK, "blockChunkRemoval",
                    "(Lnet/minecraft/entity/Entity;)Z", false);
            emitVoidGuardReturn();
        }
    }

    // ------------------------------------------------------------------
    // 共用指令生成
    // ------------------------------------------------------------------

    /**
     * 「头部条件返回」的公共基类。
     *
     * <p>各注入点生成的指令形如：
     * <pre>
     *   ALOAD 0 ...            // this + 必要的引用参数
     *   INVOKESTATIC hook(...)Z
     *   IFEQ after             // 钩子返回 false 则继续原方法
     *   &lt;默认返回&gt;            // 返回 true / false / void
     *   after:                 // 必须是一个帧，因为它是跳转目标
     * </pre>
     *
     * <p>注入点在方法最开头，局部变量表与参数完全一致，因此 join 标签处写
     * {@code F_SAME} 是精确的；无需 {@code COMPUTE_FRAMES}，也不会触发转换期类解析。
     */
    private abstract static class GuardMethodVisitor extends MethodVisitor {

        GuardMethodVisitor(MethodVisitor mv) {
            super(Opcodes.ASM5, mv);
        }

        /** 栈顶为钩子返回的 boolean；为 true 时直接 {@code return value}。 */
        final void emitBooleanGuardReturn(boolean value) {
            Label after = new Label();
            super.visitJumpInsn(Opcodes.IFEQ, after);
            super.visitInsn(value ? Opcodes.ICONST_1 : Opcodes.ICONST_0);
            super.visitInsn(Opcodes.IRETURN);
            super.visitLabel(after);
            super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        }

        /** 栈顶为钩子返回的 boolean；为 true 时直接 {@code return}（void 方法）。 */
        final void emitVoidGuardReturn() {
            Label after = new Label();
            super.visitJumpInsn(Opcodes.IFEQ, after);
            super.visitInsn(Opcodes.RETURN);
            super.visitLabel(after);
            super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        }
    }
}
