package com.fox.network;

import com.fox.elytra.ElytraFlight;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 客户端请求“开始鞘翅飞行”（因为原版请求包只认 {@code Items.ELYTRA}）。
 *
 * <p>服务端用与原版 {@code START_FALL_FLYING} 相同的条件校验，通过则
 * {@code EntityPlayerMP#setElytraFlying()}，失败则清掉飞行标志。
 */
public class ElytraFlightStartMessage implements IMessage {

    @Override
    public void fromBytes(ByteBuf buf) {
    }

    @Override
    public void toBytes(ByteBuf buf) {
    }

    public static class Handler implements IMessageHandler<ElytraFlightStartMessage, IMessage> {

        @Override
        public IMessage onMessage(ElytraFlightStartMessage message, MessageContext context) {
            final EntityPlayerMP player = context.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> ElytraFlight.handleStartRequest(player));
            return null;
        }
    }
}
