package com.fox.effect;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/**
 * 传给 effects.js 的上下文对象。
 *
 * <p>字段一律 public，Nashorn 里直接写 {@code e.level}、{@code e.damage}；
 * 需要参数或实体的方法用 {@code e.xxx(...)}。
 */
public final class EffectContext {

    private static final Logger LOG = LogManager.getLogger("FoxTinkerTraits/Effects");
    private static final Random RANDOM = new Random();

    // ---------------- 绑定信息 ----------------
    public String type = "";
    public String phase = "";
    public String trait = "";

    // ---------------- 通用 Forge 事件（onForge） ----------------
    /** 原始 Forge 事件对象；脚本可以直接调用 Forge 事件类自己的方法。 */
    public Object event;
    public String eventName = "";
    public String eventClass = "";
    /** 逻辑端：server / client。 */
    public String eventSide = "";
    public boolean eventCancelable;
    public boolean eventCanceled;
    public boolean eventHasResult;
    /** 事件涉及的原始实体/世界/位置（可能为 null，实体方法名生产环境是 SRG）。 */
    public Entity entity;
    /** 状态快照（纯数据，脚本直接用 e.playerState.sneaking 等）。 */
    public EntityState playerState = new EntityState();
    public EntityState attackerState = new EntityState();
    public EntityState victimState = new EntityState();
    public EntityState entityState = new EntityState();
    public EntityLivingBase living;
    public World world;
    public BlockPos pos;    /** 事件位置（pos 不为空时同步；BlockPos 的方法名生产环境是 SRG，脚本用这三个字段）。 */
    public int x;
    public int y;
    public int z;
    /** TickEvent 的阶段：START / END（其它事件为空）。 */
    public String tickPhase = "";
    /** 事件涉及实体的注册名 / 类型 / 血量（可能为空）。 */
    public String entityId = "";
    public String entityType = "none";
    public double entityHealth;
    public double entityMaxHealth;
    /** 伤害类事件自带的伤害源。 */
    public DamageSource source;

    // ---------------- 数值 ----------------
    public double damage;
    public double value;
    public double original;
    public long level;
    /** 命中物品里的单件最高等级（多件只生效一次时用它）。 */
    public long levelMax;
    /** 强化点数合计（锋利/急速的 current）。 */
    public long current;
    /** 强化次数合计：锋利/急速看 current，材料词条按 1 次算（levelMode "count"）。 */
    public long count;
    /** 命中件数。 */
    public long pieces;
    public double roll;
    /** 本次攻击是否为匠魂暴击（暴击判定在 ToolHelper 里，含词条 isCriticalHit）。 */
    public boolean crit;
    /** nbt 模式下当前词条原始 tag（供 data 用）。 */
    NBTTagCompound traitTag;

    // ---------------- 伤害信息 ----------------
    public String damageType = "";
    /** 自定义伤害标签（逗号分隔，来自附加伤害/攻击类型）。 */
    public String damageTags = "";
    /** 伤害源类名（其它模组自定义 DamageSource 时可以用来识别）。 */
    public String damageSourceClass = "";
    /** 直接来源（弹射物/法术实体）；纯 MAGIC/摔落等没有来源时为空。 */
    public String immediateSourceId = "";
    public String immediateSourceType = "none";
    public String immediateSourceClass = "";
    /** 直接来源和真正来源不是同一个实体（如法术弹射物）→ 间接伤害。 */
    public boolean isIndirectDamage;
    /** 不是间接伤害（直接命中/无来源环境伤害）。 */
    public boolean isDirectDamage;
    /** 连真正来源都没有（原版 MAGIC、FALL、DROWN 等）。 */
    public boolean isSourcelessDamage;
    public boolean isProjectile;
    public boolean isExplosion;
    public boolean isFire;
    public boolean isMagic;
    /** 直接魔法：带 magic 标记且不是间接伤害（含无来源的 MAGIC）。 */
    public boolean isDirectMagic;
    /** 间接魔法：带 magic 标记且 immediateSource != trueSource（法术弹射物/法术实体）。 */
    public boolean isIndirectMagic;
    public boolean isAbsolute;
    public boolean isUnblockable;
    /** 穿甲（护甲计算跳过；armor_pierce / unblockable / absolute）。 */
    public boolean isArmorPierce;
    /** 穿盾（盾牌格挡跳过；shield_pierce / unblockable / absolute）。 */
    public boolean isShieldPierce;
    /** 原版 absolute 语义：只跳抗性/保护附魔、不穿护甲（enchant_bypass / absolute_only）。 */
    public boolean isEnchantPierce;
    /** 伤害可以在创造模式生效（creative）。 */
    public boolean canHarmCreative;
    /** 玩家受伤按难度缩放（difficulty / scaled）。 */
    public boolean isDifficultyScaled;
    /** 按荆棘伤害处理（thorns）。 */
    public boolean isThorns;
    public boolean isCreative;

