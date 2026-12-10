package com.fox.network;

import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 推进器的客户端 → 服务端通道（燃料持久化）。
 */
public final class ThrusterNetwork {

    public static final SimpleNetworkWrapper CHANNEL =
            NetworkRegistry.INSTANCE.newSimpleChannel("foxtinkerthruster");

    private static boolean initialized;

    private ThrusterNetwork() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        CHANNEL.registerMessage(
                ThrusterFuelMessage.Handler.class,
                ThrusterFuelMessage.class,
                0,
                Side.SERVER
        );
        initialized = true;
    }
}
