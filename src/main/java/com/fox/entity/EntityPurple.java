package com.fox.entity;

import com.fox.config.FoxConfig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.world.World;

/**
 * 虚式「茈」——不带任何力的纯伤害场。
 *
 * <p>和苍/赫共用同一套实体实现（飞行、存档、伤害管线），但：
 * <ul>
 *   <li>没有吸引/排斥，也不参与撕扯结算（{@code pullStep} 为 0，力表直接跳过它）；</li>
 *   <li>碰撞箱与球相交的<b>所有实体</b>会被卷住、保持相对静止地跟着球走（可以一起穿墙）；</li>
 *   <li>被卷住的活体每 tick 吃一次<b>绝对伤害</b>（跳护甲 + 保护附魔 + 抗性 + 吸收）。</li>
 * </ul>
 */
public class EntityPurple extends EntityBlue {

    /** 客户端用的空构造（实体注册表反射调用）。 */
    public EntityPurple(World worldIn) {
        super(worldIn);
    }

    /** 服务端释放用构造；坐标语义同赫：{@code spawn*} 是起点球心，{@code target*} 是终点球心。 */
    public EntityPurple(World worldIn, EntityPlayer owner, int level, BlueSettings settings,
                        double spawnX, double spawnY, double spawnZ,
                        double targetX, double targetY, double targetZ,
                        float fallbackAttackDamage) {
        super(worldIn, owner, level, settings, spawnX, spawnY, spawnZ,
                targetX, targetY, targetZ, fallbackAttackDamage);
    }

    @Override
    protected boolean explodeOnBlock() {
        return FoxConfig.purpleExplodeOnBlock;
    }

    @Override
    protected boolean directHitsEntities() {
        return FoxConfig.purpleDirectHitsEntities;
    }

    @Override
    protected boolean tearHitsEntities() {
        return FoxConfig.purpleTearHitsEntities;
    }

    /** 湮灭模式（和爆炸是两个独立开关，开启时优先于爆炸）。 */
    @Override
    protected boolean annihilateOnBlock() {
        return FoxConfig.purpleAnnihilate;
    }

    /** 茈不用通用的重合伤害：伤害由「卷入」那一步按绝对伤害结算。 */
    @Override
    protected void damageOverlapping() {
        // 由 carryOverlapping 负责，这里留空。
    }

    @Override
    public void tickOverlapDamage() {
        super.tickOverlapDamage();
        if (this.isDead) {
            return;
        }
        // 这一 tick 球自己走了多远（onUpdate 开头记的位置 vs 现在的位置）。
        double dx = this.posX - this.lastCenterX;
        double dy = (this.posY + this.height * 0.5) - this.lastCenterY;
        double dz = this.posZ - this.lastCenterZ;
        this.carryOverlapping(dx, dy, dz);
    }
}
