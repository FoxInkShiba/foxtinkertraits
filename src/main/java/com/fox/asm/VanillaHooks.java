package com.fox.asm;

import com.fox.config.FoxConfig;
import com.fox.handler.BlossomHandler;
import com.fox.handler.EssenceHandler;
import com.fox.handler.MultiLayerArmorHandler;
import com.fox.handler.SoulboundGuard;
import com.fox.handler.StarAbsorbHandler;
import com.fox.handler.TimingResolver;
import com.fox.health.HealthCapHelper;
import com.fox.health.HealthWriteHandler;
import com.fox.health.LifeContractHandler;
import com.fox.undying.UndyingHandler;
import com.fox.util.FoxFields;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;

/**
 * 原版类字节码改写的运行期钩子。
 *
 * <p>本类只做「参数转换 + 调用已有 handler」，不承载业务逻辑；所有判定都在
 * {@code com.fox.handler} / {@code com.fox.health} 里，便于阅读与测试。
 *
 * <h3>为什么用静态方法并被字节码直接调用</h3>
 * ASM 改写只负责把 {@code INVOKESTATIC} 写进目标方法的正确位置；参数与返回值类型
 * 必须和改写点当时的栈形严格一致。每个方法下方的注释写明了对应的原 Mixin 注入点。
 *
 * <h3>线程安全</h3>
 * 服务端是单线程，但一次攻击可能嵌套触发另一次攻击（反击、反伤、连锁伤害），
 * 因此“本质”的放行判定用 {@link ThreadLocal} 逐线程保存，而不是全局布尔。
 */
public final class VanillaHooks {

    /** 当前正在处理的玩家受击（防御者）。 */
    private static final ThreadLocal<EntityPlayer> PLAYER_DEFENDER = new ThreadLocal<>();
    /** 当前正在处理的玩家受击的伤害来源。 */
    private static final ThreadLocal<DamageSource> PLAYER_SOURCE = new ThreadLocal<>();

    private VanillaHooks() {
    }

    // ==================================================================
    // EntityLivingBase#attackEntityFrom(DamageSource, float)
    // ==================================================================

    /**
     * 原 Mixin：{@code MixinEntityLivingBaseAttack#fox$enterAttack}（HEAD）。
     * 压入一次“本质”判定帧。
     */
    public static void enterAttack(EntityLivingBase self) {
        EssenceHandler.enterAttack(self);
    }

    /**
     * 原 Mixin：{@code MixinEntityLivingBase#fox$reduceRawDamage}（参数改写，HEAD）。
     *
     * <p>现在同时作为效果表的 raw 乘区入口（LivingAttackEvent 的 amount 是 final，
     * 只能在这里改数值）。
     */
    public static float reduceRawDamage(EntityLivingBase self, net.minecraft.util.DamageSource source, float amount) {
        // 伤害上下文：attackEntityFrom 的整条调用链（含 damageEntity → setHealth）都在这一帧里，
        // health 阶段的脚本靠它拿回攻击者/伤害类型；exitAttack 里配对 pop。
        com.fox.effect.EffectTable.pushDamageContext(self, source);
        if (self.world == null || self.world.isRemote) {
            return amount;
        }
        // 受击侧（玩家被穿甲）和攻击侧（玩家打怪/打人）都在这里走 raw 乘区
        double dmg = com.fox.effect.EffectTable.damageRaw(self, source, amount);
        if (!(self instanceof EntityPlayer)) {
            return (float) dmg;
        }
        EntityPlayer player = (EntityPlayer) self;

        StarAbsorbHandler.captureRawDamage(player, dmg);
        dmg = MultiLayerArmorHandler.absorbRawDamage(player, dmg);

        if (TimingResolver.resolve(player, "blossom",
                FoxConfig.blossomDamageTiming, 3) == 1) {
            dmg = BlossomHandler.reduceDamage(player, dmg);
        }
        if (TimingResolver.resolve(player, "lifecontract",
                FoxConfig.lifeContractDamageTiming, 3) == 1) {
            dmg = LifeContractHandler.reduceDamage(player, dmg);
        }

        return (float) dmg;
    }

