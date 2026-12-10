package com.fox.explosion;

import com.fox.config.FoxConfig;
import com.fox.entity.EntityBlue;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentProtection;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.network.play.server.SPacketExplosion;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 和原版 {@link Explosion} 效果一致、但开销低得多的爆炸。
 *
 * <p>和原版逐条对齐的部分：射线步进（0.3 格一步、每步扣 0.225）、方块爆炸抗性衰减、
 * 实体暴露度 {@code getBlockDensity}、伤害与击退公式、方块掉落与 {@code onBlockExploded}、
 * {@code ExplosionEvent.Start / Detonate} 两个 Forge 事件（防爆、爆炸保护、其它模组的拦截照常生效）。
 *
 * <p>相对原版的改动：
 * <ol>
 *   <li><b>尺寸由调用方给</b>：球体这边按 {@code sqrt(威力)} 传进来，所以坑和伤害范围都在
 *       {@code sqrt(威力)} 的尺度上，不再出现“威力 400 → 半径 800 格”的爆炸；</li>
 *   <li><b>零分配内循环</b>：射线方向预先算好；每步复用同一个 {@link BlockPos.MutableBlockPos}；
 *       破坏方块用自写的 long 开地址哈希表去重，不再每步 {@code new BlockPos} + 装箱进
 *       {@code HashSet}；</li>
 *   <li><b>只记实心方块</b>：原版会把射线经过的空气位置也塞进破坏列表（随后在
 *       {@code doExplosionB} 里再查一次方块并各发两个粒子），这里空气不记；</li>
 *   <li><b>粒子走原版通道</b>：服务端只做破坏和伤害（{@code doExplosionB(false)}），
 *       然后给 64 格内的玩家发 {@code SPacketExplosion}，由客户端本地跑
 *       {@code doExplosionB(true)} 产生粒子、音效和玩家击退；包里带的方块位置按
 *       {@code [explosion] particleLimit} 抽样，客户端只为这些位置撒粒子；</li>
 *   <li><b>大尺寸降采样</b>：尺寸 &gt; 32 时射线从 1352 条降到 296 条，&gt; 64 降到 56 条
 *       （方块尺度上看不出差别，方块查询量降到 1/4.5 和 1/24）。</li>
 * </ol>
 *
 * <p>这里不负责“补齐”爆炸射线打不到的方块：球体要清掉的方块由调用方按自己的节奏再引爆
 * （见 {@code EntityBlue#tickOverlapDamage}），每次都是完整的爆炸，坑口边缘保持爆炸的锯齿状。
 *
 * <p>发射者（玩家）被排除在伤害列表之外，不需要像原版那样“先炸再还原”。
 */
public class FastExplosion extends Explosion {

    /** 原版 16³ 外壳射线 = 1352 条。 */
    private static final double[][] RAYS_16 = buildRays(16);
    private static final double[][] RAYS_8 = buildRays(8);
    private static final double[][] RAYS_4 = buildRays(4);

    private final World world;
    private final Entity exploder;
    private final double x;
    private final double y;
    private final double z;
    private final float size;
    private final boolean causesFire;
    private final boolean damagesTerrain;
    private final Vec3d position;

    /** 会被炸掉的方块（只含非空气方块）。 */
    private final List<BlockPos> affected = new ArrayList<>();
    private final Map<EntityPlayer, Vec3d> playerKnockbackMap = new HashMap<>();

    /** 射线步进时复用的可变坐标，避免每步 new。 */
    private final BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();

    private FastExplosion(World world, Entity exploder, double x, double y, double z,
                          float size, boolean causesFire, boolean damagesTerrain) {
        super(world, exploder, x, y, z, size, causesFire, damagesTerrain);
        this.world = world;
        this.exploder = exploder;
        this.x = x;
        this.y = y;
        this.z = z;
        this.size = size;
        this.causesFire = causesFire;
        this.damagesTerrain = damagesTerrain;
        this.position = new Vec3d(x, y, z);
    }

    /**
     * 在指定位置引爆一次。
     *
     * <p>实际爆炸尺寸 = {@code sqrt(威力) × [explosion] radiusScale}。威力仍然用伤害数值，
     * 但坑的半径按开方收，所以大威力不会变成覆盖半个世界的爆炸。
     */
    public static void explode(World world, Entity exploder, double x, double y, double z, float power) {
        if (world == null || world.isRemote || !(power > 0.0f)) {
            return;
        }
        double scale = FoxConfig.explosionRadiusScale;
        if (!(scale > 0.0)) {
            return;
        }
        float size = (float) (Math.sqrt(power) * scale);
        if (!(size > 0.0f) || Float.isInfinite(size)) {
            return;
        }
        // 安全上限：只防数值失控（公式不夹取）把射线步进拖成死循环，不是爆炸规则。
        if (size > 256.0f) {
            size = 256.0f;
        }
        FastExplosion explosion = new FastExplosion(world, exploder, x, y, z, size, false, true);
        if (ForgeEventFactory.onExplosionStart(world, explosion)) {
            return;
        }
        explosion.doExplosionA();
        // 和原版 WorldServer#newExplosion 一样：服务端只做破坏/伤害，不逐方块发粒子包，
        // 由 SPacketExplosion 让客户端本地跑 doExplosionB(true)（粒子、音效、玩家击退都在客户端）。
        explosion.doExplosionB(false);
        if (world instanceof WorldServer) {
            explosion.sendClientPackets((WorldServer) world);
        }
    }

    @Override
    public void doExplosionA() {
        if (this.damagesTerrain) {
            computeAffectedBlocks();
        }
        computeAffectedEntities();
    }

    // ------------------------------------------------------------------
    // 方块：射线步进
    // ------------------------------------------------------------------

    private void computeAffectedBlocks() {
        double[][] rays = raysFor(this.size);
        LongSet destroyed = new LongSet(1024);
        final float step = 0.3f;
        for (int r = 0; r < rays.length; r++) {
            double dx = rays[r][0];
            double dy = rays[r][1];
            double dz = rays[r][2];
            float f = this.size * (0.7f + this.world.rand.nextFloat() * 0.6f);
            double px = this.x;
            double py = this.y;
            double pz = this.z;
            while (f > 0.0f) {
                this.mutable.setPos(px, py, pz);
                IBlockState state = this.world.getBlockState(this.mutable);
                boolean solid = state.getMaterial() != Material.AIR;
                if (solid) {
                    // 注意：这里把复用的可变坐标传给模组的抗性/破坏判定。原版传的是新对象，
                    // 理论上模组若把 pos 存下来会出问题；1.12.2 的抗性/判定实现都是同步读取，实际安全。
                    float resistance = this.exploder != null
                            ? this.exploder.getExplosionResistance(this, this.world, this.mutable, state)
                            : state.getBlock().getExplosionResistance(this.world, this.mutable, null, this);
                    f -= (resistance + 0.3f) * 0.3f;
                }
                if (f > 0.0f && solid
                        && (this.exploder == null
                        || this.exploder.canExplosionDestroyBlock(this, this.world, this.mutable, state, f))) {
                    int bx = this.mutable.getX();
                    int by = this.mutable.getY();
                    int bz = this.mutable.getZ();
                    if (destroyed.add(encode(bx, by, bz))) {
                        this.affected.add(new BlockPos(bx, by, bz));
                    }
                }
                px += dx * step;
                py += dy * step;
                pz += dz * step;
                f -= 0.22500001f;
            }
        }
    }

    private static double[][] raysFor(float size) {
        if (size <= 32.0f) {
            return RAYS_16;
        }
        if (size <= 64.0f) {
            return RAYS_8;
        }
        return RAYS_4;
    }

    /** 和原版一样：取立方体外壳的格子方向并归一化。 */
    private static double[][] buildRays(int n) {
        List<double[]> out = new ArrayList<>();
        int last = n - 1;
        for (int j = 0; j < n; j++) {
            for (int k = 0; k < n; k++) {
                for (int l = 0; l < n; l++) {
                    if (j != 0 && j != last && k != 0 && k != last && l != 0 && l != last) {
                        continue;
                    }
                    double dx = (double) ((float) j / (float) last * 2.0f - 1.0f);
                    double dy = (double) ((float) k / (float) last * 2.0f - 1.0f);
                    double dz = (double) ((float) l / (float) last * 2.0f - 1.0f);
                    double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    out.add(new double[]{dx / len, dy / len, dz / len});
                }
            }
        }
        return out.toArray(new double[0][]);
    }

    // ------------------------------------------------------------------
    // 实体：伤害 + 击退（公式和原版逐行一致）
    // ------------------------------------------------------------------

    private void computeAffectedEntities() {
        float f3 = this.size * 2.0f;
        int minX = MathHelper.floor(this.x - (double) f3 - 1.0D);
        int maxX = MathHelper.floor(this.x + (double) f3 + 1.0D);
        int minY = MathHelper.floor(this.y - (double) f3 - 1.0D);
        int maxY = MathHelper.floor(this.y + (double) f3 + 1.0D);
        int minZ = MathHelper.floor(this.z - (double) f3 - 1.0D);
        int maxZ = MathHelper.floor(this.z + (double) f3 + 1.0D);
        List<Entity> list = this.world.getEntitiesWithinAABBExcludingEntity(
                this.exploder, new AxisAlignedBB((double) minX, (double) minY, (double) minZ,
                        (double) maxX, (double) maxY, (double) maxZ));
        ForgeEventFactory.onExplosionDetonate(this.world, this, list, f3);
        Vec3d center = this.position;

        for (int i = 0; i < list.size(); i++) {
            Entity entity = list.get(i);
            // 不炸自己的球（否则球会被爆炸的击退带走）。
            if (entity instanceof EntityBlue) {
                continue;
            }
            if (entity.isImmuneToExplosions()) {
                continue;
            }
            double distance = entity.getDistance(this.x, this.y, this.z) / (double) f3;
            if (distance > 1.0D) {
                continue;
            }
            double dx = entity.posX - this.x;
            double dy = entity.posY + (double) entity.getEyeHeight() - this.y;
            double dz = entity.posZ - this.z;
            double length = (double) MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
            if (length == 0.0D) {
                continue;
            }
            dx /= length;
            dy /= length;
            dz /= length;
            double exposure = (double) this.world.getBlockDensity(center, entity.getEntityBoundingBox());
            double density = (1.0D - distance) * exposure;
            entity.attackEntityFrom(DamageSource.causeExplosionDamage(this),
                    (float) ((int) ((density * density + density) / 2.0D * 7.0D * (double) f3 + 1.0D)));
            double knockback = density;
            if (entity instanceof EntityLivingBase) {
                knockback = EnchantmentProtection.getBlastDamageReduction((EntityLivingBase) entity, density);
            }
            entity.motionX += dx * knockback;
            entity.motionY += dy * knockback;
            entity.motionZ += dz * knockback;
            if (entity instanceof EntityPlayer) {
                EntityPlayer player = (EntityPlayer) entity;
                if (!player.isSpectator() && (!player.isCreative() || !player.capabilities.isFlying)) {
                    this.playerKnockbackMap.put(player, new Vec3d(dx * density, dy * density, dz * density));
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 表现：音效 + 粒子 + 破坏方块
    // ------------------------------------------------------------------

    /**
     * 服务端把「这次爆炸要表现成什么样」发给 64 格内的玩家。
     *
     * <p>方块位置只发抽样子集（上限 {@code [explosion] particleLimit}）：客户端收到的列表只用来
     * 生成粒子和本地画面，真正的方块破坏由服务端的世界更新负责，所以少发不影响结果。
     */
    private void sendClientPackets(WorldServer server) {
        int limit = Math.max(0, FoxConfig.explosionParticleLimit);
        List<BlockPos> positions = this.affected;
        if (limit <= 0) {
            // 0 = 不生成方块粒子；客户端 doExplosionB 仍会放音效和中心大爆炸粒子。
            positions = java.util.Collections.emptyList();
        } else if (positions.size() > limit) {
            List<BlockPos> subset = new ArrayList<>(limit);
            double step = (double) positions.size() / (double) limit;
            for (int i = 0; i < limit; i++) {
                int index = (int) ((double) i * step);
                if (index < positions.size()) {
                    subset.add(positions.get(index));
                }
            }
            positions = subset;
        }
        for (int i = 0; i < server.playerEntities.size(); i++) {
            EntityPlayer player = server.playerEntities.get(i);
            if (player.getDistanceSq(this.x, this.y, this.z) < 4096.0D) {
                ((EntityPlayerMP) player).connection.sendPacket(new SPacketExplosion(
                        this.x, this.y, this.z, this.size, positions, this.playerKnockbackMap.get(player)));
            }
        }
    }

    @Override
    public void doExplosionB(boolean spawnParticles) {
        this.world.playSound(null, this.x, this.y, this.z, SoundEvents.ENTITY_GENERIC_EXPLODE,
                SoundCategory.BLOCKS, 4.0f,
                (1.0f + (this.world.rand.nextFloat() - this.world.rand.nextFloat()) * 0.2f) * 0.7f);
        if (this.size >= 2.0f && this.damagesTerrain) {
            this.world.spawnParticle(EnumParticleTypes.EXPLOSION_HUGE, this.x, this.y, this.z, 1.0, 0.0, 0.0);
        } else {
            this.world.spawnParticle(EnumParticleTypes.EXPLOSION_LARGE, this.x, this.y, this.z, 1.0, 0.0, 0.0);
        }

        if (!this.damagesTerrain) {
            return;
        }

        int limit = Math.max(0, FoxConfig.explosionParticleLimit);
        int total = this.affected.size();
        for (int i = 0; i < total; i++) {
            BlockPos pos = this.affected.get(i);
            if (spawnParticles && limit > 0 && (total <= limit || this.world.rand.nextFloat() * total < limit)) {
                spawnBlockParticle(pos);
            }
            IBlockState state = this.world.getBlockState(pos);
            if (state.getMaterial() == Material.AIR) {
                continue;
            }
            Block block = state.getBlock();
            if (block.canDropFromExplosion(this)) {
                block.dropBlockAsItemWithChance(this.world, pos, state, 1.0f / this.size, 0);
            }
            block.onBlockExploded(this.world, pos, this);
        }

        // 原版靠“空气位置也进列表”制造满屏烟雾；这里固定补一批球内随机点，视觉近似但成本固定。
        if (spawnParticles) {
            spawnVolumeSmoke(Math.max(8, limit / 2));
        }

        if (this.causesFire) {
            for (int i = 0; i < total; i++) {
                BlockPos pos = this.affected.get(i);
                if (this.world.getBlockState(pos).getMaterial() == Material.AIR
                        && this.world.getBlockState(pos.down()).isFullBlock()
                        && this.world.rand.nextInt(3) == 0) {
                    this.world.setBlockState(pos, net.minecraft.init.Blocks.FIRE.getDefaultState());
                }
            }
        }
    }

    private void spawnBlockParticle(BlockPos pos) {
        double d0 = (double) ((float) pos.getX() + this.world.rand.nextFloat());
        double d1 = (double) ((float) pos.getY() + this.world.rand.nextFloat());
        double d2 = (double) ((float) pos.getZ() + this.world.rand.nextFloat());
        double d3 = d0 - this.x;
        double d4 = d1 - this.y;
        double d5 = d2 - this.z;
        double d6 = (double) MathHelper.sqrt(d3 * d3 + d4 * d4 + d5 * d5);
        if (d6 == 0.0D) {
            return;
        }
        d3 /= d6;
        d4 /= d6;
        d5 /= d6;
        double d7 = 0.5D / (d6 / (double) this.size + 0.1D);
        d7 *= (double) (this.world.rand.nextFloat() * this.world.rand.nextFloat() + 0.3F);
        d3 *= d7;
        d4 *= d7;
        d5 *= d7;
        this.world.spawnParticle(EnumParticleTypes.EXPLOSION_NORMAL,
                (d0 + this.x) / 2.0D, (d1 + this.y) / 2.0D, (d2 + this.z) / 2.0D, d3, d4, d5);
        this.world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, d0, d1, d2, d3, d4, d5);
    }

    /** 球内随机点补烟雾：数量固定，不随方块数增长。 */
    private void spawnVolumeSmoke(int count) {
        for (int i = 0; i < count; i++) {
            double u = this.world.rand.nextDouble() * 2.0D - 1.0D;
            double v = this.world.rand.nextDouble() * 2.0D - 1.0D;
            double w = this.world.rand.nextDouble() * 2.0D - 1.0D;
            double len = Math.sqrt(u * u + v * v + w * w);
            if (len < 1.0E-4D) {
                continue;
            }
            u /= len;
            v /= len;
            w /= len;
            double radius = (double) this.size * Math.cbrt(this.world.rand.nextDouble()) * 1.1D;
            this.world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL,
                    this.x + u * radius, this.y + v * radius, this.z + w * radius,
                    u * 0.05D, v * 0.05D, w * 0.05D);
        }
    }

    // ------------------------------------------------------------------
    // Explosion 的字段都是 private，这里全部走覆写
    // ------------------------------------------------------------------

    @Override
    public List<BlockPos> getAffectedBlockPositions() {
        return this.affected;
    }

    @Override
    public void clearAffectedBlockPositions() {
        this.affected.clear();
    }

    @Override
    public Map<EntityPlayer, Vec3d> getPlayerKnockbackMap() {
        return this.playerKnockbackMap;
    }

    @Override
    public Vec3d getPosition() {
        return this.position;
    }

    // ------------------------------------------------------------------
    // 坐标压缩 + 开地址哈希表（破坏方块去重用，零装箱）
    // ------------------------------------------------------------------

    /** 25 bit X、12 bit Y、25 bit Z 压进一个 long，+1 避开 0（0 留给空槽）。 */
    private static long encode(int x, int y, int z) {
        return (((long) (x & 0x1FFFFFF) << 37)
                | ((long) (z & 0x1FFFFFF) << 12)
                | (long) (y & 0xFFF)) + 1L;
    }

    private static int mix(long value) {
        long h = value;
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= h >>> 33;
        return (int) h;
    }

    private static final class LongSet {
        private long[] slots;
        private int size;

        LongSet(int initialCapacity) {
            int cap = 16;
            while (cap < initialCapacity) {
                cap <<= 1;
            }
            this.slots = new long[cap];
        }

        boolean add(long value) {
            int mask = this.slots.length - 1;
            int index = mix(value) & mask;
            while (true) {
                long current = this.slots[index];
                if (current == 0L) {
                    this.slots[index] = value;
                    if (++this.size * 4 >= this.slots.length * 3) {
                        rehash();
                    }
                    return true;
                }
                if (current == value) {
                    return false;
                }
                index = (index + 1) & mask;
            }
        }

        private void rehash() {
            long[] old = this.slots;
            long[] next = new long[old.length << 1];
            int mask = next.length - 1;
            for (long value : old) {
                if (value == 0L) {
                    continue;
                }
                int index = mix(value) & mask;
                while (next[index] != 0L) {
                    index = (index + 1) & mask;
                }
                next[index] = value;
            }
            this.slots = next;
        }
    }
}
