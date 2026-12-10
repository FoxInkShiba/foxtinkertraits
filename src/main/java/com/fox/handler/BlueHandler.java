package com.fox.handler;

import com.fox.config.FoxConfig;
import com.fox.entity.BlueSettings;
import com.fox.entity.EntityBlue;
import com.fox.entity.EntityRed;
import com.fox.formula.FormulaEngine;
import com.fox.formula.Vars;
import net.minecraft.entity.Entity;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 苍（Blue）的释放逻辑。
 *
 * <p>触发有两条路，同时生效，靠 {@link #markAttempt} 合并成一颗：
 * <ul>
 *   <li>客户端挥臂包（{@code BlueCastMessage}）：<b>挥空也放</b>——
 *       客户端检测到一次新的挥臂就发一个包，服务端按当时的主手/副手判定；
 *       该路仅在 {@code blue.requireHit = false}（默认）时生效；</li>
 *   <li>服务端 {@link LivingHurtEvent}：真的用带苍的工具近战命中生物。
 *       {@code requireHit = true} 时这是唯一途径；默认模式下它给「打中了」兜底，
 *       和挥臂包撞在同一 tick/相邻 tick 时只放一颗。</li>
 * </ul>
 * 同一 tick 只尝试一次（横扫多目标也只放一颗），并且 {@code maxActive} 限制同时存在数量。
 *
 * <p>所有数值都在释放瞬间按公式算好存进 {@link BlueSettings}，具体运动/吸引/伤害由
 * {@link EntityBlue} 每 tick 执行。
 */
public final class BlueHandler {

    /** 词条 identifier（工具 NBT 里的 modifier id）。 */
    public static final String MODIFIER_ID = "blue";
    /** 赫的 modifier id。 */
    public static final String MODIFIER_ID_RED = "red";

    /** 同一玩家同一 tick 只尝试释放一次（横扫/多重命中不叠）；跨来源也去重，见 {@link #markAttempt}。 */
    private static final Map<UUID, long[]> LAST_ATTEMPT_BLUE = new ConcurrentHashMap<>();
    /** 赫的去重状态，和苍各算各的（同一件工具同时带两个词条时，一次挥动各放一颗）。 */
    private static final Map<UUID, long[]> LAST_ATTEMPT_RED = new ConcurrentHashMap<>();

    /** 触发来源：客户端挥臂（挥空）。 */
    private static final int SOURCE_SWING = 1;
    /** 触发来源：服务端命中事件。 */
    private static final int SOURCE_HIT = 2;

    private BlueHandler() {
    }

    // ------------------------------------------------------------------
    // 触发
    // ------------------------------------------------------------------

    /**
     * 命中生物时触发。
     *
     * <p>两种模式都监听：
     * <ul>
     *   <li>{@code requireHit = true}：这是唯一的触发途径（挥空不放）；</li>
     *   <li>{@code requireHit = false}：挥空由客户端挥臂包触发，而<b>真正打中</b>由这里兜底——
     *       同一次攻击两条路都会响，靠 {@link #markAttempt} 去重成一颗。</li>
     * </ul>
     *
     * <p>只认「直接用带苍的工具近战命中」（伤害源的即时来源就是这名玩家）：
     * 投射物、多重打击的滞留伤害、DoT 之类虽然真实来源也是玩家，但它们没有挥臂动作，
     * 放进来会变成毫无意义的连发。
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getTrueSource() instanceof EntityPlayerMP)) {
            return;
        }
        // 苍球自己的伤害不算「命中」：否则每跳伤害都会再放一颗，无限叠。
        if (event.getSource() instanceof com.fox.entity.BlueDamageSource) {
            return;
        }
        if (event.getSource().getImmediateSource() != event.getSource().getTrueSource()) {
            // 间接伤害（箭矢、滞留补伤、DoT ……）：不是挥臂打出来的，不算。
            return;
        }
        if (event.getSource().isExplosion()) {
            // 爆炸（含球体接触方块的爆炸）也不算挥臂命中，否则会自己炸自己、无限放球。
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getSource().getTrueSource();
        if (player.world == null || player.world.isRemote) {
            return;
        }
        if (event.getEntityLiving() == player) {
            return;
        }
        tryCast(player, false, SOURCE_HIT);
        tryCast(player, true, SOURCE_HIT);
    }

    /**
     * 客户端挥臂请求（挥空也放）。
     *
     * <p>苍和赫各自判断自己的 {@code requireHit}：同一件工具同时带两个词条时，
     * 一次挥动会各放一颗。
     */
    public static void onSwing(EntityPlayerMP player) {
        if (!FoxConfig.blueRequireHit) {
            tryCast(player, false, SOURCE_SWING);
        }
        if (!FoxConfig.redRequireHit) {
            tryCast(player, true, SOURCE_SWING);
        }
        PurpleHandler.onSwing(player);
    }

    /**
     * 服务端 tick 结束时统一驱动所有苍球。
     *
     * <p>必须放在 END：实体本 tick 的 AI / 自主移动都已结算完，苍球这一下位移不会被
     * 同一 tick 内覆盖，所以「速度不快但难以抵抗」。
     *
     * <p>先让所有苍球把拉力累加到同一张表里再统一施加——这样多个苍的力才能
     * 同向叠加、异向相消并结算撕扯伤害；如果每个球各自施加，后一个会覆盖前一个。
     */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = net.minecraftforge.fml.common.FMLCommonHandler.instance()
                .getMinecraftServerInstance();
        if (server == null) {
            return;
        }
        java.util.Map<Entity, EntityBlue.PullAccumulator> pulls = new java.util.IdentityHashMap<>();
        for (WorldServer world : server.worlds) {
            if (world == null) {
                continue;
            }
            java.util.List<Entity> entities = world.loadedEntityList;
            java.util.List<EntityBlue> blues = new java.util.ArrayList<>();
            java.util.List<EntityBlue> reds = new java.util.ArrayList<>();
            java.util.List<EntityBlue> purples = new java.util.ArrayList<>();
            for (int i = 0; i < entities.size(); i++) {
                Entity entity = entities.get(i);
                if (entity instanceof EntityBlue) {
                    EntityBlue orb = (EntityBlue) entity;
                    orb.collectPulls(pulls);
                    orb.tickOverlapDamage();
                    if (orb instanceof EntityRed) {
                        reds.add(orb);
                    } else if (orb instanceof com.fox.entity.EntityPurple) {
                        purples.add(orb);
                    } else if (!(orb instanceof com.fox.entity.EntityInfinity)) {
                        blues.add(orb);
                    }
                }
            }
            fuse(world, blues, reds);
            convergePurples(purples);        }
        for (java.util.Map.Entry<Entity, EntityBlue.PullAccumulator> entry : pulls.entrySet()) {
            EntityBlue.applyPull(entry.getKey(), entry.getValue());
        }
    }

    /**
     * 异向撕扯伤害（每 tick 结算）。
     *
     * <p>{@code opposeForce} = 各球力度之和 − 净合力，单位是格/秒；
     * 两个默认等级、方向相反的苍在互相拉扯时是 {@code 16}，乘默认系数 0.5 得每 tick 8 点。
     */
    public static float tearDamage(EntityPlayer owner, EntityBlue.PullAccumulator p,
                                   double opposeForce, double netForce, double totalForce) {
        int maxLevel = Math.max(1, FoxConfig.blueMaxLevel);
        int level = Math.max(1, p.maxLevel);
        Double value = FormulaEngine.eval(
                FormulaEngine.BLUE_TEAR,
                owner,
                Vars.of()
                        .put("opposeForce", opposeForce)
                        .put("netForce", netForce)
                        .put("totalForce", totalForce)
                        .put("orbs", p.orbs)
                        .put("level", level)
                        .put("maxLevel", maxLevel)
                        .put("factor", FoxConfig.blueTearFactor));
        double damage = value == null ? opposeForce * FoxConfig.blueTearFactor : value;
        return (float) damage;
    }

    /**
     * 赫的撕扯伤害（每 tick 结算）。
     *
     * <p>{@code force} = 各股赫力 + 各股苍力（格/秒）；{@code multiplier} 是多股力按夹角
     * 差分出来的倍率：同向到直角是 1，完全对拉时是 {@code tearOpposedMultiplier}（默认 8）。
     * 单独一颗 1 级赫：{@code 8 × 1.0 × 1 = 每 tick 8 点}。
     */
    public static float redTearDamage(EntityPlayer owner, EntityBlue.PullAccumulator p,
                                      double force, double blueForce, double redForce, double multiplier) {
        int maxLevel = Math.max(1, FoxConfig.redMaxLevel);
        int level = Math.max(1, p.redMaxLevel);
        Double value = FormulaEngine.eval(
                FormulaEngine.RED_TEAR,
                owner,
                Vars.of()
                        .put("force", force)
                        .put("blueForce", blueForce)
                        .put("redForce", redForce)
                        .put("factor", FoxConfig.redTearFactor)
                        .put("multiplier", multiplier)
                        .put("opposedMultiplier", FoxConfig.redTearOpposedMultiplier)
                        .put("orbs", p.redOrbs + p.orbs)
                        .put("level", level)
                        .put("maxLevel", maxLevel));
        double damage = value == null
                ? force * FoxConfig.redTearFactor * multiplier
                : value;
        return (float) damage;
    }

    /**
     * 苍球与赫球完全重合（或一个包住另一个）时融合成无限制「茈」。
     *
     * <p>融合后两颗球消失；等级 = 两者等级之和；伤害基础 = 两者攻击力快照之和；
     * 初始边长 = 苍边长³ × 赫边长³；每 tick 边长 += (苍边长 + 赫边长) / 20；
     * 存在时间 = 等级 × 200 tick；生成点是<b>被包住</b>那颗球的圆心。
     */
    private static void fuse(WorldServer world, List<EntityBlue> blues, List<EntityBlue> reds) {
        for (EntityBlue blue : blues) {
            if (blue.isDead) {
                continue;
            }
            for (EntityBlue red : reds) {
                if (red.isDead) {
                    continue;
                }
                EntityBlue inner;
                if (contains(red.getEntityBoundingBox(), blue.getEntityBoundingBox())) {
                    inner = blue;
                } else if (contains(blue.getEntityBoundingBox(), red.getEntityBoundingBox())) {
                    inner = red;
                } else {
                    continue;
                }
                spawnInfinity(world, blue, red, inner);
                blue.setDead();
                red.setDead();
                break;
            }
        }
    }

    private static boolean contains(AxisAlignedBB outer, AxisAlignedBB inner) {
        return outer.minX <= inner.minX && outer.maxX >= inner.maxX
                && outer.minY <= inner.minY && outer.maxY >= inner.maxY
                && outer.minZ <= inner.minZ && outer.maxZ >= inner.maxZ;
    }

    private static void spawnInfinity(WorldServer world, EntityBlue blue, EntityBlue red, EntityBlue inner) {
        int level = Math.max(1, blue.getLevel()) + Math.max(1, red.getLevel());
        float blueSize = blue.getBodySize();
        float redSize = red.getBodySize();
        // 初始边长 = (苍边长 + 赫边长)²，并且在这里就截断：
        // 超大尺寸会先把实体放到世界外（setPosition 用 height 算底部），之后就再也看不到它了。
        float initialSize = Math.min(
                com.fox.entity.EntityInfinity.maxSize(),
                (blueSize + redSize) * (blueSize + redSize));
        // 每 tick 边长 += (苍边长 + 赫边长) / 20
        float growth = (blueSize + redSize) / 20.0f;
        float baseDamage = blue.getAttackSnapshot() + red.getAttackSnapshot();
        int duration = level * 200; // 等级 × 10 秒
        Vec3d center = inner.getCenter();
        EntityPlayer owner = blue.getOwner() != null ? blue.getOwner() : red.getOwner();
        // 苍和赫可能是两个不同的人：两人的 UUID 都记下，融合后两人都算发射者。
        java.util.UUID casterA = blue.getOwnerId();
        java.util.UUID casterB = red.getOwnerId();
        if (casterA != null && casterA.equals(casterB)) {
            casterB = null;
        }
        BlueSettings settings = new BlueSettings(
                level, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                Math.max(0.01f, initialSize), 0.0, 1, 1, duration, false, false, 1.0);
        com.fox.entity.EntityInfinity infinity = new com.fox.entity.EntityInfinity(
                world, owner, level, settings, center.x, center.y, center.z, growth, baseDamage, casterB);
        world.spawnEntity(infinity);
    }

    /**
     * 多颗虚式「茈」碰撞箱相交时，把它们**吸到完全重合**（不会删掉其中一颗）：
     * 以**最晚发射**的那颗为准，其余球改朝它的终点飞、并以自身移动速度的一半朝它靠拢。
     */
    private static void convergePurples(List<EntityBlue> purples) {
        for (int i = 0; i < purples.size(); i++) {
            EntityBlue a = purples.get(i);
            if (a.isDead) {
                continue;
            }
            for (int j = i + 1; j < purples.size(); j++) {
                EntityBlue b = purples.get(j);
                if (b.isDead) {
                    continue;
                }
                if (!a.getEntityBoundingBox().intersects(b.getEntityBoundingBox())) {
                    continue;
                }
                // ticksExisted 越小 = 越晚发射，以它为准。
                EntityBlue newer = a.ticksExisted <= b.ticksExisted ? a : b;
                EntityBlue older = newer == a ? b : a;
                older.convergeTo(newer, older.getFlyStep() * 0.5);
            }
        }
    }

    private static void tryCast(EntityPlayerMP player, boolean red, int source) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        if (player.isSpectator()) {
            return;
        }
        if (!markAttempt(player, red, source)) {
            return;
        }

        ItemStack stack = findOrbStack(player, red);
        int level = levelOf(stack, red);
        if (level <= 0) {
            return;
        }
        if (!withinActiveLimit(player, red)) {
            return;
        }

        BlueSettings settings = buildSettings(player, level, red);
        if (settings.chance < 1.0 && player.getRNG().nextDouble() >= settings.chance) {
            return;
        }
        spawn(player, level, settings, red);
    }

    /**
     * 去重：同一次攻击可能同时产生「客户端挥臂包」和「服务端命中事件」，两者相差 1~2 tick（网络延迟）。
     *
     * <p>规则：同一玩家同一 tick 只算一次；<b>不同来源</b>在 2 tick 内只算一次
     * （挥臂包和命中事件是同一次挥动的两条上报路径，合并成一颗）。
     * 同一来源的重复不受影响——所以挥空连点照样每次一颗。
     *
     * @return true = 这次算数，可以往下走
     */
    private static boolean markAttempt(EntityPlayerMP player, boolean red, int source) {
        long now = player.world.getTotalWorldTime();
        UUID id = player.getUniqueID();
        Map<UUID, long[]> attempts = red ? LAST_ATTEMPT_RED : LAST_ATTEMPT_BLUE;
        long[] previous = attempts.get(id);
        if (previous != null) {
            if (previous[0] == now) {
                return false;
            }
            if (previous[0] + 2 >= now && previous[1] != source) {
                return false;
            }
        }
        attempts.put(id, new long[] {now, source});
        return true;
    }

    /** 主手优先，其次副手；都没有该词条返回 null。 */
    private static ItemStack findOrbStack(EntityPlayer player, boolean red) {
        ItemStack main = player.getHeldItemMainhand();
        if (levelOf(main, red) > 0) {
            return main;
        }
        ItemStack off = player.getHeldItemOffhand();
        if (levelOf(off, red) > 0) {
            return off;
        }
        return null;
    }

    /** 读取物品上的苍等级；未带词条或已损坏返回 0。 */
    public static int levelOf(ItemStack stack) {
        return levelOf(stack, false);
    }

    /** 读取物品上的苍（{@code red = false}）或赫（{@code red = true}）等级。 */
    public static int levelOf(ItemStack stack, boolean red) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        if (ToolHelper.isBroken(stack)) {
            return 0;
        }
        NBTTagCompound tag = TinkerUtil.getModifierTag(
                stack, red ? MODIFIER_ID_RED : MODIFIER_ID);
        if (tag == null) {
            return 0;
        }
        return ModifierNBT.readTag(tag).level;
    }

    /** 0 = 不限；否则同一发射者同时最多存在这么多颗同类球。 */
    private static boolean withinActiveLimit(EntityPlayer player, boolean red) {
        int limit = red ? FoxConfig.redMaxActive : FoxConfig.blueMaxActive;
        if (limit <= 0) {
            return true;
        }
        AxisAlignedBB area = new AxisAlignedBB(
                player.posX - 128.0, player.posY - 128.0, player.posZ - 128.0,
                player.posX + 128.0, player.posY + 128.0, player.posZ + 128.0);
        List<EntityBlue> orbs = player.world.getEntitiesWithinAABB(EntityBlue.class, area);
        int count = 0;
        for (EntityBlue orb : orbs) {
            if (orb.isRepel() == red && orb.isOwner(player)) {
                ++count;
            }
        }
        return count < limit;
    }

    // ------------------------------------------------------------------
    // 数值解析
    // ------------------------------------------------------------------

    private static BlueSettings buildSettings(EntityPlayer player, int level, boolean red) {
        return red ? buildRedSettings(player, level) : buildBlueSettings(player, level);
    }

    private static BlueSettings buildBlueSettings(EntityPlayer player, int level) {
        int maxLevel = Math.max(1, FoxConfig.blueMaxLevel);

        double chance = eval(FormulaEngine.BLUE_CHANCE, player,
                vars(level, maxLevel)
                        .put("chancePerLevel", FoxConfig.blueChancePerLevel),
                level * FoxConfig.blueChancePerLevel);

        double distance = eval(FormulaEngine.BLUE_DISTANCE, player,
                vars(level, maxLevel)
                        .put("distancePerLevel", FoxConfig.blueDistancePerLevel),
                level * FoxConfig.blueDistancePerLevel);

        double stopDistance = eval(FormulaEngine.BLUE_STOP, player,
                vars(level, maxLevel)
                        .put("stopDistance", FoxConfig.blueStopDistance)
                        .put("spawnDistance", distance),
                FoxConfig.blueStopDistance);

        double speed = eval(FormulaEngine.BLUE_SPEED, player,
                vars(level, maxLevel)
                        .put("speedPerLevel", FoxConfig.blueSpeedPerLevel),
                level * FoxConfig.blueSpeedPerLevel);

        double radius = eval(FormulaEngine.BLUE_RADIUS, player,
                vars(level, maxLevel)
                        .put("radiusPerLevel", FoxConfig.blueRadiusPerLevel),
                level * FoxConfig.blueRadiusPerLevel);

        double pullSpeed = eval(FormulaEngine.BLUE_PULL, player,
                vars(level, maxLevel)
                        .put("pullSpeedPerLevel", FoxConfig.bluePullSpeedPerLevel)
                        .put("radius", radius),
                level * FoxConfig.bluePullSpeedPerLevel);

        double size = eval(FormulaEngine.BLUE_SIZE, player,
                vars(level, maxLevel)
                        .put("sizePerLevel", FoxConfig.blueSizePerLevel),
                level * FoxConfig.blueSizePerLevel);

        double damageRatio = eval(FormulaEngine.BLUE_DAMAGE, player,
                vars(level, maxLevel)
                        .put("ratioPerLevel", FoxConfig.blueDamageRatioPerLevel)
                        .put("attackDamage", getAttackDamage(player)),
                level * FoxConfig.blueDamageRatioPerLevel);

        int hitInterval = evalCount(FormulaEngine.BLUE_INTERVAL, player,
                vars(level, maxLevel)
                        .put("hitIntervalTicks", FoxConfig.blueHitIntervalTicks),
                // 每级快 1 tick，最低 1 tick。
                Math.max(1, FoxConfig.blueHitIntervalTicks - (level - 1)));

        int duration = evalCount(FormulaEngine.BLUE_DURATION, player,
                vars(level, maxLevel)
                        .put("durationTicks", FoxConfig.blueDurationTicks),
                // 每级 +1 倍基础时长。
                FoxConfig.blueDurationTicks * level);

        // 几何/时间上的结构性下限：负数或 0 没有物理意义，会直接导致碰撞箱/除数异常。
        // 这不是「数值夹取」——概率、伤害系数等结果仍然原样使用。
        return new BlueSettings(
                level,
                chance,
                Math.max(0.0, distance),
                Math.max(0.0, stopDistance),
                Math.max(0.0, speed),
                Math.max(0.0, radius),
                Math.max(0.0, pullSpeed),
                Math.max(0.01, size),
                damageRatio,
                FoxConfig.blueDamageTiming,
                Math.max(1, hitInterval),
                Math.max(1, duration),
                FoxConfig.bluePullCaster,
                FoxConfig.bluePullOtherPlayers,
                FoxConfig.blueCasterPullRatio);
    }

    /**
     * 赫的数值解析。
     *
     * <p>和苍共用 {@link BlueSettings}：{@code spawnDistance} 是「终点距离」，
     * {@code stopDistance} 在赫这边是「起点距离」（玩家正前方多远处生成）——
     * 两者正好是苍的镜像。
     */
    private static BlueSettings buildRedSettings(EntityPlayer player, int level) {
        int maxLevel = Math.max(1, FoxConfig.redMaxLevel);

        double chance = eval(FormulaEngine.RED_CHANCE, player,
                vars(level, maxLevel)
                        .put("chancePerLevel", FoxConfig.redChancePerLevel),
                level * FoxConfig.redChancePerLevel);

        double distance = eval(FormulaEngine.RED_DISTANCE, player,
                vars(level, maxLevel)
                        .put("distancePerLevel", FoxConfig.redDistancePerLevel),
                level * FoxConfig.redDistancePerLevel);

        double startDistance = eval(FormulaEngine.RED_START, player,
                vars(level, maxLevel)
                        .put("startDistance", FoxConfig.redStartDistance)
                        .put("spawnDistance", distance),
                FoxConfig.redStartDistance);

        double speed = eval(FormulaEngine.RED_SPEED, player,
                vars(level, maxLevel)
                        .put("speedPerLevel", FoxConfig.redSpeedPerLevel),
                level * FoxConfig.redSpeedPerLevel);

        double radius = eval(FormulaEngine.RED_RADIUS, player,
                vars(level, maxLevel)
                        .put("radiusPerLevel", FoxConfig.redRadiusPerLevel),
                level * FoxConfig.redRadiusPerLevel);

        double pushSpeed = eval(FormulaEngine.RED_PUSH, player,
                vars(level, maxLevel)
                        .put("pushSpeedPerLevel", FoxConfig.redPushSpeedPerLevel)
                        .put("radius", radius),
                level * FoxConfig.redPushSpeedPerLevel);

        double size = eval(FormulaEngine.RED_SIZE, player,
                vars(level, maxLevel)
                        .put("sizePerLevel", FoxConfig.redSizePerLevel),
                level * FoxConfig.redSizePerLevel);

        double damageRatio = eval(FormulaEngine.RED_DAMAGE, player,
                vars(level, maxLevel)
                        .put("ratioPerLevel", FoxConfig.redDamageRatioPerLevel)
                        .put("attackDamage", getAttackDamage(player)),
                level * FoxConfig.redDamageRatioPerLevel);

        int hitInterval = evalCount(FormulaEngine.RED_INTERVAL, player,
                vars(level, maxLevel)
                        .put("hitIntervalTicks", FoxConfig.redHitIntervalTicks),
                Math.max(1, FoxConfig.redHitIntervalTicks - (level - 1)));

        int duration = evalCount(FormulaEngine.RED_DURATION, player,
                vars(level, maxLevel)
                        .put("durationTicks", FoxConfig.redDurationTicks),
                FoxConfig.redDurationTicks * level);

        // 几何/时间上的结构性下限，同苍：这不是数值夹取。
        return new BlueSettings(
                level,
                chance,
                Math.max(0.0, distance),
                Math.max(0.0, startDistance),
                Math.max(0.0, speed),
                Math.max(0.0, radius),
                Math.max(0.0, pushSpeed),
                Math.max(0.01, size),
                damageRatio,
                FoxConfig.redDamageTiming,
                Math.max(1, hitInterval),
                Math.max(1, duration),
                FoxConfig.redPushCaster,
                FoxConfig.redPushOtherPlayers,
                FoxConfig.redCasterRatio);
    }

    private static Vars vars(int level, int maxLevel) {
        return Vars.of()
                .put("level", level)
                .put("maxLevel", maxLevel);
    }

    private static double eval(String key, EntityPlayer player, Vars vars, double fallback) {
        Double value = FormulaEngine.eval(key, player, vars);
        return value == null ? fallback : value;
    }

    private static int evalCount(String key, EntityPlayer player, Vars vars, int fallback) {
        Double value = FormulaEngine.eval(key, player, vars);
        return value == null ? fallback : FormulaEngine.toCount(value);
    }

    /**
     * 发射者当前的近战攻击力（{@code ATTACK_DAMAGE} 属性值）。
     *
     * <p>匠魂工具的攻击力本身就是以属性修饰符的形式挂在玩家身上的（{@code ToolCore#getAttributeModifiers}），
     * 所以这里取到的就是「工具面板攻击力 + 强化/材料加成 + 力量药水等属性加成」，
     * 而不是只有白字基础值。释放时取一次作为快照，见 {@code blueDamageTiming}。
     */
    public static float getAttackDamage(EntityPlayer player) {
        if (player == null) {
            return 0.0f;
        }
        IAttributeInstance attribute =
                player.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE);
        if (attribute == null) {
            return 0.0f;
        }
        return (float) attribute.getAttributeValue();
    }

    // ------------------------------------------------------------------
    // 生成
    // ------------------------------------------------------------------

    private static void spawn(EntityPlayerMP player, int level, BlueSettings settings, boolean red) {
        Vec3d eye = player.getPositionEyes(1.0f);
        Vec3d look = player.getLookVec();
        double far = settings.spawnDistance;
        double near = Math.max(0.0, settings.stopDistance);

        double spawnX;
        double spawnY;
        double spawnZ;
        double targetX;
        double targetY;
        double targetZ;
        if (red) {
            // 赫：在玩家正前方 near 格生成，朝视线末端 far 格飞出去。
            spawnX = eye.x + look.x * near;
            spawnY = eye.y + look.y * near;
            spawnZ = eye.z + look.z * near;
            targetX = eye.x + look.x * far;
            targetY = eye.y + look.y * far;
            targetZ = eye.z + look.z * far;
        } else {
            // 苍：生成点在视线末端（far 格），飞回玩家正前方 near 格。
            spawnX = eye.x + look.x * far;
            spawnY = eye.y + look.y * far;
            spawnZ = eye.z + look.z * far;
            targetX = eye.x + look.x * near;
            targetY = eye.y + look.y * near;
            targetZ = eye.z + look.z * near;
        }

        float attackDamage = getAttackDamage(player);
        EntityBlue orb = red
                ? new EntityRed(player.world, player, level, settings,
                        spawnX, spawnY, spawnZ, targetX, targetY, targetZ, attackDamage)
                : new EntityBlue(player.world, player, level, settings,
                        spawnX, spawnY, spawnZ, targetX, targetY, targetZ, attackDamage);
        player.world.spawnEntity(orb);
    }
}
