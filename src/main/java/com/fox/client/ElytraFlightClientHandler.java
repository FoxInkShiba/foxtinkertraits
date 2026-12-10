package com.fox.client;

import com.fox.elytra.ElytraFlight;
import com.fox.network.ElytraFlightNetwork;
import com.fox.network.ElytraFlightStartMessage;
import com.fox.thruster.ThrusterFlight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.List;

/**
 * 鞘翅飞行的客户端处理：
 * <ul>
 *   <li>滑翔时按“跳跃键”发自定义起飞包（原版起飞包只认 {@code Items.ELYTRA}）；
 *       和原版一样只认新按下，按住不放不会触发；</li>
 *   <li>每 tick 刷新“是否放开俯仰限制”，供 {@code Entity#turn} 的 ASM 钩子读取；</li>
 *   <li>物品栏图标：把鞘翅贴图垫到护甲图标下层（{@link ElytraBottomItemModel}）；</li>
 *   <li>给穿该词条胸甲的玩家加原版鞘翅模型渲染层（{@link LayerElytraArmor}）。</li>
 * </ul>
 */
public final class ElytraFlightClientHandler {

    /** 上一 tick 的跳跃键状态：只在新按下时发送起飞包（对齐原版）。 */
    private static boolean lastJumpDown;

    private ElytraFlightClientHandler() {
    }

    /** preInit 调用：注册 tick / 模型烘焙事件。 */
    public static void init() {
        MinecraftForge.EVENT_BUS.register(ElytraFlightClientHandler.class);
    }

    /** loadComplete 调用：此时 RenderManager 的皮肤渲染器已就绪，可以挂渲染层。 */
    public static void initRenderLayers() {
        Minecraft mc = Minecraft.getMinecraft();
        for (RenderPlayer renderPlayer : mc.getRenderManager().getSkinMap().values()) {
            renderPlayer.addLayer(new LayerElytraArmor(renderPlayer));
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null) {
            ElytraFlight.updateClientPitchState(null, false);
            lastJumpDown = false;
            return;
        }

        ItemStack chest = player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
        int level = ElytraFlight.traitLevel(chest);

        // 万向锁：只在本词条滑翔时放开俯仰夹取；落地后保留落地瞬间的俯仰，不立刻夹回 ±90。
        ElytraFlight.updateClientPitchState(
                player,
                level > 0 && player.isElytraFlying() && com.fox.config.FoxConfig.elytraFlightUnlockPitch);

        boolean jumpDown = mc.currentScreen == null && mc.gameSettings.keyBindJump.isKeyDown();
        boolean jumpPressed = jumpDown && !lastJumpDown;
        lastJumpDown = jumpDown;

        if (!jumpPressed) {
            return;
        }
        // 条件与原版 EntityPlayerSP 的起飞判定一致。
        if (level <= 0 || player.isElytraFlying() || player.capabilities.isFlying) {
            return;
        }
        if (player.onGround || player.motionY >= 0.0D || player.isInWater()) {
            return;
        }
        // 穿推进器靴子时蹲下是「蹲 + 双击跳跃」的推进手势起手，不能同时把玩家切成滑翔
        // （原版鞘翅路径同样会在服务端蹲下时跳过起飞包）。
        if (player.isSneaking() && ThrusterFlight.hasThruster(player)) {
            return;
        }
        if (!ElytraFlight.isFlightUsable(chest)) {
            return;
        }
        ElytraFlightNetwork.CHANNEL.sendToServer(new ElytraFlightStartMessage());
    }

    /**
     * 模型烘焙完成后：把胸甲物品模型包一层，使图标变成「鞘翅垫底 + 护甲在上」。
     *
     * <p>不硬编码模型 key 的命名空间：遍历烘焙注册表找 path 以 {@code armor/chestplate.} 开头的
     * 条目（AntiqueArmory 的胸甲模型），以及 {@code minecraft:elytra#inventory}。
     */
    @SubscribeEvent
    public static void onModelBake(ModelBakeEvent event) {
        ModelResourceLocation chestKey = null;
        ModelResourceLocation elytraKey = null;
        for (ModelResourceLocation key : event.getModelRegistry().getKeys()) {
            String path = key.getPath();
            if (chestKey == null
                    && "inventory".equals(key.getVariant())
                    && path.endsWith(".conarm")
                    && path.contains("armor/chestplate")) {
                chestKey = key;
            } else if (elytraKey == null
                    && "minecraft".equals(key.getNamespace())
                    && "elytra".equals(path)
                    && "inventory".equals(key.getVariant())) {
                elytraKey = key;
            }
        }

        if (chestKey == null || elytraKey == null) {
            return;
        }
        IBakedModel chestModel = event.getModelRegistry().getObject(chestKey);
        IBakedModel elytraModel = event.getModelRegistry().getObject(elytraKey);
        if (chestModel == null || elytraModel == null) {
            return;
        }
        if (chestModel instanceof ElytraBottomItemModel) {
            return;
        }
        List<BakedQuad> backQuads = elytraModel.getQuads(null, null, 0L);
        if (backQuads.isEmpty()) {
            return;
        }
        // 鞘翅图标按原尺寸垫在护甲下面（露出多少由护甲图标自身的透明区域决定）。
        event.getModelRegistry().putObject(chestKey, new ElytraBottomItemModel(chestModel, backQuads));
    }
}
