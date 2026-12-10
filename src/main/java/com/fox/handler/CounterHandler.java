package com.fox.handler;

import com.fox.config.FoxConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.tools.ToolCore;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 反击——受到攻击时，手持反击工具自动攻击攻击者。
 *
 * <p>反击会造成伤害，伤害又会触发对方的反击，形成互相反击的递归。为此有两个限制：
 * <ul>
 *   <li><b>每 tick 次数上限</b>：{@link FoxConfig#counterMaxPerTick}；</li>
 *   <li><b>每 tick 深度上限</b>：{@link #MAX_DEPTH_PER_TICK}，用于限制同一条递归链的长度。</li>
 * </ul>
 *
 * <p><b>计数方式</b>：用「世界 tick + 该 tick 内已反击次数」表示，key 为玩家 UUID。
 * 不使用 {@code try/finally} 的全局深度计数器——一旦递归深处抛出 {@link StackOverflowError}，
 * {@code finally} 可能来不及执行，计数器会永久停在上限，导致之后再也无法反击（直到死亡/换线程）。
 * 改为按世界 tick 判定后，每 tick 天然重置，不会残留。
 */
public final class CounterHandler {

    /** 每 tick 单玩家最多反击次数（深度上限），硬编码。 */
    private static final int MAX_DEPTH_PER_TICK = 10;

    private static final Random RANDOM = new Random();

    /** 玩家 UUID -> 该 tick 已反击次数，key 的 tick 存在 {@link #lastTick}。 */
    private static final Map<UUID, Integer> tickCount = new HashMap<>();
    private static final Map<UUID, Long> lastTick = new HashMap<>();

    private CounterHandler() {
    }

    /**
     * 优先级 {@link EventPriority#HIGH}：反击会主动对攻击者造成一次伤害，
     * 必须在「修改本次伤害」的监听器（落花之情 / 多层护甲 / 残命之契等）之前执行，
     * 否则反击看到的伤害基准会受它们影响。
     *
     * <p>之所以不用 HIGHEST：那个位置被 {@code StarAbsorbHandler} 占用，
     * 它负责按「原始伤害」把伤害记入恢复池，反击插在它前面会打乱该值。
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHurt(LivingHurtEvent event) {
        EntityLivingBase victim = event.getEntityLiving();
        if (!(victim instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) victim;

        // 找到攻击来源实体
        Entity attacker = event.getSource().getTrueSource();
        if (attacker == null) {
            attacker = event.getSource().getImmediateSource();
        }
        if (attacker == null || attacker == player) {
            return;
        }
        if (!(attacker instanceof EntityLivingBase)) {
            return;
        }

        // 找带反击强化的手持工具：优先主手，其次副手。
        // 先取等级，概率公式可能要用到它。
        ItemStack tool = player.getHeldItemMainhand();
        int level = getCounterLevel(tool);
        if (level <= 0) {
            ItemStack off = player.getHeldItemOffhand();
            int offLevel = getCounterLevel(off);
            if (offLevel > 0) {
                tool = off;
                level = offLevel;
            } else {
                tool = ItemStack.EMPTY;
            }
        }
        if (level <= 0 || tool.isEmpty() || !(tool.getItem() instanceof ToolCore)) {
            return;
        }

        // 每 tick 次数 / 深度上限：按世界 tick 判定，跨 tick 自动重置，异常也不会残留。
        long tick = player.world.getTotalWorldTime();
        UUID uuid = player.getUniqueID();
        Long prevTick = lastTick.get(uuid);
        int count = (prevTick != null && prevTick == tick) ? tickCount.getOrDefault(uuid, 0) : 0;
        int limit = Math.min(MAX_DEPTH_PER_TICK, FoxConfig.counterMaxPerTick);
        if (limit <= 0) {
            return;
        }
        if (count >= limit) {
            return;
        }

        // 概率判定：默认用配置的固定概率，配置了公式则以公式为准（变量含等级与本 tick 次数）。
        double chance = FoxConfig.counterChance;
        Double fromFormula = com.fox.formula.FormulaEngine.eval(
                com.fox.formula.FormulaEngine.COUNTER,
                player,
                com.fox.formula.Vars.of()
                        .put("chance", chance)
                        .put("level", level)
                        .put("maxPerTick", limit)
                        .put("currentCount", count));
        if (fromFormula != null) {
            chance = fromFormula;
        }
        if (chance < 1.0 && RANDOM.nextFloat() >= chance) {
            return;
        }

        // 先计数再执行：ToolHelper.attackEntity 的返回值并不等同于"是否造成伤害"
        // （双节棍等武器可能已 dealDamage 却返回 false），若等返回值再计数，
        // 递归时计数永远不增长，上限就会失效。
        lastTick.put(uuid, tick);
        tickCount.put(uuid, count + 1);

        // ToolHelper.attackEntity 内部会按玩家的攻击冷却缩放伤害
        // （damage *= 0.2 + cooldown² × 0.8）。反击是自动触发，
        // 不应受玩家上一次挥砍的冷却影响，因此这里临时把冷却计时顶满，
        // 让反击始终按满伤害结算；调用后恢复，不影响玩家的真实冷却。
        int savedSwingTicks = com.fox.util.FoxFields.getTicksSinceLastSwing(player);
        com.fox.util.FoxFields.setTicksSinceLastSwing(player,
                Math.max(savedSwingTicks, net.minecraft.util.math.MathHelper.ceil(player.getCooldownPeriod())));
        try {
            // 用 applyCooldown=false 的重载：反击不重置玩家的攻击冷却
            // （4 参版本 applyCooldown=true 会 resetCooldown）。
            ToolHelper.attackEntity(
                    tool,
                    (ToolCore) tool.getItem(),
                    player,
                    attacker,
                    null,
                    false
            );
        } finally {
            com.fox.util.FoxFields.setTicksSinceLastSwing(player, savedSwingTicks);
        }
    }

    private static int getCounterLevel(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, "counter");
        if (tag == null) {
            return 0;
        }
        return ModifierNBT.readTag(tag).level;
    }
}
