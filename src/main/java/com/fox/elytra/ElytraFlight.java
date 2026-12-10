package com.fox.elytra;

import com.fox.config.FoxConfig;
import com.fox.formula.FormulaEngine;
import com.fox.formula.Vars;
import com.fox.traits.TraitElytraFlight;
import c4.conarm.lib.tinkering.TinkersArmor;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemElytra;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;

/**
 * 鞘翅飞行词条的运行期逻辑与字节码钩子。
 *
 * <p>这里的静态方法会被 ASM 直接写进原版方法里，签名必须和改写的栈形严格一致：
 * <ul>
 *   <li>{@link #flightItem(ItemStack)}：替换 {@code ItemStack#getItem()}，把“带词条的胸甲”伪装成
 *       原版鞘翅，让 {@code EntityLivingBase#updateElytra} 里写死的 {@code == Items.ELYTRA} 通过；</li>
 *   <li>{@link #isFlightUsable(ItemStack)}：替换 {@code ItemElytra.isUsable}，耐久判定同时兼容原版鞘翅
 *       与匠魂盔甲；</li>
 *   <li>{@link #applyDrag(EntityLivingBase)}：在 {@code EntityLivingBase#travel} 的鞘翅分支做完原版三次
 *       阻力乘法之后调用，按等级把阻力调低；</li>
 *   <li>{@link #adjustTurnPitch(float, float, float)}：替换 {@code Entity#turn} 里的
 *       {@code MathHelper.clamp(pitch, -90, 90)}，本词条滑翔时放开俯仰限制（万向锁）。</li>
 * </ul>
 *
 * <p>起飞走自定义网络包（{@link com.fox.network.ElytraFlightNetwork}），
 * 因而无需改写 {@code EntityPlayerSP}/{@code NetHandlerPlayServer} 里的鞘翅判定。
 */
public final class ElytraFlight {

    /** 原版鞘翅的水平/垂直阻力常数（travel 鞘翅分支）。 */
    private static final double DRAG_XZ = 0.99D;
    private static final double DRAG_Y = 0.98D;

    /** 默认每级阻力缩放：pow(0.9, level-1)，1 级 = 原版。 */
    private static final double DEFAULT_DRAG_PER_LEVEL = 0.9D;

    /** 客户端是否处于“本词条滑翔中且允许解锁俯仰”：由客户端 tick 每帧刷新。 */
    private static volatile boolean clientTurnPitchFree;

    /**
     * 落地后是否“保留落地瞬间的俯仰”。
     *
     * <p>滑翔时俯仰可以越过 ±90°；一旦落地，原版 {@code Entity#turn} 会立刻把俯仰夹回
     * -90~90，视角会猛跳（倒飞落地时尤其明显）。所以滑翔结束后先不夹取，保持落地瞬间的
     * 视角，等玩家自己把俯仰转回 ±90° 以内才恢复正常夹取。由 {@link #updateClientPitchState}
     * 每帧刷新。
     */
    private static volatile boolean clientKeepLandingPitch;

    /**
     * 视觉上是否处于“倒着看”：由 cos(pitch) &lt; 0 判定。
     *
     * <p>不能用 |pitch| &gt; 90：俯仰可以一路累积到 270°、360° 以上，
     * 例如 pitch=300° 视觉上已经回到正常（cos&gt;0），但 |pitch| 仍大于 90。
     */
    private static boolean isInvertedPitch(float pitch) {
        return Math.cos(pitch * (Math.PI / 180.0D)) < 0.0D;
    }

    /** 服务端/客户端都在用：记录当前正在被 {@code setPositionAndRotation} 处理的实体。 */
    private static final ThreadLocal<net.minecraft.entity.Entity> POSITION_ENTITY = new ThreadLocal<>();

    /** {@code Entity#turn} 入口的 yaw/pitch 快照（客户端单线程，用 ThreadLocal 更稳）。 */
    private static final ThreadLocal<float[]> TURN_START = new ThreadLocal<>();

    /**
     * 倒飞限制的“正常飞行基准”，按玩家实体缓存。
     *
     * <p>每次滑翔重建（用 {@code getTicksElytraFlying()} 单调递增来区分滑翔段），
     * 客户端/服务端在各自线程各存一份，但两边物理输入相同，基准基本一致。
     */
    private static final java.util.Map<EntityPlayer, GlideState> GLIDE_STATE =
            java.util.Collections.synchronizedMap(
                    new java.util.WeakHashMap<EntityPlayer, GlideState>());

