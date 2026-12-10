package com.fox.undying;

import com.fox.config.FoxConfig;
import com.fox.util.FoxFields;
import net.minecraft.entity.ai.attributes.AttributeMap;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.network.play.server.SPacketEntityEffect;
import net.minecraft.network.play.server.SPacketEntityEquipment;
import net.minecraft.network.play.server.SPacketEntityMetadata;
import net.minecraft.network.play.server.SPacketEntityProperties;
import net.minecraft.network.play.server.SPacketEntityTeleport;
import net.minecraft.network.play.server.SPacketSpawnPlayer;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 不死玩家的“存在性”兜底。
 *
 * <p>主防线是 {@code VanillaHooks#blockEntityRemoval}：它在
 * {@code World.removeEntity} / {@code removeEntityDangerously} / {@code WorldServer.onEntityRemoved}
 * 三个入口取消删除。特别是 {@code onEntityRemoved}——{@code World#updateEntities} 的死亡清理块
 * 会绕过 {@code removeEntity} 直接调它，而它同时负责 {@code EntityTracker#untrack}
 * （给客户端发 destroy 包）和 {@code entitiesById} 删除。只拦 removeEntity 的话，
 * 客户端会收到 destroy、之后再也收不到位置/装备同步，最终只剩一个不再移动、
 * 没有装备、也点不中的假模型。
 *
 * <p>这里只处理极端的旁路情况——某个模组绕过上述入口，直接操作实体表/字段，
 * 导致玩家不在 {@code playerEntities} / 区块表 / {@code entitiesById} 里但仍然在线。
 * 修复顺序刻意保守：
 * <ol>
 *   <li>复位 {@code isDead} / {@code deathTime}；</li>
 *   <li>把玩家补回 {@code playerEntities} / {@code loadedEntityList} / 区块表；</li>
 *   <li>只有 {@code entitiesById} 里指的不是本人时才重建 tracker（先 untrack 再 track，
 *       避免 {@code Entity already tracked} 的静默失败）；</li>
 *   <li>对“应该在跟踪、却不在 tracker 观察列表里”的附近玩家补发一次完整的
 *       tracking-start 包组（spawn + metadata + 属性 + 装备 + 药水 + 位置），
 *       保证客户端模型的位置和装备与真实玩家一致。</li>
 * </ol>
 *
 * <p>正常游戏里第 3、4 步不应该被触发；它们只是兜底，不打日志。
 */
public final class UndyingPresenceHandler {

    /** 每个不死玩家补发同步的最小间隔（tick）。 */
    private static final Map<UUID, Long> LAST_RESYNC = new HashMap<>();
    private static final int RESYNC_INTERVAL = 40;

    /** 补发同步的距离上限（方块）。 */
    private static final double SYNC_RANGE_SQ = 64.0D * 64.0D;

    private UndyingPresenceHandler() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null || server.getPlayerList() == null) {
            return;
        }

        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            if (!UndyingHandler.hasUndying(player)) {
                continue;
            }
            if (player.connection == null || !player.connection.netManager.isChannelOpen()) {
                continue;
            }

            // 先复位字段：WorldServer.tickPlayers 会跳过 isDead 的玩家，
            // 如果不在 tickPlayers 之前复位，下一 tick 仍然不会 tick 它。
            boolean wasDead = player.isDead;
            if (player.isDead) {
                player.isDead = false;
            }
            if (player.deathTime > 0) {
                player.deathTime = 0;
            }

            // 有些路径会直接写 dataManager 的 HEALTH；这里把真实值也拉回下限，
            // 否则 SPacketSpawnPlayer / SPacketEntityMetadata 会把 0 发给客户端，
            // 客户端会把实体当成死亡并在 20 tick 后移除（表现为“看不到”）。
            float min = Math.max(0.0F, Math.min(FoxConfig.undyingMinHealth, player.getMaxHealth()));
            Object rawHealth = player.getDataManager().get(FoxFields.getHealthKey());
            if (rawHealth instanceof Float && ((Float) rawHealth) < min) {
                player.setHealth(min);
            }

            WorldServer world = player.getServerWorld();
            if (world == null) {
                continue;
            }

            boolean repaired = false;
            if (!world.playerEntities.contains(player)) {
                world.playerEntities.add(player);
                world.updateAllPlayersSleepingFlag();
                repaired = true;
            }
            // World#updateEntities 的死亡清理块会把 isDead 的实体从 loadedEntityList 里删掉，
            // 这一行不是 Block 能拦的，只能每 tick 补回。
            if (!world.loadedEntityList.contains(player)) {
                world.loadedEntityList.add(player);
                repaired = true;
            }
            // killutil 会在 removeEntityDangerously 被拦下后，直接 chunk.removeEntity(player)；
            // 此时玩家仍在 playerEntities 里，但已经不被 AABB 查询命中；必须补回区块表。
            if (!inChunk(world, player)) {
                world.getChunk((int) Math.floor(player.posX / 16.0D),
                        (int) Math.floor(player.posZ / 16.0D)).addEntity(player);
                repaired = true;
            }
            // entitiesById 丢了的话，CPacketUseEntity 按 id 找不到目标，左键攻击会被直接丢弃。
            if (world.getEntityByID(player.getEntityId()) != player) {
                rebuildTracking(player, world);
                repaired = true;
            }

            if (repaired) {
                resyncViewers(player, world);
            } else if (wasDead || !allViewersTrack(player, world)) {
                resyncViewers(player, world);
            }
        }
    }

    /**
     * 重建 {@code entitiesById} + tracker 项。
     *
     * <p>{@code EntityTracker#track} 在“同 id 的旧 tracker 项还在”时会抛
     * {@code Entity is already tracked!}，而它自己是 catch 住只打日志的——表现为
     * 玩家永远不再被同步。所以先把同 id 的旧项 untrack 掉再 track。
     */
    private static void rebuildTracking(EntityPlayerMP player, WorldServer world) {
        player.isDead = false;
        player.deathTime = 0;
        world.getEntityTracker().untrack(player);
        world.getEntityTracker().track(player);
    }

    private static boolean allViewersTrack(EntityPlayerMP player, WorldServer world) {
        Set<? extends EntityPlayer> tracking = world.getEntityTracker().getTrackingPlayers(player);
        if (tracking.isEmpty()) {
            // tracker 项不存在时这里恒为空；交给 entitiesById 那条分支处理。
            return true;
        }
        for (EntityPlayer viewer : world.playerEntities) {
            if (viewer == player || !(viewer instanceof EntityPlayerMP)) {
                continue;
            }
            if (viewer.getDistanceSq(player) <= SYNC_RANGE_SQ && !tracking.contains(viewer)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 给附近玩家补发一次完整的 “开始跟踪” 包组。
     *
     * <p>只发 {@code SPacketSpawnPlayer} 是不够的：原版的装备/属性/药水同步只在
     * {@code EntityTrackerEntry#updatePlayerEntity} 的“开始跟踪”分支里发一次，
     * 所以裸 spawn 会得到一个没有手持物、没有盔甲的模型。这里按同一个顺序补齐。
     */
    private static void resyncViewers(EntityPlayerMP player, WorldServer world) {
        long now = world.getTotalWorldTime();
        Long last = LAST_RESYNC.get(player.getUniqueID());
        if (last != null && now - last < RESYNC_INTERVAL) {
            return;
        }
        LAST_RESYNC.put(player.getUniqueID(), now);

        Set<? extends EntityPlayer> tracking = world.getEntityTracker().getTrackingPlayers(player);
        for (EntityPlayer viewer : world.playerEntities) {
            if (!(viewer instanceof EntityPlayerMP) || viewer == player) {
                continue;
            }
            EntityPlayerMP viewerMp = (EntityPlayerMP) viewer;
            if (viewerMp.connection == null) {
                continue;
            }
            if (viewerMp.getDistanceSq(player) > SYNC_RANGE_SQ) {
                continue;
            }
            // tracker 认为已经在跟踪、而客户端也确实没丢实体时不需要重发。
            if (tracking.contains(viewerMp) && world.getEntityByID(player.getEntityId()) == player) {
                continue;
            }
            sendTrackingStart(viewerMp, player);
        }
    }

    /** 复刻 {@code EntityTrackerEntry#updatePlayerEntity} 的首次同步包组。 */
    private static void sendTrackingStart(EntityPlayerMP viewer, EntityPlayerMP player) {
        int id = player.getEntityId();
        viewer.connection.sendPacket(new SPacketSpawnPlayer(player));

        EntityDataManager dataManager = player.getDataManager();
        if (!dataManager.isEmpty()) {
            viewer.connection.sendPacket(new SPacketEntityMetadata(id, dataManager, true));
        }

        if (player.getAttributeMap() instanceof AttributeMap) {
            Collection<IAttributeInstance> attributes =
                    ((AttributeMap) player.getAttributeMap()).getWatchedAttributes();
            if (!attributes.isEmpty()) {
                viewer.connection.sendPacket(new SPacketEntityProperties(id, attributes));
            }
        }

        for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
            ItemStack stack = player.getItemStackFromSlot(slot);
            if (!stack.isEmpty()) {
                viewer.connection.sendPacket(new SPacketEntityEquipment(id, slot, stack));
            }
        }

        for (PotionEffect effect : player.getActivePotionEffects()) {
            viewer.connection.sendPacket(new SPacketEntityEffect(id, effect));
        }

        // spawn 包里带的是发包这一刻的位置；补一个 teleport，保证和当前服务端位置一致。
        viewer.connection.sendPacket(new SPacketEntityTeleport(player));
    }

    private static boolean inChunk(WorldServer world, EntityPlayerMP player) {
        List<EntityPlayer> found = world.getEntitiesWithinAABB(EntityPlayer.class,
                player.getEntityBoundingBox().grow(0.01D), e -> e == player);
        return !found.isEmpty();
    }

}
