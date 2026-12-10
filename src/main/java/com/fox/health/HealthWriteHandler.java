package com.fox.health;

import com.fox.config.FoxConfig;
import com.fox.handler.BlossomHandler;
import com.fox.handler.MultiLayerArmorHandler;
import com.fox.handler.SansHandler;
import com.fox.handler.StarAbsorbHandler;
import com.fox.handler.TimingResolver;
import com.fox.util.FoxFields;
import com.fox.undying.UndyingHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.EntityDataManager;

/**
 * 血量写入拦截（原 {@code MixinEntityDataManager} 的方法体）。
 *
 * <p>由 {@code com.fox.asm.VanillaTransformer} 在 {@code EntityDataManager.set} 的头部调用：
 * 返回 {@code true} 表示本次写入已在本类内处理完（等价于原 Mixin 的 {@code ci.cancel()}），
 * 返回 {@code false} 表示放行原方法。
 *
 * <p>之所以把逻辑搬到这里而不是留在 ASM 代码里，是因为这段包含多层词条结算，必须保持可读、
 * 可用 {@code javac} 检查；ASM 侧只保留一次调用和一个条件返回。
 *
 * <h3>原 Mixin 注释中记录的关键约束（迁移时逐条保留）</h3>
 * <ul>
 *   <li>不在 {@code value <= 0} 时放行初始化写入：否则外部直接
 *       {@code dataManager.set(HEALTH, 0)} 会绕过所有减伤；</li>
 *   <li>{@code rawTarget} 只在“本次写入被 clamp 成 0 且原始值为负”时采用，
 *       避免读到上一次残留的陈旧值；</li>
 *   <li>多层护甲模式 3 必须用 {@code current - adjusted} 作为损失量，
 *       不能写成 {@code -adjusted}（否则濒死时永远打不死）；</li>
 *   <li>最终上限不能夹到 {@code current}，否则治疗也涨不上去。</li>
 * </ul>
 */
public final class HealthWriteHandler {

    private HealthWriteHandler() {
    }

