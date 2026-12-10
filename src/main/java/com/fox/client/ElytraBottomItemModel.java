package com.fox.client;

import com.fox.elytra.ElytraFlight;
import com.google.common.collect.ImmutableList;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.lang3.tuple.Pair;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import javax.vecmath.Matrix4f;
import java.util.ArrayList;
import java.util.List;

/**
 * 把鞘翅图标垫到护甲图标**下面**的物品模型包装。
 *
 * <p>Tinkers/AntiqueArmory 自带的“词条模型”机制固定把额外贴图画在图标最上层，
 * 没法垫底；这里在 {@code ModelBakeEvent} 里把胸甲的 baked model 包一层：
 * 每个物品栈处理时先放鞘翅 quad、再放护甲自身的 quad。
 *
 * <p>渲染顺序上先画的被后画的覆盖，于是鞘翅只在护甲贴图透明的区域露出来，
 * 视觉上就是“鞘翅在底层”。
 */
@SideOnly(Side.CLIENT)
public final class ElytraBottomItemModel implements IBakedModel {

    private final IBakedModel delegate;
    private final List<BakedQuad> backQuads;
    private final ItemOverrideList overrides;

    public ElytraBottomItemModel(IBakedModel delegate, List<BakedQuad> backQuads) {
        this.delegate = delegate;
        this.backQuads = ImmutableList.copyOf(backQuads);
        this.overrides = new ItemOverrideList(ImmutableList.of()) {
            @Nonnull
            @Override
            public IBakedModel handleItemState(@Nonnull IBakedModel originalModel, @Nonnull ItemStack stack,
                                               @Nullable World world, @Nullable EntityLivingBase entity) {
                IBakedModel inner = ElytraBottomItemModel.this.delegate.getOverrides()
                        .handleItemState(ElytraBottomItemModel.this.delegate, stack, world, entity);
                if (ElytraFlight.traitLevel(stack) > 0) {
                    return new WithBackQuads(inner, ElytraBottomItemModel.this.backQuads);
                }
                return inner;
            }
        };
    }

    @Nonnull
    @Override
    public List<BakedQuad> getQuads(@Nullable net.minecraft.block.state.IBlockState state,
                                    @Nullable EnumFacing side, long rand) {
        // 未经过 handleItemState 的调用（例如直接取模型方块的渲染）不加鞘翅层，
        // 只有拿到具体物品栈、确认带词条后才会包成 WithBackQuads。
        return delegate.getQuads(state, side, rand);
    }

    @Override
    public boolean isAmbientOcclusion() {
        return delegate.isAmbientOcclusion();
    }

    @Override
    public boolean isGui3d() {
        return delegate.isGui3d();
    }

    @Override
    public boolean isBuiltInRenderer() {
        return delegate.isBuiltInRenderer();
    }

    @Nonnull
    @Override
    public TextureAtlasSprite getParticleTexture() {
        return delegate.getParticleTexture();
    }

    @Nonnull
    @Override
    @SuppressWarnings("deprecation")
    public ItemCameraTransforms getItemCameraTransforms() {
        return delegate.getItemCameraTransforms();
    }

    @Nonnull
    @Override
    public ItemOverrideList getOverrides() {
        return overrides;
    }

    @Nonnull
    @Override
    public Pair<? extends IBakedModel, Matrix4f> handlePerspective(
            @Nonnull ItemCameraTransforms.TransformType cameraTransformType) {
        return delegate.handlePerspective(cameraTransformType);
    }

    /**
     * 把一组的平面 quad 以 (0.5, 0.5) 为中心放大。
     *
     * <p>物品图标本体是完全盖住 16×16 区域的，鞘翅如果原尺寸垫底会被完全遮住，
     * 所以垫底层放大一点，让翅膀从护甲轮廓外露出来。
     *
     * <p>1.12.2 物品模型用 {@code DefaultVertexFormats.ITEM}：每顶点 7 个 int，
     * 前 3 个是 x/y/z 的 float 位。
     */
    public static List<BakedQuad> scaleQuads(List<BakedQuad> quads, float scale) {
        List<BakedQuad> out = new ArrayList<>(quads.size());
        final float center = 0.5F;
        for (BakedQuad quad : quads) {
            int[] src = quad.getVertexData();
            int[] dst = src.clone();
            int stride = quad.getFormat().getIntegerSize();
            for (int v = 0; v < 4; v++) {
                int base = v * stride;
                float x = Float.intBitsToFloat(dst[base]);
                float y = Float.intBitsToFloat(dst[base + 1]);
                x = (x - center) * scale + center;
                y = (y - center) * scale + center;
                dst[base] = Float.floatToRawIntBits(x);
                dst[base + 1] = Float.floatToRawIntBits(y);
            }
            out.add(new BakedQuad(dst, quad.getTintIndex(), quad.getFace(),
                    quad.getSprite(), quad.shouldApplyDiffuseLighting(), quad.getFormat()));
        }
        return out;
    }

    private static final class WithBackQuads implements IBakedModel {

        private final IBakedModel inner;
        private final List<BakedQuad> backQuads;

        WithBackQuads(IBakedModel inner, List<BakedQuad> backQuads) {
            this.inner = inner;
            this.backQuads = backQuads;
        }

        @Nonnull
        @Override
        public List<BakedQuad> getQuads(@Nullable net.minecraft.block.state.IBlockState state,
                                        @Nullable EnumFacing side, long rand) {
            if (side != null) {
                return inner.getQuads(state, side, rand);
            }
            List<BakedQuad> quads = new ArrayList<>(backQuads);
            quads.addAll(inner.getQuads(state, null, rand));
            return quads;
        }

        @Override
        public boolean isAmbientOcclusion() {
            return inner.isAmbientOcclusion();
        }

        @Override
        public boolean isGui3d() {
            return inner.isGui3d();
        }

        @Override
        public boolean isBuiltInRenderer() {
            return inner.isBuiltInRenderer();
        }

        @Nonnull
        @Override
        public TextureAtlasSprite getParticleTexture() {
            return inner.getParticleTexture();
        }

        @Nonnull
        @Override
        @SuppressWarnings("deprecation")
        public ItemCameraTransforms getItemCameraTransforms() {
            return inner.getItemCameraTransforms();
        }

        @Nonnull
        @Override
        public ItemOverrideList getOverrides() {
            return ItemOverrideList.NONE;
        }

        @Nonnull
        @Override
        public Pair<? extends IBakedModel, Matrix4f> handlePerspective(
                @Nonnull ItemCameraTransforms.TransformType cameraTransformType) {
            Pair<? extends IBakedModel, Matrix4f> pair = inner.handlePerspective(cameraTransformType);
            // BakedSimpleItem 在 GUI 下会换成只保留 SOUTH 面的“裁剪版”模型，
            // 如果直接传出去，我们垫的鞘翅 quad 就丢了；这里把裁剪版重新包一层。
            IBakedModel perspectiveModel = pair.getLeft();
            if (perspectiveModel != inner) {
                return Pair.of(new WithBackQuads(perspectiveModel, backQuads), pair.getRight());
            }
            return pair;
        }
    }
}
