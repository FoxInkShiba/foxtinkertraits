package com.fox.network;

import com.fox.thruster.ThrusterFlight;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 客户端 → 服务端：上报推进器靴子当前的剩余燃料，以及这一 tick 是否正在推进。
 *
 * <p>物理与燃料消耗都在客户端（玩家位移本来就由客户端主导），服务端只负责：
 * <ul>
 *   <li>把燃料写回物品 NBT 持久化（每约 10 tick 与停止消耗时各报一次）；</li>
 *   <li>{@code active} 为 true 时把服务端的 {@code fallDistance} 清零——服务端的摔落高度
 *       是按客户端位置包里的下降位移自己攒的，推进上升时它不会清，所以之前「先摔一段、
 *       再推进上升、落地」会把两段高度加起来算伤害。</li>
 * </ul>
 */
public class ThrusterFuelMessage implements IMessage {

    private double fuel;
    private boolean active;

    public ThrusterFuelMessage() {
    }

    public ThrusterFuelMessage(double fuel, boolean active) {
        this.fuel = fuel;
        this.active = active;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.fuel = buf.readDouble();
        this.active = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeDouble(this.fuel);
        buf.writeBoolean(this.active);
    }

    public static class Handler implements IMessageHandler<ThrusterFuelMessage, IMessage> {

        @Override
        public IMessage onMessage(ThrusterFuelMessage message, MessageContext context) {
            final EntityPlayerMP player = context.getServerHandler().player;
            final double fuel = message.fuel;
            final boolean active = message.active;
            player.getServerWorld().addScheduledTask(() -> {
                ItemStack boots = ThrusterFlight.bootsOf(player);
                if (ThrusterFlight.isThrusterBoots(boots)) {
                    ThrusterFlight.writeFuel(boots, fuel);
                    if (active) {
                        // 推进上升不重置服务端的摔落高度，这里主动清零，避免把推进前的高度一起算进摔落伤害。
                        player.fallDistance = 0.0F;
                    }
                }
            });
            return null;
        }
    }
}
