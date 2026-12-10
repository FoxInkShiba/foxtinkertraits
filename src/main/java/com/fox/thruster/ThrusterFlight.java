package com.fox.thruster;

import com.fox.config.FoxConfig;
import com.fox.formula.FormulaEngine;
import com.fox.formula.Vars;
import c4.conarm.lib.tinkering.TinkersArmor;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.Vec3d;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;

/**
 * 推进器词条的运行期逻辑：燃料（current）读写、烟花火箭时长换算、垂直推进与滑翔助推。
 *
 * <p>燃料单位是「秒」：1 current 相当于 1 秒烟花火箭加速量。
 * <ul>
 *   <li>无鞘翅/有鞘翅的推进模式（类飓风长靴）：每秒消耗 {@code hoverFuelPerSecond}；</li>
 *   <li>鞘翅滑翔时的火箭助推：每秒消耗 {@code glideFuelPerSecond}。</li>
 * </ul>
 *
 * <p>{@code current} 本身是整数（匠魂词条 NBT 里的强化次数），小数余量存在同一个词条
 * 标签下的 {@link #TAG_FUEL_FRACTION} 里，所以实际燃料是浮点数，不会因为「只差一点
 * 就到速度阈值」而浪费整点燃料。
 *
 * <p>物理只在客户端施加（玩家位移本来就由客户端主导），服务端负责把客户端报上来的
 * 燃料与「正在推进」状态写回物品 NBT、在推进期间清零摔落高度、并在蹲下时拦住原版
 * 「按住跳跃直接起飞滑翔」（把蹲下留给推进器手势）；鞘翅起飞本身仍按原版方式触发。
 *
 * <p>摔落伤害不做免疫：推进期间摔落高度会清零，所以「先摔一段 → 推进减速/上升 → 落地」
 * 只按推进结束之后的那一段下落计算伤害；之后自由落体撞地仍然正常结算。
 */
public final class ThrusterFlight {

    /** NBT 里注册的词条 ID（{@link c4.conarm.lib.traits.AbstractArmorTrait} 会自动加 {@code _armor}）。 */
    public static final String IDENTIFIER = "thruster_armor";

    /** 燃料的小数余量（0 ≤ x &lt; 1），和整数部分 {@code current} 一起构成浮点燃料。 */
    private static final String TAG_FUEL_FRACTION = "ThrusterFuelFraction";

    /** 每秒 tick 数。 */
    private static final double TICKS_PER_SECOND = 20.0D;

    /** 下落中（motionY &lt; 0）时内置推力/初速度的倍率：默认翻倍，用来更快刹住下坠。 */
    private static final double DESCENDING_THRUST_MULTIPLIER = 2.0D;

    /**
     * 强化台匹配到烟花火箭时记下的「本次能加多少 current」。
     *
     * <p>匠魂的 {@code Modifier#apply} 拿不到被消耗的强化物，只能在
     * {@code RecipeMatch#matches} 里先看烟花 NBT、用线程本地变量传递到 {@code apply}。
     */
    private static final ThreadLocal<Integer> CAPTURED_FUEL = new ThreadLocal<>();

    private ThrusterFlight() {
    }

    // ------------------------------------------------------------------
    // 词条等级
    // ------------------------------------------------------------------

