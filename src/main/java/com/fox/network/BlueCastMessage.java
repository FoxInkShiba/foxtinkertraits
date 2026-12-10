package com.fox.network;

import com.fox.handler.BlueHandler;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 客户端到服务端的「挥臂了」通知。
 *
 * <p>1.12.2 里客户端挥空不会给服务端发任何包，因此 {@code requireHit = false}（默认）时
 * 必须由客户端自己上报，否则服务端永远不知道玩家挥了空。
 *
 * <p>不需要任何数据：服务端在收到包的这一刻自己读主手/副手。
 */
public class BlueCastMessage implements IMessage {

    public BlueCastMessage() {
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        // 无负载
    }

    @Override
    public void toBytes(ByteBuf buf) {
        // 无负载
    }

    public static class Handler implements IMessageHandler<BlueCastMessage, IMessage> {

        @Override
        public IMessage onMessage(BlueCastMessage message, MessageContext context) {
            final EntityPlayerMP player = context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> BlueHandler.onSwing(player));
            return null;
        }
    }
}