    /** 基准速度下限（格/tick）：刚起飞就翻过去时不至于被夹到接近静止。 */
    private static final double MIN_NORMAL_SPEED_REF = 1.0D;

    /**
     * 基准加速度下限（格/tick²）：正飞巡航时加速度接近 0，没有下限会让倒飞完全动不了。
     *
     * <p>取 0.03（× 默认 2.0 = 0.06）：翻过 ±90° 时原版那一 tick 的速度变化量约 0.26，
     * 不限制时水平速度大约 12 tick 就完全反向；限制后约 22 tick，接近“2 倍时长”。
     */
    private static final double MIN_NORMAL_ACCEL_REF = 0.03D;

    /** 正飞加速度滑动平均的权重（越小越平滑、越不容易被偶发机动抬高）。 */
    private static final double ACCEL_REF_ALPHA = 0.1D;

    /** 单次滑翔的倒飞限制状态。 */
    private static final class GlideState {

        /** 正着飞达到过的最高总速度。 */
        double speedRef;

        /** 本次滑翔是否已经进入过倒飞；进入后速度基准冻结。 */
        boolean invertedSeen;

        /** 正着飞每 tick 速度变化量的滑动平均。 */
        double accelRef;

        /** 上一 tick 本钩子点的速度分量，用来算加速度。 */
        double prevX;
        double prevY;
        double prevZ;
        boolean hasPrev;

        /** 上一次钩子看到的滑翔 tick 数，用来判定是否为新一次滑翔。 */
        int lastFlyingTicks;
    }

    private ElytraFlight() {
    }

