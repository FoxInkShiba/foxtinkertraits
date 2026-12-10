package com.fox.formula;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 公式通用变量的上下文来源。
 *
 * <p>所有词条公式都能用到下面这些变量（由 {@link FormulaEngine#eval(String, EntityPlayer, Vars)}
 * 在求值前注入，**已被词条自己填过的同名变量优先**）：
 * <ul>
 *   <li>自身：{@code health}、{@code maxHealth}、{@code armor}、{@code foodLevel}、{@code saturation}、
 *       {@code speed}、{@code fallDistance}（当前累计摔落高度，格）；</li>
 *   <li>对手：{@code targetHealth}、{@code targetMaxHealth}、{@code targetArmor}、{@code targetSpeed}、
 *       {@code targetFallDistance}；</li>
 *   <li>双方：{@code relativeSpeed}（两人速度之差的模长）。</li>
 * </ul>
 *
 * <p><b>「对手」只有一份</b>：当前这次伤害交互里的另一方。
 * 被玩家攻击时它就是攻击者；玩家攻击别人时它就是被打的那个实体。
 * 之所以不拆成「攻击我的人 / 我攻击的人」两套，是因为一次伤害链里只有一个对方，
 * 拆两套只会让配置写出两套永远只有一套有值的变量。
 *
 * <h3>为什么用 ThreadLocal + 1 秒超时</h3>
 * 伤害链路（`LivingAttackEvent` → `LivingHurtEvent` → `damageEntity` → `setHealth`）
 * 全在同一线程同一 tick 内完成，公式在链路中间求值，所以把上下文挂在线程上最简单。
 * 但服务端线程会在不同实体之间复用，因此：
 * <ul>
 *   <li>只有上下文里的玩家与当前公式的玩家一致时才采用，避免串味；</li>
 *   <li>超过 {@link #STALE_NANOS} 视为过期；</li>
 *   <li>PvP 时双方各自一份上下文（两个槽位），互不覆盖。</li>
 * </ul>
 */
public final class FormulaContext {

    /** 上下文存活时间：一次伤害结算是同 tick 同步完成的，1 秒足够且足够安全。 */
    private static final long STALE_NANOS = 1_000_000_000L;

    /** 一次伤害链最多涉及两个玩家（PvP 双方），两个槽位足够。 */
    private static final int SLOTS = 2;

    private static final ThreadLocal<Ctx[]> CTX = new ThreadLocal<>();

    private FormulaContext() {
    }

    private static final class Ctx {
        EntityPlayer player;
        /** 当前这次交互的对手：被打时是攻击者，打人时是受害者。 */
        EntityLivingBase opponent;
        long time;
    }

    // ------------------------------------------------------------------
    // 事件采集
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        remember(event.getEntityLiving(), event.getSource());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        remember(event.getEntityLiving(), event.getSource());
    }

    private static void remember(EntityLivingBase victim, DamageSource source) {
        if (victim == null || victim.world == null || victim.world.isRemote || source == null) {
            return;
        }
        EntityLivingBase trueSource = resolveLiving(source.getTrueSource());

        // 视角一：玩家是受害者，对手就是攻击者。
        if (victim instanceof EntityPlayer) {
            EntityLivingBase opponent = trueSource == victim ? null : trueSource;
            remember((EntityPlayer) victim, opponent);
        }

        // 视角二：玩家是攻击者，对手就是被打的实体。
        if (trueSource instanceof EntityPlayer && trueSource != victim) {
            remember((EntityPlayer) trueSource, resolveLiving(victim));
        }
    }

    /**
     * 记录该玩家的对手。同一个玩家在同一 tick 内的后续事件会刷新对手，不会保留上一场的。
     */
    public static void remember(EntityPlayer player, EntityLivingBase opponent) {
        if (player == null) {
            return;
        }
        ctxFor(player).opponent = opponent;
    }

    public static void clear() {
        CTX.remove();
    }

    // ------------------------------------------------------------------
    // 变量注入
    // ------------------------------------------------------------------

    /** 生成一套通用变量；调用方（FormulaEngine）会用「不覆盖已有键」的方式合并。 */
    public static Vars globals(EntityPlayer player) {
        Vars vars = Vars.of();
        if (player == null) {
            return vars;
        }
        vars.put("health", player.getHealth())
                .put("maxHealth", player.getMaxHealth())
                .put("armor", armorOf(player))
                .put("foodLevel", player.getFoodStats().getFoodLevel())
                .put("saturation", player.getFoodStats().getSaturationLevel());

        Ctx ctx = currentFor(player);
        EntityLivingBase target = ctx == null ? null : ctx.opponent;
        vars.put("targetHealth", target == null ? 0.0 : target.getHealth())
                .put("targetMaxHealth", target == null ? 0.0 : target.getMaxHealth())
                .put("targetArmor", target == null ? 0.0 : armorOf(target))
                .put("speed", speedOf(player))
                .put("targetSpeed", speedOf(target))
                .put("relativeSpeed", relativeSpeedOf(player, target))
                .put("fallDistance", player.fallDistance)
                .put("targetFallDistance", target == null ? 0.0 : target.fallDistance);
        return vars;
    }

    /**
     * 实体移动速度（格/秒）。
     *
     * <p>{@code motionX/Y/Z} 是「每 tick 位移」，×20 换成每秒；含走路、冲刺、飞行、击退、下落，
     * 不区分方向，只取模长。
     */
    private static double speedOf(Entity entity) {
        if (entity == null) {
            return 0.0;
        }
        return Math.sqrt(entity.motionX * entity.motionX
                + entity.motionY * entity.motionY
                + entity.motionZ * entity.motionZ) * 20.0;
    }

    /** 双方相对速度（格/秒）：速度向量之差的模长；没有对手时为 0。 */
    private static double relativeSpeedOf(Entity player, Entity target) {
        if (player == null || target == null) {
            return 0.0;
        }
        double dx = player.motionX - target.motionX;
        double dy = player.motionY - target.motionY;
        double dz = player.motionZ - target.motionZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) * 20.0;
    }

    private static double armorOf(EntityLivingBase entity) {
        if (entity == null) {
            return 0.0;
        }
        IAttributeInstance attr = entity.getEntityAttribute(SharedMonsterAttributes.ARMOR);
        return attr == null ? 0.0 : attr.getAttributeValue();
    }

    private static EntityLivingBase resolveLiving(Object entity) {
        return entity instanceof EntityLivingBase ? (EntityLivingBase) entity : null;
    }

    /** 取（或新建）该玩家对应的槽位。 */
    private static Ctx ctxFor(EntityPlayer player) {
        long now = System.nanoTime();
        Ctx[] slots = CTX.get();
        if (slots == null) {
            slots = new Ctx[SLOTS];
            CTX.set(slots);
        }
        Ctx free = null;
        Ctx stale = null;
        for (int i = 0; i < slots.length; i++) {
            Ctx slot = slots[i];
            if (slot == null) {
                if (free == null) {
                    free = new Ctx();
                    slots[i] = free;
                }
                continue;
            }
            if (slot.player == player) {
                slot.time = now;
                return slot;
            }
            if (stale == null && now - slot.time > STALE_NANOS) {
                stale = slot;
            }
        }
        // 两个槽位都新鲜时（正常流程不会发生）覆盖第一个，宁可丢旧数据也不串到别的玩家。
        Ctx ctx = free != null ? free : (stale != null ? stale : slots[0]);
        ctx.player = player;
        ctx.opponent = null;
        ctx.time = now;
        return ctx;
    }

    private static Ctx currentFor(EntityPlayer player) {
        Ctx[] slots = CTX.get();
        if (slots == null) {
            return null;
        }
        long now = System.nanoTime();
        for (Ctx slot : slots) {
            if (slot != null && slot.player == player && now - slot.time <= STALE_NANOS) {
                return slot;
            }
        }
        return null;
    }
}
