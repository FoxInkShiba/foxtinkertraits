package com.fox.handler;

import com.fox.config.FoxConfig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class StarAbsorbHandler {

    private static final String MODIFIER_ID = "starabsorb_armor";
    private static final String TAG = "fox:starabsorb";
    private static final String KEY_POOL = "pool";

    private static final ThreadLocal<Double> RAW_DAMAGE = new ThreadLocal<>();

    private StarAbsorbHandler() {
    }

    public static void captureRawDamage(EntityPlayer player, double rawDamage) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        if (TimingResolver.resolve(player, "starabsorb",
                FoxConfig.starAbsorbDamageTiming, 3) != 1) {
            return;
        }
        RAW_DAMAGE.set(rawDamage);
    }

    public static void captureAndAccumulateHealthWrite(EntityPlayer player, double current, double target) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        if (TimingResolver.resolve(player, "starabsorb",
                FoxConfig.starAbsorbDamageTiming, 3) != 3) {
            return;
        }
        double loss = current - target;
        if (loss > 0.0) {
            addToPool(player, loss);
        }
    }

    private static double takeRawDamage(double fallback) {
        Double raw = RAW_DAMAGE.get();
        RAW_DAMAGE.remove();
        if (raw != null && raw > 0.0) {
            return raw;
        }
        return fallback;
    }

    private static void addToPool(EntityPlayer player, double damage) {
        if (damage <= 0.0) {
            return;
        }
        // 极值伤害（如 /kill 的 Float.MAX_VALUE）会让 damage * ratio 溢出成 Infinity，
        // 进而把池子永久灌成天文数字。这里先把伤害量夹到一个安全上限。
        if (Double.isNaN(damage)) {
            return;
        }
        if (Double.isInfinite(damage)) {
            damage = Double.MAX_VALUE;
        }
        int level = getTotalLevel(player);
        if (level <= 0) {
            return;
        }
        double baseRatio = FoxConfig.starAbsorbBaseRatio;
        Double fromFormula = com.fox.formula.FormulaEngine.eval(
                com.fox.formula.FormulaEngine.STARABSORB_GAIN,
                player,
                com.fox.formula.Vars.of()
                        .put("level", level)
                        .put("baseRatio", baseRatio)
                        .put("damage", damage));
        double ratio = fromFormula != null ? fromFormula : baseRatio * level;
        if (ratio == 0.0) {
            return;
        }
        double gain = damage * ratio;
        if (Double.isInfinite(gain) || Double.isNaN(gain)) {
            // ratio 已 > 0，溢出只可能是正无穷；直接按 double 上限计入。
            gain = Double.MAX_VALUE;
        }
        // 加法本身也可能溢出：先按上限截断再加，避免得到 Infinity。
        double base = getPool(player);
        double total = (gain >= Double.MAX_VALUE - base) ? Double.MAX_VALUE : base + gain;
        setPool(player, total);
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.HIGHEST)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayer)) {
            takeRawDamage(0.0);
            return;
        }
        EntityPlayer player = (EntityPlayer) event.getEntityLiving();
        if (player.world == null || player.world.isRemote) {
            takeRawDamage(0.0);
            return;
        }
        double raw = takeRawDamage(event.getAmount());
        int timing = TimingResolver.resolve(player, "starabsorb",
                FoxConfig.starAbsorbDamageTiming, 3);
        if (timing == 2) {
            addToPool(player, event.getAmount());
        } else if (timing == 1 && raw > 0.0) {
            addToPool(player, raw);
        }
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
        double pool = getPool(player);
        if (pool <= 0.0) {
            return;
        }
        int level = getTotalLevel(player);
        if (level <= 0) {
            return;
        }

        double x = FoxConfig.starAbsorbX;
        double y = FoxConfig.starAbsorbY;
        double current = player.getHealth();
        double maxHealth = player.getMaxHealth();

        Double fromFormula = com.fox.formula.FormulaEngine.eval(
                com.fox.formula.FormulaEngine.STARABSORB_HEAL,
                player,
                com.fox.formula.Vars.of()
                        .put("pool", pool)
                        .put("currentHealth", current)
                        .put("maxHealth", maxHealth)
                        .put("x", x)
                        .put("y", y)
                        .put("level", level));
        double heal;
        if (fromFormula != null) {
            heal = fromFormula;
        } else {
            if (y <= 0.0 || current <= 0.0) {
                return;
            }
            heal = (pool * x) / (current * y);
        }
        if (Double.isNaN(heal) || heal <= 0.0) {
            return;
        }
        // 极值池子会让 heal 变成天文数字（甚至经 float 转换后成为 Infinity）。
        // 单次治疗超过「补满缺口」的部分没有任何意义，先夹到缺口大小。
        double missing = Math.max(0.0, maxHealth - current);
        if (missing <= 0.0) {
            return; // 已满血，不必消耗池子
        }
        if (Double.isInfinite(heal) || heal > missing) {
            heal = missing;
        }
        if (heal > pool) {
            heal = pool;
        }
        if (FoxConfig.starAbsorbHealByEvent) {
            player.heal((float) heal);
        } else {
            double newHealth = Math.min(maxHealth, current + heal);
            player.setHealth((float) newHealth);
        }
        setPool(player, pool - heal);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayer) {
            clearPool((EntityPlayer) event.getEntityLiving());
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        clearPool(event.player);
    }

    private static int getTotalLevel(EntityPlayer player) {
        return com.fox.health.ArmorAbilityCache.getLevel(player, MODIFIER_ID);
    }

    private static double getPool(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(TAG)) {
            return 0.0;
        }
        return data.getCompoundTag(TAG).getDouble(KEY_POOL);
    }

    private static void setPool(EntityPlayer player, double pool) {
        NBTTagCompound data = player.getEntityData();
        NBTTagCompound state = data.hasKey(TAG) ? data.getCompoundTag(TAG) : new NBTTagCompound();
        // 统一兜底：NaN → 0；±Infinity → double 上下限。
        state.setDouble(KEY_POOL, clampPool(pool));
        data.setTag(TAG, state);
    }

    /** 把池值夹到 [0, Double.MAX_VALUE]；NaN 归 0，Infinity 归上限。 */
    private static double clampPool(double pool) {
        if (Double.isNaN(pool)) {
            return 0.0;
        }
        if (pool <= 0.0) {
            return 0.0;
        }
        if (Double.isInfinite(pool)) {
            return Double.MAX_VALUE;
        }
        return pool;
    }

    private static void clearPool(EntityPlayer player) {
        if (player == null) {
            return;
        }
        player.getEntityData().removeTag(TAG);
    }
}
