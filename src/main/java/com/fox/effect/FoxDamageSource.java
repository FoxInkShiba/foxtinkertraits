package com.fox.effect;

import net.minecraft.entity.Entity;
import net.minecraft.util.EntityDamageSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 可配置伤害来源：一个伤害可以同时带多种原版标志位（火焰/魔法/弹射/爆炸/绝对/不可格挡），
 * 还可以附带任意自定义标签，供后续阶段在脚本里读取。
 *
 * <p>原版各保护附魔是<b>各自独立</b>判断的：
 * <ul>
 *   <li>{@code isFireDamage()} → 火焰保护；</li>
 *   <li>{@code isExplosion()} → 爆炸保护；</li>
 *   <li>{@code isProjectile()} → 弹射物保护；</li>
 *   <li>普通保护对所有非绝对伤害生效。</li>
 * </ul>
 * 所以同时标火焰 + 魔法时，火焰保护和普通保护都会参与减伤（分别按各自 EPF 计算，再一起合成）。
 *
 * <p>1.12.2 里「穿甲」和「穿盾」原本共用 {@code isUnblockable()} 一个开关，
 * 本模组把它们拆开了：
 * <ul>
 *   <li>{@code armorPierce} → 护甲计算跳过；</li>
 *   <li>{@code shieldPierce} → 盾牌格挡跳过；</li>
 *   <li>{@code enchantPierce} → 抗性/保护附魔跳过（原版 {@code isDamageAbsolute()} 语义）；</li>
 *   <li>{@code absolute} → 真伤，以上三个全开。</li>
 * </ul>
 */
public class FoxDamageSource extends EntityDamageSource {

    private final boolean fire;
    private final boolean magic;
    private final boolean projectile;
    private final boolean explosion;
    /** 真伤：armorPierce + shieldPierce + enchantPierce 全开。 */
    private final boolean absolute;
    /** 穿甲：跳过护甲计算（token: armor_pierce / unblockable）。 */
    private final boolean armorPierce;
    /** 穿盾：跳过盾牌格挡（token: shield_pierce / unblockable）。 */
    private final boolean shieldPierce;
    /** 只跳抗性/保护附魔，不穿护甲和盾（token: enchant_bypass / absolute_only）。 */
    private final boolean enchantPierce;
    /** 创造模式也吃这段伤害（token: creative）。 */
    private final boolean canHarmCreative;
    /** 玩家受伤时按难度缩放（token: difficulty / scaled）。 */
    private final boolean difficultyScaled;
    /** 按荆棘伤害处理（受击状态包用 33，其它模组可读）（token: thorns）。 */
    private final boolean thorns;
    /** 无视事件监听：直接写生命值，不进入 attackEntityFrom（护甲/附魔/吸收/其它模组事件全部跳过）。 */
    private final boolean bypassEvents;
    /** 无视事件监听，但仍走原版 attackEntityFrom（只跳过三个伤害事件和本模组乘区）。 */
    private final boolean silentEvents;
    /** 事件只能加不能减：LivingHurt/LivingDamage 的 setAmount 取 max，cancel 也无效。 */
    private final boolean onlyUpEvents;
    /** 死亡事件不可取消（LivingDeathEvent 的 cancel 对它无效）。 */
    private final boolean noDeathCancel;
    private final List<String> tags;

    /** 兼容旧写法：{@code unblockable} 同时表示穿甲 + 穿盾（原版语义）。 */
    public FoxDamageSource(String damageType, Entity attacker,
                           boolean fire, boolean magic, boolean projectile,
                           boolean explosion, boolean absolute, boolean unblockable,
                           boolean bypassEvents, boolean silentEvents,
                           boolean onlyUpEvents, boolean noDeathCancel, List<String> tags) {
        this(damageType, attacker, fire, magic, projectile, explosion, absolute,
                unblockable, unblockable, false,
                false, false, false,
                bypassEvents, silentEvents, onlyUpEvents, noDeathCancel, tags);
    }