    // ---------------- 攻击者 ----------------
    public String attackerId = "";
    public String attackerType = "none";
    /** 攻击者唯一 UUID（追踪单个实体用；没有则空）。 */
    public String attackerUid = "";
    public boolean attackerIsUndead;
    public boolean attackerIsBoss;
    public double attackerHealth;
    public double attackerMaxHealth;

    // ---------------- 被打者 ----------------
    public String victimId = "";
    public String victimType = "none";
    /** 被打者唯一 UUID（按单个敌人计数用；没有则空）。 */
    public String victimUid = "";
    public boolean victimIsPlayer;
    public boolean victimIsUndead;
    public boolean victimIsBoss;
    public double victimHealth;
    public double victimMaxHealth;

    // ---------------- 玩家自身 ----------------
    public double health;
    public double maxHealth;
    public double armor;
    public long foodLevel;
    public double saturation;
    public double speed;
    /** 玩家当前是否着火（身上有火焰 tick）。 */
    public boolean burning;

    // ---------------- 对手（通用变量里的 target*） ----------------
    public double targetHealth;
    public double targetMaxHealth;
    public double targetArmor;
    public double targetSpeed;
    public double relativeSpeed;

    // ---------------- 动量（格/tick） ----------------
    /** 自己（玩家）的水平动量。 */
    public double momentum;
    public double momentumX;
    public double momentumY;
    public double momentumZ;
    /** 对手的水平动量。 */
    public double targetMomentum;
    public double targetMomentumX;
    public double targetMomentumY;
    public double targetMomentumZ;

    // ---------------- 工具/护甲原生面板 ----------------
    public double toolCutoff;
    public double toolDamagePotential;
    public double toolAttackStat;
    public double toolActualAttack;
    public double toolAttackSpeed;
    public double toolMiningSpeed;
    public double toolHarvestLevel;
    public double toolDurabilityMax;
    public double toolDurabilityCurrent;
    public double toolDrawSpeed;
    public double toolRange;
    public double toolBonusDamage;
    public double armorDefenseTotal;
    public double armorToughnessTotal;

    // ---------------- 当前正在处理的药水（potionEdit 用） ----------------
    public String potionId = "";
    public long potionDuration;
    public long potionAmplifier;
    public boolean potionHarmful;
    public boolean potionBeneficial;

    /** 当前主角（玩家）。 */
    public EntityPlayer player;
    /** 当前攻击者（可能有）。 */
    public EntityLivingBase attacker;
    /** 当前被打者（可能有）。 */
    public EntityLivingBase victim;

    /** 供 traitLevel 查询用的索引（可能为 null）。 */
    java.util.Map<String, TraitIndex.Info> index;

