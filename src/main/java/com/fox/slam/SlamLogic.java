package com.fox.slam;

import com.fox.config.FoxConfig;
import com.fox.formula.FormulaEngine;
import com.fox.formula.Vars;
import c4.conarm.lib.tinkering.TinkersArmor;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 下砸词条的运行期逻辑：下落加速（客户端）与落地摔落伤害转移（服务端）。
 *
 * <p>倍率 = 1 + 等级 × {@code slamMultiplierPerLevel}（默认 1.0，即 1 级 2 倍、2 级 3 倍、3 级 4 倍）：
 * <ul>
 *   <li>下落时把向下加速度乘以该倍率（在客户端施加，玩家位移本来就由客户端主导）；</li>
 *   <li>落地时把摔落距离乘以该倍率、再套原版摔落伤害公式，得到的伤害由落点下方半径内的活体平分，
 *       伤害来源记为玩家；这次摔落伤害不再由玩家自己承担。</li>
 * </ul>
 *
 * <p>加速只在蹲下且正在下落时生效；空中松开蹲会立刻停止额外加速（不保留任何状态），
 * 直到重新蹲下或落地。鞘翅滑翔与水中同样生效；伤害转移不要求蹲下。
 */
public final class SlamLogic {

    /** NBT 里注册的词条 ID（{@link c4.conarm.lib.traits.AbstractArmorTrait} 会自动加 {@code _armor}）。 */
    public static final String IDENTIFIER = "slam_armor";

    /** 原版每 tick 重力，用来把「倍率」换算成额外向下加速度。 */
    private static final double VANILLA_GRAVITY = 0.08D;

    /** 原版摔落伤害阈值：摔落距离超过该值才会产生摔落伤害。 */
    private static final float FALL_DAMAGE_THRESHOLD = 3.0F;

    /** 判定盒在脚上方留的高度（让同高度站在旁边的活体也算在「下方」）。 */
    private static final double AREA_ABOVE = 0.6D;

    private SlamLogic() {
    }

    // ------------------------------------------------------------------
    // 词条等级
    // ------------------------------------------------------------------

    /** 读取某件物品上的下砸等级；不是该词条返回 0。 */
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

    /** 玩家腿上的护腿。 */
    public static ItemStack leggingsOf(EntityPlayer player) {
        if (player == null) {
            return ItemStack.EMPTY;
        }
        return player.getItemStackFromSlot(EntityEquipmentSlot.LEGS);
    }

    /** 玩家穿着的下砸等级；没穿返回 0。 */
    public static int levelOf(EntityPlayer player) {
        return traitLevel(leggingsOf(player));
    }

    /** 玩家是否穿着带下砸词条的护腿。 */
    public static boolean hasSlam(EntityPlayer player) {
        return player != null && levelOf(player) > 0;
    }

    /** 等级对应的倍率：默认 1 级 = 1 + 1 × 每级倍率（默认 1 级 2 倍、2 级 3 倍、3 级 4 倍）。 */
    public static double multiplier(EntityPlayer player, int level) {
        if (level <= 0) {
            return 1.0D;
        }
        int lv = Math.max(1, level);
        double perLevel = Math.max(0.0D, FoxConfig.slamMultiplierPerLevel);
        double base = 1.0D + lv * perLevel;
        Double fromFormula = FormulaEngine.eval(FormulaEngine.SLAM_MULTIPLIER, player,
                Vars.of().put("level", lv).put("perLevel", perLevel).put("base", base));
        return fromFormula != null ? fromFormula : base;
    }

    // ------------------------------------------------------------------
    // 客户端：下落加速
    // ------------------------------------------------------------------

    /**
     * 蹲下且正在下落时，按倍率补一份额外向下加速度（等效重力 ×倍率）。
     *
     * <p>每 tick 调用一次；不蹲 / 不向下运动时什么都不做，也不留状态，所以空中松开蹲会立即停止加速。
     * 创造/旁观飞行与骑乘时不生效；鞘翅滑翔与水中照常生效。
     * 按住跳跃键也照样生效——只有推进器真的在推进时由客户端处理器让路（推进器优先）。
     */
    public static void applyFallAccel(EntityPlayer player, int level) {
        if (player == null || level <= 0) {
            return;
        }
        if (!player.isSneaking() || player.onGround || player.motionY >= 0.0D) {
            return;
        }
        if (player.capabilities.isFlying || player.isSpectator() || player.isRiding()) {
            return;
        }
        double mult = multiplier(player, level);
        double base = VANILLA_GRAVITY * Math.max(0.0D, mult - 1.0D);
        Double fromFormula = FormulaEngine.eval(FormulaEngine.SLAM_ACCEL, player,
                Vars.of().put("level", Math.max(1, level)).put("multiplier", mult)
                        .put("gravity", VANILLA_GRAVITY).put("base", base));
        double extra = fromFormula != null ? Math.max(0.0D, fromFormula) : base;
        if (extra <= 0.0D) {
            return;
        }
        player.motionY -= extra;
    }