    /**
     * @return {@code true} 表示已处理（调用方应直接返回，不再执行原方法）。
     */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    public static boolean handleHealthWrite(EntityDataManager manager,
                                            DataParameter<?> key, Object value) {
        // dataManager.set 是极高频路径：先比 key（无反射），只有血量写入才读 entity。
        if (key != FoxFields.getHealthKey()) {
            return false;
        }
        final Entity entity = FoxFields.getEntity(manager);
        if (!(entity instanceof EntityPlayer)) {
            return false;
        }
        EntityPlayer player = (EntityPlayer) entity;
        if (player.world == null || player.getGameProfile() == null) {
            return false;
        }
        if (!(value instanceof Float)) {
            return false;
        }

        if (player.world.isRemote) {
            // 客户端只保留 EntityPlayerSP 的本地写入，其余玩家一律以服务端同步为准。
            return !"net.minecraft.client.entity.EntityPlayerSP".equals(player.getClass().getName());
        }

        if (HealthCapHelper.isProcessing()) {
            return false;
        }

        // 这里不再对 value <= 0 做「初始化放行」。
        //
        // 原实现只要 rawTarget 为空就直接 return（用于避开复活/克隆期间
        // 「新实体还没拿到存档血量，先写入 0」的假死）。但别的模组/命令直接
        // dataManager.set(HEALTH, 0) 时同样没有 rawTarget，结果半神 / 乌龟 /
        // 残命之契模式 3 根本没有机会削减这次向下修改，表现就是「设置生命值 0 必死」。
        //
        // 初始化写入也走完整链路：没有词条时 adjusted 仍是 0，行为与原版一致；
        // 有词条时由各 handler 自己决定是否把目标抬回正数。
        double target = (Float) value;
        // 不死兜底：即使有路径绕过 EntityUndyingPlayerMP.setHealth 直接写 dataManager，
        // 也不允许把 Health 参数写成 0；否则客户端会收到 0 并播放死亡/移除实体。
        if (UndyingHandler.hasUndying(player)) {
            double min = Math.max(0.0, Math.min(FoxConfig.undyingMinHealth, player.getMaxHealth()));
            if (target < min) {
                target = min;
            }
        }
        Double rawTarget = HealthCapHelper.consumeRawHealthTarget(player);
        // 只在「确实需要保留过量伤害」时才用 rawTarget。
        //
        // rawTarget 的唯一不可替代用途：原版 setHealth 会 clamp(health, 0, maxHealth)，
        // 把 -40 变成 0，丢失了「过量伤害」信息；只有这种负数场景才需要它。
        //
        // 但 rawTarget 只在 setHealth 路径（参数改写）生成。若别的 mod 直接调用
        // dataManager.set(HEALTH, ...) 绕过 setHealth，队列里可能残留上一次的值，
        // 无条件覆盖会让血量按陈旧值计算 —— 表现为随机出现的血量/饥饿不同步。
        // 因此这里加两道校验：只有「本次写入被 clamp 成 0」且「rawTarget 为负」才采用。
        if (rawTarget != null && rawTarget < 0.0 && target <= 0.0) {
            target = rawTarget;
        }
        double current = player.getHealth();
        double adjusted = target;

        StarAbsorbHandler.captureAndAccumulateHealthWrite(player, current, adjusted);

        // 效果表：生命值写入乘区（脚本减伤先于本模组所有生命值写入减伤结算，
        // 半神 / 乌龟 / 落花 / 残命 / 多层护盾之后都基于脚本处理后的值）。
        double netDamage = current - adjusted;
        double netAfterEffects = com.fox.effect.EffectTable.dispatchHealth(player, netDamage);
        if (netAfterEffects != netDamage) {
            adjusted = current - netAfterEffects;
        }

        final boolean hasSans = SansHandler.hasSans(player);
        SansHandler.clearRollState();
        if (hasSans) {
            adjusted = SansHandler.applyDodgePath2(player, current, adjusted);
        }

        if (TimingResolver.resolve(player, "blossom",
                FoxConfig.blossomDamageTiming, 3) == 3) {
            adjusted = BlossomHandler.reduceHealthTarget(player, current, adjusted);
        }
        if (TimingResolver.resolve(player, "lifecontract",
                FoxConfig.lifeContractDamageTiming, 3) == 3) {
            boolean suppress = hasSans && FoxConfig.sansLifeContractBeforeSans;
            if (suppress) {
                SansHandler.setSuppressLock(player, true);
            }
            try {
                adjusted = LifeContractHandler.reduceHealthTarget(player, current, adjusted);
            } finally {
                if (suppress) {
                    SansHandler.setSuppressLock(player, false);
                }
            }
        }

        if (HealthCapHelper.isTurtleActive(player)) {
            if (FoxConfig.turtleStackWithDemigod) {
                adjusted = HealthCapHelper.applyDemigod(player, adjusted);
            }
            adjusted = HealthCapHelper.applyTurtle(player, adjusted);
        } else {
            adjusted = HealthCapHelper.applyDemigod(player, adjusted);
        }

        double maxHealth = player.getMaxHealth();
        int mlTiming = TimingResolver.resolve(player, "multilayerarmor",
                FoxConfig.multiLayerDamageTiming, 4);

        // 多层护甲抵挡：两个模式都基于「减伤之后」的 adjusted，
        // 否则护盾会按未减伤的原始伤害被扣光（半神 / 乌龟 / 落花之情 / 残命之契的减伤全白费）。
        //
        // 两者只在「目标血量变负（会致死）」时才真正分道扬镳：
        //
        //   模式 3：按设置值本身扣盾；统一按实际损失 current - adjusted 扣盾，
        //           目标为负时这个值包含过量伤害，所以 1 血挨 -40 要扣 41 盾，
        //           盾不够时剩余伤害继续扣血（会死）。
        //
        //   模式 4：先把设置值夹到 [0, maxHealth]，只按「实际会掉的血」扣盾。
        //           1 血挨 -40，最多只会掉 1 点血，因此只扣 1 盾。
        double targetLoss;
        if (mlTiming != 3 && mlTiming != 4) {
            // 模式 1 / 2 在更早的阶段（attackEntityFrom / LivingHurtEvent）就已经扣过盾，
            // 这里不能再扣一次。
            targetLoss = 0.0;
        } else if (adjusted >= current) {
            // 治疗 / 不变：没有伤害要抵，护盾不参与。
            targetLoss = 0.0;
        } else if (mlTiming == 4) {
            double clamped = Math.max(0.0, Math.min(maxHealth, adjusted));
            targetLoss = Math.max(0.0, current - clamped);
        } else {
            // 模式 3：按「真实损失量」扣盾，过量伤害也算进去。
            //
            // 注意这里必须是 current - adjusted，不能写成 -adjusted。
            // adjusted 为负时它只是「溢出量」（例如 10 血挨 10.06 伤害，adjusted=-0.06），
            // 若 targetLoss 取 -adjusted，最终 finalTarget 会变成
            // current - 0.06 = 9.94，等于把已经损失的血又加了回来：
            // 表现是濒死时每下只掉 0.06 / 0.12 / 0.25 / 0.5 ... 永远打不死。
            targetLoss = current - adjusted;
            if (targetLoss < 0.0) {
                targetLoss = 0.0;
            }
        }
        double shieldUsed = MultiLayerArmorHandler.absorbAmount(player, targetLoss);

        // 抵消后的目标血量：
        //   治疗时直接用 adjusted；受伤时从当前血量扣掉「未被护盾抵消的那部分」。
        double finalTarget = (targetLoss <= 0.0)
                ? adjusted
                : current - (targetLoss - shieldUsed);

        // 最后才夹取到原版合法范围。
        //
        // 注意：这里不能把上限夹到 current。由于 MultiLayerArmorHandler.absorbAmount
        // 会把护盾池里扣掉的部分加回去，若上限取 current 就会把「治疗」也一起封死
        // （回血永远只能回到当前值，生命值再也涨不上去）。
        finalTarget = Math.max(0.0, Math.min(maxHealth, finalTarget));
        finalTarget = LifeContractHandler.limitHealthTarget(player, finalTarget);

        float written = (float) finalTarget;
        if (written == (Float) value) {
            // 不拦截时原版 setHealth 会正常返回，理论上 setHealth 的 RETURN 注入会清理
            // rawTarget；但 dataManager.set 也可能被别的 mod 直接调用（绕过 setHealth），
            // 那时没有任何 RETURN 注入可依赖，rawTarget 会残留到下一次写入并被误用。
            // 这里主动清理一次。
            HealthCapHelper.endRawHealthWrite(player);
            return false;
        }

        HealthCapHelper.enterProcessing();
        try {
            manager.set((DataParameter) key, (Object) written);
        } finally {
            HealthCapHelper.exitProcessing();
            // 拦截路径跳过了 setHealth 的方法体，因此 EntityLivingBase 那边的
            // RETURN 注入不会执行。必须在这里主动清理本次的 rawTarget，
            // 否则它会残留到下一次写入，被误当成「本次的原始目标值」。
            HealthCapHelper.endRawHealthWrite(player);
        }
        return true;
    }
}