    void reset() {
        type = "";
        phase = "";
        trait = "";
        event = null;
        eventName = "";
        eventClass = "";
        eventSide = "";
        eventCancelable = false;
        eventCanceled = false;
        eventHasResult = false;
        entity = null;
        playerState.reset();
        attackerState.reset();
        victimState.reset();
        entityState.reset();
        living = null;
        world = null;
        pos = null;
        x = 0;
        y = 0;
        z = 0;
        tickPhase = "";
        entityId = "";
        entityType = "none";
        entityHealth = 0.0;
        entityMaxHealth = 0.0;
        source = null;
        damage = 0.0;
        value = 0.0;
        original = 0.0;
        level = 0;
        levelMax = 0;
        current = 0;
        count = 0;
        pieces = 0;
        roll = 0.0;
        crit = false;
        traitTag = null;
        damageType = "";
        damageTags = "";
        damageSourceClass = "";
        immediateSourceId = "";
        immediateSourceType = "none";
        immediateSourceClass = "";
        isIndirectDamage = false;
        isDirectDamage = false;
        isSourcelessDamage = false;
        isProjectile = false;
        isExplosion = false;
        isFire = false;
        isMagic = false;
        isDirectMagic = false;
        isIndirectMagic = false;
        isAbsolute = false;
        isUnblockable = false;
        isArmorPierce = false;
        isShieldPierce = false;
        isEnchantPierce = false;
        canHarmCreative = false;
        isDifficultyScaled = false;
        isThorns = false;
        isCreative = false;
        attackerId = "";
        attackerType = "none";
        attackerUid = "";
        attackerIsUndead = false;
        attackerIsBoss = false;
        attackerHealth = 0.0;
        attackerMaxHealth = 0.0;
        victimId = "";
        victimType = "none";
        victimUid = "";
        victimIsPlayer = false;
        victimIsUndead = false;
        victimIsBoss = false;
        victimHealth = 0.0;
        victimMaxHealth = 0.0;
        health = 0.0;
        maxHealth = 0.0;
        armor = 0.0;
        foodLevel = 0;
        saturation = 0.0;
        speed = 0.0;
        burning = false;
        targetHealth = 0.0;
        targetMaxHealth = 0.0;
        targetArmor = 0.0;
        targetSpeed = 0.0;
        relativeSpeed = 0.0;
        momentum = 0.0;
        momentumX = 0.0;
        momentumY = 0.0;
        momentumZ = 0.0;
        targetMomentum = 0.0;
        targetMomentumX = 0.0;
        targetMomentumY = 0.0;
        targetMomentumZ = 0.0;
        toolCutoff = 0.0;
        toolDamagePotential = 0.0;
        toolAttackStat = 0.0;
        toolActualAttack = 0.0;
        toolAttackSpeed = 0.0;
        toolMiningSpeed = 0.0;
        toolHarvestLevel = 0.0;
        toolDurabilityMax = 0.0;
        toolDurabilityCurrent = 0.0;
        toolDrawSpeed = 0.0;
        toolRange = 0.0;
        toolBonusDamage = 0.0;
        armorDefenseTotal = 0.0;
        armorToughnessTotal = 0.0;
        potionId = "";
        potionDuration = 0;
        potionAmplifier = 0;
        potionHarmful = false;
        potionBeneficial = false;
        player = null;
        attacker = null;
        victim = null;
        index = null;
    }

    // ------------------------------------------------------------------
    // 暴露给脚本的方法
    // ------------------------------------------------------------------

    public boolean hasEffect(String id) {
        return player != null && potionOf(id) != null && player.isPotionActive(potionOf(id));
    }

    public boolean attackerHasEffect(String id) {
        Potion potion = potionOf(id);
        return potion != null && attacker != null && attacker.isPotionActive(potion);
    }

    public boolean victimHasEffect(String id) {
        Potion potion = potionOf(id);
        return potion != null && victim != null && victim.isPotionActive(potion);
    }

    /** 自己身上某药水的剩余时长（tick，没有则 0）。 */
    public long effectDuration(String id) {
        PotionEffect effect = effectOf(player, id);
        return effect == null ? 0L : (long) effect.getDuration();
    }

    /** 自己身上某药水的等级（0 基，没有则 -1）。 */
    public long effectAmplifier(String id) {
        PotionEffect effect = effectOf(player, id);
        return effect == null ? -1L : (long) effect.getAmplifier();
    }

    /** 攻击者身上某药水的剩余时长（tick，没有则 0）。 */
    public long attackerEffectDuration(String id) {
        PotionEffect effect = effectOf(attacker, id);
        return effect == null ? 0L : (long) effect.getDuration();
    }