    /**
     * 原 Mixin：{@code MixinEntityLivingBaseAttack#fox$bypassLivingAttack}（{@code @Redirect}）。
     *
     * <p>仍然照常 post {@code LivingAttackEvent}，其它模组可见；被取消时若本次攻击由
     * 带“本质”的玩家发起则强制放行，后续无敌帧/护甲/减伤/死亡判定全部照常执行。
     */
    public static boolean onLivingAttack(EntityLivingBase self, DamageSource source, float amount) {
        // silent：连 LivingAttackEvent 都不发，后续原版流程（动画/无敌帧/击退/经验/图腾）照常
        if (silent(source)) {
            return true;
        }
        boolean allowed = ForgeHooks.onLivingAttack(self, source, amount);
        if (allowed) {
            return true;
        }
        // 本质放行 / only_up 伤害源不可被 LivingAttackEvent 取消
        return EssenceHandler.shouldBypass(self, source == null ? null : source.getTrueSource())
                || onlyUp(source);
    }

    /**
     * 原 Mixin：{@code MixinEntityLivingBaseAttack#fox$exitAttack}（RETURN）。
     */
    public static void exitAttack() {
        com.fox.effect.EffectTable.popDamageContext();
        EssenceHandler.exitAttack();
        com.fox.effect.EffectTable.clearAttackState();
    }

    // ==================================================================
    // EntityLivingBase#setHealth(float)
    // ==================================================================

    /**
     * 原 Mixin：{@code MixinEntityLivingBase#fox$captureRawHealthTarget}（参数改写，HEAD）。
     *
     * <p>返回原值；副作用是记录“本次写入的原始目标值”，供 {@code dataManager.set}
     * 保留过量伤害信息。
     */
    public static float captureRawHealthTarget(EntityLivingBase self, float health) {
        if (self instanceof EntityPlayer && self.world != null && !self.world.isRemote) {
            EntityPlayer player = (EntityPlayer) self;
            double target = health;
            HealthCapHelper.beginRawHealthWrite(self, target);
            MultiLayerArmorHandler.onHealthWrite(player, player.getHealth(), target);
        }
        return health;
    }

    /**
     * 原 Mixin：{@code MixinEntityLivingBase#fox$clearRawHealthTarget}（RETURN）。
     *
     * <p>正常路径的清理。拦截路径（dataManager.set 直接改写）由
     * {@link HealthWriteHandler} 自行清理，因为它跳过了 setHealth 的方法体。
     */
    public static void clearRawHealthTarget(EntityLivingBase self) {
        if (self instanceof EntityPlayer && self.world != null && !self.world.isRemote) {
            HealthCapHelper.endRawHealthWrite(self);
        }
    }

    // ==================================================================
    // EntityLivingBase#getHealth()
    // ==================================================================

    /**
     * 原 Mixin：{@code MixinEntityLivingBaseHealth#fox$clampHealthRead}（RETURN）。
     *
     * <p>不死词条现在只剩这一处效果：服务端读取血量时抬到配置下限，使死亡判定
     * （{@code attackEntityFrom} / {@code onEntityUpdate} 里的 {@code getHealth() <= 0}）
     * 看不到 0。客户端不抬升，显示以服务端同步值为准。
     */
    public static float clampHealthRead(float health, EntityLivingBase self) {
        if (!FoxConfig.undyingEnabled) {
            return health;
        }
        if (!(self instanceof EntityPlayer)) {
            return health;
        }
        if (self.world == null || self.world.isRemote) {
            return health;
        }
        return UndyingHandler.clampHealthRead((EntityPlayer) self, health);
    }

    /**
     * 原 Mixin：{@code MixinEntityLivingBase#fox$decayDeathTime}（onLivingUpdate 的 HEAD）。
     *
     * <p>与不死词条无关：实体血量恢复（&gt; 0）后，死亡动画计时每 20 tick 递减一次，
     * 避免尸体姿势长期卡住。原先被误当作不死的一部分，现已恢复为独立功能。
     */
    public static void decayDeathTime(EntityLivingBase self) {
        if (self.deathTime <= 0) {
            return;
        }
        if (self.getHealth() <= 0.0F) {
            return;
        }
        if (self.world == null) {
            return;
        }
        if (self.world.getTotalWorldTime() % 20L == 0L) {
            self.deathTime = Math.max(0, self.deathTime - 1);
        }
    }

