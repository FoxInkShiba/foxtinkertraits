package com.fox.client;

import com.fox.elytra.ElytraFlight;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelElytra;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.player.EnumPlayerModelParts;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 给“穿带鞘翅飞行词条胸甲”的玩家渲染原版鞘翅模型（{@link ModelElytra}）。
 *
 * <p>原版 {@code LayerElytra} 只认胸甲是 {@code Items.ELYTRA}，所以这里复制它的渲染逻辑，
 * 判定改成“胸甲带鞘翅飞行词条”。贴图选择也和原版一致：皮肤 elytra → 披风 → 默认鞘翅贴图。
 * 翅膀开合角度由 {@code isElytraFlying} 决定（滑翔时展开）。
 */
@SideOnly(Side.CLIENT)
public class LayerElytraArmor implements LayerRenderer<AbstractClientPlayer> {

    private static final ResourceLocation TEXTURE_ELYTRA = new ResourceLocation("textures/entity/elytra.png");

    private final RenderLivingBase<?> renderPlayer;
    private final ModelElytra modelElytra = new ModelElytra();

    public LayerElytraArmor(RenderLivingBase<?> renderPlayer) {
        this.renderPlayer = renderPlayer;
    }

    @Override
    public void doRenderLayer(AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                              float partialTicks, float ageInTicks, float netHeadYaw, float headPitch,
                              float scale) {
        ItemStack chest = player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
        if (ElytraFlight.traitLevel(chest) <= 0) {
            return;
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);

        if (player.isPlayerInfoSet() && player.getLocationElytra() != null) {
            this.renderPlayer.bindTexture(player.getLocationElytra());
        } else if (player.hasPlayerInfo() && player.getLocationCape() != null
                && player.isWearing(EnumPlayerModelParts.CAPE)) {
            this.renderPlayer.bindTexture(player.getLocationCape());
        } else {
            this.renderPlayer.bindTexture(TEXTURE_ELYTRA);
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 0.125F);
        this.modelElytra.setRotationAngles(limbSwing, limbSwingAmount, ageInTicks,
                netHeadYaw, headPitch, scale, player);
        this.modelElytra.render(player, limbSwing, limbSwingAmount, ageInTicks,
                netHeadYaw, headPitch, scale);
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    @Override
    public boolean shouldCombineTextures() {
        return false;
    }
}