    /** 攻击者身上某药水的等级（0 基，没有则 -1）。 */
    public long attackerEffectAmplifier(String id) {
        PotionEffect effect = effectOf(attacker, id);
        return effect == null ? -1L : (long) effect.getAmplifier();
    }

    /** 被打者身上某药水的剩余时长（tick，没有则 0）。 */
    public long victimEffectDuration(String id) {
        PotionEffect effect = effectOf(victim, id);
        return effect == null ? 0L : (long) effect.getDuration();
    }

    /** 被打者身上某药水的等级（0 基，没有则 -1）。 */
    public long victimEffectAmplifier(String id) {
        PotionEffect effect = effectOf(victim, id);
        return effect == null ? -1L : (long) effect.getAmplifier();
    }

    public long traitLevel(String identifier) {
        if (index == null || identifier == null) {
            return 0;
        }
        TraitIndex.Info info = index.get(identifier);
        return info == null ? 0 : info.level;
    }

    public long maxTraitLevel(String... identifiers) {
        long best = 0;
        if (index != null && identifiers != null) {
            for (String id : identifiers) {
                TraitIndex.Info info = index.get(id);
                if (info != null && info.level > best) {
                    best = info.level;
                }
            }
        }
        return best;
    }

    /** 再抽一个独立随机数（短写里的 roll 在一次触发内固定）。 */
    public double random() {
        return RANDOM.nextDouble();
    }

    // ---------------- 通用 Forge 事件辅助 ----------------

    /** 取消当前事件（不可取消的事件忽略）。 */
    public void cancel() {
        if (event instanceof Event && ((Event) event).isCancelable()) {
            ((Event) event).setCanceled(true);
            eventCanceled = true;
        }
    }

    /** 取消取消状态。 */
    public void uncancel() {
        if (event instanceof Event && ((Event) event).isCancelable()) {
            ((Event) event).setCanceled(false);
            eventCanceled = false;
        }
    }