    // ==================================================================
    // EntityDataManager#set(DataParameter, Object)
    // ==================================================================

    /**
     * 原 Mixin：{@code MixinEntityDataManager#fox$capHealthWrite}（HEAD，cancellable）。
     */
    public static boolean handleHealthWrite(EntityDataManager manager,
                                            DataParameter<?> key, Object value) {
        return HealthWriteHandler.handleHealthWrite(manager, key, value);
    }

    // ==================================================================
    // Entity#isEntityInvulnerable(DamageSource)
    // ==================================================================

    /**
     * 原 Mixin：{@code MixinEntityInvulnerable#fox$bypassInvulnerable}（HEAD，cancellable）。
     */
    public static boolean bypassInvulnerable(Entity self, DamageSource source) {
        if (source == null) {
            return false;
        }
        return EssenceHandler.shouldBypass(self, source.getTrueSource());
    }

    // ==================================================================
    // EntityPlayer#attackEntityFrom(DamageSource, float)
    // ==================================================================

    /**
     * 原 Mixin：{@code MixinEntityPlayerAttack#fox$enterAttack}（HEAD）。
     */
    public static void enterPlayerAttack(EntityPlayer self, DamageSource source) {
        PLAYER_DEFENDER.set(self);
        PLAYER_SOURCE.set(source);
        EssenceHandler.enterAttack(self);
    }

    /**
     * 原 Mixin：{@code MixinEntityPlayerAttack#fox$bypassPlayerAttack}（{@code @Redirect}）。
     */
    public static boolean onPlayerAttack(EntityLivingBase self, DamageSource source, float amount) {
        if (silent(source)) {
            return true;
        }
        boolean allowed = ForgeHooks.onPlayerAttack(self, source, amount);
        if (allowed) {
            return true;
        }
        return EssenceHandler.shouldBypass(self, source == null ? null : source.getTrueSource())
                || onlyUp(source);
    }

    /** only_up 伤害源：LivingHurt/LivingDamage 的数值只能变大、不能变小或取消。 */
    private static boolean onlyUp(DamageSource source) {
        return source instanceof com.fox.effect.FoxDamageSource
                && ((com.fox.effect.FoxDamageSource) source).isOnlyUpEvents();
    }

    /** silent 伤害源：发不发 LivingAttackEvent 由这里决定（伤害事件由 EffectHooks 负责跳过）。 */
    private static boolean silent(DamageSource source) {
        return source instanceof com.fox.effect.FoxDamageSource
                && ((com.fox.effect.FoxDamageSource) source).isSilentEvents();
    }

    /**
     * 替换原版 {@code canBlockDamageSource} 调用：把「穿甲」和「穿盾」拆开。
     * 原版只有一个 {@code isUnblockable()} 开关同时管护甲和盾，这里对
     * {@code FoxDamageSource} 改用单独的 {@code shieldPierce} 判断盾牌。
     */
    public static boolean canBlockDamageSource(EntityLivingBase self, DamageSource source) {
        if (source == null || self == null) {
            return false;
        }
        if (source instanceof com.fox.effect.FoxDamageSource) {
            com.fox.effect.FoxDamageSource fox = (com.fox.effect.FoxDamageSource) source;
            if (fox.hasShieldPierce()) {
                return false;
            }
            return shieldGeometry(self, source);
        }
        if (source.isUnblockable()) {
            return false;
        }
        return shieldGeometry(self, source);
    }

    /** 原版 {@code canBlockDamageSource} 去掉 unblockable 判断后的几何部分。 */
    private static boolean shieldGeometry(EntityLivingBase self, DamageSource source) {
        if (!self.isActiveItemStackBlocking()) {
            return false;
        }
        Vec3d location = source.getDamageLocation();
        if (location == null) {
            return false;
        }
        Vec3d look = self.getLook(1.0F);
        Vec3d dir = location.subtractReverse(new Vec3d(self.posX, self.posY, self.posZ)).normalize();
        dir = new Vec3d(dir.x, 0.0D, dir.z);
        return dir.dotProduct(look) < 0.0D;
    }