    /** 读取某件物品上的推进器等级；不是该词条返回 0。 */
    public static int traitLevel(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof TinkersArmor)) {
            return 0;
        }
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, IDENTIFIER);
        if (tag == null) {
            return 0;
        }
        return ModifierNBT.readTag(tag).level;
    }

    /** 是否带推进器词条（等级 > 0）。 */
    public static boolean isThrusterBoots(ItemStack stack) {
        return traitLevel(stack) > 0;
    }

    /** 玩家脚上的靴子。 */
    public static ItemStack bootsOf(EntityPlayer player) {
        if (player == null) {
            return ItemStack.EMPTY;
        }
        return player.getItemStackFromSlot(EntityEquipmentSlot.FEET);
    }

    /** 玩家穿着的推进器等级；没穿返回 0。 */
    public static int levelOf(EntityPlayer player) {
        return traitLevel(bootsOf(player));
    }

    /** 玩家是否穿着带推进器词条的靴子。 */
    public static boolean hasThruster(EntityPlayer player) {
        return player != null && levelOf(player) > 0;
    }

    // ------------------------------------------------------------------
    // 燃料（current）
    // ------------------------------------------------------------------

    /** 词条标签里的剩余燃料（整数 current + 小数余量）。 */
    public static double fuelFromTag(NBTTagCompound tag) {
        if (tag == null) {
            return 0.0D;
        }
        int whole = tag.getInteger("current");
        if (whole < 0) {
            whole = 0;
        }
        double fraction = tag.hasKey(TAG_FUEL_FRACTION)
                ? tag.getDouble(TAG_FUEL_FRACTION) : 0.0D;
        // 手改 NBT / 旧数据兜底：小数部分只在 [0,1) 内才算数。
        if (!(fraction >= 0.0D) || !(fraction < 1.0D)) {
            fraction = 0.0D;
        }
        return whole + fraction;
    }

    /** 读取物品上的剩余燃料；不是推进器返回 0。 */
    public static double readFuel(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof TinkersArmor)) {
            return 0.0D;
        }
        return fuelFromTag(TinkerUtil.getModifierTag(stack, IDENTIFIER));
    }

    /** 把剩余燃料写回物品，整数部分存 current、小数部分存隐藏键。 */
    public static void writeFuel(ItemStack stack, double fuel) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof TinkersArmor)) {
            return;
        }
        if (!Double.isFinite(fuel)) {
            return;
        }
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, IDENTIFIER);
        if (tag == null) {
            return;
        }
        double value = Math.max(0.0D, fuel);
        int whole = (int) Math.min((double) Integer.MAX_VALUE, Math.floor(value));
        double fraction = value - whole;
        tag.setInteger("current", whole);
        if (fraction > 1.0E-9D) {
            tag.setDouble(TAG_FUEL_FRACTION, fraction);
        } else {
            tag.removeTag(TAG_FUEL_FRACTION);
        }
    }

    /** 强化时增加燃料（1 个烟花火箭 = 它在 NBT 里写的飞行时长，至少 1）。 */
    public static void addFuel(ItemStack stack, int amount) {
        if (stack == null || stack.isEmpty() || amount <= 0) {
            return;
        }
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, IDENTIFIER);
        if (tag == null) {
            return;
        }
        long whole = (long) tag.getInteger("current") + amount;
        tag.setInteger("current", (int) Math.min((long) Integer.MAX_VALUE, whole));
    }

    /**
     * 烟花火箭能提供多少 current：读 {@code Fireworks.Flight}（1/2/3），
     * 没有 NBT 的火箭按 1 算（原版发射时也是按 1 计算存活时间）。
     */
    public static int fireworkFuel(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem() != Items.FIREWORKS) {
            return 1;
        }
        NBTTagCompound root = stack.getTagCompound();
        if (root == null || !root.hasKey("Fireworks", 10)) {
            return 1;
        }
        int flight = root.getCompoundTag("Fireworks").getByte("Flight");
        return Math.max(1, flight);
    }

    /** 强化台匹配阶段调用：记住这次烟花能给多少 current。 */
    public static void captureFuel(int fuel) {
        CAPTURED_FUEL.set(Math.max(1, fuel));
    }

    /** 强化阶段调用：取出并清空上面记下的 current（读不到按 1 算）。 */
    public static int takeCapturedFuel() {
        Integer fuel = CAPTURED_FUEL.get();
        CAPTURED_FUEL.remove();
        return fuel == null ? 1 : Math.max(1, fuel);
    }

    // ------------------------------------------------------------------
    // 配置换算（都先看公式槽位，留空才用内置默认）
    // ------------------------------------------------------------------

    /** 当前是否在往下掉（推进时据此给双倍推力）。 */
    private static boolean isDescending(EntityPlayer player) {
        return player != null && player.motionY < 0.0D;
    }

    /** 下落倍率：往下掉时 {@value #DESCENDING_THRUST_MULTIPLIER}，否则 1。 */
    private static double descendMultiplier(EntityPlayer player) {
        return isDescending(player) ? DESCENDING_THRUST_MULTIPLIER : 1.0D;
    }

    /**
     * 推进模式每 tick 的垂直加速度（格/tick²）。
     *
     * <p>内置默认在玩家<b>有向下速度</b>时会翻倍（{@code base × descendMultiplier}），
     * 让下坠中重新推进能更快刹住；公式返回值按原样使用，需要时可自己乘
     * {@code descendMultiplier} 变量。
     */
    public static double hoverAccel(EntityPlayer player, int level) {
        int lv = Math.max(1, level);
        double perLevel = Math.max(0.0D, FoxConfig.thrusterAccelPerLevel);
        double base = perLevel * lv;
        double mult = descendMultiplier(player);
        Double fromFormula = FormulaEngine.eval(FormulaEngine.THRUSTER_ACCEL, player,
                Vars.of().put("level", lv).put("perLevel", perLevel).put("base", base)
                        .put("motionY", player == null ? 0.0D : player.motionY)
                        .put("falling", isDescending(player))
                        .put("descendMultiplier", mult));
        return fromFormula != null ? Math.max(0.0D, fromFormula) : base * mult;
    }

    /**
     * 刚起飞推进时给的初速度（格/tick），默认 ≈ 原版重力，只用来抵消重力。
     *
     * <p>和加速度一样：内置默认在下落中翻倍，公式返回值按原样使用。
     */
    public static double hoverInitialImpulse(EntityPlayer player, int level) {
        int lv = Math.max(1, level);
        double base = Math.max(0.0D, FoxConfig.thrusterInitialImpulse);
        double mult = descendMultiplier(player);
        Double fromFormula = FormulaEngine.eval(FormulaEngine.THRUSTER_IMPULSE, player,
                Vars.of().put("level", lv).put("impulse", base).put("base", base)
                        .put("motionY", player == null ? 0.0D : player.motionY)
                        .put("falling", isDescending(player))
                        .put("descendMultiplier", mult));
        return fromFormula != null ? Math.max(0.0D, fromFormula) : base * mult;
    }

    /** 推进模式的上升速度上限（格/tick）。 */
    public static double hoverMaxSpeed(EntityPlayer player, int level) {
        int lv = Math.max(1, level);
        double perLevel = Math.max(0.0D, FoxConfig.thrusterMaxSpeedPerLevel);
        double base = perLevel * lv;
        Double fromFormula = FormulaEngine.eval(FormulaEngine.THRUSTER_MAX_SPEED, player,
                Vars.of().put("level", lv).put("perLevel", perLevel).put("base", base));
        return fromFormula != null ? Math.max(0.0D, fromFormula) : base;
    }

    /** 滑翔助推的目标速度（格/tick）：默认 1 级 = 1.5，2 级 = 3.0，3 级 = 4.5。 */
    public static double glideTargetSpeed(EntityPlayer player, int level) {
        int lv = Math.max(1, level);
        double rocketSpeed = Math.max(0.0D, FoxConfig.thrusterRocketSpeed);
        double base = rocketSpeed * lv;
        Double fromFormula = FormulaEngine.eval(FormulaEngine.THRUSTER_GLIDE_SPEED, player,
                Vars.of().put("level", lv).put("rocketSpeed", rocketSpeed).put("base", base));
        return fromFormula != null ? Math.max(0.0D, fromFormula) : base;
    }

    /** 推进模式每 tick 消耗的燃料（公式配的是每秒消耗，这里换成每 tick）。 */
    public static double hoverFuelPerTick(EntityPlayer player, int level) {
        return fuelPerSecond(FormulaEngine.THRUSTER_HOVER_FUEL, player, level,
                Math.max(0.0D, FoxConfig.thrusterHoverFuelPerSecond)) / TICKS_PER_SECOND;
    }

    /** 滑翔助推每 tick 消耗的燃料（公式配的是每秒消耗，这里换成每 tick）。 */
    public static double glideFuelPerTick(EntityPlayer player, int level) {
        return fuelPerSecond(FormulaEngine.THRUSTER_GLIDE_FUEL, player, level,
                Math.max(0.0D, FoxConfig.thrusterGlideFuelPerSecond)) / TICKS_PER_SECOND;
    }

    /** 燃料公式的公共部分：返回「每秒消耗」，留空用内置默认。 */
    private static double fuelPerSecond(String formulaKey, EntityPlayer player, int level, double base) {
        int lv = Math.max(1, level);
        Double fromFormula = FormulaEngine.eval(formulaKey, player,
                Vars.of().put("level", lv).put("perSecond", base).put("base", base));
        return fromFormula != null ? Math.max(0.0D, fromFormula) : base;
    }

    // ------------------------------------------------------------------
    // 物理（客户端施加）
    // ------------------------------------------------------------------

    /**
     * 类飓风长靴的垂直推进：速度未到上限时 {@code motionY += accel}，到达上限后夹住。
     *
     * <p>只改垂直速度，不加水平速度（和飓风长靴的“几乎只往上走”一致）。
     * 玩家有向下速度时每 tick 的推力默认翻倍（见 {@link #hoverAccel}）。
     */
    public static void applyHover(EntityPlayer player, int level) {
        if (player == null) {
            return;
        }
        double accel = hoverAccel(player, level);
        double cap = hoverMaxSpeed(player, level);
        if (accel <= 0.0D || player.motionY >= cap) {
            return;
        }
        player.motionY = Math.min(player.motionY + accel, cap);
    }

    /**
     * 刚起飞推进的那一下：只加一个刚好抵消重力的初速度，再由 {@link #applyHover} 每 tick 加速。
     *
     * <p>不把下坠速度归零——下落中按下也能「慢慢减速」，而不是瞬间停住；空中松开再按不会
     * 重复给这个初速度（客户端只在一次滞空里给第一次）。
     */
    public static void applyHoverImpulse(EntityPlayer player, int level) {
        if (player == null) {
            return;
        }
        double impulse = hoverInitialImpulse(player, level);
        if (impulse <= 0.0D) {
            return;
        }
        double cap = hoverMaxSpeed(player, level);
        player.motionY = Math.min(player.motionY + impulse, cap);
    }

    /**
     * 鞘翅滑翔时的「烟花火箭助推」：套用原版烟花对鞘翅玩家的每 tick 推动公式
     * {@code motion += look * 0.1 + (look * target - motion) * 0.5}，
     * 目标速度随等级提高（2 级 = 2 倍烟花速度）。
     *
     * <p>只有这一下确实会让速度变大（也就是「当前速度低于烟花能推到的速度」）时才生效；
     * 已经在俯冲、速度超过烟花时什么都不做，也不扣燃料。
     *
     * @return 本次是否施加了助推
     */
    public static boolean applyGlideBoost(EntityPlayer player, int level) {
        if (player == null) {
            return false;
        }
        double target = glideTargetSpeed(player, level);
        if (target <= 0.0D) {
            return false;
        }
        Vec3d look = player.getLookVec();
        double deltaX = look.x * 0.1D + (look.x * target - player.motionX) * 0.5D;
        double deltaY = look.y * 0.1D + (look.y * target - player.motionY) * 0.5D;
        double deltaZ = look.z * 0.1D + (look.z * target - player.motionZ) * 0.5D;
        // 与当前速度同向（点积为正）才意味着加速；否则等于烟花在给你减速，直接不触发。
        double dot = deltaX * player.motionX + deltaY * player.motionY + deltaZ * player.motionZ;
        if (dot <= 1.0E-6D) {
            return false;
        }
        player.motionX += deltaX;
        player.motionY += deltaY;
        player.motionZ += deltaZ;
        return true;
    }

    // ------------------------------------------------------------------
    // 服务端：鞘翅起飞入口
    // ------------------------------------------------------------------

    /**
     * 替换原版 {@code NetHandlerPlayServer#processEntityAction} 里
     * {@code START_FALL_FLYING} 分支的 {@code player.setElytraFlying()}。
     *
     * <p>鞘翅飞行本身仍按原版触发（空中按住跳跃）；只有穿推进器靴子并且<b>蹲下</b>时跳过——
     * 蹲下要留给「蹲 + 双击跳跃」的纯垂直推进手势，不跳过的话起飞包会立刻把玩家切成滑翔。
     */
    public static void setElytraFlyingIfAllowed(EntityPlayerMP player) {
        if (player == null) {
            return;
        }
        if (hasThruster(player) && player.isSneaking()) {
            return;
        }
        player.setElytraFlying();
    }
}
