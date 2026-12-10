package com.fox.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class MultiLayerHudRenderer {

    private static final int ABSORB_FULL_X = 16 + 144;
    private static final int ABSORB_HALF_X = 16 + 153;
    private static final int MAX_HEART_POINTS = 80;

    private MultiLayerHudRenderer() {
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }

        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.player == null) {
            return;
        }
        if (ClassicBarCompat.isRegistered()) {
            return;
        }
        EntityPlayer player = minecraft.player;
        Entity riding = player.getRidingEntity();
        if (riding != null) {
            return;
        }

        int shield = MathHelper.ceil(MultiLayerClientCache.getShield());
        if (shield <= 0) {
            return;
        }

        ScaledResolution scaledRes = event.getResolution();
        int left = scaledRes.getScaledWidth() / 2 + 91;
        int top = scaledRes.getScaledHeight() - 39;

        minecraft.getTextureManager().bindTexture(Gui.ICONS);

        Gui gui = minecraft.ingameGUI;
        if (gui == null) {
            return;
        }

        int heartsPoints = Math.min(shield, MAX_HEART_POINTS);
        int remaining = heartsPoints;
        int rowY = top;
        while (remaining > 0) {
            int rowPoints = Math.min(remaining, 20);
            int heartsInRow = (rowPoints + 1) / 2;
            for (int i = 0; i < heartsInRow; ++i) {
                int x = left - i * 8 - 9;
                int drawn = i * 2;
                if (drawn + 1 < rowPoints) {
                    gui.drawTexturedModalRect(x, rowY, ABSORB_FULL_X, 0, 9, 9);
                } else if (drawn + 1 == rowPoints) {
                    gui.drawTexturedModalRect(x, rowY, ABSORB_HALF_X, 0, 9, 9);
                }
            }
            remaining -= rowPoints;
            rowY -= 10;
        }

        if (shield > MAX_HEART_POINTS) {
            double current = MultiLayerClientCache.getShield();
            double cap = MultiLayerClientCache.getCap();
            String text = String.format(java.util.Locale.ROOT, "%.1f/%.1f", current, cap);
            int textY = scaledRes.getScaledHeight() - 39;
            int textX = scaledRes.getScaledWidth() / 2 + 91 + 3;
            minecraft.fontRenderer.drawStringWithShadow(text, textX, textY, 0xFFD700);
        }
    }
}