    /**
     * 替换 EntityLivingBase.onDeath 里的 {@code ForgeHooks.onLivingDeath}。
     * no_death_cancel 伤害源击杀时，其它模组取消死亡无效。
     *
     * @return true = 跳过原版死亡流程（保持被取消）；false = 正常死亡
     */
    public static boolean onLivingDeath(EntityLivingBase self, DamageSource source) {
        boolean canceled = ForgeHooks.onLivingDeath(self, source);
        if (!canceled) {
            return false;
        }
        return !(source instanceof com.fox.effect.FoxDamageSource
                && ((com.fox.effect.FoxDamageSource) source).isNoDeathCancel());
    }

    /**
     * {@code EntityPlayerMP#onDeath} 方法入口：有血死亡兜底（{@code [death] guardMode=2}）。
     *
     * <p>注入在方法最开头、连 {@code ForgeHooks.onLivingDeath} 都还没调用的位置：
     * 返回 true 时整个死亡流程直接 return，{@code LivingDeathEvent} 不会被发出，
     * 所以别的模组（哪怕同为 HIGHEST 且注册更早）的死亡监听、死亡界面包、死亡提示、
     * 掉背包、死亡统计都不会发生 —— 不依赖任何事件监听顺序。
     *
     * <p>只处理服务端玩家真实血量 &gt; 0 的情况；真死（血量 ≤ 0）放行；
     * 本模组 {@code no_death_cancel} 的效果伤害源按约定不可取消，同样放行。
     *
     * @return true = 跳过原版死亡流程；false = 正常死亡
     */
    public static boolean blockPlayerDeath(EntityPlayerMP self, DamageSource source) {
        return com.fox.health.FakeDeathGuard.blockPlayerDeath(self, source);
    }

    /**
     * 原 Mixin：{@code MixinEntityPlayerAttack#fox$bypassCreativeImmunity}（字段 {@code @Redirect}）。
     *
     * <p>原版表达式是 {@code capabilities.disableDamage && !source.canHarmInCreative()}；
     * 这里接管对 {@code disableDamage} 的读取：本质放行时把该字段视为 false，
     * 于是后续 {@code canHarmInCreative()} 也按原版短路规则执行。
     */
    public static boolean isDisableDamage(PlayerCapabilities capabilities) {
        boolean disabled = capabilities.disableDamage;
        if (!disabled) {
            return false;
        }
        EntityPlayer self = PLAYER_DEFENDER.get();
        DamageSource source = PLAYER_SOURCE.get();
        if (self != null && source != null
                && EssenceHandler.shouldBypass(self, source.getTrueSource())) {
            return false;
        }
        return true;
    }

    /**
     * 原 Mixin：{@code MixinEntityPlayerAttack#fox$exitAttack}（RETURN）。
     */
    public static void exitPlayerAttack() {
        EssenceHandler.exitAttack();
        PLAYER_DEFENDER.remove();
        PLAYER_SOURCE.remove();
    }

    // ==================================================================
    // EntityPlayer#setItemStackToSlot(EntityEquipmentSlot, ItemStack)
    // ==================================================================

    /**
     * 原 Mixin：{@code MixinEntityPlayerSlotGuard#fox$guardSlotClear}（HEAD，cancellable）。
     */
    public static boolean shouldBlockSlotClear(EntityPlayer self,
                                               EntityEquipmentSlot slot, ItemStack stack) {
        return SoulboundGuard.shouldBlockSlotClear(self, slot, stack);
    }

    // ==================================================================
    // World#spawnEntity(Entity) / WorldClient#spawnEntity(Entity)
    // ==================================================================

    /**
     * 原 Mixin：{@code MixinWorldSpawnEntityGuard#fox$guardDisarmDrop}（HEAD，cancellable）。
     *
     * <p>只处理服务端。客户端由 {@link #shouldBlockClientSpawn} 处理，原因见那里的注释。
     */
    public static boolean shouldBlockWorldSpawn(World self, Entity entityIn) {
        if (self.isRemote) {
            return false;
        }
        if (!(entityIn instanceof EntityItem)) {
            return false;
        }
        return SoulboundGuard.shouldBlockDrop(self, (EntityItem) entityIn);
    }

