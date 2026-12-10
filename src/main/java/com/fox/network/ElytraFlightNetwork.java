package com.fox.network;

import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 鞘翅飞行的客户端 → 服务端请求通道。
 */
public final class ElytraFlightNetwork {

    public static final SimpleNetworkWrapper CHANNEL =
            NetworkRegistry.INSTANCE.newSimpleChannel("foxtinkerelytra");

    private static boolean initialized;

    private ElytraFlightNetwork() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        CHANNEL.registerMessage(
                ElytraFlightStartMessage.Handler.class,
                ElytraFlightStartMessage.class,
                0,
                Side.SERVER
        );
        initialized = true;
    }
}
