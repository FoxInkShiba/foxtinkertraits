package com.fox.network;

import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 苍（Blue）的网络通道：客户端 → 服务端的挥臂通知。
 */
public final class BlueNetwork {

    public static final SimpleNetworkWrapper CHANNEL =
            NetworkRegistry.INSTANCE.newSimpleChannel("foxtinkerblue");

    private static boolean initialized;

    private BlueNetwork() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        CHANNEL.registerMessage(
                BlueCastMessage.Handler.class,
                BlueCastMessage.class,
                0,
                Side.SERVER
        );
        initialized = true;
    }
}
