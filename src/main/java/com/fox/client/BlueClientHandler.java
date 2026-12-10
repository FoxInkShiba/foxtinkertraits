package com.fox.client;

import com.fox.config.FoxConfig;
import com.fox.entity.EntityBlue;
import com.fox.handler.BlueHandler;
import com.fox.network.BlueCastMessage;
import com.fox.network.BlueNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * 苍（Blue）的客户端部分：
 * <ul>
 *   <li>检测「新的一次挥臂」，把挥手事件上报给服务端（挥空也能放的关键）；</li>
 *   <li>把自带粒子贴图注册进方块图集；</li>
 *   <li>每 tick 给附近每颗苍球撒一次粒子。</li>
 * </ul>
 *
 * <p>由主类在客户端用 {@code Class.forName} 反射调用 {@link #init()}，
 * 服务端永远不加载这个类。
 */
@SideOnly(Side.CLIENT)
public final class BlueClientHandler {

    /** 粒子扫描范围（格）。 */
    private static final double EFFECT_RANGE = 96.0;

    /** 上一次 tick 是否处于挥臂中。 */
    private static boolean previousSwing;
    /** 上一次 tick 的本地玩家；换人/换世界时重置状态。 */
    private static EntityPlayerSP previousPlayer;
    /** 苍球渲染器是否已经塞进 RenderManager。 */
    private static boolean rendererRegistered;

    private BlueClientHandler() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(BlueClientHandler.class);
    }

    /**
     * 把自带贴图注册进方块图集（{@code particle/blue_flare.png}）。
     *
     * <p>图集会多次重建（资源包切换等），每次都要重新注册，注册多次是幂等的。
     */
    @SubscribeEvent
    public static void onTextureStitch(TextureStitchEvent.Pre event) {
        event.getMap().registerSprite(new ResourceLocation(BlueParticle.BLUE_SPRITE));
        event.getMap().registerSprite(new ResourceLocation(BlueParticle.RED_SPRITE));
        event.getMap().registerSprite(new ResourceLocation(BlueParticle.PURPLE_SPRITE));
        event.getMap().registerSprite(new ResourceLocation(BlueParticle.INFINITY_SPRITE));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        ensureRenderer();
        if (event.phase == TickEvent.Phase.END) {
            spawnEffects();
            return;
        }
        if (FoxConfig.blueRequireHit) {
            // 命中才放的模式由服务端监听 LivingHurtEvent，客户端不用上报。
            return;
        }
        detectSwing();
    }

    /**
     * 苍球不该被渲染（外观全由粒子负责）。
     *
     * <p>不注册渲染器时，{@code RenderManager} 会沿父类找兜底渲染器——只要别的模组
     * 给 {@code Entity.class} 注册过，苍球就会被画成一个白色方块。这里直接占住自己那一格。
     */
    private static void ensureRenderer() {
        if (rendererRegistered) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.getRenderManager() == null) {
            return;
        }
        mc.getRenderManager().entityRenderMap.put(EntityBlue.class, new RenderBlue(mc.getRenderManager()));
        rendererRegistered = true;
    }

    /**
     * 挥臂上升沿检测。
     *
     * <p>{@code isSwingInProgress} 会持续整段挥臂动画（约 6 tick），只看上升沿，
     * 一次左键只上报一次；连续点击每次都能检测到。
     */
    private static void detectSwing() {
        EntityPlayerSP player = Minecraft.getMinecraft().player;
        if (player == null) {
            previousSwing = false;
            previousPlayer = null;
            return;
        }
        if (player != previousPlayer) {
            previousPlayer = player;
            previousSwing = player.isSwingInProgress;
            return;
        }

        boolean swinging = player.isSwingInProgress;
        if (swinging && !previousSwing && !isMining() && hasOrb(player)) {
            BlueNetwork.CHANNEL.sendToServer(new BlueCastMessage());
        }
        previousSwing = swinging;
    }

    /** 挖方块也会触发挥臂动画，这里把它排除掉（按住左键挖矿不该刷苍球）。 */
    private static boolean isMining() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.playerController != null && mc.playerController.getIsHittingBlock();
    }

    /** 手上有没有苍 / 赫 / 茈（同一次挥动各放一颗）。 */
    private static boolean hasOrb(EntityPlayer player) {
        return BlueHandler.levelOf(player.getHeldItemMainhand(), false) > 0
                || BlueHandler.levelOf(player.getHeldItemOffhand(), false) > 0
                || BlueHandler.levelOf(player.getHeldItemMainhand(), true) > 0
                || BlueHandler.levelOf(player.getHeldItemOffhand(), true) > 0
                || com.fox.handler.PurpleHandler.levelOf(player.getHeldItemMainhand()) > 0
                || com.fox.handler.PurpleHandler.levelOf(player.getHeldItemOffhand()) > 0;
    }

    /** 每 tick 给视野附近的苍球各撒一次粒子（每个 tick 一次，与帧率无关）。 */
    private static void spawnEffects() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        if (player == null || mc.world == null || mc.isGamePaused()) {
            // 暂停时原版不跑 updateEffects，粒子不会老化；继续撒就会越堆越多，
            // 一解除暂停全部同时出现，糊成一块。直接不撒。
            return;
        }
        AxisAlignedBB area = new AxisAlignedBB(
                player.posX - EFFECT_RANGE, player.posY - EFFECT_RANGE, player.posZ - EFFECT_RANGE,
                player.posX + EFFECT_RANGE, player.posY + EFFECT_RANGE, player.posZ + EFFECT_RANGE);
        List<EntityBlue> orbs = mc.world.getEntitiesWithinAABB(EntityBlue.class, area);
        for (EntityBlue orb : orbs) {
            BlueParticle.spawn(orb, orb.posX, orb.posY + orb.height * 0.5, orb.posZ);
        }
    }
}