    /**
     * 原 Mixin：{@code MixinWorldClientSpawnEntityGuard#fox$guardDisarmDropClient}（HEAD）。
     *
     * <p>{@code WorldClient#spawnEntity} 在 {@code super.spawnEntity} 返回 false 时会把实体
     * 塞进 {@code entitySpawnQueue}，每 tick 重试 10 次、永远失败、永远塞回，形成物品喷泉。
     * 因此这里在 HEAD 直接让调用方返回 true，并先把实体标记为死亡：
     * 既不 spawn，也不进 {@code entityList} / {@code entitySpawnQueue}。
     *
     * <p>参数用 {@link World} 而不是 {@code WorldClient}，避免专用服务器加载钩子类时
     * 解析仅客户端存在的类型。
     */
    public static boolean shouldBlockClientSpawn(World self, Entity entityIn) {
        if (!(entityIn instanceof EntityItem)) {
            return false;
        }
        if (SoulboundGuard.shouldBlockDrop(self, (EntityItem) entityIn)) {
            entityIn.setDead();
            return true;
        }
        return false;
    }

    // ==================================================================
    // World#removeEntity(Entity) / removeEntityDangerously(Entity)
    // ==================================================================

    /**
     * 不死玩家的存在性主防线：取消“把玩家移出实体表”。
     *
     * <p>只拦“在线、连接开着、仍在 PlayerList、且维度一致”的玩家，放行原版自己的
     * 合法移除路径：
     * <ul>
     *   <li><b>下线</b>：{@code PlayerList.playerLoggedOut} 调 {@code World.removeEntity}，
     *       此时网络连接已关闭；</li>
     *   <li><b>重生</b>：{@code recreatePlayerEntity} 会先把玩家移出 {@code playerEntityList}
     *       再调 {@code removeEntityDangerously}；</li>
     *   <li><b>换维度</b>：{@code transferPlayerToDimension} 先把
     *       {@code player.dimension} 改成目标维度，再对旧世界调
     *       {@code removeEntityDangerously}，因此维度与当前 world 不一致。</li>
     * </ul>
     *
     * <p>同一个钩子也挂在 {@code WorldServer#onEntityRemoved} 上：{@code World#updateEntities}
     * 的死亡清理块会用 “chunk.removeEntity + loadedEntityList.remove + onEntityRemoved”
     * 直接删掉 {@code isDead} 的实体，绕开 {@code removeEntity}。若只拦 removeEntity，
     * 结果就是玩家被 untrack（客户端收到 destroy 包后只剩一个不再更新的假模型）、
     * 同时从 {@code entitiesById} 消失（左键攻击按 id 找不到目标）。
     */
    public static boolean blockEntityRemoval(Entity entityIn) {
        if (!(entityIn instanceof EntityPlayerMP)) {
            return false;
        }
        EntityPlayerMP player = (EntityPlayerMP) entityIn;
        if (player.world == null || player.world.isRemote) {
            return false;
        }
        if (!UndyingHandler.hasUndying(player)) {
            return false;
        }
        MinecraftServer server = player.getServer();
        if (server == null || server.getPlayerList() == null) {
            return false;
        }
        // 重生：原版在调用 removeEntityDangerously 之前已经把它从 PlayerList 移除。
        if (!server.getPlayerList().getPlayers().contains(player)) {
            return false;
        }
        // 下线：连接已经关闭；不能拦，否则玩家会永久留在世界里。
        if (player.connection == null || !player.connection.netManager.isChannelOpen()) {
            return false;
        }
        // 换维度：dimension 已切成目标维度，而 world 还是旧世界。
        if (player.dimension != player.world.provider.getDimension()) {
            return false;
        }
        return true;
    }

    /**
     * 区块表删除入口的守卫。
     *
     * <p>有些模组（黄金之秋的 {@code MeteoriteSword#killutil}）在
     * {@code removeEntityDangerously} 之后还会直接
     * {@code chunk.removeEntity(player)}，绕过 World 层。这里用同一套条件再拦一次，
     * 否则玩家虽然还在 {@code playerEntities}/loaded 表里，却不再能被 AABB 查询命中。
     */
    public static boolean blockChunkRemoval(Entity entityIn) {
        return blockEntityRemoval(entityIn);
    }

