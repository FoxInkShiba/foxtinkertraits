package com.fox.network;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 服务端 → 客户端：同步玩家的多层护甲护盾值与上限。
 *
 * 仅用于显示（客户端照抄原版吸收黄心的绘制），不参与任何服务端逻辑。
 */
public class MultiLayerShieldMessage implements IMessage {

    private float shield;
    private float cap;

    public MultiLayerShieldMessage() {
    }

    public MultiLayerShieldMessage(float shield, float cap) {
        this.shield = shield;
        this.cap = cap;
    }

    public float getShield() {
        return shield;
    }

    public float getCap() {
        return cap;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        shield = buf.readFloat();
        cap = buf.readFloat();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeFloat(shield);
        buf.writeFloat(cap);
    }

    public static class ClientHandler implements IMessageHandler<MultiLayerShieldMessage, IMessage> {
        @Override
        public IMessage onMessage(MultiLayerShieldMessage message, MessageContext context) {
            final float value = message.getShield();
            final float capValue = message.getCap();
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(() -> {
                com.fox.client.MultiLayerClientCache.setShield(value);
                com.fox.client.MultiLayerClientCache.setCap(capValue);
            });
            return null;
        }
    }
}
