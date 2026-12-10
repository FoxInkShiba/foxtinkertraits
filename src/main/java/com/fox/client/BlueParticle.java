package com.fox.client;

import com.fox.config.FoxConfig;
import com.fox.entity.EntityBlue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 苍球的粒子外观。
 *
 * <p>用自带贴图 {@code foxtinkertraits:particle/blue_flare.png}：中间一颗亮核，
 * 四周放射状长光刺。两层次：
 * <ul>
 *   <li><b>主光球</b>：整张图缩到「苍实体边长」量级，亮核就是球心；</li>
 *   <li><b>外射光线</b>：同一张图放大到吸引范围，光刺正好指向吸引半径。</li>
 * </ul>
 *
 * <p>走第 1 层（方块图集）：原版 {@code Particle.setParticleTexture} 只允许这一层设置贴图。
 * 贴图由 {@link BlueClientHandler} 在 {@code TextureStitchEvent.Pre} 里注册进该图集；
 * 每次取图都重新查（资源包重载后会换新的 sprite 对象），拿不到就干脆不撒粒子，
 * 避免再出现黑紫方块。
 */
@SideOnly(Side.CLIENT)
public class BlueParticle extends Particle {

    /** 苍的自带贴图（对应 assets/foxtinkertraits/textures/particle/blue_flare.png）。 */
    public static final String BLUE_SPRITE = "foxtinkertraits:particle/blue_flare";
    /** 赫的自带贴图：和苍同一套光刺，只是中心亮核缩到 1/8、配色变红。 */
    public static final String RED_SPRITE = "foxtinkertraits:particle/red_flare";
    /** 茈的自带贴图：纯光球，没有射线（射线留给以后的无限制茈）。 */
    public static final String PURPLE_SPRITE = "foxtinkertraits:particle/purple_void";
    /** 无限制「茈」的贴图：带射线，会旋转。 */
    public static final String INFINITY_SPRITE = "foxtinkertraits:particle/purple_flare";
    /** 兼容旧引用。 */
    public static final String SPRITE = BLUE_SPRITE;

    /** 每颗苍球每个 tick 只撒一次粒子（渲染帧率远高于 20）。 */
    private static final Map<EntityBlue, Integer> LAST_TICK = new WeakHashMap<>();

    public BlueParticle(World world, double x, double y, double z, float widthBlocks,
                        TextureAtlasSprite sprite, float alpha, int maxAge) {
        super(world, x, y, z);
        this.motionX = 0.0;
        this.motionY = 0.0;
        this.motionZ = 0.0;
        this.particleGravity = 0.0f;
        this.particleMaxAge = Math.max(1, maxAge);
        // 原版 renderParticle 里半宽 = 0.1 * particleScale，所以整宽 = 0.2 * particleScale。
        this.particleScale = widthBlocks / 0.2f;
        this.setParticleTexture(sprite);
        this.setRBGColorF(1.0f, 1.0f, 1.0f);
        this.setAlphaF(alpha);
    }

    /** 让整个四边形绕视线旋转（无限制茈用）。 */
    public void setRotation(float angle, float angleSpeed) {
        this.prevParticleAngle = angle;
        this.particleAngle = angle;
        this.angleSpeed = angleSpeed;
    }

    /** 每 tick 把旋转推进一点（多层粒子靠世界时间对齐，所以不会错位）。 */
    @Override
    public void onUpdate() {
        this.prevParticleAngle = this.particleAngle;
        this.particleAngle += this.angleSpeed;
        super.onUpdate();
    }

    /** 每秒旋转的弧度增量（0 = 不转）。 */
    private float angleSpeed;

    /**
     * 取图集里的贴图；没有注册成功 / 图集还没拼好时返回 null（调用方直接跳过粒子）。
     */
    private static TextureAtlasSprite sprite(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.getTextureMapBlocks() == null) {
            return null;
        }
        TextureAtlasSprite sprite = mc.getTextureMapBlocks().getAtlasSprite(name);
        if (sprite == null || "missingno".equals(sprite.getIconName())) {
            return null;
        }
        return sprite;
    }

    /**
     * 必须走第 1 层（方块图集）：原版只允许这一层用 {@code setParticleTexture}，
     * 否则会抛 {@code Invalid call to Particle.setTex, use coordinate methods}。
     */
    @Override
    public int getFXLayer() {
        return 1;
    }

    /** 不写深度：光晕是半透明的，写深度会把后面的实体/粒子挡出一个个方块。 */
    @Override
    public boolean shouldDisableDepth() {
        return true;
    }

    /**
     * 在球心撒一次粒子（每个 tick 最多一次）。
     *
     * @param x 世界坐标
     */
    public static void spawn(EntityBlue orb, double x, double y, double z) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            return;
        }
        Integer last = LAST_TICK.get(orb);
        if (last != null && last == orb.ticksExisted) {
            return;
        }
        LAST_TICK.put(orb, orb.ticksExisted);

        boolean red = orb.isRepel();
        boolean infinity = orb instanceof com.fox.entity.EntityInfinity;
        boolean purple = orb instanceof com.fox.entity.EntityPurple;
        String spriteName = infinity
                ? INFINITY_SPRITE
                : (purple ? PURPLE_SPRITE : (red ? RED_SPRITE : BLUE_SPRITE));
        TextureAtlasSprite sprite = sprite(spriteName);
        if (sprite == null) {
            return;
        }
        float coreAlpha = infinity
                ? FoxConfig.infinityAlpha
                : (purple ? FoxConfig.purpleCoreAlpha : (red ? FoxConfig.redCoreAlpha : FoxConfig.blueCoreAlpha));
        float outerAlpha = red ? FoxConfig.redOuterAlpha : FoxConfig.blueOuterAlpha;
        // 无限制茈：按等级加速旋转，1 级 = 每秒一圈；粒子活 4 tick 叠出更浓的亮度。
        float angle = 0.0f;
        float angleSpeed = 0.0f;
        int lifetime = 1;
        if (infinity) {
            angleSpeed = (float) (Math.PI * 2.0 / 20.0) * Math.max(1, orb.getLevel());
            angle = (float) ((mc.world.getTotalWorldTime() * angleSpeed) % (Math.PI * 2.0));
            lifetime = 6;
        }

        float size = orb.getBodySize();
        if (size > 0.0f) {
            // 贴图里亮核约占整宽 40%（赫只有 1/8 那么大），放大到 2.5 倍让亮核大致等于球的边长。
            BlueParticle core = new BlueParticle(mc.world, x, y, z,
                    Math.max(0.2f, size * 2.5f), sprite, coreAlpha, lifetime);
            core.setRotation(angle, angleSpeed);
            mc.effectRenderer.addEffect(core);
        }

        float radius = orb.getRadius();
        if (radius > 0.0f) {
            // 整张贴图铺满作用范围：直径 = 2 × 半径。外圈光刺更透，避免糊成一片。
            mc.effectRenderer.addEffect(new BlueParticle(mc.world, x, y, z,
                    Math.max(0.5f, radius * 2.0f), sprite, outerAlpha, 1));
        }
    }
}
