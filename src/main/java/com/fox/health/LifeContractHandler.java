package com.fox.health;

import com.fox.config.FoxConfig;
import com.fox.handler.SansHandler;
import com.fox.handler.TimingResolver;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class LifeContractHandler {

    private static final String MODIFIER_ID = "lifecontract_armor";

    private LifeContractHandler() {
    }

    public static double reduceDamage(EntityPlayer player, double amount) {
        if (amount <= 0.0) {
            return amount;
        }
        double reduction = getDamageReduction(player, amount, player.getHealth());
        return amount * (1.0 - reduction);
    }

    /**
     * 残命之契模式 2：在 {@code LivingHurtEvent} 的<b>最后</b>执行减伤。
     *
     * <p>用 {@link EventPriority#LOW}：此时其它监听器（落花之情、多层护甲、扎根、
     * 反击以及其它 mod 的减伤）都已经处理完毕，残命之契按「最终剩余伤害」的比例再减一次，
     * 避免被后续监听器改写而失效。
     *
     * <p>不用 {@code LOWEST}：那个优先级留给「穿甲保护」的独立乘区
     * （{@code TraitPiercingProtection.onHurtFinal}）。同一优先级内 Forge 不保证顺序，
     * 两个都改伤害的监听器放在一起会导致结果不可预测。
     *
     * <p>该逻辑原先写在 {@code BlossomHandler.onHurt} 里（NORMAL 优先级），
     * 与落花之情共用同一个监听器，顺序上会先于多层护甲的 LOW。
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.getEntityLiving();
        if (player.world == null || player.world.isRemote) {
            return;
        }
        if (TimingResolver.resolve(player, "lifecontract",
                FoxConfig.lifeContractDamageTiming, 3) != 2) {
            return;
        }
        double amount = event.getAmount();
        event.setAmount((float) reduceDamage(player, amount));
    }

    public static double reduceHealthTarget(EntityPlayer player, double current, double target) {
        double cap = getHealthCap(player);
        double effectiveCurrent = Math.min(current, cap);
        double effectiveTarget = Math.min(target, cap);

        if (effectiveTarget >= effectiveCurrent) {
            return effectiveTarget;
        }

        double actualLoss = effectiveCurrent - effectiveTarget;
        double reduction = getDamageReduction(player, actualLoss, current);
        return effectiveCurrent - actualLoss * (1.0 - reduction);
    }

    public static double limitHealthTarget(EntityPlayer player, double target) {
        return Math.min(target, getHealthCap(player));
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        EntityPlayer player = event.player;
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        double cap = getHealthCap(player);
        double health = player.getHealth();
        if (health > cap) {
            player.setHealth((float) cap);
        }
    }

    public static double getHealthCap(EntityPlayer player) {
        int level = getLevel(player);
        if (level <= 0) {
            return player.getMaxHealth();
        }
        double maxHealth = player.getMaxHealth();
        int maxLevel = Math.max(1, FoxConfig.lifeContractMaxLevel);
        if (level >= maxLevel) {
            return Math.min(maxHealth, 1.0);
        }
        double healthRatio = 1.0 - ((double) level / (double) maxLevel);
        return Math.min(maxHealth, maxHealth * healthRatio);
    }

    /**
     * 残命之契的减伤率。
     *
     * <p>配置里填了公式时用公式（返回减伤率 r），否则走内置默认实现。
     * 三条时机（原始攻击 / 受击事件 / 血量写入）共用这一个入口。
     *
     * <p>减伤公式里的 {@code maxHealth} 默认取「剔除 sans 锁定后的真实上限」：
     * sans 会把 {@code MAX_HEALTH} 锁到 1，若直接用 {@link EntityPlayer#getMaxHealth()}，
     * 满级残命之契的 {@code base = 1 - 1/1 = 0}，减伤会被完全吞掉。
     * {@code sans/lifeContractBeforeSans=false} 时保留旧行为（按锁定后的上限算）。
     *
     * @param loss          本次要削减的损失量
     * @param currentHealth 当前生命值
     */
    private static double getDamageReduction(EntityPlayer player, double loss, double currentHealth) {
        int level = getLevel(player);
        if (level <= 0) {
            return 0.0;
        }
        double maxHealth = FoxConfig.sansLifeContractBeforeSans
                ? SansHandler.getRealMaxHealth(player)
                : player.getMaxHealth();
        if (maxHealth <= 0.0) {
            return 0.0;
        }
        int maxLevel = Math.max(1, FoxConfig.lifeContractMaxLevel);
        double base;
        if (level >= maxLevel) {
            base = 1.0 - (1.0 / maxHealth);
        } else {
            base = (double) level / (double) maxLevel;
        }
        base = clampRatio(base);

        double scale = FoxConfig.lifeContractDamageReductionScale;
        double defaultReduction;
        if (scale <= 0.0) {
            defaultReduction = 0.0;           // 系数非正：不减伤（沿用原配置语义）
        } else {
            // 以「等级算出的承伤比例」为锚点做倒数缩放
            double remain = (1.0 - base) / scale;
            defaultReduction = clampRatio(1.0 - remain);
        }

        Double fromFormula = com.fox.formula.FormulaEngine.eval(
                com.fox.formula.FormulaEngine.LIFECONTRACT,
                player,
                com.fox.formula.Vars.of()
                        .put("level", level)
                        .put("maxLevel", maxLevel)
                        .put("maxHealth", maxHealth)
                        .put("scale", scale)
                        .put("damage", loss)
                        .put("currentHealth", currentHealth));
        return fromFormula != null ? fromFormula : defaultReduction;
    }

    private static int getLevel(EntityPlayer player) {
        return Math.min(
                Math.max(0, HealthCapHelper.getArmorAbilityLevel(player, MODIFIER_ID)),
                Math.max(1, FoxConfig.lifeContractMaxLevel)
        );
    }

    private static double clampRatio(double ratio) {
        return Math.max(0.0, Math.min(1.0, ratio));
    }
}
