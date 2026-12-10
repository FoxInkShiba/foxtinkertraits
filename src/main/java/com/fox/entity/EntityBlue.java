package com.fox.entity;

import com.fox.config.FoxConfig;
import com.fox.handler.BlueHandler;
import com.fox.util.LongIntMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.network.play.server.SPacketEntityVelocity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.block.state.IBlockState;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 苍（Blue）的球体实体。
 *
 * <p>生命周期（服务端）：
 * <ol>
 *   <li>在发射者视线方向 {@code spawnDistance} 格处生成；</li>
 *   <li>以 {@code flySpeed} 格/秒朝「视线末端前 1 格」飞，飞到即停（位置世界锚定，
 *       之后发射者怎么走都不跟着动）；</li>
 *   <li>飞行途中与停留期间，半径 {@code radius} 内的活体被拉向球心（速度为 {@code pullSpeed} 格/秒）；</li>
 *   <li>与球重合（AABB 相交）的活体每 {@code hitInterval} tick 吃一次
 *       「发射者当前近战攻击力 × damageRatio」的伤害；</li>
 *   <li>生成后经过 {@code durationTicks} tick 消失。</li>
 * </ol>
 *
 * <p>客户端不需要任何自定义模型：{@link com.fox.client.BlueClientHandler} 每 tick 按本实体的
 * 大小/半径撒粒子，所以本类不引用任何客户端类，服务端可安全加载。
 *
 * <p>穿透与碰撞：球体 {@code noClip}，不挡路、不推挤、不会被推动，也不会因为进入方块而被移除。
 */
public class EntityBlue extends Entity {

    /** 吸引半径（同步到客户端，仅用于粒子尺度）。 */
    private static final DataParameter<Float> RADIUS =
            EntityDataManager.createKey(EntityBlue.class, DataSerializers.FLOAT);
    /** 实体边长（同步到客户端，用于粒子尺度与碰撞箱）。 */
    private static final DataParameter<Float> BODY_SIZE =
            EntityDataManager.createKey(EntityBlue.class, DataSerializers.FLOAT);

    private static final float DEFAULT_SIZE = 0.8f;

    /**
     * 所有球（苍/赫/虚式茈/无限制茈）的边长与作用半径的硬上限。
     *
     * <p>边长决定碰撞箱，半径决定力的查询范围；任意一个变成几百格，
     * 每 tick 的实体查询/方块检测都会把 TPS 拖垮。
     */
    public static final float MAX_BODY_SIZE = 64.0f;

    /** 湮灭模式下，球体覆盖的方块格数不超过该值时每 tick 全扫；更大的球跟完全遍历同节奏。 */
    private static final int ANNIHILATE_EVERY_TICK_CELLS = 4096;

    /** 地面滑动摩擦：原版 travel 是 {@code 0.6 * 0.91}。 */
    private static final double GROUND_FRICTION = 0.546;
    /** 空气阻力。 */
    private static final double AIR_DRAG = 0.98;
    /** 每 tick 重力加速度。 */
    private static final double GRAVITY = 0.08;

    /** 发射者 UUID；为空表示找不到来源（例如世界重载后玩家已离线）。 */
    private UUID ownerId;
    private int level;

    /** 自生成起经过的 tick 数。不用 {@code ticksExisted}，避免和其它逻辑互相影响。 */
    private int lifeTicks;
    /** 距离下一次重合伤害还差几个 tick。 */
    private int hitTimer;
    /** 距离下一次接触方块爆炸还差几个 tick（爆炸固定 2 tick 一次）。 */
    private int explodeTimer;
    /** 距离下一次「完全遍历球体体积」还差几个 tick。 */
    private int bodyScanTimer;
    /** 上一次完全遍历时的球心；苍 8 格/秒，光靠定时会整个跳过路径，所以位移够了也补扫一次。 */
    private double lastBodyScanX;
    private double lastBodyScanY;
    private double lastBodyScanZ;
    private boolean bodyScanPositionValid;
    /** 这颗球对每个方块引爆过几次；达到 {@code [explosion] maxPerBlock} 后不再对它引爆。 */
    private LongIntMap explosionCounts;

    private double targetX;
    private double targetY;
    private double targetZ;

    /** 每 tick 的飞行位移（格）。 */
    private double flyStep;
    /** 每 tick 的吸引位移（格）。 */
    private double pullStep;

    private double damageRatio;
    /** 伤害取值的时刻：1 = 释放瞬间的工具攻击力快照（默认），2 = 每次命中现取。 */
    private int damageTiming = 1;
    /** 释放瞬间发射者的近战攻击力：默认就用它，发射者离线时也用它。 */
    private float fallbackAttackDamage;

    private int hitInterval = 5;
    private int durationTicks = 100;

    private boolean pullCaster;
    private boolean pullOtherPlayers;
    private double casterRatio;

    private boolean arrived;

    /** 上一个 tick 开始时（移动前）的球心位置：茈用来把卷住的实体一起搬走。 */
    protected double lastCenterX;
    protected double lastCenterY;
    protected double lastCenterZ;

    public EntityBlue(World worldIn) {
        super(worldIn);
        this.noClip = true;
        this.setSize(DEFAULT_SIZE, DEFAULT_SIZE);
    }

    /**
     * 服务端释放用构造。
     *
     * <p>注意这里传的是**球心**坐标：{@link Entity#setPosition} 的 Y 是包围盒底部，
     * 所以内部会自己减掉半个边长，让球心正好落在给定点上。
     *
     * @param spawnX 生成点球心（视线末端）
     * @param targetX 停留点球心（玩家正前方 stopDistance 格）
     */
    public EntityBlue(World worldIn, EntityPlayer owner, int level, BlueSettings settings,
                      double spawnX, double spawnY, double spawnZ,
                      double targetX, double targetY, double targetZ,
                      float fallbackAttackDamage) {
        this(worldIn);
        this.ownerId = owner == null ? null : owner.getUniqueID();
        this.level = level;
        this.flyStep = Math.max(0.0, settings.flySpeed) / 20.0;
        this.pullStep = Math.max(0.0, settings.pullSpeed) / 20.0;
        this.damageRatio = settings.damageRatio;
        this.damageTiming = settings.damageTiming;
        this.fallbackAttackDamage = fallbackAttackDamage;
        this.hitInterval = Math.max(1, settings.hitInterval);
        this.durationTicks = Math.max(1, settings.durationTicks);
        this.pullCaster = settings.pullCaster;
        this.pullOtherPlayers = settings.pullOtherPlayers;
        this.casterRatio = settings.casterRatio;
        this.targetX = targetX;
        this.targetY = targetY;
        this.targetZ = targetZ;

        // 边长与半径都封顶：这两个值直接决定 AABB，谁都能从配置/公式里调出天文数字，
        // 而碰撞箱一大，实体查询、方块检测、渲染全都要跟着爆炸。
        float bodySize = (float) Math.max(0.01, Math.min(MAX_BODY_SIZE, settings.size));
        this.setSize(bodySize, bodySize);
        this.dataManager.set(BODY_SIZE, bodySize);
        this.dataManager.set(RADIUS, (float) Math.max(0.0, Math.min(MAX_BODY_SIZE, settings.radius)));

        this.setCenter(spawnX, spawnY, spawnZ);
        this.motionX = 0.0;
        this.motionY = 0.0;
        this.motionZ = 0.0;
    }

