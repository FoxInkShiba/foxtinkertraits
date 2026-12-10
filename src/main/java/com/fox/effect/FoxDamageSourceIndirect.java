package com.fox.effect;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * 间接伤害源（原版 {@code EntityDamageSourceIndirect} 语义）：
 * {@code getImmediateSource()} 是命中实体（法术弹射物等），{@code getTrueSource()} 是真正的施法者。
 *
 * <p>脚本里用 {@code type:["indirect"]} 且 {@code inherit:true} 从间接伤害继承时才会生成；
 * 没有可用的 immediate 实体时退回直接伤害源。
 */
public class FoxDamageSourceIndirect extends FoxDamageSource {

    private final Entity immediateSource;
    private final Entity trueSource;

    public FoxDamageSourceIndirect(String damageType, Entity attacker,
                                   boolean fire, boolean magic, boolean projectile,
                                   boolean explosion, boolean absolute,
                                   boolean armorPierce, boolean shieldPierce, boolean enchantPierce,
                                   boolean canHarmCreative, boolean difficultyScaled, boolean thorns,
                                   boolean bypassEvents, boolean silentEvents,
                                   boolean onlyUpEvents, boolean noDeathCancel, List<String> tags,
                                   Entity immediateSource, Entity trueSource) {
        super(damageType, trueSource == null ? attacker : trueSource,
                fire, magic, projectile, explosion, absolute,
                armorPierce, shieldPierce, enchantPierce,
                canHarmCreative, difficultyScaled, thorns,
                bypassEvents, silentEvents, onlyUpEvents, noDeathCancel, tags);
        this.immediateSource = immediateSource;
        this.trueSource = trueSource == null ? attacker : trueSource;
    }

    @Override
    public Entity getImmediateSource() {
        return immediateSource;
    }

    @Override
    public Entity getTrueSource() {
        return trueSource;
    }

    @Override
    public Vec3d getDamageLocation() {
        if (immediateSource == null) {
            return super.getDamageLocation();
        }
        return new Vec3d(immediateSource.posX, immediateSource.posY, immediateSource.posZ);
    }
}
