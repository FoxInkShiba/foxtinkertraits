package com.fox.handler;

import com.fox.config.FoxConfig;
import com.fox.health.ArmorAbilityCache;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class SansHandler {

    private static final String MODIFIER_ID = "sans_armor";

    private static final ThreadLocal<Boolean> SUPPRESS_LOCK = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> DODGE_ROLLED = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> DODGE_SUCCESS = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final java.util.UUID LOCK_MODIFIER_ID =
            java.util.UUID.fromString("8b7f1a2c-3d4e-4f50-9a61-7b8c9d0e1f22");
    private static final String LOCK_MODIFIER_NAME = "foxtinkertraits.sans.lock";

    private SansHandler() {
    }

    public static void updateMaxHealthLock(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        net.minecraft.entity.ai.attributes.IAttributeInstance attr = player.getEntityAttribute(
                net.minecraft.entity.SharedMonsterAttributes.MAX_HEALTH);
        if (attr == null) {
            return;
        }
        attr.removeModifier(LOCK_MODIFIER_ID);
        if (!shouldLockMaxHealth(player)) {
            return;
        }
        double othersValue = attr.getAttributeValue();
        if (Double.isNaN(othersValue) || Double.isInfinite(othersValue) || othersValue <= 1.0 + 1.0E-6) {
            return;
        }
        double amount = 1.0 / othersValue - 1.0;
        attr.applyModifier(new net.minecraft.entity.ai.attributes.AttributeModifier(
                LOCK_MODIFIER_ID, LOCK_MODIFIER_NAME, amount, 2));
    }

    public static boolean hasSans(EntityPlayer player) {
        return getLevel(player) > 0;
    }

    public static int getLevel(EntityPlayer player) {
        return ArmorAbilityCache.getLevel(player, MODIFIER_ID);
    }

    public static boolean shouldLockMaxHealth(EntityPlayer player) {
        if (SUPPRESS_LOCK.get()) {
            return false;
        }
        return hasSans(player);
    }

    public static void setSuppressLock(boolean suppress) {
        SUPPRESS_LOCK.set(suppress);
    }

    public static void setSuppressLock(EntityPlayer player, boolean suppress) {
        SUPPRESS_LOCK.set(suppress);
        updateMaxHealthLock(player);
        SUPPRESS_LOCK.set(false);
    }

    public static double getDodgeChance(EntityPlayer player) {
        int level = getLevel(player);
        if (level <= 0) {
            return 0.0;
        }
        double factor = FoxConfig.sansMaxHealthFactor;
        double maxHealth = getRealMaxHealth(player);
        double perLevel = FoxConfig.sansPerLevel;
        int foodLevel = player.getFoodStats().getFoodLevel();
        double threshold = FoxConfig.sansSaturationThreshold;

        // 配置里填了公式就用公式（返回闪避概率），留空走内置默认实现。
        Double fromFormula = com.fox.formula.FormulaEngine.eval(
                com.fox.formula.FormulaEngine.SANS,
                player,
                com.fox.formula.Vars.of()
                        .put("level", level)
                        .put("maxHealth", maxHealth)
                        .put("maxHealthFactor", factor)
                        .put("perLevel", perLevel)
                        .put("foodLevel", foodLevel)
                        .put("saturationThreshold", threshold));
        if (fromFormula != null) {
            return fromFormula;
        }
        return defaultDodgeChance(level, factor, maxHealth, perLevel, foodLevel, threshold);
    }

    /** 内置默认闪避公式；与 {@link #getDodgeChance} 的「公式留空」分支完全等价。 */
    private static double defaultDodgeChance(int level, double factor, double maxHealth,
                                             double perLevel, int foodLevel, double threshold) {
        if (factor <= 0.0) {
            return 0.0;
        }
        if (maxHealth <= 0.0) {
            return 0.0;
        }

        // 基准闪避率（1 级、perLevel=1 时的锚点）
        double base = 1.0 - (1.0 / (maxHealth * factor));
        base = clamp01(base);

        // 总除数：等级 × 每级系数；对「未闪避率」做倒数缩放
        double divisor = level * perLevel;
        if (divisor <= 0.0) {
            return 0.0;
        }
        double chance = 1.0 - (1.0 - base) / divisor;
        chance = clamp01(chance);

        // 饱食度加成：已经是「未闪避率再减半」，保持不变
        if (foodLevel > 20 * threshold) {
            chance = 1.0 - (1.0 - chance) / 2.0;
        }
        return clamp01(chance);
    }

    public static double getRealMaxHealth(EntityPlayer player) {
        net.minecraft.entity.ai.attributes.IAttributeInstance attr = player.getEntityAttribute(
                net.minecraft.entity.SharedMonsterAttributes.MAX_HEALTH);
        if (attr == null) {
            return player.getMaxHealth();
        }
        net.minecraft.entity.ai.attributes.AttributeModifier lock = attr.getModifier(LOCK_MODIFIER_ID);
        if (lock == null) {
            return attr.getAttributeValue();
        }
        attr.removeModifier(lock);
        try {
            return attr.getAttributeValue();
        } finally {
            attr.applyModifier(lock);
        }
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingAttack(LivingAttackEvent event) {
        if ((FoxConfig.sansDodgePath & 1) == 0) {
            return;
        }
        if (!(event.getEntityLiving() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.getEntityLiving();
        if (player.world == null || player.world.isRemote) {
            return;
        }
        if (!hasSans(player)) {
            return;
        }
        if (player.getHealth() <= 0.0F) {
            return;
        }
        boolean success = rollDodge(player);
        DODGE_ROLLED.set(Boolean.TRUE);
        DODGE_SUCCESS.set(success);
        if (success) {
            event.setCanceled(true);
        }
    }

    /** 路径 2：取消生命值向下修改（在 setHealth 阶段生效）。 */
    public static double applyDodgePath2(EntityPlayer player, double current, double target) {
        if ((FoxConfig.sansDodgePath & 2) == 0) {
            return target;
        }
        if (player.world == null || player.world.isRemote) {
            return target;
        }
        if (!hasSans(player)) {
            return target;
        }
        if (target >= current) {
            return target;
        }

        boolean success;
        if (DODGE_ROLLED.get()) {
            success = DODGE_SUCCESS.get();
        } else if ((FoxConfig.sansDodgePath & 1) == 0) {
            success = rollDodge(player);
        } else {
            success = false;
        }
        return success ? current : target;
    }

    public static void clearRollState() {
        DODGE_ROLLED.set(Boolean.FALSE);
        DODGE_SUCCESS.set(Boolean.FALSE);
    }

    private static boolean rollDodge(EntityPlayer player) {
        double chance = getDodgeChance(player);
        if (chance <= 0.0) {
            return false;
        }
        if (chance >= 1.0) {
            return true;
        }
        return player.getRNG().nextFloat() < chance;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        updateMaxHealthLock(event.player);
    }
}
