package com.fox.client;

import com.fox.slam.SlamLogic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * 下砸的客户端处理：每 tick 给「蹲着下落」的玩家补一份按等级放大的向下加速度。
 *
 * <p>只在蹲下且向下运动时生效，不保留任何状态，所以空中松开蹲会立刻停止额外加速，
 * 不需要网络同步（玩家位移本来由客户端主导）。
 *
 * <p>按住跳跃键也照样加速（蹲 + 跳同时按着也算「蹲着下落」）；
 * 只有 {@link ThrusterClientHandler} 这一 tick 真的在推进/助推时才让路——推进器优先，
 * 避免下砸把推进器托起来的玩家又往下拽。
 */
public final class SlamClientHandler {

    private SlamClientHandler() {
    }

    /** preInit 调用：注册客户端 tick。 */
    public static void init() {
        MinecraftForge.EVENT_BUS.register(SlamClientHandler.class);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || player.world == null) {
            return;
        }
        int level = SlamLogic.levelOf(player);
        if (level <= 0) {
            return;
        }
        // 推进器这一 tick 正在推进/滑翔助推时让路（推进器优先）。
        // 推进器的处理器比本处理器先注册，所以在同一个 END 事件里读到的已是本 tick 的状态。
        if (ThrusterClientHandler.isPropelling()) {
            return;
        }
        SlamLogic.applyFallAccel(player, level);
    }
}