    @Override
    protected void entityInit() {
        this.dataManager.register(BODY_SIZE, DEFAULT_SIZE);
        this.dataManager.register(RADIUS, 0.0f);
    }

    // ------------------------------------------------------------------
    // 每 tick
    // ------------------------------------------------------------------

    @Override
    public void onUpdate() {
        // 移动前记下球心，供茈算「这一 tick 走了多远」。
        this.lastCenterX = this.posX;
        this.lastCenterY = this.centerY();
        this.lastCenterZ = this.posZ;
        super.onUpdate();

        if (this.world.isRemote) {
            return;
        }

        ++this.lifeTicks;
        if (this.lifeTicks > this.durationTicks) {
            this.setDead();
            return;
        }

        this.stepTowardsTarget();
        // 吸引与重合伤害不在这里做：AI 会把自己本 tick 的移动算完再覆盖回去，
        // 统一放到服务端 tick 结束时执行（见 BlueHandler#onServerTick），才咬得住。
    }

    /**
     * 重合伤害。由 {@link BlueHandler} 在每个服务端 tick 结束时调用。
     *
     * <p>吸引不在这里做：多个苍要先把力合在一起（同向叠加、异向撕扯），
     * 统一在 {@link BlueHandler#onServerTick} 里聚合后一次性施加。
     */
    public void tickOverlapDamage() {
        if (this.isDead) {
            return;
        }
        if (this.annihilateOnBlock()) {
            // 湮灭优先于爆炸：这颗球不再执行接触爆炸/遍历爆炸，改成直接删除球体里的方块。
            this.tickAnnihilate();
        } else if (this.explodeOnBlock()) {
            // 接触方块时的爆炸：固定 2 tick 一次，爆心就是碰到的那个方块中心，每次都是完整威力。
            if (++this.explodeTimer >= 2) {
                this.explodeTimer = 0;
                BlockPos hit = this.findTouchingBlock();
                if (hit != null) {
                    float power = this.nominalDamage();
                    if (power > 0.0f) {
                        this.markExplosion(hit.getX(), hit.getY(), hit.getZ());
                        this.explodeAt(hit.getX() + 0.5, hit.getY() + 0.5, hit.getZ() + 0.5, power);
                    }
                }
            }
            // 定时 + 位移补扫：球体里的方块（包括被整个吞住、表面碰不到的那些）挨个引爆，
            // 和边缘触碰的爆炸完全一样——完整威力、在该方块中心。
            // 光靠定时不行：苍的飞行速度是 level×8 格/秒，1 秒能跨过 8 格，整个路径只会被采到一两个点，
            // 所以球心移动超过半个边长时也补扫一次，保证路径上的每一段都被覆盖。
            if (this.bodyScanDue()) {
                this.explodeBodyBlocks();
            }
        }
        if (++this.hitTimer >= this.hitInterval) {
            this.hitTimer = 0;
            this.damageOverlapping();
        }
    }

    /** 是否处于湮灭模式（子类按词条覆盖）。和 {@link #explodeOnBlock()} 是两个独立开关。 */
    protected boolean annihilateOnBlock() {
        return false;
    }

    /** 湮灭模式每个 tick 的运行节奏：小球每 tick 全扫，大球跟完全遍历同节奏。 */
    protected void tickAnnihilate() {
        boolean due = this.bodyScanDue();
        if (due || this.bodyCellCount() <= ANNIHILATE_EVERY_TICK_CELLS) {
            this.annihilateBodyBlocks();
        }
    }

