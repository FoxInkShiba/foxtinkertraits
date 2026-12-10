package com.fox.handler;

import com.fox.config.FoxConfig;
import com.fox.entity.BlueSettings;
import com.fox.entity.EntityBlue;
import com.fox.entity.EntityPurple;
import com.fox.formula.FormulaEngine;
import com.fox.formula.Vars;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 虚式「茈」的释放逻辑。
 *
 * <p>触发方式和苍/赫一致（挥空也放、打中也放、同一次攻击去重成一颗），
 * 只是它没有任何力：生成一颗 {@link EntityPurple}，由实体自己负责「卷入 + 绝对伤害」。
 */
public final class PurpleHandler {

    public static final String MODIFIER_ID = "purple";

    private static final Map<UUID, long[]> LAST_ATTEMPT = new ConcurrentHashMap<>();
    private static final int SOURCE_SWING = 1;
    private static final int SOURCE_HIT = 2;

    private PurpleHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getTrueSource() instanceof EntityPlayerMP)) {
            return;
        }
        if (event.getSource() instanceof com.fox.entity.BlueDamageSource) {
            return; // 茈自己的伤害不算命中
        }
        if (event.getSource().getImmediateSource() != event.getSource().getTrueSource()) {
            return; // 只认直接近战
        }
        if (event.getSource().isExplosion()) {
            return; // 爆炸不算挥臂命中
        }
        EntityPlayerMP player = (EntityPlayerMP) event.getSource().getTrueSource();
        if (player.world == null || player.world.isRemote) {
            return;
        }
        if (event.getEntityLiving() == player) {
            return;
        }
        tryCast(player, SOURCE_HIT);
    }

    /** 客户端挥臂请求（由 {@link BlueHandler#onSwing} 转发）。 */
    public static void onSwing(EntityPlayerMP player) {
        if (FoxConfig.purpleRequireHit) {
            return;
        }
        tryCast(player, SOURCE_SWING);
    }

    private static void tryCast(EntityPlayerMP player, int source) {
        if (player == null || player.world == null || player.world.isRemote || player.isSpectator()) {
            return;
        }
        if (!markAttempt(player, source)) {
            return;
        }
        ItemStack stack = findStack(player);
        int level = levelOf(stack);
        if (level <= 0 || !withinActiveLimit(player)) {
            return;
        }
        BlueSettings settings = buildSettings(player, level);
        if (settings.chance < 1.0 && player.getRNG().nextDouble() >= settings.chance) {
            return;
        }
        spawn(player, level, settings);
    }

    /** 同一次攻击可能同时产生挥臂包和命中事件，2 tick 内只算一次。 */
    private static boolean markAttempt(EntityPlayerMP player, int source) {
        long now = player.world.getTotalWorldTime();
        UUID id = player.getUniqueID();
        long[] previous = LAST_ATTEMPT.get(id);
        if (previous != null) {
            if (previous[0] == now) {
                return false;
            }
            if (previous[0] + 2 >= now && previous[1] != source) {
                return false;
            }
        }
        LAST_ATTEMPT.put(id, new long[] {now, source});
        return true;
    }

    private static ItemStack findStack(EntityPlayer player) {
        ItemStack main = player.getHeldItemMainhand();
        if (levelOf(main) > 0) {
            return main;
        }
        ItemStack off = player.getHeldItemOffhand();
        if (levelOf(off) > 0) {
            return off;
        }
        return null;
    }

    /** 读取物品上的茈等级；未带词条或已损坏返回 0。 */
    public static int levelOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || ToolHelper.isBroken(stack)) {
            return 0;
        }
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, MODIFIER_ID);
        return tag == null ? 0 : ModifierNBT.readTag(tag).level;
    }

    private static boolean withinActiveLimit(EntityPlayer player) {
        int limit = FoxConfig.purpleMaxActive;
        if (limit <= 0) {
            return true;
        }
        AxisAlignedBB area = new AxisAlignedBB(
                player.posX - 128.0, player.posY - 128.0, player.posZ - 128.0,
                player.posX + 128.0, player.posY + 128.0, player.posZ + 128.0);
        List<EntityBlue> orbs = player.world.getEntitiesWithinAABB(EntityBlue.class, area);
        int count = 0;
        for (EntityBlue orb : orbs) {
            if (orb instanceof EntityPurple && orb.isOwner(player)) {
                ++count;
            }
        }
        return count < limit;
    }

    // ------------------------------------------------------------------
    // 数值解析
    // ------------------------------------------------------------------

    private static BlueSettings buildSettings(EntityPlayer player, int level) {
        int maxLevel = Math.max(1, FoxConfig.purpleMaxLevel);

        double chance = eval(FormulaEngine.PURPLE_CHANCE, player,
                vars(level, maxLevel).put("chancePerLevel", FoxConfig.purpleChancePerLevel),
                level * FoxConfig.purpleChancePerLevel);

        double distance = eval(FormulaEngine.PURPLE_DISTANCE, player,
                vars(level, maxLevel).put("distancePerLevel", FoxConfig.purpleDistancePerLevel),
                level * FoxConfig.purpleDistancePerLevel);

        double startDistance = eval(FormulaEngine.PURPLE_START, player,
                vars(level, maxLevel)
                        .put("startDistance", FoxConfig.purpleStartDistance)
                        .put("spawnDistance", distance),
                FoxConfig.purpleStartDistance);

        double speed = eval(FormulaEngine.PURPLE_SPEED, player,
                vars(level, maxLevel).put("speedPerLevel", FoxConfig.purpleSpeedPerLevel),
                level * FoxConfig.purpleSpeedPerLevel);

        double size = eval(FormulaEngine.PURPLE_SIZE, player,
                vars(level, maxLevel).put("sizePerLevel", FoxConfig.purpleSizePerLevel),
                level * FoxConfig.purpleSizePerLevel);

        double damageRatio = eval(FormulaEngine.PURPLE_DAMAGE, player,
                vars(level, maxLevel)
                        .put("ratioPerLevel", FoxConfig.purpleDamageRatioPerLevel)
                        .put("attackDamage", BlueHandler.getAttackDamage(player)),
                level * FoxConfig.purpleDamageRatioPerLevel);

        int hitInterval = evalCount(FormulaEngine.PURPLE_INTERVAL, player,
                vars(level, maxLevel)
                        .put("hitIntervalTicks", FoxConfig.purpleHitIntervalTicks),
                FoxConfig.purpleHitIntervalTicks);

        int duration = evalCount(FormulaEngine.PURPLE_DURATION, player,
                vars(level, maxLevel).put("durationTicks", FoxConfig.purpleDurationTicks),
                FoxConfig.purpleDurationTicks * level);

        // 茈没有吸引力/排斥力：radius 与 pullSpeed 都是 0（力表会直接跳过它）。
        return new BlueSettings(
                level,
                chance,
                Math.max(0.0, distance),
                Math.max(0.0, startDistance),
                Math.max(0.0, speed),
                0.0,
                0.0,
                Math.max(0.01, size),
                damageRatio,
                FoxConfig.purpleDamageTiming,
                Math.max(1, hitInterval),
                Math.max(1, duration),
                false,
                false,
                1.0);
    }

    private static Vars vars(int level, int maxLevel) {
        return Vars.of().put("level", level).put("maxLevel", maxLevel);
    }

    private static double eval(String key, EntityPlayer player, Vars vars, double fallback) {
        Double value = FormulaEngine.eval(key, player, vars);
        return value == null ? fallback : value;
    }

    private static int evalCount(String key, EntityPlayer player, Vars vars, int fallback) {
        Double value = FormulaEngine.eval(key, player, vars);
        return value == null ? fallback : FormulaEngine.toCount(value);
    }

    // ------------------------------------------------------------------
    // 生成
    // ------------------------------------------------------------------

    private static void spawn(EntityPlayerMP player, int level, BlueSettings settings) {
        Vec3d eye = player.getPositionEyes(1.0f);
        Vec3d look = player.getLookVec();
        double far = settings.spawnDistance;
        double near = Math.max(0.0, settings.stopDistance);

        // 和赫一样：玩家前方 near 格生成，朝视线末端 far 格飞出去。
        double spawnX = eye.x + look.x * near;
        double spawnY = eye.y + look.y * near;
        double spawnZ = eye.z + look.z * near;
        double targetX = eye.x + look.x * far;
        double targetY = eye.y + look.y * far;
        double targetZ = eye.z + look.z * far;

        EntityPurple orb = new EntityPurple(player.world, player, level, settings,
                spawnX, spawnY, spawnZ, targetX, targetY, targetZ,
                BlueHandler.getAttackDamage(player));
        player.world.spawnEntity(orb);
    }
}
