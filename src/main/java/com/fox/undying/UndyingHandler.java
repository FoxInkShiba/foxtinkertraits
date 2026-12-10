package com.fox.undying;

import com.fox.config.FoxConfig;
import com.fox.health.HealthCapHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * 不死词条。
 *
 * <p>效果分三层：
 * <ol>
 *   <li>血量：{@link EntityUndyingPlayerMP#setHealth(float)} 把真实血量钳到下限，
 *       {@code getHealth} 的 RETURN 钩子作为直接写 dataManager 的兜底；</li>
 *   <li>死亡：{@link EntityUndyingPlayerMP} override {@code onDeath} / {@code onKillCommand} /
 *       {@code setDead} / {@code onDeathUpdate}；</li>
 *   <li>存在：{@code VanillaHooks#blockEntityRemoval} 拦截
 *       {@code World.removeEntity} / {@code removeEntityDangerously}，
 *       {@link UndyingPresenceHandler} 只处理旁路移出实体表的兜底重加。</li>
 * </ol>
 *
 * <p>注入点见 {@code com.fox.asm.VanillaTransformer} 与 {@code com.fox.asm.PlayerListTransformer}。
 */
public final class UndyingHandler {

    private static final String MODIFIER_ID = "undying_armor";

    private UndyingHandler() {
    }

    /**
     * 抬升服务端血量读数。
     *
     * <p>只处理服务端玩家：客户端的 conarm 词条数据不可靠（ability map 只在玩家自己换装备时
     * 重建，其他玩家的数据在本地始终为空），若客户端也按本地数据抬升，会与服务端同步下来的
     * 血量不一致，出现血条与实际掉血不同步的观感。客户端显示以服务端同步值为准。
     *
     * <p>签名保留 float（由 {@code getHealth} 的返回类型决定），内部用 double 比较。
     */
    public static float clampHealthRead(EntityPlayer player, float health) {
        if (!hasUndying(player)) {
            return health;
        }
        double minHealth = Math.max(0.0, Math.min(FoxConfig.undyingMinHealth, player.getMaxHealth()));
        double h = health;
        if (Double.isNaN(h) || Double.isInfinite(h)) {
            return (float) minHealth;
        }
        return h < minHealth ? (float) minHealth : health;
    }

    public static boolean hasUndying(EntityPlayer player) {
        if (!FoxConfig.undyingEnabled) {
            return false;
        }
        if (player == null || player instanceof FakePlayer) {
            return false;
        }
        // 构造期/异常实体可能还没有 UUID，ArmorAbilityCache 的 ConcurrentHashMap 不接受 null key。
        if (player.getUniqueID() == null) {
            return false;
        }
        return getLevel(player) > 0;
    }

    private static int getLevel(EntityPlayer player) {
        return Math.max(0, HealthCapHelper.getArmorAbilityLevel(player, MODIFIER_ID));
    }
}
