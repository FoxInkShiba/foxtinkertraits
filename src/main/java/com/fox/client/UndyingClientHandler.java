package com.fox.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.ArrayList;

/**
 * 不死玩家的客户端状态修复。
 *
 * <p>服务端实体被 {@code MeteoriteSword#killutil} 直接 {@code setDead()} 时，
 * 客户端不一定收到任何同步；但客户端自己的 {@code EntityOtherPlayerMP} 可能因为
 * 历史 HEALTH=0 / destroy 包进入 {@code isDead=true}。而
 * {@code EntityLivingBase.canBeCollidedWith()} 的实现是 {@code !isDead}，
 * 客户端鼠标拾取又会用它过滤实体——于是表现为“看得见，但左键选不中”。
 *
 * <p>注意遍历的是 {@code world.loadedEntityList}：客户端的其他玩家是由
 * {@code WorldClient#addEntityToWorld} 加进去的，不会出现在
 * {@code world.playerEntities} 里（那张表在客户端只有本地玩家），
 * 所以按 {@code playerEntities} 遍历永远修不到别人。
 *
 * <p>这里只做客户端本地的状态校正，不发送任何包；真正的血量/存在性仍由服务端负责。
 */
@SideOnly(Side.CLIENT)
public final class UndyingClientHandler {

    private UndyingClientHandler() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.world == null) {
            return;
        }
        // 复制一份再遍历：修复 isDead 时不应该让正在遍历的实体表发生变化。
        for (Entity entity : new ArrayList<Entity>(minecraft.world.loadedEntityList)) {
            if (!(entity instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) entity;
            if (player == minecraft.player || !UndyingRenderHandler.hasUndyingArmor(player)) {
                continue;
            }
            if (player.isDead) {
                player.isDead = false;
                player.deathTime = 0;
            }
            if (player.getHealth() <= 0.0F) {
                // 只修正本地显示，服务端仍是权威；下一次 SPacketUpdateHealth 会覆盖。
                player.setHealth(1.0F);
            }
        }
    }
}