    // ------------------------------------------------------------------
    // 鞘翅飞行
    // ------------------------------------------------------------------

    /**
     * 替换 {@code EntityLivingBase#updateElytra} 中胸甲 {@code ItemStack#getItem()} 的返回值。
     * 带鞘翅飞行词条的胸甲会被伪装成 {@code Items.ELYTRA}，让原版写死的比较通过。
     */
    public static net.minecraft.item.Item flightItem(ItemStack stack) {
        return com.fox.elytra.ElytraFlight.flightItem(stack);
    }

    /** 替换 {@code ItemElytra.isUsable(ItemStack)}：原版鞘翅与匠魂盔甲耐久都支持。 */
    public static boolean isFlightUsable(ItemStack stack) {
        return com.fox.elytra.ElytraFlight.isFlightUsable(stack);
    }

    /** 在 {@code EntityLivingBase#travel} 鞘翅分支的原版阻力乘法之后追加等级修正。 */
    public static void applyElytraDrag(EntityLivingBase entity) {
        com.fox.elytra.ElytraFlight.applyDrag(entity);
    }

    /** 替换 {@code Entity#turn} 里的 {@code MathHelper.clamp(pitch, -90, 90)}。 */
    public static float adjustTurnPitch(float pitch, float min, float max) {
        return com.fox.elytra.ElytraFlight.adjustTurnPitch(pitch, min, max);
    }

    /**
     * 替换 {@code Entity#getVectorForRotation(float,float)}（{@code func_174806_f}）的返回值：
     * 本词条滑翔解锁俯仰时改用 double 精度计算，避免 1.12.2 的 sin/cos 查找表在特定角度
     * 返回精确 0 导致 {@code travel} 里 {@code 0/0} 产生 NaN（位置 X/Z 永久损坏、非法移动包被踢）。
     * 返回 null 时继续走原版实现。
     */
    public static net.minecraft.util.math.Vec3d fixedRotationVector(
            Entity entity, float pitch, float yaw) {
        return com.fox.elytra.ElytraFlight.fixedRotationVector(entity, pitch, yaw);
    }

    /**
     * 替换 {@code NetHandlerPlayServer#processEntityAction} 里 {@code START_FALL_FLYING}
     * 分支的 {@code EntityPlayerMP#setElytraFlying()}：
     * 穿推进器靴子并蹲下时跳过（蹲下留给推进器的纯垂直推进手势），其余情况保持原版行为。
     */
    public static void maybeSetElytraFlying(EntityPlayerMP player) {
        com.fox.thruster.ThrusterFlight.setElytraFlyingIfAllowed(player);
    }

    /** {@code Entity#setPositionAndRotation} 入口：记录正在处理的实体。 */
    public static void enterPositionSet(Entity entity) {
        com.fox.elytra.ElytraFlight.enterPositionSet(entity);
    }

    /** 替换 {@code Entity#setPositionAndRotation} 里的 {@code MathHelper.clamp(pitch, -90, 90)}。 */
    public static float adjustPositionPitch(float pitch, float min, float max) {
        return com.fox.elytra.ElytraFlight.adjustPositionPitch(pitch, min, max);
    }

    /**
     * 替换 {@code NetHandlerPlayServer#processPlayer} 里“moved wrongly”判定的
     * {@code EntityPlayerMP#isInvulnerableDimensionChange()}：
     * 本词条滑翔中的玩家跳过该位置拉回/告警。
     */
    public static boolean skipPositionCorrection(EntityPlayerMP player) {
        return player != null
                && player.isElytraFlying()
                && com.fox.elytra.ElytraFlight.hasFlight(player);
    }

    /** {@code Entity#turn} 入口：记录旋转前后值。 */
    public static void beginTurn(Entity entity) {
        com.fox.elytra.ElytraFlight.beginTurn(entity);
    }

    /** {@code Entity#turn} 返回前：倒飞时把鼠标输入取反。 */
    public static void endTurn(Entity entity) {
        com.fox.elytra.ElytraFlight.endTurn(entity);
    }
}
