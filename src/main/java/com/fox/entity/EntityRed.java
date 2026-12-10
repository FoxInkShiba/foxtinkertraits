package com.fox.entity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

/**
 * 赫（Red）——苍的反面。
 *
 * <p>行为和苍共用同一个实现（飞行、存档、重合伤害、多部位命中、伤害管线全部继承），
 * 只把力的方向反了过来：不再把半径内的实体拉向球心，而是推离球心。
 *
 * <p>撕扯规则不同（排斥即撕、8 倍系数、苍赫异向再翻 8 倍），
 * 那部分在 {@link EntityBlue#applyPull} 里按通道结算。
 */
public class EntityRed extends EntityBlue {

    /** 客户端用的空构造（实体注册表反射调用）。 */
    public EntityRed(World worldIn) {
        super(worldIn);
    }

    /**
     * 服务端释放用构造。
     *
     * <p>注意坐标语义和苍一致：{@code spawn*} 是生成点球心，{@code target*} 是终点球心。
     * 只是对赫来说生成点在玩家前方、终点在视线末端（和苍正好相反，由 {@code BlueHandler} 决定）。
     */
    public EntityRed(World worldIn, EntityPlayer owner, int level, BlueSettings settings,
                     double spawnX, double spawnY, double spawnZ,
                     double targetX, double targetY, double targetZ,
                     float fallbackAttackDamage) {
        super(worldIn, owner, level, settings, spawnX, spawnY, spawnZ,
                targetX, targetY, targetZ, fallbackAttackDamage);
    }

    @Override
    protected double forceSign() {
        return -1.0;
    }

    @Override
    protected boolean explodeOnBlock() {
        return com.fox.config.FoxConfig.redExplodeOnBlock;
    }

    @Override
    protected boolean directHitsEntities() {
        return com.fox.config.FoxConfig.redDirectHitsEntities;
    }

    @Override
    protected boolean tearHitsEntities() {
        return com.fox.config.FoxConfig.redTearHitsEntities;
    }

    @Override
    public boolean isRepel() {
        return true;
    }
}
