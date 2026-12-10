package com.fox.health;

import com.fox.config.FoxConfig;
import com.fox.formula.FormulaEngine;
import com.fox.formula.Vars;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.common.util.FakePlayer;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

public final class HealthCapHelper {

    private static final ThreadLocal<Integer> PROCESSING_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Deque<RawHealthWrite>> RAW_HEALTH_WRITES = new ThreadLocal<>();

    public static boolean isProcessing() {
        return PROCESSING_DEPTH.get() > 0;
    }

    public static void enterProcessing() {
        PROCESSING_DEPTH.set(PROCESSING_DEPTH.get() + 1);
    }

    public static void exitProcessing() {
        int depth = PROCESSING_DEPTH.get() - 1;
        if (depth <= 0) {
            PROCESSING_DEPTH.remove();
        } else {
            PROCESSING_DEPTH.set(depth);
        }
    }

    public static void beginRawHealthWrite(EntityLivingBase entity, double target) {
        Deque<RawHealthWrite> writes = RAW_HEALTH_WRITES.get();
        if (writes == null) {
            writes = new ArrayDeque<>();
            RAW_HEALTH_WRITES.set(writes);
        }
        Iterator<RawHealthWrite> iterator = writes.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().entity == entity) {
                iterator.remove();
            }
        }
        writes.push(new RawHealthWrite(entity, target));
    }

    public static Double consumeRawHealthTarget(EntityLivingBase entity) {
        Deque<RawHealthWrite> writes = RAW_HEALTH_WRITES.get();
        if (writes == null) {
            return null;
        }
        for (RawHealthWrite write : writes) {
            if (write.entity == entity) {
                if (write.consumed) {
                    return null;
                }
                write.consumed = true;
                return write.target;
            }
        }
        return null;
    }

    public static void endRawHealthWrite(EntityLivingBase entity) {
        Deque<RawHealthWrite> writes = RAW_HEALTH_WRITES.get();
        if (writes == null) {
            return;
        }
        Iterator<RawHealthWrite> iterator = writes.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().entity == entity) {
                iterator.remove();
                break;
            }
        }
        if (writes.isEmpty()) {
            RAW_HEALTH_WRITES.remove();
        }
    }

    public static boolean isDemigodActive(EntityPlayer player) {
        if (player instanceof FakePlayer) {
            return false;
        }
        return getArmorAbilityLevel(player, "demigod_armor") > 0;
    }

    /** 乌龟是否处于生效状态：FakePlayer、最低生命值门槛、等级门槛都在这里判定。 */
    public static boolean isTurtleActive(EntityPlayer player) {
        if (player instanceof FakePlayer) {
            return false;
        }
        if (player.getHealth() < FoxConfig.turtleMinHealth) {
            return false;
        }
        return getArmorAbilityLevel(player, "turtle_armor") > 0;
    }

    public static int getArmorAbilityLevel(EntityPlayer player, String identifier) {
        return ArmorAbilityCache.getLevel(player, identifier);
    }

    /**
     * 半神：按比例削减本次生命值修改量。
     *
     * <p>配置里填了公式时用公式（返回减伤率 r），留空走内置默认 {@code level * perLevel}。
     * 治愈路径只有开启 {@code halveHealing} 时才受 r 影响。
     */
    public static double applyDemigod(EntityPlayer player, double target) {
        if (!isDemigodActive(player)) {
            return target;
        }
        int level = getArmorAbilityLevel(player, "demigod_armor");
        double current = player.getHealth();
        double delta = target - current;
        boolean heal = delta >= 0.0;
        double perLevel = FoxConfig.demigodPerLevel;

        Double fromFormula = FormulaEngine.eval(
                FormulaEngine.DEMIGOD,
                player,
                Vars.of()
                        .put("level", level)
                        .put("perLevel", perLevel)
                        .put("loss", delta)
                        .put("currentHealth", current)
                        .put("isHeal", heal)
                        .put("halveHealing", FoxConfig.demigodHalveHealing));
        double r = fromFormula != null ? fromFormula : clampRatio(level * perLevel);

        if (heal) {
            if (!FoxConfig.demigodHalveHealing) {
                return target;
            }
            return current + delta * (1.0 - r);
        }
        return current - (-delta) * (1.0 - r);
    }

    /**
     * 芝诺的乌龟：限制单次损失。
     *
     * <p>公式返回「允许的最大损失比例」r，本次掉血不超过 {@code currentHealth * r}；
     * 留空走内置默认 {@code pow(perLevel, level)}。
     */
    public static double applyTurtle(EntityPlayer player, double target) {
        if (!isTurtleActive(player)) {
            return target;
        }
        int level = getArmorAbilityLevel(player, "turtle_armor");
        double current = player.getHealth();
        double delta = target - current;
        if (delta >= 0.0) {
            return target;
        }
        double loss = -delta;
        double perLevel = FoxConfig.turtlePerLevel;
        double defaultRatio = clampRatio(Math.pow(perLevel, level));

        Double fromFormula = FormulaEngine.eval(
                FormulaEngine.TURTLE,
                player,
                Vars.of()
                        .put("level", level)
                        .put("perLevel", perLevel)
                        .put("currentHealth", current)
                        .put("loss", loss)
                        .put("ratio", defaultRatio));
        double ratio = fromFormula != null ? fromFormula : defaultRatio;

        double maxLoss = current * ratio;
        double actualLoss = Math.min(loss, maxLoss);
        return current - actualLoss;
    }

    private static double clampRatio(double ratio) {
        return Math.max(0.0, Math.min(1.0, ratio));
    }

    private static final class RawHealthWrite {
        private final EntityLivingBase entity;
        private final double target;
        private boolean consumed;

        private RawHealthWrite(EntityLivingBase entity, double target) {
            this.entity = entity;
            this.target = target;
        }
    }
}