    /** 设置事件 Result：deny / default / allow（没有 Result 的事件忽略）。 */
    public void setResult(String value) {
        if (!(event instanceof Event) || !((Event) event).hasResult() || value == null) {
            return;
        }
        try {
            ((Event) event).setResult(Event.Result.valueOf(value.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ignored) {
            // 写错就忽略，避免脚本一个拼写错误刷屏
        }
    }

    /** 当前事件 Result 的小写名（没有则空串）。 */
    public String result() {
        if (!(event instanceof Event)) {
            return "";
        }
        Event.Result r = ((Event) event).getResult();
        return r == null ? "" : r.name().toLowerCase(Locale.ROOT);
    }

    /** 伤害/治疗类事件改数值；同时同步 e.damage。 */
    public void setAmount(double value) {
        damage = value;
        if (event instanceof LivingHurtEvent) {
            ((LivingHurtEvent) event).setAmount((float) value);
        } else if (event instanceof LivingDamageEvent) {
            ((LivingDamageEvent) event).setAmount((float) value);
        } else if (event instanceof LivingHealEvent) {
            ((LivingHealEvent) event).setAmount((float) value);
        }
    }

    /** 当前伤害是否带某个自定义标签（附加伤害/攻击类型里写的 tags）。 */
    public boolean hasDamageTag(String tag) {
        if (tag == null || tag.isEmpty() || damageTags == null || damageTags.isEmpty()) {
            return false;
        }
        for (String s : damageTags.split("[,;|]")) {
            if (s.trim().equalsIgnoreCase(tag.trim())) {
                return true;
            }
        }
        return false;
    }

    /** 读本词条 NBT 里的任意数值/字符串字段（没有则 0）。 */
    public double data(String key) {
        if (traitTag == null || key == null) {
            return 0.0;
        }
        if (traitTag.hasKey(key + "f")) {
            return traitTag.getFloat(key);
        }
        if (traitTag.hasKey(key, 99)) {
            return traitTag.getInteger(key);
        }
        if (traitTag.hasKey(key, 8)) {
            try {
                return Double.parseDouble(traitTag.getString(key));
            } catch (NumberFormatException ignored) {
                return 0.0;
            }
        }
        return 0.0;
    }

    // ---------------- 跨 tick 计数器 ----------------
    // 按「玩家 + 当前词条」隔离，只在服务端内存里；退出登录/重进服务器归零。
    // 用于延迟生效、连击层数、冷却等需要跨 tick 记状态的效果。

    /**
     * 服务端世界总时间（tick）。同一存档所有维度一致，/time set 不影响，
     * 随存档持久；适合做「冷却到点没有」的绝对时间戳。
     */
    public long time() {
        if (player == null || player.world == null) {
            return 0L;
        }
        return player.world.getTotalWorldTime();
    }

    /**
     * 直接给当前玩家物品，格式同 giveItem（modid:item[:count][:meta][:{SNBT}]、ore:xxx）。
     * 超过单组上限时自动拆成多组；单次最多 4096 个（防脚本误写超大数）。
     * 客户端、无玩家时忽略；背包满时掉在脚下。
     * 例：e.give("contenttweaker:sentient_circuit", 100)
     */
    public boolean give(String item, long amount) {
        if (player == null || player.world == null || player.world.isRemote
                || item == null || item.isEmpty()) {
            return false;
        }
        try {
            long total = amount > 0 ? Math.min(4096L, amount) : 0L;
            ItemStack base = ItemSpec.parse(item, total > 0 ? 1 : 0);
            if (base.isEmpty()) {
                LOG.warn("[效果表] e.give 物品解析失败：{}", item);
                return false;
            }
            if (total <= 0) {
                if (!player.inventory.addItemStackToInventory(base)) {
                    player.dropItem(base, false);
                }
                return true;
            }
            int max = Math.max(1, base.getMaxStackSize());
            boolean any = false;
            while (total > 0) {
                int n = (int) Math.min(max, total);
                ItemStack stack = base.copy();
                stack.setCount(n);
                if (!player.inventory.addItemStackToInventory(stack)) {
                    player.dropItem(stack, false);
                }
                total -= n;
                any = true;
            }
            return any;
        } catch (Throwable t) {
            LOG.warn("[效果表] e.give 执行失败：{}", t.toString());
            return false;
        }
    }

    // ---------------- 生命值 ----------------

    /**
     * 给当前玩家回血（例：{@code e.heal(4 * e.level)}）。
     *
     * <p>走原版 {@code EntityLivingBase#heal}：会触发 {@code LivingHealEvent}（其它模组的治疗加成
     * / 本模组半神 halveHealing 都会照常参与），并自动夹到生命上限。只接受正数；
     * 扣血 / 指定血量用 {@code e.setHealth}。
     *
     * @return 是否真的执行（客户端、玩家已死、参数非法时为 false）
     */
    public boolean heal(double amount) {
        return healEntity(player, amount);
    }

    /** 给任意实体回血（{@code e.attacker} / {@code e.victim} / {@code e.living} 等）。 */
    public boolean heal(EntityLivingBase target, double amount) {
        return healEntity(target, amount);
    }

    /**
     * 把当前玩家的生命值直接设为 value（例：{@code e.setHealth(e.maxHealth * 0.5)}）。
     *
     * <p>数值会夹到 0 ~ 生命上限；玩家走本模组正常的生命值写入链路
     * （半神 / 尼诺的乌龟 / 多层护甲 / 不死兜底等照常生效），
     * 因此「设血」不保证等于你写的数字。要无视一切保护直接扣血请用
     * {@code e.setAmount} / {@code extra(mode:"true")}。
     */
    public boolean setHealth(double value) {
        return writeHealth(player, value);
    }

    /** 把任意实体的生命值设为 value（夹到 0 ~ 该实体的生命上限；怪物不经过本模组的写入链路）。 */
    public boolean setHealth(EntityLivingBase target, double value) {
        return writeHealth(target, value);
    }

    private boolean healEntity(EntityLivingBase target, double amount) {
        if (target == null || target.world == null || target.world.isRemote) {
            return false;
        }
        if (target.isDead || target.getHealth() <= 0.0F) {
            return false;
        }
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0.0) {
            return false;
        }
        try {
            target.heal((float) Math.min(amount, 1.0E7));
            return true;
        } catch (Throwable t) {
            LOG.warn("[效果表] e.heal 执行失败：{}", t.toString());
            return false;
        }
    }

    private boolean writeHealth(EntityLivingBase target, double value) {
        if (target == null || target.world == null || target.world.isRemote) {
            return false;
        }
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return false;
        }
        try {
            double max = Math.max(1.0, target.getMaxHealth());
            float v = (float) Math.max(0.0, Math.min(max, value));
            target.setHealth(v);
            return true;
        } catch (Throwable t) {
            LOG.warn("[效果表] e.setHealth 执行失败：{}", t.toString());
            return false;
        }
    }

