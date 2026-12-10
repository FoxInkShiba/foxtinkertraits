package com.fox.handler;

import com.fox.slam.SlamLogic;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 下砸的服务端结算：在摔落伤害真正扣血之前（{@link LivingFallEvent}）拦截。
 *
 * <ol>
 *   <li>摔落距离已过原版伤害阈值且落点下方有活体：把伤害转给它们，取消玩家自己的这次摔落伤害；</li>
 *   <li>否则如果玩家正蹲着下落（说明正在吃下砸的下落加速），把「1 点档」的摔落伤害抹掉。</li>
 * </ol>
 *
 * <p>第 2 条是为了抹平原版的落地 tick 抖动：原版摔落距离按逐 tick 位移累计、落地那一下的位移
 * 不计入，下落变快会改变落地 tick，可能把「2 格台子跳下」（跳跃先加约 1.25 格，真实摔落距离
 * 约 3.25 格）从 0 血稳定变成 1 血。加速只应该影响下落速度、不应该降低安全摔落高度，
 * 所以蹲着加速下落时不再结算这 1 点；4 格以上（2 点及以上）的摔落伤害照常计算。
 *
 * <p>只处理服务端玩家；伤害转移不要求蹲下（蹲下只影响客户端的下落加速）。
 */
public final class SlamHandler {

    private SlamHandler() {
    }

    @SubscribeEvent
    public static void onLivingFall(LivingFallEvent event) {
        if (event.isCanceled()) {
            return;
        }
        EntityLivingBase entity = event.getEntityLiving();
        if (!(entity instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) entity;
        if (player.world == null || player.world.isRemote || player.isRiding()) {
            return;
        }
        // 与原版一致：跳跃提升每级让摔落伤害公式里的有效距离少 1。
        PotionEffect jumpBoost = player.getActivePotionEffect(MobEffects.JUMP_BOOST);
        float jumpBoostReduction = jumpBoost == null ? 0.0F : (float) (jumpBoost.getAmplifier() + 1);

        if (SlamLogic.transferFallDamage(
                player, event.getDistance(), event.getDamageMultiplier(), jumpBoostReduction)) {
            event.setCanceled(true);
            return;
        }

        // 没转移：蹲着（正在吃加速）时忽略 1 点档摔落伤害，抹平原版落地 tick 抖动。
        if (!player.isSneaking() || !SlamLogic.hasSlam(player)) {
            return;
        }
        int vanillaDamage = MathHelper.ceil(
                (event.getDistance() - 3.0F - jumpBoostReduction) * event.getDamageMultiplier());
        if (vanillaDamage == 1) {
            event.setDistance(0.0F);
        }
    }
}
