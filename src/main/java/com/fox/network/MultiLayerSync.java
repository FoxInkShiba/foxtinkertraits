package com.fox.network;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 多层护甲的护盾值同步通道（服务端 → 客户端）。
 *
 * 仅在护盾值发生变化时发送，用于客户端绘制"黄心"。
 */
public final class MultiLayerSync {

    private static final SimpleNetworkWrapper CHANNEL =
            NetworkRegistry.INSTANCE.newSimpleChannel("foxtinkerml");

    private static boolean initialized;

    private MultiLayerSync() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        CHANNEL.registerMessage(
                MultiLayerShieldMessage.ClientHandler.class,
                MultiLayerShieldMessage.class,
                0,
                Side.CLIENT
        );
        initialized = true;
    }

    /**
     * 把护盾值与上限发给指定玩家自己的客户端。
     */
    public static void send(EntityPlayer player, float shield, float cap) {
        if (player instanceof EntityPlayerMP) {
            CHANNEL.sendTo(new MultiLayerShieldMessage(shield, cap), (EntityPlayerMP) player);
        }
    }
}