    /** 读计数器（没有则 0）。 */
    public long counter(String key) {
        return EffectTable.counterGet(player, trait, key);
    }

    /** 加 delta（可为负）并返回新值。 */
    public long counter(String key, long delta) {
        return EffectTable.counterAdd(player, trait, key, delta);
    }

    /** 直接设为 value 并返回。 */
    public long counterSet(String key, long value) {
        return EffectTable.counterSet(player, trait, key, value);
    }

    /** 删除计数器（之后读回 0）。 */
    public void counterReset(String key) {
        EffectTable.counterReset(player, trait, key);
    }

    // 按敌人隔离的计数器：同一只怪一个桶，敌人死亡/长时间没写入会自动清理，
    // 不会因为刷怪把 key 越积越多。适合连击、对同一目标叠层。

    /** 读当前敌人的计数器（没有则 0）。 */
    public long victimCounter(String key) {
        return EffectTable.victimCounterGet(player, trait, victimUid, key);
    }

    /** 给当前敌人加 delta 并返回新值。 */
    public long victimCounter(String key, long delta) {
        return EffectTable.victimCounterAdd(player, trait, victimUid, key, delta);
    }

    /** 直接设置当前敌人的计数器。 */
    public long victimCounterSet(String key, long value) {
        return EffectTable.victimCounterSet(player, trait, victimUid, key, value);
    }

    /** 删除当前敌人的计数器。 */
    public void victimCounterReset(String key) {
        EffectTable.victimCounterReset(player, trait, victimUid, key);
    }

    // 按攻击者隔离的计数器：同一攻击者一个桶，攻击者死亡/长时间没写入会自动清理；
    // 适合「同一敌人连续打你」这类按攻击者叠层的逻辑。
    // 在 damageTaken 里用 e.attackerUid 分桶；其它没有攻击者的时机返回 0 / 空操作。

    /** 读当前攻击者的计数器（没有则 0）。 */
    public long attackerCounter(String key) {
        return EffectTable.attackerCounterGet(player, trait, attackerUid, key);
    }

    /** 给当前攻击者加 delta 并返回新值。 */
    public long attackerCounter(String key, long delta) {
        return EffectTable.attackerCounterAdd(player, trait, attackerUid, key, delta);
    }

    /** 直接设置当前攻击者的计数器。 */
    public long attackerCounterSet(String key, long value) {
        return EffectTable.attackerCounterSet(player, trait, attackerUid, key, value);
    }

    /** 删除当前攻击者的计数器。 */
    public void attackerCounterReset(String key) {
        EffectTable.attackerCounterReset(player, trait, attackerUid, key);
    }

    // ---------------- 持久化存储（写进存档，跨登录/重启） ----------------
    // 和上面的 counter* 的区别：counter 只在服务端内存里（退出登录就清），适合战斗内的
    // 连击层数/冷却；pcounter / pstore 存在主世界存档 data/foxtinkertraits_effects.dat 里，
    // 跨登录、跨重启、跨维度保留，适合永久层数、进度、货币、上次触发时间这类长期数据。
    // 作用域同样是「玩家 + 当前词条 + key」，不同词条的同名 key 互不影响。
    // 服务端线程使用；写入只改内存，由原版世界保存（自动保存/退出）落盘。

    /**
     * 读持久计数器（没有则 0）。
     * 例：{@code e.pcounter("kills")}
     */
    public long pcounter(String key) {
        return EffectStore.counterGet(player, trait, key);
    }

