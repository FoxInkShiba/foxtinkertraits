package com.fox.client;

import com.fox.entity.EntityBlue;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 苍球的渲染器：刻意什么都不画。
 *
 * <p>不注册渲染器时，{@code RenderManager.getEntityClassRenderObject} 会沿父类往上找，
 * 一旦有别的模组给 {@code Entity.class} 注册了兜底渲染器，苍球就会被画成一个白色方块。
 * 这里占住自己的位置，把它彻底隐藏——外观全部由 {@link BlueParticle} 负责。
 */
@SideOnly(Side.CLIENT)
public final class RenderBlue extends Render<EntityBlue> {

    public RenderBlue(RenderManager renderManager) {
        super(renderManager);
    }

    @Override
    public void doRender(EntityBlue entity, double x, double y, double z,
                         float entityYaw, float partialTicks) {
        // 不画模型。
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityBlue entity) {
        return TextureMap.LOCATION_BLOCKS_TEXTURE;
    }
}
