package com.fox.entity;

import com.fox.config.FoxConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketEntityVelocity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;

import java.util.List;
import java.util.UUID;

/**
 * 无限制「茈」——苍球与赫球完全重合（或一个包住另一个）时融合出来的“事件实体”。
 *
 * <p>和虚式「茈」的区别：
 * <ul>
 *   <li>不是词条，只能由苍 + 赫融合产生；</li>
 *   <li>诞生的瞬间就<b>不再移动</b>，落在被包裹的那颗球的圆心；</li>
 *   <li>存在期间每 tick 长大（边长 += 成长速度）；</li>
 *   <li>贴图带射线，并按等级加速旋转（等级 1 = 每秒一圈）。</li>
 * </ul>
 *
 * <p>伤害基础 = 两颗球的攻击力快照之和；每 tick 一次绝对伤害 = 基础 × 10 × 等级。
 * 非发射者的速度向量被锁定（0），进来跑不掉；发射者只被减半速度，并且只吃 0.01% 的伤害
 * （且单次最多 1 点）。苍和赫的发射者不同时，两人都算发射者。
 */
public class EntityInfinity extends EntityBlue {

    /**
     * 边长硬上限（和苍/赫/虚式茈共用同一个值）。
     *
     * <p>1 级融合按 `(苍+赫)²` 是 16 格；10 级是 1600 格——那么大的球每 tick 要遍历/伤害
     * 太多实体（两个并存的球更明显），所以和普通球一样封在 {@link EntityBlue#MAX_BODY_SIZE}。
     */
    public static float maxSize() {
        return EntityBlue.MAX_BODY_SIZE;
    }

    /** 每 tick 的边长增长。 */
    private float growthPerTick;
    /** 两球攻击力快照之和。 */
    private float baseDamage;
    /** 第二个发射者（苍、赫不同人时才有）。第一个是父类的 ownerId。 */
    private UUID casterB;

    /** 客户端用的空构造（实体注册表反射调用）。 */
    public EntityInfinity(World worldIn) {
        super(worldIn);
    }

    /**
     * 服务端融合用构造。
     *
     * @param centerX  生成点（被包裹那颗球的圆心）
     * @param growth   每 tick 边长增长
     * @param baseDamage 两球攻击力快照之和
     * @param otherOwner 另一个发射者（可为 null）
     */
    public EntityInfinity(World worldIn, EntityPlayer owner, int level, BlueSettings settings,
                          double centerX, double centerY, double centerZ,
                          float growth, float baseDamage, UUID otherOwner) {
        super(worldIn, owner, level, settings, centerX, centerY, centerZ,
                centerX, centerY, centerZ, baseDamage);
        this.growthPerTick = growth;
        this.baseDamage = baseDamage;
        this.casterB = otherOwner;
        if (this.getBodySize() > EntityBlue.MAX_BODY_SIZE) {
            this.resizeBody(EntityBlue.MAX_BODY_SIZE);
        }
    }

    @Override
    protected boolean explodeOnBlock() {
        return FoxConfig.infinityExplodeOnBlock;
    }

    @Override
    protected boolean directHitsEntities() {
        return FoxConfig.infinityDirectHitsEntities;
    }

    @Override
    protected boolean tearHitsEntities() {
        return FoxConfig.infinityTearHitsEntities;
    }

    /** 湮灭模式（和爆炸是两个独立开关，开启时优先于爆炸）。 */
    @Override
    protected boolean annihilateOnBlock() {
        return FoxConfig.infinityAnnihilate;
    }

    /** 无限制茈的伤害：两球攻击力之和 × 10 × 等级。 */
    @Override
    protected float nominalDamage() {
        return this.baseDamage * 10.0f * Math.max(1, getLevel());
    }

    @Override
    protected void damageOverlapping() {
        // 由 tickOverlapDamage 统一处理（锁定 + 伤害）。
    }

    @Override
    public void tickOverlapDamage() {
        super.tickOverlapDamage();
        if (this.isDead) {
            return;
        }
        if (this.growthPerTick > 0.0f && this.getBodySize() < EntityBlue.MAX_BODY_SIZE) {
            this.resizeBody(Math.min(EntityBlue.MAX_BODY_SIZE, this.getBodySize() + this.growthPerTick));
        }
        lockAndDamage();
    }

