package com.fox.handler;

import com.fox.config.FoxConfig;
import com.fox.formula.FormulaEngine;
import com.fox.formula.Vars;
import com.fox.health.LifeContractHandler;
import com.fox.network.MultiLayerSync;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

public final class MultiLayerArmorHandler {

    private static final String MODIFIER_ID = "multilayerarmor_armor";
    private static final String TAG = "fox:multilayerarmor";
    private static final String KEY_POOL = "pool";
    private static final String KEY_LAST_DECAY = "lastDecay";

    private static final java.util.Map<java.util.UUID, Double> LAST_SYNCED = new java.util.HashMap<>();

    private MultiLayerArmorHandler() {
    }

    public static void onHealthWrite(EntityPlayer player, double current, double target) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        if (target <= current) {
            return;
        }
        int level = getTotalLevel(player);
        if (level <= 0) {
            return;
        }
        double ceiling = FoxConfig.multiLayerOverflowMode == 2
                ? LifeContractHandler.getHealthCap(player)
                : player.getMaxHealth();
        double overflow = target - ceiling;
        if (overflow <= 0.0) {
            return;
        }
        double gainRatio = gainRatio(player, level, overflow);
        if (gainRatio == 0.0) {
            return;
        }
        double cap = poolCap(player, level);
        // 先算「本次增加的护盾量」。极值伤害下 overflow * gainRatio 可能溢出成 Infinity，
        // 这里直接夹到 cap，避免 Infinity 参与后续运算。
        double gain = overflow * gainRatio;
        if (Double.isNaN(gain) || gain == 0.0) {
            return;
        }
        // 加法本身也可能溢出；先截断到 cap 再相加。
        double base = Math.min(getPool(player), cap);
        double add = Math.min(gain, cap - base);
        double pool = base + add;
        setPool(player, pool);
    }

    public static double absorbRawDamage(EntityPlayer player, double damage) {
        if (TimingResolver.resolve(player, "multilayerarmor",
                FoxConfig.multiLayerDamageTiming, 4) != 1) {
            return damage;
        }
        return absorb(player, damage);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.getEntityLiving();
        if (TimingResolver.resolve(player, "multilayerarmor",
                FoxConfig.multiLayerDamageTiming, 4) != 2) {
            return;
        }
        if (player.world == null || player.world.isRemote) {
            return;
        }
        event.setAmount((float) absorb(player, event.getAmount()));
    }

    /**
     * 从护盾池中扣除指定量的伤害，返回实际抵消掉的数额（不会超过池子当前值）。
     *
     * <p>只负责「扣盾」，不判断时机 —— 时机由调用方（{@code HealthWriteHandler} /
     * 根据模式决定要抵消多少伤害，再调用这里。
     */
    public static double absorbAmount(EntityPlayer player, double amount) {
        if (player == null || amount <= 0.0) {
            return 0.0;
        }
        double pool = getPool(player);
        if (pool <= 0.0) {
            return 0.0;
        }
        double used = absorbUsed(player, amount, pool);
        setPool(player, pool - used);
        return used;
    }

    /** 本次从护盾池抵扣多少（公式优先，留空 = min(pool, damage)）。 */
    private static double absorbUsed(EntityPlayer player, double amount, double pool) {
        int level = getTotalLevel(player);
        Double fromFormula = FormulaEngine.eval(
                FormulaEngine.MULTILAYER_ABSORB,
                player,
                Vars.of()
                        .put("pool", pool)
                        .put("damage", amount)
                        .put("level", level));
        double used = fromFormula != null ? fromFormula : Math.min(pool, amount);
        // 物理约束：抵扣量不能超过池子当前值；其余不夹取。
        if (used > pool) {
            used = pool;
        }
        return used;
    }

    /** 护盾上限：公式优先，留空 = {@code level * maxPerLevel}。 */
    private static double poolCap(EntityPlayer player, int level) {
        double maxPerLevel = FoxConfig.multiLayerMaxPerLevel;
        Double fromFormula = FormulaEngine.eval(
                FormulaEngine.MULTILAYER_CAP,
                player,
                Vars.of()
                        .put("level", level)
                        .put("maxPerLevel", maxPerLevel));
        return fromFormula != null ? fromFormula : level * maxPerLevel;
    }

    /** 溢出治疗转护盾的比例：公式优先，留空 = {@code level * baseRatio}。 */
    private static double gainRatio(EntityPlayer player, int level, double overflow) {
        double baseRatio = FoxConfig.multiLayerBaseRatio;
        Double fromFormula = FormulaEngine.eval(
                FormulaEngine.MULTILAYER_GAIN,
                player,
                Vars.of()
                        .put("level", level)
                        .put("baseRatio", baseRatio)
                        .put("overflow", overflow)
                        .put("currentHealth", player.getHealth())
                        .put("maxHealth", player.getMaxHealth()));
        return fromFormula != null ? fromFormula : level * baseRatio;
    }

    private static double absorb(EntityPlayer player, double damage) {
        if (Double.isNaN(damage) || damage <= 0.0) {
            return damage;
        }
        // 极值伤害不必真的参与减法（且 Infinity - used 仍是 Infinity），直接按上限处理。
        if (Double.isInfinite(damage)) {
            double pool = getPool(player);
            if (pool > 0.0) {
                setPool(player, 0.0);
            }
            return damage;
        }
        double pool = getPool(player);
        if (pool <= 0.0) {
            return damage;
        }
        double used = absorbUsed(player, damage, pool);
        setPool(player, pool - used);
        return damage - used;
    }

    public static double debugPool(EntityPlayer player) {
        if (player == null) {
            return 0.0;
        }
        try {
            return getPool(player);
        } catch (Throwable t) {
            return -1.0;
        }
    }

    public static int debugLevel(EntityPlayer player) {
        if (player == null) {
            return 0;
        }
        try {
            return getTotalLevel(player);
        } catch (Throwable t) {
            return -1;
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
        if (pool > 0.0) {
            long now = player.world.getTotalWorldTime();
            NBTTagCompound state = getState(player);
            long last = state.getLong(KEY_LAST_DECAY);
            if (last <= 0L || last > now) {
                state.setLong(KEY_LAST_DECAY, now);
                player.getEntityData().setTag(TAG, state);
            } else {
                long elapsed = now - last;
                if (elapsed >= 20L) {
                    long seconds = elapsed / 20L;
                    double factor = Math.pow(
                            1.0 - Math.max(0.0, Math.min(1.0, FoxConfig.multiLayerDecayPerSecond)),
                            (double) seconds);
                    pool = pool * factor;
                    state.setLong(KEY_LAST_DECAY, last + seconds * 20L);
                    state.setDouble(KEY_POOL, clampPool(pool));
                    player.getEntityData().setTag(TAG, state);
                }
            }
        }

        syncIfChanged(player);
    }

    private static void syncIfChanged(EntityPlayer player) {
        double pool = getPool(player);
        Double last = LAST_SYNCED.get(player.getUniqueID());
        if (last != null && Math.abs(last - pool) < 0.0001) {
            return;
        }
        LAST_SYNCED.put(player.getUniqueID(), pool);
        MultiLayerSync.send(player, (float) pool, (float) getPoolCap(player));
    }

    public static double getPoolCap(EntityPlayer player) {
        int level = getTotalLevel(player);
        if (level <= 0) {
            return 0.0;
        }
        return poolCap(player, level);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) event.getEntityLiving();
            clearPool(player);
            LAST_SYNCED.remove(player.getUniqueID());
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        EntityPlayer player = event.player;
        clearPool(player);
        LAST_SYNCED.remove(player.getUniqueID());
        MultiLayerSync.send(player, 0.0F, (float) getPoolCap(player));
    }

    private static int getTotalLevel(EntityPlayer player) {
        return com.fox.health.ArmorAbilityCache.getLevel(player, MODIFIER_ID);
    }

    private static NBTTagCompound getState(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(TAG)) {
            data.setTag(TAG, new NBTTagCompound());
        }
        return data.getCompoundTag(TAG);
    }

    private static double getPool(EntityPlayer player) {
        NBTTagCompound data = player.getEntityData();
        if (!data.hasKey(TAG)) {
            return 0.0;
        }
        return data.getCompoundTag(TAG).getDouble(KEY_POOL);
    }

    private static void setPool(EntityPlayer player, double pool) {
        NBTTagCompound state = getState(player);
        // 统一兜底：NaN → 0；±Infinity / 超界 → 夹到 double 范围。
        state.setDouble(KEY_POOL, clampPool(pool));
        player.getEntityData().setTag(TAG, state);
    }

    /** 把池值夹到 [0, Double.MAX_VALUE]；NaN 归 0，Infinity 归上限。 */
    private static double clampPool(double pool) {
        if (Double.isNaN(pool)) {
            return 0.0;
        }
        if (pool <= 0.0) {
            return 0.0;
        }
        if (Double.isInfinite(pool) || pool > Double.MAX_VALUE) {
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