    public FoxDamageSource(String damageType, Entity attacker,
                           boolean fire, boolean magic, boolean projectile,
                           boolean explosion, boolean absolute,
                           boolean armorPierce, boolean shieldPierce, boolean enchantPierce,
                           boolean canHarmCreative, boolean difficultyScaled, boolean thorns,
                           boolean bypassEvents, boolean silentEvents,
                           boolean onlyUpEvents, boolean noDeathCancel, List<String> tags) {
        super(damageType, attacker);
        this.fire = fire;
        this.magic = magic;
        this.projectile = projectile;
        this.explosion = explosion;
        this.absolute = absolute;
        this.armorPierce = armorPierce;
        this.shieldPierce = shieldPierce;
        this.enchantPierce = enchantPierce;
        this.canHarmCreative = canHarmCreative;
        this.difficultyScaled = difficultyScaled;
        this.thorns = thorns;
        this.bypassEvents = bypassEvents;
        this.silentEvents = silentEvents;
        this.onlyUpEvents = onlyUpEvents;
        this.noDeathCancel = noDeathCancel;
        this.tags = tags == null || tags.isEmpty()
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(tags);
    }

    @Override
    public boolean isFireDamage() {
        return fire;
    }

    @Override
    public boolean isMagicDamage() {
        return magic;
    }

    @Override
    public boolean isProjectile() {
        return projectile;
    }

    @Override
    public boolean isExplosion() {
        return explosion;
    }

    /** 原版 getter：抗性/保护附魔是否跳过（{@code absolute} 或 {@code enchant_bypass}）。 */
    @Override
    public boolean isDamageAbsolute() {
        return absolute || enchantPierce;
    }

    /**
     * 原版 1.12.2 里这个 getter 同时控制护甲和盾牌；本模组只用它控制**护甲计算**，
     * 盾牌由单独的 {@code shieldPierce} 在本模组的 {@code canBlockDamageSource} 钩子里判断。
     */
    @Override
    public boolean isUnblockable() {
        return absolute || armorPierce;
    }

    @Override
    public boolean canHarmInCreative() {
        return canHarmCreative;
    }

    @Override
    public boolean isDifficultyScaled() {
        return difficultyScaled;
    }

    @Override
    public boolean getIsThornsDamage() {
        return thorns;
    }

    /** 是否穿甲（含 absolute）。 */
    public boolean hasArmorPierce() {
        return absolute || armorPierce;
    }

    /** 是否穿盾（含 absolute）。 */
    public boolean hasShieldPierce() {
        return absolute || shieldPierce;
    }

    /** 是否只跳抗性/保护附魔（含 absolute）。 */
    public boolean hasEnchantPierce() {
        return absolute || enchantPierce;
    }

    /** 原始 token 状态（供 inherit 复制，避免 absolute 被折叠成三项后无法再单独去掉）。 */
    public boolean isAbsoluteFlag() {
        return absolute;
    }

    public boolean isArmorPierceFlag() {
        return armorPierce;
    }

    public boolean isShieldPierceFlag() {
        return shieldPierce;
    }

    public boolean isEnchantPierceFlag() {
        return enchantPierce;
    }

    public boolean hasCanHarmCreative() {
        return canHarmCreative;
    }

    public boolean hasThorns() {
        return thorns;
    }

    /** true = 该伤害直接写血，不经过任何事件/护甲（由 type:"bypass" 标记）。 */
    public boolean isBypassEvents() {
        return bypassEvents;
    }

    /** true = 不触发事件，但仍走原版 attackEntityFrom（只跳过三个伤害事件和本模组乘区）。 */
    public boolean isSilentEvents() {
        return silentEvents;
    }

    /** true = 事件伤害只能增加，不能减少或取消（由 type:"only_up" 标记）。 */
    public boolean isOnlyUpEvents() {
        return onlyUpEvents;
    }

    /** true = LivingDeathEvent 的取消对它无效（由 type:"no_death_cancel" 标记）。 */
    public boolean isNoDeathCancel() {
        return noDeathCancel;
    }

    public List<String> tags() {
        return tags;
    }

    public String tagsJoined() {
        if (tags.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String tag : tags) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(tag);
        }
        return sb.toString();
    }

    public static List<String> splitTags(String joined) {
        if (joined == null || joined.trim().isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.asList(joined.split("[,;|]"));
    }
}