    // ------------------------------------------------------------------
    // 服务端：落地摔落伤害转移
    // ------------------------------------------------------------------

    /**
     * 落地摔落伤害结算：摔落距离超过阈值时，把「摔落距离 × 倍率」套原版摔落伤害公式得到的伤害
     * 平分给落点下方（水平半径 {@code slamRadius}、向下约 2 格）的所有活体，伤害来源记为玩家。
     *
     * @param jumpBoost 原版公式里跳跃提升带来的伤害减免（每级 1，0 表示没有）
     * @return true 表示伤害已经转移，调用方应取消这次摔落伤害
     */
    public static boolean transferFallDamage(EntityPlayer player, float distance,
                                             float damageMultiplier, float jumpBoost) {
        if (player == null || player.world == null || player.world.isRemote) {
            return false;
        }
        int level = levelOf(player);
        if (level <= 0) {
            return false;
        }
        if (!(distance > FALL_DAMAGE_THRESHOLD)) {
            return false;
        }
        double mult = multiplier(player, level);
        double baseDamage = MathHelper.ceil(
                (float) ((distance * mult - FALL_DAMAGE_THRESHOLD - jumpBoost) * damageMultiplier));
        Double fromFormula = FormulaEngine.eval(FormulaEngine.SLAM_DAMAGE, player,
                Vars.of().put("level", level).put("distance", distance).put("multiplier", mult)
                        .put("jumpBoost", jumpBoost).put("damageMultiplier", damageMultiplier)
                        .put("base", baseDamage));
        double totalDamage = fromFormula != null ? fromFormula : baseDamage;
        if (totalDamage <= 0.0D) {
            return false;
        }
        List<EntityLivingBase> targets = targetsBelow(player, level);
        if (targets.isEmpty()) {
            return false;
        }
        float share = (float) (totalDamage / targets.size());
        if (share <= 0.0F) {
            return false;
        }
        // 按摔落伤害处理（无视护甲），但来源记成玩家：击杀、经验与掉落都算玩家的；
        // 死亡提示由 SlamDamageSource 换成「xxx 被 xxx 砸扁了」。
        SlamDamageSource source = new SlamDamageSource(player);
        for (EntityLivingBase target : targets) {
            target.attackEntityFrom(source, share);
        }
        return true;
    }

    /**
     * 落点下方的活体：水平距离在判定半径内，竖直方向从脚上方 0.6 格一直向下
     * {@code 半径 + 1} 格。不含玩家自己、旁观者与已经死亡的目标。
     */
    private static List<EntityLivingBase> targetsBelow(EntityPlayer player, int level) {
        double configured = Math.max(0.0D, FoxConfig.slamRadius);
        Double fromFormula = FormulaEngine.eval(FormulaEngine.SLAM_RADIUS, player,
                Vars.of().put("level", Math.max(1, level)).put("radius", configured)
                        .put("base", configured));
        double radius = Math.max(0.0D, fromFormula != null ? fromFormula : configured);
        AxisAlignedBB area = new AxisAlignedBB(
                player.posX - radius,
                player.posY - radius - 1.0D,
                player.posZ - radius,
                player.posX + radius,
                player.posY + AREA_ABOVE,
                player.posZ + radius);
        List<EntityLivingBase> result = new ArrayList<>();
        for (EntityLivingBase entity : player.world.getEntitiesWithinAABB(EntityLivingBase.class, area)) {
            if (entity == player || !entity.isEntityAlive()) {
                continue;
            }
            if (entity instanceof EntityPlayer && ((EntityPlayer) entity).isSpectator()) {
                continue;
            }
            result.add(entity);
        }
        return result;
    }
}