    /** 给持久计数器加 delta（可为负）并返回新值。 */
    public long pcounter(String key, long delta) {
        return EffectStore.counterAdd(player, trait, key, delta);
    }

    /** 直接设置持久计数器并返回。 */
    public long pcounterSet(String key, long value) {
        return EffectStore.counterSet(player, trait, key, value);
    }

    /** 删除持久计数器（之后读回 0）。 */
    public void pcounterReset(String key) {
        EffectStore.counterReset(player, trait, key);
    }

    /** 读持久文本（没有则空串）。 */
    public String pstore(String key) {
        return EffectStore.stringGet(player, trait, key);
    }

    /**
     * 写持久文本（数字/字符串/布尔都行；传 null 等于删除该 key）。
     * 例：{@code e.pstore("lastBoss", "wither")}、{@code e.pstore("stage", 3)}
     */
    public void pstore(String key, Object value) {
        EffectStore.stringSet(player, trait, key, valueText(value));
    }

    /** 删除持久文本。 */
    public void pstoreReset(String key) {
        EffectStore.stringReset(player, trait, key);
    }

    /** 读世界级持久文本（不按玩家/词条隔离，全服共享）。 */
    public String wstore(String key) {
        return EffectStore.worldGet(key);
    }

    /** 写世界级持久文本（传 null 等于删除）。例：{@code e.wstore("worldBoss", 1)} */
    public void wstore(String key, Object value) {
        EffectStore.worldSet(key, valueText(value));
    }

    /** 删除世界级持久文本。 */
    public void wstoreReset(String key) {
        EffectStore.worldReset(key);
    }

    /** 数字按整数存（5.0 → "5"），小数保留；布尔/字符串原样转文本。 */
    private static String valueText(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String) {
            return (String) value;
        }
        if (value instanceof Number) {
            Number n = (Number) value;
            double d = n.doubleValue();
            if (!Double.isNaN(d) && !Double.isInfinite(d) && d == Math.rint(d) && Math.abs(d) < 9.0E15) {
                return Long.toString((long) d);
            }
            return Double.toString(d);
        }
        return String.valueOf(value);
    }

    public void log(String message) {
        LOG.info("[效果表] {}: {}", type + "/" + phase + "/" + trait, message);
    }

    static Potion potionOf(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        try {
            if (id.chars().allMatch(Character::isDigit)) {
                return Potion.getPotionById(Integer.parseInt(id));
            }
            String norm = id.trim().toLowerCase(java.util.Locale.ROOT);
            ResourceLocation rl = norm.indexOf(':') >= 0
                    ? new ResourceLocation(norm)
                    : new ResourceLocation("minecraft", norm);
            Potion potion = ForgeRegistries.POTIONS.getValue(rl);
            if (potion == null) {
                // 有些模组的药水注册名不带命名空间/大小写有差异，最后再按路径兜底找一次
                for (Potion p : ForgeRegistries.POTIONS.getValuesCollection()) {
                    ResourceLocation key = p.getRegistryName();
                    if (key != null && key.getPath().equalsIgnoreCase(norm)) {
                        return p;
                    }
                }
            }
            return potion;
        } catch (Throwable t) {
            return null;
        }
    }

    static PotionEffect effectOf(EntityLivingBase entity, String id) {
        Potion potion = potionOf(id);
        return potion == null || entity == null ? null : entity.getActivePotionEffect(potion);
    }

    /** 实体唯一 UUID 字符串；没有实体返回空。 */
    static String uidOf(Entity entity) {
        if (entity == null) {
            return "";
        }
        try {
            UUID id = entity.getUniqueID();
            return id == null ? "" : id.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    static String idOf(Entity entity) {        if (entity == null) {
            return "";
        }
        try {
            ResourceLocation key = net.minecraft.entity.EntityList.getKey(entity);
            if (key != null) {
                return key.toString();
            }
        } catch (Throwable ignored) {
        }
        return entity.getClass().getName();
    }

    static String typeOf(Entity entity) {
        if (entity == null) {
            return "none";
        }
        if (entity instanceof EntityPlayer) {
            return "player";
        }
        if (entity instanceof EntityLivingBase) {
            return "mob";
        }
        return "other";
    }
}
