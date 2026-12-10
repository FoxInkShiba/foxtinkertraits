package com.fox.handler;

import com.fox.config.FoxConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 本质——工具强化。
 *
 * <p>用带该词条的工具攻击时，有一定概率（默认 100%）「无视拦截」，使攻击能正常打中目标：
 * <ul>
 *   <li>无视 {@code LivingAttackEvent} 的取消（如冠军强敌的「防护」词条）；</li>
 *   <li>无视 {@code isEntityInvulnerable}（invulnerable 无敌标志）；</li>
 *   <li>无视创造模式玩家的免伤（{@code capabilities.disableDamage}）。</li>
 * </ul>
 *
 * <p><b>实现方式</b>：不绕过 {@code attackEntityFrom}，而是用 {@code @Redirect} 让该方法的
 * 几个「早期拦截点」在满足条件时直接放行；其余流程（无敌帧、护甲、减伤、受伤动画、
 * 死亡判定、击退）全部照常执行。
 *
 * <p><b>判定复用与隔离</b>：一次攻击要在多个放行点判定，必须复用同一个随机结果；
 * 但服务端是单线程，一次攻击中又可能嵌套触发另一次攻击（反伤、连锁伤害等）。
 * 因此不能用一个全局布尔缓存，而是维护<b>逐线程的调用栈</b>：每次进入
 * {@code attackEntityFrom} 压一层，退出时弹一层，判定只认<b>栈顶且防御者身份匹配</b>
 * 的那一层。这样"我方攻击"的放行结果绝不会泄漏到"我方受击"。
 */
public final class EssenceHandler {

    private static final String MODIFIER_ID = "essence";

    /** 逐线程的攻击调用栈。栈顶代表当前正在处理的攻击。 */
    private static final ThreadLocal<Deque<Frame>> STACK = ThreadLocal.withInitial(ArrayDeque::new);

    private EssenceHandler() {
    }

    /** 一次 {@code attackEntityFrom} 对应的判定帧。 */
    private static final class Frame {
        final Entity defender;
        boolean decided;
        boolean allowed;

        Frame(Entity defender) {
            this.defender = defender;
        }
    }

    // ------------------------------------------------------------------
    // 生命周期：由 VanillaTransformer 在 attackEntityFrom 的头/尾调用
    // ------------------------------------------------------------------

    /** 进入一次攻击判定（{@code attackEntityFrom} 入口）。 */
    public static void enterAttack(Entity defender) {
        if (defender == null) {
            return;
        }
        STACK.get().push(new Frame(defender));
    }

    /** 退出一次攻击判定（{@code attackEntityFrom} 出口）。 */
    public static void exitAttack() {
        Deque<Frame> stack = STACK.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
        if (stack.isEmpty()) {
            STACK.remove();
        }
    }

    // ------------------------------------------------------------------
    // 放行判定
    // ------------------------------------------------------------------

    /**
     * 判断"对指定防御者的这次拦截"是否应被本质放行。
     *
     * <p>分两种情况：
     * <ul>
     *   <li><b>栈顶帧的防御者正是本次受击者</b>：属于本次 {@code attackEntityFrom}，复用同一随机结果
     *       （同一次攻击只 roll 一次）。</li>
     *   <li><b>没有匹配的帧</b>：说明调用发生在 {@code attackEntityFrom} 之外，例如
     *       {@code EntityMob#attackEntityFrom} 在调用 {@code super} 之前的 {@code isEntityInvulnerable}
     *       检查。此时独立判定一次，<b>不写入任何缓存</b>，因此不会把结果泄漏到别的攻击。</li>
     * </ul>
     *
     * @param defender   正在受击的实体
     * @param trueSource 攻击来源的真源
     */
    public static boolean shouldBypass(Entity defender, Entity trueSource) {
        Deque<Frame> stack = STACK.get();
        Frame frame = stack.peek();
        if (frame != null && frame.defender == defender) {
            if (!frame.decided) {
                frame.decided = true;
                frame.allowed = rollBypass(trueSource);
            }
            return frame.allowed;
        }
        // 无匹配帧：独立判定，绝不写缓存，避免串味。
        return rollBypass(trueSource);
    }

    /** 只读：当前攻击是否已放行（用于创造免伤那个拿不到来源的放行点）。 */
    public static boolean isBypassActive() {
        Frame frame = STACK.get().peek();
        return frame != null && frame.decided && frame.allowed;
    }

    /**
     * 攻击者是否持有带本质的工具，并且本次概率判定通过。
     *
     * <p>会 roll 随机数，仅在攻击帧内被 {@link #shouldBypass} 调用一次。
     */
    private static boolean rollBypass(Entity trueSource) {
        if (!(trueSource instanceof EntityPlayer)) {
            return false;
        }
        EntityPlayer attacker = (EntityPlayer) trueSource;
        int level = getToolLevel(attacker);
        if (level <= 0) {
            return false;
        }
        float chance = getChance(attacker, level);
        if (chance >= 1.0F) {
            return true;
        }
        if (chance <= 0.0F) {
            return false;
        }
        return attacker.getRNG().nextFloat() < chance;
    }

    // ------------------------------------------------------------------
    // 工具等级读取
    // ------------------------------------------------------------------

    /** 取攻击者主手/副手工具上本词条的等级（取较高者）。 */
    private static int getToolLevel(EntityPlayer attacker) {
        int level = readLevel(attacker.getHeldItemMainhand());
        level = Math.max(level, readLevel(attacker.getHeldItemOffhand()));
        return level;
    }

    private static int readLevel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, MODIFIER_ID);
        if (tag == null) {
            return 0;
        }
        return ModifierNBT.readTag(tag).level;
    }

    /** 触发概率：默认每级 chancePerLevel，夹到 [0,1]；配置了公式则以公式为准（不夹取）。 */
    private static float getChance(EntityPlayer attacker, int level) {
        double chancePerLevel = FoxConfig.essenceChancePerLevel;
        Double fromFormula = com.fox.formula.FormulaEngine.eval(
                com.fox.formula.FormulaEngine.ESSENCE,
                attacker,
                com.fox.formula.Vars.of()
                        .put("level", level)
                        .put("chancePerLevel", chancePerLevel));
        if (fromFormula != null) {
            return (float) (double) fromFormula;
        }
        float chance = (float) (level * chancePerLevel);
        return Math.max(0.0F, Math.min(1.0F, chance));
    }
}