    /**
     * 把碰撞箱里的实体处理掉。
     *
     * <p>两个伤害区，都是每 tick 结算一次、分开算：
     * <ul>
     *   <li><b>球体内</b>：限制移动（速度清零）+ **两次**伤害；</li>
     *   <li><b>球体外</b>、以球心为中心每个方向再各扩一个边长的范围（即边长 ×3）：
     *       只吃**一次**伤害，不限制移动。</li>
     * </ul>
     * 发射者在任何一个区里都只吃 0.01%（单次最多 1 点），球体内速度只减半。
     */
    private void lockAndDamage() {
        // 查询范围 = 边长 ×3（球心为中心，每边各扩一个边长）。
        // 这里直接遍历已加载实体表而不是 getEntitiesWithinAABB：
        // 后者按区块遍历，大球会一次扫成千上万个区块；实体表是 O(实体数)。
        AxisAlignedBB body = this.getEntityBoundingBox().grow(0.05);
        AxisAlignedBB zone = this.getEntityBoundingBox().grow(this.getBodySize()).grow(0.05);
        List<Entity> all = this.world.loadedEntityList;
        for (int i = 0; i < all.size(); i++) {
            Entity entity = all.get(i);
            if (entity == this || entity.isDead || entity instanceof EntityBlue) {
                continue;
            }
            AxisAlignedBB hitbox = nearestHitbox(entity).getEntityBoundingBox();
            boolean inside = intersects(hitbox, body);
            if (!inside && !intersects(hitbox, zone)) {
                continue;
            }
            EntityPlayer sourceOwner = sourceOwnerFor(entity);
            if (isCaster(entity)) {
                if (inside) {
                    // 发射者只是速度减半，仍然能移动。
                    entity.motionX *= 0.5;
                    entity.motionY *= 0.5;
                    entity.motionZ *= 0.5;
                    entity.fallDistance = 0.0f;
                    entity.velocityChanged = true;
                    if (entity instanceof EntityPlayerMP) {
                        ((EntityPlayerMP) entity).connection.sendPacket(new SPacketEntityVelocity(
                                entity.getEntityId(), entity.motionX, entity.motionY, entity.motionZ));
                    }
                }
                if (canDirectlyDamage(entity)) {
                    float per = (float) Math.min(this.nominalDamage() * 0.0001, 1.0);
                    int hits = inside ? 2 : 1;
                    for (int k = 0; k < hits; k++) {
                        damageAbsoluteRaw(entity, per, sourceOwner);
                    }
                }
            } else {
                if (inside) {
                    entity.motionX = 0.0;
                    entity.motionY = 0.0;
                    entity.motionZ = 0.0;
                    entity.fallDistance = 0.0f;
                    entity.velocityChanged = true;
                    if (entity instanceof EntityPlayerMP) {
                        ((EntityPlayerMP) entity).connection.sendPacket(
                                new SPacketEntityVelocity(entity.getEntityId(), 0.0, 0.0, 0.0));
                    }
                }
                if (canDirectlyDamage(entity)) {
                    int hits = inside ? 2 : 1;
                    for (int k = 0; k < hits; k++) {
                        damageAbsoluteRaw(entity, this.nominalDamage(), sourceOwner);
                    }
                }
            }
        }
    }

    /** 这颗实体是不是发射者（苍、赫不同人时两人都算）。 */
    private boolean isCaster(Entity entity) {
        UUID id = entity.getUniqueID();
        UUID first = getOwnerId();
        return (first != null && first.equals(id)) || (this.casterB != null && this.casterB.equals(id));
    }

    /** 伤害归属：优先给「不是受害者本人」的发射者。 */
    private EntityPlayer sourceOwnerFor(Entity victim) {
        EntityPlayer first = playerByUuid(getOwnerId());
        EntityPlayer second = playerByUuid(this.casterB);
        if (first != null && first != victim) {
            return first;
        }
        if (second != null && second != victim) {
            return second;
        }
        return first != null ? first : second;
    }

    private EntityPlayer playerByUuid(UUID id) {
        return id == null || this.world == null ? null : this.world.getPlayerEntityByUUID(id);
    }

    /** 多部位实体（末影龙）要打部位。父类的同名方法是 private，这里单独实现一份。 */
    private Entity nearestHitbox(Entity target) {
        Entity[] parts = target.getParts();
        if (parts == null || parts.length == 0) {
            return target;
        }
        Entity best = null;
        double bestDist = Double.MAX_VALUE;
        double centerY = this.posY + this.height * 0.5;
        for (Entity part : parts) {
            if (part == null || part.isDead) {
                continue;
            }
            double dist = part.getDistanceSq(this.posX, centerY, this.posZ);
            if (dist < bestDist) {
                bestDist = dist;
                best = part;
            }
        }
        return best == null ? target : best;
    }

    private static boolean intersects(AxisAlignedBB a, AxisAlignedBB b) {
        return a.maxX > b.minX && a.minX < b.maxX
                && a.maxY > b.minY && a.minY < b.maxY
                && a.maxZ > b.minZ && a.minZ < b.maxZ;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        compound.setFloat("InfGrowth", this.growthPerTick);
        compound.setFloat("InfBase", this.baseDamage);
        compound.setString("InfCasterB", this.casterB == null ? "" : this.casterB.toString());
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        this.growthPerTick = compound.getFloat("InfGrowth");
        this.baseDamage = compound.getFloat("InfBase");
        String other = compound.getString("InfCasterB");
        this.casterB = null;
        if (!other.isEmpty()) {
            try {
                this.casterB = UUID.fromString(other);
            } catch (IllegalArgumentException ignored) {
                this.casterB = null;
            }
        }
    }
}