    /**
     * 湮灭：直接删掉球体碰撞箱里的方块。
     *
     * <p>无掉落、无视爆炸抗性和硬度（基岩/屏障也会被删）；流体（水/岩浆）不删。
     * 优先于爆炸：开启湮灭后这颗球不再对任何方块引爆。
     */
    protected void annihilateBodyBlocks() {
        if (this.world.isRemote) {
            return;
        }
        AxisAlignedBB box = this.getEntityBoundingBox();
        int minX = (int) Math.floor(box.minX);
        int maxX = (int) Math.floor(box.maxX);
        int minY = (int) Math.floor(box.minY);
        int maxY = (int) Math.floor(box.maxY);
        int minZ = (int) Math.floor(box.minZ);
        int maxZ = (int) Math.floor(box.maxZ);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pos.setPos(x, y, z);
                    IBlockState state = this.world.getBlockState(pos);
                    if (state.getBlock().isAir(state, this.world, pos)) {
                        continue;
                    }
                    if (state.getMaterial().isLiquid()) {
                        continue;
                    }
                    this.world.setBlockToAir(pos);
                }
            }
        }
    }

    /** 球体碰撞箱覆盖的方块格数（用来决定湮灭是全扫还是跟完全遍历节奏）。 */
    private int bodyCellCount() {
        AxisAlignedBB box = this.getEntityBoundingBox();
        long dx = (long) Math.floor(box.maxX) - (long) Math.floor(box.minX) + 1L;
        long dy = (long) Math.floor(box.maxY) - (long) Math.floor(box.minY) + 1L;
        long dz = (long) Math.floor(box.maxZ) - (long) Math.floor(box.minZ) + 1L;
        long cells = dx * dy * dz;
        return cells > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) cells;
    }

    /**
     * 按「定时 + 位移」判断这次要不要做一次完全遍历（会更新计时与上次位置）。
     */
    private boolean bodyScanDue() {
        ++this.bodyScanTimer;
        double centerX = this.posX;
        double centerY = this.centerY();
        double centerZ = this.posZ;
        boolean due = this.bodyScanTimer >= Math.max(1, FoxConfig.explosionBodyScanIntervalTicks)
                || !this.bodyScanPositionValid
                || this.movedPastBodyScanStep(centerX, centerY, centerZ);
        if (due) {
            this.bodyScanTimer = 0;
            this.lastBodyScanX = centerX;
            this.lastBodyScanY = centerY;
            this.lastBodyScanZ = centerZ;
            this.bodyScanPositionValid = true;
        }
        return due;
    }

    /**
     * 完全遍历球体碰撞箱，在里面的方块中心各引爆一次完整爆炸（和 {@link #findTouchingBlock()}
     * 触发的边缘爆炸完全一样：同样的威力、同样的爆心规则）。
     *
     * <p>爆炸会把周围的方块一起炸掉，所以扫描继续往下走时，上一颗爆炸清掉的位置已经是空气、
     * 不会重复引爆；这里不设次数上限。
     *
     * <p>方块判定和边缘接触一致：非空气、实心（{@code isNormalCube}）、硬度 ≥ 0；
     * 流体（水/岩浆）不算，不触发。
     */
    protected void explodeBodyBlocks() {
        float power = this.nominalDamage();
        if (!(power > 0.0f)) {
            return;
        }
        AxisAlignedBB box = this.getEntityBoundingBox();
        int minX = (int) Math.floor(box.minX);
        int maxX = (int) Math.floor(box.maxX);
        int minY = (int) Math.floor(box.minY);
        int maxY = (int) Math.floor(box.maxY);
        int minZ = (int) Math.floor(box.minZ);
        int maxZ = (int) Math.floor(box.maxZ);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pos.setPos(x, y, z);
                    IBlockState state = this.world.getBlockState(pos);
                    // 排除空气和流体（水/岩浆）。
                    if (state.getBlock().isAir(state, this.world, pos)
                            || state.getMaterial().isLiquid()
                            || !state.isNormalCube()) {
                        continue;
                    }
                    if (state.getBlockHardness(this.world, pos) < 0.0f) {
                        continue;
                    }
                    // 同一个方块爆够次数就不再对它引爆（接触爆炸也走同一张计数表）。
                    if (this.isExplosionCapped(x, y, z)) {
                        continue;
                    }
                    this.markExplosion(x, y, z);
                    this.explodeAt(x + 0.5, y + 0.5, z + 0.5, power);
                }
            }
        }
    }

    /** 这颗球对这个方块的引爆次数是否已达上限（{@code [explosion] maxPerBlock}，0 = 不限）。 */
    private boolean isExplosionCapped(int x, int y, int z) {
        int max = FoxConfig.explosionMaxPerBlock;
        if (max <= 0 || this.explosionCounts == null) {
            return false;
        }
        return this.explosionCounts.get(LongIntMap.encode(x, y, z)) >= max;
    }

    /** 记一次“对这个世界坐标引爆”。 */
    private void markExplosion(int x, int y, int z) {
        if (FoxConfig.explosionMaxPerBlock <= 0) {
            return;
        }
        if (this.explosionCounts == null) {
            this.explosionCounts = new LongIntMap(256);
        }
        this.explosionCounts.incrementAndGet(LongIntMap.encode(x, y, z));
    }

    /** 球心相对上一次完全遍历是否已经走够半个边长（不足 0.5 格按 0.5 格算）。 */
    private boolean movedPastBodyScanStep(double centerX, double centerY, double centerZ) {
        double step = Math.max(0.5, this.getBodySize() * 0.5);
        double dx = centerX - this.lastBodyScanX;
        double dy = centerY - this.lastBodyScanY;
        double dz = centerZ - this.lastBodyScanZ;
        return dx * dx + dy * dy + dz * dz >= step * step;
    }

    /** 当前词条是否开启「接触方块爆炸」（子类按词条覆盖）。 */
    protected boolean explodeOnBlock() {
        return FoxConfig.blueExplodeOnBlock;
    }

    /** 直接（重合/卷入）伤害是否也打「掉落物之类」的实体（子类按词条覆盖）。 */
    protected boolean directHitsEntities() {
        return FoxConfig.blueDirectHitsEntities;
    }

    /** 撕扯伤害是否也打「掉落物之类」的实体（子类按词条覆盖）。 */
    protected boolean tearHitsEntities() {
        return FoxConfig.blueTearHitsEntities;
    }

    /**
     * 直接伤害能不能作用于该实体。
     *
     * <p>生物、以及末影水晶/船/矿车/挂饰这些本来就有受伤判定的非生物总是可以；
     * 掉落物、经验球、箭矢这类要看 {@link #directHitsEntities()} 开关。
     */
    protected boolean canDirectlyDamage(Entity entity) {
        return isDamageable(entity) || this.directHitsEntities();
    }

    /** 这一次结算的伤害数值（就是面板伤害，爆炸威力也用它）。 */
    protected float nominalDamage() {
        EntityPlayer owner = this.getOwner();
        float baseDamage = this.damageTiming == 2 && owner != null
                ? BlueHandler.getAttackDamage(owner)
                : this.fallbackAttackDamage;
        return (float) (baseDamage * this.damageRatio);
    }

    /**
     * 找球碰到的第一个「可爆炸」方块，找不到返回 null。
     *
     * <p>只扫碰撞箱的**六个外表面**（每个面都是一层方块）：球接触方块只可能发生在表面上，
     * 成本是 O(6 × 边长²)，还能一命中就返回。整个体积遍历是 O(边长³)，
     * 64 格的球就是 27 万次查询/tick，光是空气里飘着就会拖垮 TPS。
     *
     * <p>「可爆炸」= 实心、非空气、硬度 ≥ 0（基岩、屏障这类硬度 &lt; 0 的不算）。
     */
    protected BlockPos findTouchingBlock() {
        AxisAlignedBB box = this.getEntityBoundingBox();
        int minX = (int) Math.floor(box.minX);
        int maxX = (int) Math.floor(box.maxX);
        int minY = (int) Math.floor(box.minY);
        int maxY = (int) Math.floor(box.maxY);
        int minZ = (int) Math.floor(box.minZ);
        int maxZ = (int) Math.floor(box.maxZ);
        // 先看上下两面（最常见的“贴地/顶头”）
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos hit = hitBlock(x, minY, z);
                if (hit != null) {
                    return hit;
                }
                hit = hitBlock(x, maxY, z);
                if (hit != null) {
                    return hit;
                }
            }
        }
        // 四个侧面
        for (int y = minY + 1; y < maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos hit = hitBlock(minX, y, z);
                if (hit != null) {
                    return hit;
                }
                hit = hitBlock(maxX, y, z);
                if (hit != null) {
                    return hit;
                }
            }
            for (int x = minX + 1; x < maxX; x++) {
                BlockPos hit = hitBlock(x, y, minZ);
                if (hit != null) {
                    return hit;
                }
                hit = hitBlock(x, y, maxZ);
                if (hit != null) {
                    return hit;
                }
            }
        }
        // 内部网格采样：补上“整块被球吞在里面、不和表面相交”的情况。
        // 步长按尺寸自适应，最多 8×8×8 个点，成本与球大小无关。
        int spanX = Math.max(1, maxX - minX);
        int spanY = Math.max(1, maxY - minY);
        int spanZ = Math.max(1, maxZ - minZ);
        int step = Math.max(1, (int) Math.ceil(Math.max(spanX, Math.max(spanY, spanZ)) / 8.0));
        for (int x = minX + step; x < maxX; x += step) {
            for (int y = minY + step; y < maxY; y += step) {
                for (int z = minZ + step; z < maxZ; z += step) {
                    BlockPos hit = hitBlock(x, y, z);
                    if (hit != null) {
                        return hit;
                    }
                }
            }
        }
        return null;
    }

    /** 该位置是可爆炸方块就返回它，否则 null。 */
    private BlockPos hitBlock(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        IBlockState state = this.world.getBlockState(pos);
        if (state.getBlock().isAir(state, this.world, pos) || !state.isNormalCube()) {
            return null;
        }
        // 硬度 < 0：基岩这类不可破坏方块，不触发爆炸。
        if (state.getBlockHardness(this.world, pos) < 0.0f) {
            return null;
        }
        // 已经爆够次数：跳过，继续找别的方块。
        return this.isExplosionCapped(x, y, z) ? null : pos;
    }

    /**
     * 真爆炸（和 TNT 同一套：会被防爆、爆炸保护、其它模组的爆炸拦截拦下）。
     *
     * <p>威力 = 该球这一次的伤害数值，但实际爆炸尺寸 = {@code sqrt(威力) × radiusScale}，
     * 所以坑不会随伤害线性膨胀。发射者在实体查询里被直接排除，不需要“先炸再还原”。
     */
    protected void explodeAt(double x, double y, double z, float power) {
        com.fox.explosion.FastExplosion.explode(this.world, this.getOwner(), x, y, z, power);
    }

    /**
     * 茈用：把碰撞箱与球相交的实体整体搬走（相对静止、跟着球走、可穿墙），
     * 再缓慢吸向球心，并给其中的活体每 tick 结算一次绝对伤害。
     *
     * <p>发射者完全不参与（既不搬也不打）。
     * 速度每 tick 清零，否则实体自己的动量/重力会把它甩出去。
     *
     * @param dx 球这一 tick 的位移
     */
    protected void carryOverlapping(double dx, double dy, double dz) {
        AxisAlignedBB self = this.getEntityBoundingBox().grow(0.05);
        List<Entity> others = this.world.getEntitiesWithinAABB(Entity.class, self);
        EntityPlayer owner = this.getOwner();
        double centerY = this.centerY();
        for (Entity entity : others) {
            if (entity == this || entity.isDead || entity instanceof EntityBlue) {
                continue;
            }
            if (owner != null && entity == owner) {
                continue; // 虚式茈不伤发射者、也不搬发射者
            }
            Entity hitbox = hitboxOf(entity, this.posX, centerY, this.posZ);
            if (!intersects(hitbox.getEntityBoundingBox(), self)) {
                continue;
            }
            // 1) 相对静止：跟着球平移（setPosition 不走碰撞，所以能一起穿墙）。
            double x = entity.posX + dx;
            double y = entity.posY + dy;
            double z = entity.posZ + dz;
            // 2) 再以较慢的速度吸向球心：速度 = 球每 tick 位移的一半。
            double ex = this.posX - x;
            double ey = centerY - (y + entity.height * 0.5);
            double ez = this.posZ - z;
            double distance = Math.sqrt(ex * ex + ey * ey + ez * ez);
            if (distance > 1.0E-3) {
                double step = Math.min(this.flyStep * 0.5, distance);
                x += ex / distance * step;
                y += ey / distance * step;
                z += ez / distance * step;
            }
            entity.setPosition(x, y, z);
            entity.motionX = 0.0;
            entity.motionY = 0.0;
            entity.motionZ = 0.0;
            entity.fallDistance = 0.0f;
            entity.velocityChanged = true;
            if (entity instanceof EntityPlayerMP) {
                EntityPlayerMP player = (EntityPlayerMP) entity;
                // 玩家位置是客户端权威的，必须服务端强制下发位置才拉得动。
                player.connection.setPlayerLocation(
                        entity.posX, entity.posY, entity.posZ, player.rotationYaw, player.rotationPitch);
                player.connection.sendPacket(new SPacketEntityVelocity(entity.getEntityId(), 0.0, 0.0, 0.0));
            }
            if (canDirectlyDamage(entity)) {
                damageAbsolute(entity);
            }
        }
    }

    /** 球每 tick 的飞行位移（格）。 */
    public double getFlyStep() {
        return this.flyStep;
    }

    /**
     * 虚式茈合并用：以 {@code other} 为准，改朝它的终点飞，并把球心朝它挪 {@code step} 格。
     *
     * <p>目的是让两颗球的碰撞箱逐渐完全重合（而不是把其中一颗删掉）。
     */
    public void convergeTo(EntityBlue other, double step) {
        this.targetX = other.targetX;
        this.targetY = other.targetY;
        this.targetZ = other.targetZ;
        this.arrived = false;
        double otherCenterY = other.posY + other.height * 0.5;
        double thisCenterY = this.posY + this.height * 0.5;
        double dx = other.posX - this.posX;
        double dy = otherCenterY - thisCenterY;
        double dz = other.posZ - this.posZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= 1.0E-4) {
            return;
        }
        double move = Math.min(step, distance);
        this.setCenter(
                this.posX + dx / distance * move,
                thisCenterY + dy / distance * move,
                this.posZ + dz / distance * move);
    }

    /** 发射者 UUID（可能为 null）。 */
    public UUID getOwnerId() {
        return this.ownerId;
    }

    /** 绝对伤害，指定伤害数值和伤害归属（不做「不伤自己」判断，由调用方决定）。 */
    protected void damageAbsoluteRaw(Entity victim, float damage, EntityPlayer sourceOwner) {
        if (damage <= 0.0f) {
            return;
        }
        if (victim instanceof EntityPlayer && ((EntityPlayer) victim).isSpectator()) {
            return;
        }
        BlueDamageSource source = new BlueDamageSource(this, sourceOwner, false);
        source.setDamageBypassesArmor();
        source.setDamageIsAbsolute();
        Entity hitbox = hitboxOf(victim, this.posX, this.centerY(), this.posZ);
        if (victim instanceof EntityLivingBase) {
            EntityLivingBase living = (EntityLivingBase) victim;
            int hurtResistant = living.hurtResistantTime;
            living.hurtResistantTime = 0;
            try {
                damageWithoutKnockback(hitbox, living, source, damage);
            } finally {
                living.hurtResistantTime = hurtResistant;
            }
        } else {
            damageWithoutKnockback(hitbox, victim, source, damage);
        }
    }

    /** 绝对伤害：跳护甲 + 保护附魔 + 抗性 + 吸收，不击退、不占无敌帧。 */
    protected void damageAbsolute(Entity victim) {
        float damage = this.nominalDamage();
        if (damage <= 0.0f) {
            return;
        }
        EntityPlayer owner = this.getOwner();
        if (owner != null && victim == owner) {
            return; // 不伤自己
        }
        damageAbsoluteRaw(victim, damage, owner);
    }

    /** 单个实体本 tick 受到的所有球的合力（苍的吸引与赫的排斥分两路记）。 */
    public static final class PullAccumulator {
        /** 苍的合力（格/tick）。 */
        public double sumX;
        public double sumY;
        public double sumZ;
        /** 各苍球力度之和（格/tick），用于算「异向力」。 */
        public double total;
        public int orbs;
        public int maxLevel;
        /** 等级最高的那颗苍，用来当伤害来源。 */
        public EntityBlue source;

        /** 赫的合力（格/tick），方向已经反过来（向外）。 */
        public double redSumX;
        public double redSumY;
        public double redSumZ;
        /** 各赫球排斥力之和（格/tick）。 */
        public double redTotal;
        public int redOrbs;
        public int redMaxLevel;
        /** 等级最高的那颗赫，用来当伤害来源。 */
        public EntityBlue sourceRed;

        /** 本 tick 作用在目标上的每一股力（撕扯按向量/角度算，不能只留合力）。 */
        public final List<Force> forces = new ArrayList<>();

        void add(EntityBlue orb, double dx, double dy, double dz, double step, double nominal) {
            this.sumX += dx;
            this.sumY += dy;
            this.sumZ += dz;
            this.total += step;
            this.orbs++;
            if (orb.level >= this.maxLevel) {
                this.maxLevel = orb.level;
                this.source = orb;
            }
            addForce(dx, dy, dz, step, nominal, false);
        }

        void addRed(EntityBlue orb, double dx, double dy, double dz, double step, double nominal) {
            this.redSumX += dx;
            this.redSumY += dy;
            this.redSumZ += dz;
            this.redTotal += step;
            this.redOrbs++;
            if (orb.level >= this.redMaxLevel) {
                this.redMaxLevel = orb.level;
                this.sourceRed = orb;
            }
            addForce(dx, dy, dz, step, nominal, true);
        }

        /**
         * {@code dx/dy/dz} 是「方向 × step」，这里拆回单位方向和撕扯力度（格/秒）。
         *
         * <p>力度用 {@code nominal}（名义值）而不是被距离截断的 {@code step}：
         * 目标贴着球心时 step 会很小，但力本身并不该因此衰减。
         */
        private void addForce(double dx, double dy, double dz, double step, double nominal, boolean red) {
            if (step <= 0.0 || nominal <= 0.0) {
                return;
            }
            double mag = nominal * 20.0;
            if (red) {
                // 赫的位移只有苍的 1/8，但撕扯力度和苍同量级（8/等级）。
                mag *= 8.0;
            }
            this.forces.add(new Force(dx / step, dy / step, dz / step, mag, red));
        }
    }

    /** 一股撕扯用的力：单位方向 + 力度（格/秒）。 */
    public static final class Force {
        final double dx;
        final double dy;
        final double dz;
        /** 撕扯力度（格/秒）：苍 = 吸引速度，赫 = 排斥速度 × 8。 */
        final double tearMag;
        final boolean red;

        Force(double dx, double dy, double dz, double tearMag, boolean red) {
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.tearMag = tearMag;
            this.red = red;
        }
    }

    /**
     * 把一个球对周围实体的拉力累加进 {@code acc}（不直接改实体）。
     *
     * <p>目标是「尽可能所有实体」：生物、其他玩家、掉落物、箭矢（插地上的也算）。
     * 只跳过：苍球自身、挂在方块上的实体（画 / 物品展示框，硬拽会掉落）、旁观者。
     */
    public void collectPulls(Map<Entity, PullAccumulator> acc) {
        if (this.isDead) {
            return;
        }
        double radius = this.getRadius();
        if (radius <= 0.0 || this.pullStep <= 0.0) {
            return;
        }
        AxisAlignedBB area = new AxisAlignedBB(
                this.posX - radius, this.posY - radius, this.posZ - radius,
                this.posX + radius, this.posY + radius, this.posZ + radius);
        List<Entity> targets = this.world.getEntitiesWithinAABB(Entity.class, area);
        if (targets.isEmpty()) {
            return;
        }

        double centerY = this.centerY();
        for (Entity target : targets) {
            if (target == null || target == this || target.isDead) {
                continue;
            }
            if (target instanceof EntityBlue) {
                continue; // 球与球之间互不吸引，避免互相拉扯
            }
            if (target instanceof EntityHanging) {
                continue; // 画、物品展示框：移动会直接掉下来
            }
            double ratio = this.pullRatio(target);
            if (ratio <= 0.0) {
                continue;
            }
            double sign = this.forceSign();
            double dx = (this.posX - target.posX) * sign;
            double dy = (centerY - (target.posY + target.height * 0.5)) * sign;
            double dz = (this.posZ - target.posZ) * sign;
            double distanceSq = dx * dx + dy * dy + dz * dz;
            if (distanceSq < 0.01) {
                continue;
            }
            double distance = Math.sqrt(distanceSq);
            // nominal = 名义力度（格/秒）；step 会被距离截断，只用于位移，避免冲过球心。
            // 撕扯必须用 nominal：目标贴在球心附近时 step 会被截到很小，
            // 撕扯就会莫名其妙掉到 1 点出头（实测把目标放在球心附近时出现过）。
            double nominal = this.pullStep * ratio;
            double step = Math.min(nominal, distance);
            PullAccumulator acc1 = acc.get(target);
            if (acc1 == null) {
                acc1 = new PullAccumulator();
                acc.put(target, acc1);
            }
            if (this.isRepel()) {
                acc1.addRed(this, dx / distance * step, dy / distance * step, dz / distance * step,
                        step, nominal);
            } else {
                acc1.add(this, dx / distance * step, dy / distance * step, dz / distance * step,
                        step, nominal);
            }
        }
    }

    /**
     * 把一个实体的合力施加到它身上，并按「异向力」结算撕扯伤害。
     *
     * <p>同向的多个苍：合力叠加，拉得更狠；
     * 异向的多个苍：合力互相抵消，但两边力度之和减掉净合力就是「异向力」，按它造成撕扯伤害。
     */
    /** 撕扯的动量系数（苍）：垂直于对抗轴 / 逆着合力（增伤）/ 顺着合力（减伤）。 */
    private static final double VEL_PERP = 1.0;
    private static final double VEL_AGAINST = 0.5;
    private static final double VEL_WITH = 0.5;
    /** 赫的增伤系数 = 苍的 2 倍，减伤系数 = 苍的 1/2。 */
    private static final double RED_UP_SCALE = 2.0;
    private static final double RED_DOWN_SCALE = 0.5;

    public static void applyPull(Entity target, PullAccumulator p) {
        if (target.isDead) {
            return;
        }
        // 目标当前速度（格/秒）。必须在改 motion 之前取——那才是外部动量。
        double vx = target.motionX * 20.0;
        double vy = target.motionY * 20.0;
        double vz = target.motionZ * 20.0;

        // 赫和苍对着拉时，赫的位移力度按 8 倍算，才顶得住苍的吸引。
        double redScale = redOpposesBlue(p) ? 8.0 : 1.0;
        double netX = p.sumX + p.redSumX * redScale;
        double netY = p.sumY + p.redSumY * redScale;
        double netZ = p.sumZ + p.redSumZ * redScale;
        double netMag = Math.sqrt(netX * netX + netY * netY + netZ * netZ);

        // ---- 位移 ----
        if (netMag > 1.0E-4) {
            double nx = netX / netMag;
            double ny = netY / netMag;
            double nz = netZ / netMag;
            if (target instanceof EntityArrow && isNearlyStill(target)) {
                // 插在地上的箭 onUpdate 直接 return，不会用 motion，只能我们挪
                target.move(MoverType.SELF, netX, netY, netZ);
            } else {
                // 顺着力跑的目标吃满力度（先把它跑掉的那部分也追回来），
                // 逆着力的不额外加速，免得在球心附近来回冲过头。
                double along = target.motionX * nx + target.motionY * ny + target.motionZ * nz;
                double desired = netMag;
                if (along < 0.0) {
                    desired -= along;
                }
                // 上限：被击飞之类的情况下别把实体甩出去
                desired = Math.min(desired, netMag * 2.0);

                // 摩擦补偿：实体自己的 travel 会先把 motion 乘一次摩擦再走。
                // 这里除回去，落地后的实际位移才等于 desired —— 也就是"无视摩擦"。
                double friction = (target instanceof EntityLivingBase && target.onGround)
                        ? GROUND_FRICTION : AIR_DRAG;
                double vxOut = nx * desired / friction;
                double vyOut = ny * desired / friction;
                double vzOut = nz * desired / friction;
                // 竖直方向还要抵消重力，否则抬不起地上的东西
                if (vyOut > 0.0) {
                    vyOut += GRAVITY;
                }
                target.motionX = vxOut;
                target.motionY = vyOut;
                target.motionZ = vzOut;
                target.velocityChanged = true;
                if (target instanceof EntityPlayerMP) {
                    // 追踪器不会给玩家自己发自己的速度，必须单独发一份。
                    ((EntityPlayerMP) target).connection.sendPacket(
                            new SPacketEntityVelocity(target.getEntityId(), vxOut, vyOut, vzOut));
                }
            }
            target.fallDistance = 0.0f;
        }

        // ---- 撕扯 ----
        double blueForce = 0.0;
        double redForce = 0.0;
        for (Force f : p.forces) {
            if (f.red) {
                redForce += f.tearMag;
            } else {
                blueForce += f.tearMag;
            }
        }
        if (redForce > 0.01) {
            // 有赫在场就走赫的规则：排斥即撕，多股力按角度差分。
            applyRedTear(target, p, blueForce, redForce, vx, vy, vz);
        } else if (blueForce > 0.01) {
            applyBlueTear(target, p, blueForce, vx, vy, vz);
        }
    }

    /** 是否有「赫与苍方向相反」的一对力（决定赫的位移力度要不要 ×8）。 */
    private static boolean redOpposesBlue(PullAccumulator p) {
        for (Force blue : p.forces) {
            if (blue.red) {
                continue;
            }
            for (Force red : p.forces) {
                if (!red.red) {
                    continue;
                }
                if (blue.dx * red.dx + blue.dy * red.dy + blue.dz * red.dz < 0.0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 对抗轴：合力方向；合力为 0 时取力度最大的那股力。 */
    private static double[] axis(PullAccumulator p) {
        double x = p.sumX + p.redSumX;
        double y = p.sumY + p.redSumY;
        double z = p.sumZ + p.redSumZ;
        double mag = Math.sqrt(x * x + y * y + z * z);
        if (mag > 1.0E-6) {
            return new double[] {x / mag, y / mag, z / mag};
        }
        Force best = null;
        for (Force f : p.forces) {
            if (best == null || f.tearMag > best.tearMag) {
                best = f;
            }
        }
        return best == null ? new double[] {0.0, 0.0, 0.0} : new double[] {best.dx, best.dy, best.dz};
    }

    /** 速度沿对抗轴的分量：正 = 顺着力，负 = 逆着力（逃逸）。 */
    private static double velocityAlong(double[] axis, double vx, double vy, double vz) {
        return vx * axis[0] + vy * axis[1] + vz * axis[2];
    }

    /** 速度垂直于对抗轴的分量（拧着走的那部分）。 */
    private static double velocityPerp(double vx, double vy, double vz, double along) {
        double sq = vx * vx + vy * vy + vz * vz - along * along;
        return sq <= 0.0 ? 0.0 : Math.sqrt(sq);
    }

    /** 撕扯的动量项（苍）：垂直 + 逆向增伤，顺向减伤。 */
    private static double velocityTerm(double vx, double vy, double vz, PullAccumulator p,
                                       double perpScale, double againstScale, double withScale) {
        double[] axis = axis(p);
        double along = velocityAlong(axis, vx, vy, vz);
        double perp = velocityPerp(vx, vy, vz, along);
        double against = Math.max(0.0, -along);
        double with = Math.max(0.0, along);
        return perpScale * perp + againstScale * against - withScale * with;
    }

    /** 苍的撕扯：只有异向抵消才撕，(Σ力度 − 净力度) × 0.5，再加速度项。 */
    private static void applyBlueTear(Entity target, PullAccumulator p, double totalForce,
                                      double vx, double vy, double vz) {
        EntityBlue source = p.source;
        EntityPlayer owner = source == null ? null : source.getOwner();
        if (owner != null && target == owner) {
            return; // 不撕自己
        }
        double netMag = Math.sqrt(p.sumX * p.sumX + p.sumY * p.sumY + p.sumZ * p.sumZ) * 20.0;
        double opposeForce = Math.max(0.0, totalForce - netMag);
        double base = opposeForce > 0.01
                ? BlueHandler.tearDamage(owner, p, opposeForce, netMag, totalForce)
                : 0.0;
        double damage = base
                + velocityTerm(vx, vy, vz, p, VEL_PERP, VEL_AGAINST, VEL_WITH);
        if (damage > 0.0) {
            dealTearDamage(target, source, owner, (float) damage);
        }
    }

    /**
     * 赫的撕扯：只要被排斥就每 tick 结算，不需要两个球对抗。
     *
     * <p>力度 = 各股赫力 + 各股苍力；多股力按夹角差分：
     * 同向到直角不额外放大，从直角开始平滑地升到 {@code tearOpposedMultiplier} 倍（默认 8）。
     * 再叠加动量项，赫的增伤是苍的 8 倍、减伤是苍的 1/8。
     */
    private static void applyRedTear(Entity target, PullAccumulator p, double blueForce, double redForce,
                                     double vx, double vy, double vz) {
        EntityBlue source = p.sourceRed;
        EntityPlayer owner = source == null ? null : source.getOwner();
        if (owner != null && target == owner) {
            return; // 不撕自己
        }
        double total = blueForce + redForce;
        double multiplier = oppositionMultiplier(p);
        double base = BlueHandler.redTearDamage(owner, p, total, blueForce, redForce, multiplier);
        double damage = base
                + velocityTerm(vx, vy, vz, p,
                        VEL_PERP * RED_UP_SCALE,
                        VEL_AGAINST * RED_UP_SCALE,
                        VEL_WITH * RED_DOWN_SCALE);
        if (damage > 0.0) {
            dealTearDamage(target, source, owner, (float) damage);
        }
    }

    /**
     * 多股力的对立程度 → 撕扯倍率。
     *
     * <p>取最「对立」的一对的夹角 θ：θ ≤ 90° 不加成；从 90° 平滑升到 180° 时的
     * {@code redTearOpposedMultiplier}（默认 8）。
     */
    private static double oppositionMultiplier(PullAccumulator p) {
        double minDot = 1.0;
        boolean any = false;
        for (int i = 0; i < p.forces.size(); i++) {
            Force a = p.forces.get(i);
            for (int j = i + 1; j < p.forces.size(); j++) {
                Force b = p.forces.get(j);
                double dot = a.dx * b.dx + a.dy * b.dy + a.dz * b.dz;
                if (!any || dot < minDot) {
                    minDot = dot;
                    any = true;
                }
            }
        }
        if (!any) {
            return 1.0;
        }
        double angle = Math.acos(Math.max(-1.0, Math.min(1.0, minDot)));
        double alpha = Math.max(0.0, Math.min(1.0,
                (angle - Math.PI / 2.0) / (Math.PI / 2.0)));
        return 1.0 + (FoxConfig.redTearOpposedMultiplier - 1.0) * alpha;
    }

    /** 几乎静止的实体（插在地上的箭等）。 */
    private static boolean isNearlyStill(Entity entity) {
        return entity.motionX * entity.motionX
                + entity.motionY * entity.motionY
                + entity.motionZ * entity.motionZ < 1.0E-6;
    }

    /**
     * 多部位实体（末影龙等）必须打「部位」：它们的本体 {@code attackEntityFrom} 直接 return false，
     * 只有 {@code MultiPartEntityPart#attackEntityFrom} 才会转发到 {@code attackEntityFromPart}。
     *
     * <p>取离苍球中心最近的部位。
     */
    private static Entity hitboxOf(Entity target, double x, double y, double z) {
        Entity[] parts = target.getParts();
        if (parts == null || parts.length == 0) {
            return target;
        }
        Entity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity part : parts) {
            if (part == null || part.isDead) {
                continue;
            }
            double dist = part.getDistanceSq(x, y, z);
            if (dist < bestDist) {
                bestDist = dist;
                best = part;
            }
        }
        return best == null ? target : best;
    }

    /**
     * 造成一次<b>不击退</b>的伤害。
     *
     * <p>原版 {@code EntityLivingBase#attackEntityFrom} 里只要 {@code getTrueSource()} 是实体，
     * 就会调用 {@code knockBack(实体, 0.4F, ...)}——把目标运动乘 0.5 再推 0.4。
     * 我们的伤害源真实来源是发射者（为了算击杀、让末影龙吃伤害、让怪仇恨玩家），
     * 所以每一跳都会顺带击退一次；连续结算时看着就像被一直推。
     *
     * <p>这里在伤害前后把运动原样还原（并标脏让客户端同步），击退就消失了。
     */
    private static boolean damageWithoutKnockback(Entity hitbox, Entity victim,
                                                  DamageSource source, float damage) {
        double mx = victim.motionX;
        double my = victim.motionY;
        double mz = victim.motionZ;
        try {
            return hitbox.attackEntityFrom(source, damage);
        } finally {
            victim.motionX = mx;
            victim.motionY = my;
            victim.motionZ = mz;
            victim.velocityChanged = true;
            if (victim instanceof EntityPlayerMP) {
                // 玩家自己收不到追踪器的速度包，单独发一份还原后的速度。
                ((EntityPlayerMP) victim).connection.sendPacket(
                        new SPacketEntityVelocity(victim.getEntityId(), mx, my, mz));
            }
        }
    }

    /**
     * 撕扯伤害：无视护甲、但**保留保护附魔**，且不占无敌帧。
     *
     * <p>原版里护甲在 {@code applyArmorCalculations} 里算（`isUnblockable` 时跳过），
     * 保护附魔在 {@code applyPotionDamageCalculations} 里算（只要不是 `isDamageAbsolute` 就会应用）。
     * 所以 {@code setDamageBypassesArmor()} 正好是「跳护甲、留保护」。
     *
     * <p>无敌帧：打完把 {@code hurtResistantTime / hurtTime / maxHurtTime} 全部还原，
     * 这样这次伤害既不会被别的伤害吃掉，也不会给别的伤害留下无敌帧或红闪。
     */
    private static void dealTearDamage(Entity victim, EntityBlue orb, EntityPlayer owner, float damage) {
        if (!(victim instanceof EntityLivingBase) && !isDamageable(victim)
                && (orb == null || !orb.tearHitsEntities())) {
            // 「掉落物之类」的实体默认不吃撕扯（否则拉扯掉落物会直接把它们打没）；
            // 对应词条的 tearHitsEntities 打开后才结算。
            return;
        }
        BlueDamageSource source = new BlueDamageSource(orb, owner, true);
        source.setDamageBypassesArmor();
        Entity hitbox = hitboxOf(victim, orb.posX, orb.centerY(), orb.posZ);
        if (victim instanceof EntityLivingBase) {
            EntityLivingBase living = (EntityLivingBase) victim;
            int hurtResistant = living.hurtResistantTime;
            int hurt = living.hurtTime;
            int maxHurt = living.maxHurtTime;
            living.hurtResistantTime = 0;
            try {
                damageWithoutKnockback(hitbox, living, source, damage);
            } finally {
                living.hurtResistantTime = hurtResistant;
                living.hurtTime = hurt;
                living.maxHurtTime = maxHurt;
            }
        } else {
            // 非生物（末影水晶、船、矿车、画……）没有无敌帧，直接打。
            damageWithoutKnockback(hitbox, victim, source, damage);
        }
    }

    /** 球心 Y（包围盒底部 + 半高）。 */
    private double centerY() {
        return this.posY + this.height * 0.5;
    }

    /** 把球心放到给定点（内部换算成 setPosition 需要的包围盒底部）。 */
    private void setCenter(double x, double y, double z) {
        this.setPosition(x, y - this.height * 0.5, z);
    }

    /** 朝停留点匀速移动；到达后停住（位置不再变化）。 */
    private void stepTowardsTarget() {
        if (this.arrived) {
            return;
        }
        if (this.flyStep <= 0.0) {
            this.arrive();
            return;
        }
        double dx = this.targetX - this.posX;
        double dy = this.targetY - this.centerY();
        double dz = this.targetZ - this.posZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= 1.0E-4 || distance <= this.flyStep) {
            this.arrive();
            return;
        }
        this.setCenter(
                this.posX + dx / distance * this.flyStep,
                this.centerY() + dy / distance * this.flyStep,
                this.posZ + dz / distance * this.flyStep);
    }

    private void arrive() {
        this.setCenter(this.targetX, this.targetY, this.targetZ);
        this.motionX = 0.0;
        this.motionY = 0.0;
        this.motionZ = 0.0;
        this.arrived = true;
    }

    /** 该实体受本次吸引的强度倍率；0 表示不拉。 */
    private double pullRatio(Entity entity) {
        if (entity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) entity;
            if (player.isSpectator()) {
                return 0.0;
            }
            if (this.isOwner(player)) {
                return this.pullCaster ? this.casterRatio : 0.0;
            }
            if (!this.pullOtherPlayers) {
                return 0.0;
            }
        }
        return 1.0;
    }

    /** 与球重合（AABB 相交）的活体每 {@code hitInterval} tick 吃一次伤害。 */
    protected void damageOverlapping() {
        if (this.damageRatio == 0.0) {
            return;
        }
        AxisAlignedBB box = this.getEntityBoundingBox().grow(0.05);
        // 多部位实体（末影龙）本体和部位的包围盒差得很远（部位甚至不在实体表里），
        // 先把范围放大再逐个用「实际要打的部位」做相交判断。
        List<Entity> targets = this.world.getEntitiesWithinAABB(Entity.class, box.grow(16.0));
        if (targets.isEmpty()) {
            return;
        }

        EntityPlayer owner = this.getOwner();
        // 默认用释放瞬间那把工具的攻击力快照：之后再换武器/丢装备，苍的伤害不会跟着掉。
        // damageTiming = 2 时才每次命中现取发射者当前的攻击力。
        float baseDamage = this.damageTiming == 2 && owner != null
                ? BlueHandler.getAttackDamage(owner)
                : this.fallbackAttackDamage;
        float damage = (float) (baseDamage * this.damageRatio);
        if (damage <= 0.0f) {
            return;
        }
        DamageSource source = owner != null
                ? new BlueDamageSource(this, owner, false)
                : DamageSource.MAGIC;

        for (Entity target : targets) {
            if (target == null || target.isDead || target instanceof EntityBlue) {
                continue;
            }
            if (!canDirectlyDamage(target)) {
                continue; // 掉落物、箭、经验球等：默认没有受伤判定，只有 directHitsEntities 打开才打
            }
            // 苍不会伤到发射者自己：站在球里只会被吸，不会掉血。
            if (owner != null && target == owner) {
                continue;
            }
            if (target instanceof EntityPlayer && ((EntityPlayer) target).isSpectator()) {
                continue;
            }
            Entity hitbox = hitboxOf(target, this.posX, this.centerY(), this.posZ);
            if (!intersects(hitbox.getEntityBoundingBox(), box)) {
                continue;
            }
            if (target instanceof EntityLivingBase) {
                EntityLivingBase living = (EntityLivingBase) target;
                int hurtTime = living.hurtResistantTime;
                // 原版无敌帧默认 10 tick，而伤害间隔可能只有 5 tick，必须清零才能吃满。
                living.hurtResistantTime = 0;
                try {
                    damageWithoutKnockback(hitbox, living, source, damage);
                } finally {
                    living.hurtResistantTime = hurtTime;
                }
            } else {
                // 末影水晶、船、矿车、画这些没有无敌帧，直接打。
                damageWithoutKnockback(hitbox, target, source, damage);
            }
        }
    }

    /**
     * 能不能被打：生物都算；非生物只认末影水晶、船、矿车、挂饰（画/物品展示框）。
     *
     * <p>掉落物 / 经验球其实有内部血量（{@code EntityItem.health} / {@code EntityXPOrb.xpOrbHealth}，
     * 打空会消失），但 {@code attackEntityFrom} 恒返回 false；箭矢则完全没有受伤判定。
     * 默认不把它们算进来，由各球体的 {@code directHitsEntities} / {@code tearHitsEntities} 开关决定。
     */
    protected static boolean isDamageable(Entity entity) {
        return entity instanceof EntityLivingBase
                || entity instanceof net.minecraft.entity.item.EntityEnderCrystal
                || entity instanceof net.minecraft.entity.item.EntityBoat
                || entity instanceof net.minecraft.entity.item.EntityMinecart
                || entity instanceof EntityHanging;
    }

    /** 两个 AABB 是否相交。 */
    private static boolean intersects(AxisAlignedBB a, AxisAlignedBB b) {
        return a.maxX > b.minX && a.minX < b.maxX
                && a.maxY > b.minY && a.minY < b.maxY
                && a.maxZ > b.minZ && a.minZ < b.maxZ;
    }

    // ------------------------------------------------------------------
    // 数据同步 / 存档
    // ------------------------------------------------------------------

    @Override
    public void notifyDataManagerChange(DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (BODY_SIZE.equals(key)) {
            float size = this.dataManager.get(BODY_SIZE);
            if (size > 0.0f) {
                this.setSize(size, size);
            }
        }
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        compound.setString("Owner", this.ownerId == null ? "" : this.ownerId.toString());
        compound.setInteger("BlueLevel", this.level);
        compound.setInteger("Life", this.lifeTicks);
        compound.setInteger("HitTimer", this.hitTimer);
        compound.setDouble("TargetX", this.targetX);
        compound.setDouble("TargetY", this.targetY);
        compound.setDouble("TargetZ", this.targetZ);
        compound.setDouble("FlyStep", this.flyStep);
        compound.setDouble("PullStep", this.pullStep);
        compound.setDouble("DamageRatio", this.damageRatio);
        compound.setInteger("DamageTiming", this.damageTiming);
        compound.setFloat("FallbackAttack", this.fallbackAttackDamage);
        compound.setInteger("HitInterval", this.hitInterval);
        compound.setInteger("Duration", this.durationTicks);
        compound.setBoolean("PullCaster", this.pullCaster);
        compound.setBoolean("PullOtherPlayers", this.pullOtherPlayers);
        compound.setDouble("CasterRatio", this.casterRatio);
        compound.setBoolean("Arrived", this.arrived);
        compound.setFloat("Radius", this.getRadius());
        compound.setFloat("BodySize", this.getBodySize());
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        String owner = compound.getString("Owner");
        this.ownerId = null;
        if (!owner.isEmpty()) {
            try {
                this.ownerId = UUID.fromString(owner);
            } catch (IllegalArgumentException ignored) {
                this.ownerId = null;
            }
        }
        this.level = compound.getInteger("BlueLevel");
        this.lifeTicks = compound.getInteger("Life");
        this.hitTimer = compound.getInteger("HitTimer");
        this.targetX = compound.getDouble("TargetX");
        this.targetY = compound.getDouble("TargetY");
        this.targetZ = compound.getDouble("TargetZ");
        this.flyStep = compound.getDouble("FlyStep");
        this.pullStep = compound.getDouble("PullStep");
        this.damageRatio = compound.getDouble("DamageRatio");
        this.damageTiming = compound.hasKey("DamageTiming") ? compound.getInteger("DamageTiming") : 1;
        this.fallbackAttackDamage = compound.getFloat("FallbackAttack");
        this.hitInterval = Math.max(1, compound.getInteger("HitInterval"));
        this.durationTicks = Math.max(1, compound.getInteger("Duration"));
        this.pullCaster = compound.getBoolean("PullCaster");
        this.pullOtherPlayers = compound.getBoolean("PullOtherPlayers");
        this.casterRatio = compound.getDouble("CasterRatio");
        this.arrived = compound.getBoolean("Arrived");

        float size = compound.getFloat("BodySize");
        if (size > 0.0f) {
            this.setSize(size, size);
            this.dataManager.set(BODY_SIZE, size);
        }
        this.dataManager.set(RADIUS, compound.getFloat("Radius"));
    }

    // ------------------------------------------------------------------
    // 只读属性
    // ------------------------------------------------------------------

    /** 吸引半径（客户端粒子尺度也用它）。 */
    public float getRadius() {
        Float value = this.dataManager.get(RADIUS);
        return value == null ? 0.0f : value;
    }

    /** 实体边长（立方体）。 */
    public float getBodySize() {
        Float value = this.dataManager.get(BODY_SIZE);
        return value == null ? DEFAULT_SIZE : value;
    }

    /** 释放瞬间存下的攻击力快照（无限制茈融合时要把两颗球的加起来）。 */
    public float getAttackSnapshot() {
        return this.fallbackAttackDamage;
    }

    /** 调整实体边长（无限制茈会随存在时间长大），同时同步给客户端。 */
    protected void resizeBody(float size) {
        float clamped = Math.max(0.01f, Math.min(MAX_BODY_SIZE, size));
        this.setSize(clamped, clamped);
        this.dataManager.set(BODY_SIZE, clamped);
    }

    /**
     * 力的方向：{@code +1} = 拉向球心（苍），{@code -1} = 推离球心（赫）。
     *
     * <p>赫只覆盖这一个方法，其余（飞行、存档、重合伤害、多部位命中）全部复用苍的实现。
     */
    protected double forceSign() {
        return 1.0;
    }

    /** true = 排斥球（赫）。 */
    public boolean isRepel() {
        return false;
    }

    public int getLevel() {
        return this.level;
    }

    public boolean isOwner(EntityPlayer player) {
        return player != null && this.ownerId != null && this.ownerId.equals(player.getUniqueID());
    }

    /** 当前发射者；离线/已死/不在同一世界时返回 null。 */
    public EntityPlayer getOwner() {
        if (this.ownerId == null || this.world == null || this.world.isRemote) {
            return null;
        }
        EntityPlayer player = this.world.getPlayerEntityByUUID(this.ownerId);
        return player != null && player.isEntityAlive() ? player : null;
    }

    /** 球心位置，粒子与位移都以它为准。 */
    public Vec3d getCenter() {
        return new Vec3d(this.posX, this.posY + this.height * 0.5, this.posZ);
    }

    // ------------------------------------------------------------------
    // 碰撞 / 渲染相关
    // ------------------------------------------------------------------

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    /** 苍球不可被攻击：右键/左键命中它都不该有任何反应。 */
    @Override
    public boolean attackEntityFrom(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean canBePushed() {
        return false;
    }

    @Override
    protected boolean canTriggerWalking() {
        return false;
    }

    @Override
    public boolean isEntityAlive() {
        return !this.isDead;
    }

    @Override
    public boolean isInRangeToRenderDist(double distance) {
        double range = this.getBodySize() * 64.0 * 4.0;
        return distance < range * range;
    }
}