    /** 读取某件物品上的鞘翅飞行等级；不是该词条返回 0。 */
    public static int traitLevel(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof TinkersArmor)) {
            return 0;
        }
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, TraitElytraFlight.IDENTIFIER);
        if (tag == null) {
            return 0;
        }
        return ModifierNBT.readTag(tag).level;
    }

    /** 胸甲槽是否算“飞行胸甲”：原版鞘翅，或带鞘翅飞行词条的盔甲。 */
    public static boolean isFlightChest(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.getItem() instanceof ItemElytra) {
            return true;
        }
        return traitLevel(stack) > 0;
    }

    public static boolean hasFlight(EntityPlayer player) {
        return player != null && traitLevel(player.getItemStackFromSlot(EntityEquipmentSlot.CHEST)) > 0;
    }

    /** ASM 钩子：伪装 {@code ItemStack#getItem()} 的返回值。 */
    public static Item flightItem(ItemStack stack) {
        if (isFlightChest(stack)) {
            return Items.ELYTRA;
        }
        return stack.getItem();
    }

    /** ASM 钩子：兼容原版鞘翅与匠魂盔甲耐久的可用性判定。 */
    public static boolean isFlightUsable(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.getItem() instanceof ItemElytra) {
            return ItemElytra.isUsable(stack);
        }
        if (traitLevel(stack) > 0) {
            return stack.getItemDamage() < stack.getMaxDamage() - 1;
        }
        return false;
    }

    /**
     * 等级 → 阻力缩放系数。1.0 = 原版阻力；越小阻力越低、极速越高。
     *
     * <p>默认 {@code pow(0.9, level - 1)}；配置了公式则用公式（变量 level / maxLevel）。
     * 结果 NaN/Infinity 按 1.0 处理；默认不夹取，`clampDrag` 开启后才夹到 [dragMin, dragMax]。
     */
    public static double dragScale(int level, EntityPlayer player) {
        double scale;
        if (FoxConfig.elytraFlightDragFormula != null
                && !FoxConfig.elytraFlightDragFormula.trim().isEmpty()
                && FormulaEngine.hasFormula(FormulaEngine.ELYTRA_DRAG)) {
            Double fromFormula = FormulaEngine.eval(
                    FormulaEngine.ELYTRA_DRAG,
                    player,
                    Vars.of()
                            .put("level", level)
                            .put("maxLevel", Math.max(1, FoxConfig.elytraFlightMaxLevel)));
            scale = fromFormula == null ? defaultDragScale(level) : fromFormula;
        } else {
            scale = defaultDragScale(level);
        }
        if (!Double.isFinite(scale)) {
            return 1.0D;
        }
        if (FoxConfig.elytraFlightClampDrag) {
            double min = FoxConfig.elytraFlightDragMin;
            double max = FoxConfig.elytraFlightDragMax;
            if (min > max) {
                double tmp = min;
                min = max;
                max = tmp;
            }
            scale = MathHelper.clamp(scale, min, max);
        }
        return scale;
    }

    private static double defaultDragScale(int level) {
        return Math.pow(DEFAULT_DRAG_PER_LEVEL, Math.max(0, level - 1));
    }

    /**
     * ASM 钩子：在 travel 的鞘翅分支做完原版三次阻力乘法之后调用。
     *
     * <p>做两件事：
     * <ul>
     *   <li>按等级调阻力：等价于把 0.99/0.98/0.99 换成 {@code 1 - (1 - 原版) * scale}，
     *       因为原版乘法已经执行过，这里只需再乘一次补偿系数 {@code extra = newDrag / oldDrag}；</li>
     *   <li>倒飞（视觉倒置）时限制总速度与每 tick 速度变化量，基准取本次滑翔正飞时的动态值。</li>
     * </ul>
     */
    public static void applyDrag(EntityLivingBase entity) {
        if (!(entity instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) entity;
        ItemStack chest = player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
        int level = traitLevel(chest);
        if (level <= 0) {
            return;
        }
        double scale = dragScale(level, player);
        double extraXZ = (1.0D - (1.0D - DRAG_XZ) * scale) / DRAG_XZ;
        double extraY = (1.0D - (1.0D - DRAG_Y) * scale) / DRAG_Y;
        if (extraXZ != 1.0D) {
            entity.motionX *= extraXZ;
            entity.motionZ *= extraXZ;
        }
        if (extraY != 1.0D) {
            entity.motionY *= extraY;
        }

        // 倒飞（俯仰超出 ±90°，视觉倒置）的两条限制：
        //   1) 总速度上限 = 本次滑翔正飞最高速度 × factor；
        //   2) 每 tick 速度变化量上限 = 本次滑翔正飞平均加速度 × factor。
        // 第 2 条才是主要的：倒飞瞬间原版会把水平速度朝“反向视线的水平分量”拉，
        // 一 tick 就能产生普通巡航几十倍的加速度（实测约 0.26 格/tick²，正飞约 0.006），
        // 单纯夹速度是夹不住的，必须夹加速度。两条都只削速度、不改方向，正飞完全不受影响。
        double motionX = entity.motionX;
        double motionY = entity.motionY;
        double motionZ = entity.motionZ;
        double speed = Math.sqrt(motionX * motionX + motionY * motionY + motionZ * motionZ);
        GlideState state = glideState(player);
        if (!isInvertedPitch(player.rotationPitch)) {
            // 还没倒飞过：持续记录正飞速度/加速度的动态基准。
            if (!state.invertedSeen && speed > state.speedRef) {
                state.speedRef = speed;
            }
            if (state.hasPrev) {
                double accel = Math.sqrt(sq(motionX - state.prevX)
                        + sq(motionY - state.prevY)
                        + sq(motionZ - state.prevZ));
                state.accelRef = state.accelRef <= 0.0D
                        ? accel
                        : state.accelRef + (accel - state.accelRef) * ACCEL_REF_ALPHA;
            }
        } else {
            // 本次滑翔第一次倒飞后基准冻结，避免“倒飞加速→回正→再倒飞”把基准越抬越高。
            state.invertedSeen = true;
            double factor = FoxConfig.elytraFlightInvertedSpeedFactor;
            if (factor > 0.0D) {
                double speedCap = factor * Math.max(state.speedRef, MIN_NORMAL_SPEED_REF);
                if (speed > speedCap && speed > 0.0D) {
                    double k = speedCap / speed;
                    motionX *= k;
                    motionY *= k;
                    motionZ *= k;
                }
                // 撞墙/落地那一 tick 原版会直接把速度清零，别把这种“巨大变化”也当加速度去夹。
                boolean collided = player.collidedHorizontally || player.collidedVertically;
                if (state.hasPrev && !collided) {
                    double accel = Math.sqrt(sq(motionX - state.prevX)
                            + sq(motionY - state.prevY)
                            + sq(motionZ - state.prevZ));
                    double accelCap = factor * Math.max(state.accelRef, MIN_NORMAL_ACCEL_REF);
                    if (accel > accelCap && accel > 1.0E-6D) {
                        double k = accelCap / accel;
                        motionX = state.prevX + (motionX - state.prevX) * k;
                        motionY = state.prevY + (motionY - state.prevY) * k;
                        motionZ = state.prevZ + (motionZ - state.prevZ) * k;
                    }
                }
            }
        }
        state.prevX = motionX;
        state.prevY = motionY;
        state.prevZ = motionZ;
        state.hasPrev = true;
        entity.motionX = motionX;
        entity.motionY = motionY;
        entity.motionZ = motionZ;
    }

    private static double sq(double value) {
        return value * value;
    }

    /** 取出（必要时按“滑翔段”重建）该玩家的倒飞限制状态。 */
    private static GlideState glideState(EntityPlayer player) {
        int flyingTicks = player.getTicksElytraFlying();
        synchronized (GLIDE_STATE) {
            GlideState state = GLIDE_STATE.get(player);
            // 同一次滑翔里 ticksElytraFlying 单调递增；一旦变小说明落地/重新起飞，换新状态。
            if (state == null || flyingTicks < state.lastFlyingTicks) {
                state = new GlideState();
                GLIDE_STATE.put(player, state);
            }
            state.lastFlyingTicks = flyingTicks;
            return state;
        }
    }

    /**
     * ASM 钩子：替换 {@code Entity#turn} 里的俯仰夹取。
     *
     * <p>本词条滑翔中且配置允许时，把 -90~90 的夹取放开（保留原值，相当于万向锁解除）；
     * 落地后仍保留落地瞬间的俯仰（见 {@link #updateClientPitchState}），等玩家把视角转回
     * ±90° 以内才恢复夹取；其余情况保持原版夹取。
     */
    public static float adjustTurnPitch(float pitch, float min, float max) {
        if (clientTurnPitchFree || clientKeepLandingPitch) {
            return pitch;
        }
        return MathHelper.clamp(pitch, min, max);
    }

    /**
     * 客户端 tick 刷新视角状态（{@link #adjustTurnPitch} / {@link #endTurn} 会读）：
     * 是否放开俯仰夹取、以及“落地后保留落地瞬间的视角”。
     *
     * <p>落地时把俯仰归一化到 (-180, 180]（与原值只差 360 的整数倍，画面完全不变），
     * 这样“保留视角”的窗口是有界的：滑翔里翻过好几圈（俯仰累积成 700° 之类）落地的，
     * 归一化后立刻回到正常范围；俯仰仍在 ±90° 之外的，先不夹取，由玩家自己转回来。
     */
    public static void updateClientPitchState(EntityPlayer player, boolean gliding) {
        clientTurnPitchFree = gliding;
        if (gliding || player == null) {
            clientKeepLandingPitch = false;
            return;
        }
        float pitch = player.rotationPitch;
        float canonical = pitch % 360.0F;
        if (canonical > 180.0F) {
            canonical -= 360.0F;
        } else if (canonical <= -180.0F) {
            canonical += 360.0F;
        }
        if (canonical != pitch) {
            float delta = canonical - pitch;
            player.rotationPitch = canonical;
            player.prevRotationPitch += delta;
        }
        clientKeepLandingPitch = FoxConfig.elytraFlightUnlockPitch
                && Math.abs(canonical) > 90.0F;
    }

    /** ASM 钩子：{@code Entity#turn} 入口，记录本次输入前的 yaw/pitch。 */
    public static void beginTurn(net.minecraft.entity.Entity entity) {
        if (entity == null) {
            return;
        }
        TURN_START.set(new float[]{entity.rotationYaw, entity.rotationPitch});
    }

    /**
     * ASM 钩子：{@code Entity#turn} 返回前。
     *
     * <p>倒飞（输入开始时 |pitch| &gt; 90°）时，屏幕相对方向与世界轴方向相反，
     * 这里把本次 yaw/pitch 增量取反，让鼠标左右/上下符合屏幕直觉。
     * 物理仍然使用真实俯仰，倒飞特性保留。落地后保留视角的窗口里
     * （{@link #clientKeepLandingPitch}）同样按倒飞处理。
     */
    public static void endTurn(net.minecraft.entity.Entity entity) {
        float[] start = TURN_START.get();
        if (start == null) {
            return;
        }
        TURN_START.remove();

        if (!(entity instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) entity;
        if (!FoxConfig.elytraFlightUnlockPitch
                || !hasFlight(player)
                || !(player.isElytraFlying() || clientKeepLandingPitch)) {
            return;
        }
        // 本次鼠标输入开始时还在正常角度内：这一拍不反转，避免刚越过 90° 时来回抖。
        if (!isInvertedPitch(start[1])) {
            return;
        }

        float dYaw = entity.rotationYaw - start[0];
        // 只反 yaw：俯仰方向在越过 ±90° 后屏幕上的上下方向本来就仍与世界 pitch 同向，
        // 之前连 pitch 一起反转会导致上下颠倒。
        entity.rotationYaw = start[0] - dYaw;
        // 方法内部已经把 prevRotationYaw 也按原增量推进过，这里把增量方向纠回来。
        entity.prevRotationYaw -= 2.0F * dYaw;
    }

    /** ASM 钩子：{@code Entity#setPositionAndRotation} 入口，记录正在处理的实体。 */
    public static void enterPositionSet(net.minecraft.entity.Entity entity) {
        POSITION_ENTITY.set(entity);
    }

    /**
     * ASM 钩子：{@code Entity#setPositionAndRotation} 里的俯仰夹取。
     *
     * <p>服务端处理玩家移动包时会用 ±90 夹取，本词条滑翔时让它保持客户端发来的真实俯仰，
     * 否则客户端（物理已解锁）和服务端会因俯仰不同步而打架。落地后保留视角的窗口里
     * 同理先不夹取，等客户端把俯仰转回 ±90° 以内（投掷物方向等服务端计算才会与视角一致）。
     */
    public static float adjustPositionPitch(float pitch, float min, float max) {
        net.minecraft.entity.Entity entity = POSITION_ENTITY.get();
        if (entity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) entity;
            if (FoxConfig.elytraFlightUnlockPitch) {
                if (player.isElytraFlying() && hasFlight(player)) {
                    return pitch;
                }
                if (Math.abs(pitch) > 90.0F) {
                    return pitch;
                }
            }
        }
        return MathHelper.clamp(pitch, min, max);
    }

    /** 骑士史莱姆锭（优先取矿辞，取不到返回空）。 */
    public static ItemStack knightslimeIngot() {
        net.minecraft.util.NonNullList<ItemStack> ores =
                net.minecraftforge.oredict.OreDictionary.getOres("ingotKnightslime");
        if (ores.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return ores.get(0).copy();
    }

    // ------------------------------------------------------------------
    // 原版 sin/cos 查找表修复
    // ------------------------------------------------------------------

    /**
     * 修复原版 1.12.2 的一个除零隐患：{@code MathHelper.sin/cos} 是 65536 项查找表，
     * {@code cos} 在参数（弧度）写入后索引回绕到 0 时会返回<b>精确 0.0F</b>。
     * 原版 {@code travel} 的鞘翅分支里 {@code d6 = sqrt(look.x² + look.z²)}，俯仰为负时
     * <pre>
     *   motionX -= look.x * d10 / d6;
     *   motionZ -= look.z * d10 / d6;
     * </pre>
     * 这一段<b>没有 d6 &gt; 0 的守卫</b>；cos 精确为 0 时 look.x/look.z 也是 0，于是 0/0 得到 NaN，
     * 位置 X/Z 从此永久 NaN，下一包移动包就是 NaN → 原版判定非法移动包直接踢人。
     * 原版俯仰被夹在 ±90° 内时索引永远到不了回绕点，所以只有本词条“万向锁解锁”后才可能触发。
     *
     * <p>修法：滑翔解锁俯仰时，用 double 精度重算旋转向量（Math.cos 不会精确为 0），
     * 且 {@code look.x/d6} 的比值与原来完全一致，物理不变。
     *
     * @return 修正后的朝向向量；不需要修正时返回 null（继续走原版）
     */
    public static Vec3d fixedRotationVector(net.minecraft.entity.Entity entity, float pitch, float yaw) {
        if (!(entity instanceof EntityPlayer) || !FoxConfig.elytraFlightUnlockPitch) {
            return null;
        }
        EntityPlayer player = (EntityPlayer) entity;
        if (!player.isElytraFlying() || !hasFlight(player)) {
            return null;
        }
        double yawRad = Math.toRadians(-yaw) - Math.PI;
        double horizontalX = Math.sin(yawRad);
        double horizontalZ = Math.cos(yawRad);
        double pitchCos = -Math.cos(Math.toRadians(-pitch));
        double pitchSin = Math.sin(Math.toRadians(-pitch));
        return new Vec3d(horizontalX * pitchCos, pitchSin, horizontalZ * pitchCos);
    }

    /** 客户端起飞请求的服务端校验，条件与原版 {@code START_FALL_FLYING} 处理一致。 */
    public static void handleStartRequest(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        // 已经在滑翔：重复的起飞请求当作无事发生。
        // 客户端在服务端刚设置滑翔、还没收到同步的那几 tick 里可能重复发请求，
        // 若不在这里短路，下面的 clearElytraFlying 会把刚起飞的滑翔立刻取消。
        if (player.isElytraFlying()) {
            return;
        }
        if (!player.onGround && player.motionY < 0.0D
                && !player.isInWater()) {
            ItemStack chest = player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
            if (isFlightChest(chest) && isFlightUsable(chest)) {
                player.setElytraFlying();
                return;
            }
        }
        player.clearElytraFlying();
    }
}
