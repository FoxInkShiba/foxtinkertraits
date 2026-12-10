package com.fox.config;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 配置注释的英文翻译。
 *
 * <p>中文注释写在 {@link FoxConfig} 的每个 {@code cfg.getXxx(...)} 调用处，这里在配置加载完成
 * 之后把英文追加到同一条注释末尾，让生成的 {@code foxtinkertraits.cfg} 是「中文 + 英文」双语言
 * （与相邻整合包的做法一致）。
 *
 * <p>只在启动读取配置时执行；如果本次新加了英文注释（升级后第一次启动），会强制保存一次配置，
 * 把英文写进 cfg。之后启动检测到英文已存在就不再改文件。
 *
 * <p>维护约定：新增/修改配置项时，中文注释照常写在 {@link FoxConfig}，然后在下面的表里补一行对应
 * 英文即可；键格式为 {@code 分类/配置项名}。
 */
final class ConfigEnglish {

    /** 分类注释（分类名 -> 英文）。 */
    private static final Map<String, String> CATEGORIES = new LinkedHashMap<>();

    /** 配置项注释（"分类/配置项名" -> 英文）。 */
    private static final Map<String, String> PROPERTIES = new LinkedHashMap<>();

    static {
        CATEGORIES.put("demigod", "Demigod: armor enhancement.");
        CATEGORIES.put("turtle", "Zeno's Turtle: armor enhancement, requires Demigod.");
        CATEGORIES.put("blossom", "Falling Blossom: undamaged armor provides flat reduction based on max durability; pieces stack and no durability is consumed.");
        CATEGORIES.put("lifecontract", "Life Contract: limits the player's current health and grants damage reduction by level.");
        CATEGORIES.put("gasmask", "Gas Mask: helmet-only enhancement. Mode 1 = negative effects only; 2 = negative + neutral; 3 = all effects.");
        CATEGORIES.put("supergasmask", "Super Gas Mask: helmet-only enhancement, cancels matching potion effects by default (shares the mode with Gas Mask).");
        CATEGORIES.put("counter", "Counter: Tinkers tool enhancement, works while held in main or off hand.");
        CATEGORIES.put("autoattack", "Auto Attack: while the attack key is held, automatically attacks the crosshair target at the tool's attack speed.");
        CATEGORIES.put("weaponmaster", "Weapon Mastery: ranged tool enhancement; Tinkers projectiles gain a configurable fraction of the player's melee attack damage per level.");
        CATEGORIES.put("multistrike", "Multi Strike: projectile enhancement. On hit it lingers and deals several hits, then keeps flying; the level sets pierced targets, linger ticks and extra hits.");
        CATEGORIES.put("undying", "Undying: armor enhancement. While worn, server-side health reads never go below the configured floor and the wearer is rendered translucent dark.");
        CATEGORIES.put("piercingprotection", "Piercing Protection: armor enhancement. Reduces armor-piercing damage (wither, magic, fall, fire, drowning...); pieces add up.");
        CATEGORIES.put("starabsorb", "Star Absorb: armor enhancement. Part of the damage is stored in a recovery pool and healed back over time; pieces are merged, the pool is cleared on death.");
        CATEGORIES.put("multilayerarmor", "Multi-Layer Armor: armor enhancement. Overflow healing is converted into a separate shield pool that absorbs damage at a chosen timing and decays every second; the shield uses the vanilla yellow-heart style.");
        CATEGORIES.put("sans", "sans: armor enhancement. Requires max-level Life Contract on the same piece. Locks max health to 1 and converts max health into dodge chance; dodge improves above half saturation.");
        CATEGORIES.put("rooted", "Rooted: tool enhancement. The hit target is rooted for a while: level 1 = knockback immune, level 2 = also cannot move; refreshed on every hit.");
        CATEGORIES.put("essence", "Essence: tool enhancement. Chance to ignore hit cancellation (e.g. Champion mobs' protection), creative immunity and the invulnerable flag.");
        CATEGORIES.put("blue", "Blue: tool enhancement. On attack (a miss counts by default) a Blue orb may spawn at the end of the look vector; it flies back to 1 block in front of the player, pulls nearby entities and periodically damages those overlapping it. Overlap and tear damage can optionally also hit dropped-item-like entities (directHitsEntities / tearHitsEntities, both off by default).");
        CATEGORIES.put("red", "Red: tool enhancement, the opposite of Blue. Spawns in front of the player and flies out to the look end, slowly pushes entities away and deals high tear damage inside its radius (push = tear, 8x factor; Blue+Red pulling against each other multiplies again by 8). Overlap and tear damage can optionally also hit dropped-item-like entities (directHitsEntities / tearHitsEntities, both off by default).");
        CATEGORIES.put("purple", "Purple (Hollow Purple): tool enhancement with no pull/push/tear. Spawns in front of the player and flies out; overlapping entities are dragged along (even through walls) and take absolute damage every tick (ignores armor, protection, resistance and absorption). Carried damage can optionally also hit dropped-item-like entities (directHitsEntities off by default; infinityDirectHitsEntities on by default).");
        CATEGORIES.put("explosion", "Explosion: shared by Blue/Red/Purple/Unlimited Purple when touching blocks. Size = sqrt(power) * radiusScale, power is still the orb's damage; a full explosion fires every 2 ticks at touched blocks, plus a full sphere scan every bodyScanIntervalTicks at every solid block (fluids do not trigger), at most maxPerBlock times per block; particles are limited by particleLimit.");
        CATEGORIES.put("soulbound", "Soulbound signature (an enhancement of Tinkers' own soulbound): records the signer on enhancement, re-enhancing overwrites the signature.");
        CATEGORIES.put("timingmode", "Timing mode: change a trait's timing with \"enhancement item + N flints\" at the tool station, consuming no modifier slots. No enhancement items are provided by default so they do not clash with the trait's own recipe.");
        CATEGORIES.put("effecttable", "Effect table (effects.js): runtime settings for trait scripts. After editing scripts run /foxtinkertraits reload to hot-reload.");
        CATEGORIES.put("death", "Death fallback: when a mod triggers a death while the player still has health left, cancel the death event (protects against mods that judge death without reading the real health).");
        CATEGORIES.put("elytraflight", "Elytra Flight: chestplate-only enhancement (1 elytra + 2 knightslime ingots). Once worn, glide exactly like a vanilla elytra (jump to deploy, stop on landing/unequip, firework boost, 1 durability per second on the chestplate). Level only affects air drag. With the pitch limit unlocked the look direction is computed in double precision: vanilla 1.12.2 uses sin/cos lookup tables that can return exactly 0 for some angles, which made the glide physics compute 0/0 and turn position X/Z into NaN (then kicked as an illegal movement packet).");
        CATEGORIES.put("thruster", "Thruster: boots-only enhancement (firework rockets by default). Without an elytra, double-tap jump in midair after the ground jump (three jump presses in total) then hold to thrust upward. With an elytra, elytra flight triggers exactly like vanilla (hold jump in midair to deploy); the fuel powers the elytra glide, and for pure vertical thrust sneak and double-tap jump to unlock (the first tap may be the ground jump, you do not have to be gliding first), then hold jump to rise. While gliding it burns current for firework-like boosting to keep speed. Each level linearly multiplies thrust acceleration, the ascent speed cap and the glide sustain speed (level 2 = 2x, level 3 = 3x); fuel consumption is unchanged and current is unlimited. While moving downward, the built-in thrust and launch impulse are doubled so a fall can be braked faster.");
        CATEGORIES.put("slam", "Slam: leggings-only enhancement (anvils by default). While sneaking and falling, downward acceleration is multiplied by (level + 1); jumping up is unaffected and your own fall damage is unchanged. Holding jump still accelerates, but the Thruster takes priority while it is actually propelling (vertical thrust or glide boost). It also works while gliding with an elytra and in water. While slam-accelerating, 1-point fall damage (fall distance 3-4 blocks) is not applied, so the faster landing tick cannot turn a 3-block jump-down from 0 into 1 damage; larger fall damage is unchanged. On landing, if the fall distance would already hurt you and living entities are within range below, the fall damage is split evenly among them and amplified: the fall distance is multiplied by (level + 1) before the vanilla formula, the damage source counts as the player, and the death message becomes \"X was flattened by Y\". The transfer works without sneaking.");
        CATEGORIES.put("sweetener", "Sweetener: tool and armor enhancement. Each enhancement adds modifier slots and costs no modifier slot itself; default 10 levels, +1 slot per level; default recipe 4 Ender Crystals + 1 Beacon. The tool and armor versions share this category.");

        PROPERTIES.put("demigod/maxLevel", "Max enhancement level of the Demigod trait.");
        PROPERTIES.put("demigod/perLevel", "Fraction by which Demigod reduces health changes per level (applies to damage loss; also to healing when halveHealing is on).");
        PROPERTIES.put("demigod/halveHealing", "Whether healing is also reduced by the same fraction. Off by default (only damage loss is reduced).");
        PROPERTIES.put("demigod/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("demigod/items", "Enhancement items for the Demigod trait; comma/semicolon separated registry names (e.g. minecraft:dragon_egg).");
        PROPERTIES.put("demigod/formula", "Demigod reduction formula (Nashorn/JS). Empty = built-in default: level * perLevel.\nVariables: level (total level), perLevel, loss (this health change, negative when healing), currentHealth, isHeal (0 = damage, 1 = heal), halveHealing (config 0/1).\nReturns: reduction rate r. On damage: loss *= (1 - r); on healing it is applied only when halveHealing is on.\nNo clamping: negative r amplifies this change (e.g. heals more), r > 1 reverses it.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: level * perLevel * 2");
        PROPERTIES.put("turtle/maxLevel", "Max enhancement level of Zeno's Turtle.");
        PROPERTIES.put("turtle/perLevel", "Per level cap on the fraction of current health that a single hit may remove.");
        PROPERTIES.put("turtle/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("turtle/minHealth", "Minimum health required for Turtle to work. Below this value Turtle does nothing (Demigod is unaffected).");
        PROPERTIES.put("turtle/stackWithDemigod", "Whether Demigod also applies while Turtle is active. Off by default; when on, Demigod reduces the loss first and Turtle then caps the single-hit loss.");
        PROPERTIES.put("turtle/items", "Enhancement items for Turtle; comma/semicolon separated registry names (e.g. minecraft:totem_of_undying).");
        PROPERTIES.put("turtle/itemAmount", "Enhancement items consumed per enhancement. Default 5.");
        PROPERTIES.put("turtle/formula", "Turtle formula (Nashorn/JS). Empty = built-in default: pow(perLevel, level).\nVariables: level (total level), perLevel, currentHealth, loss (this loss), ratio (result of the built-in expression).\nReturns: max loss fraction r allowed per hit, i.e. loss <= currentHealth * r.\nNo clamping: r < 0 heals the target, r > 1 means no cap.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: Math.min(1, level * 0.1)");
        PROPERTIES.put("blossom/maxLevel", "Max level of Falling Blossom. Each level counts this piece's max durability into the reduction pool.");
        PROPERTIES.put("blossom/durabilityPerDamage", "How much max durability pays for 1 point of damage (flat reduction). Default 100: 100 durability = 1 damage.");
        PROPERTIES.put("blossom/damageTiming", "Timing of Falling Blossom: 1 = raw hit (LivingAttackEvent, before armor/protection), 2 = LivingHurtEvent (default, same stage as event-based protection), 3 = final health write (same stage as Demigod/Turtle).");
        PROPERTIES.put("blossom/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("blossom/items", "Enhancement items for Falling Blossom; comma/semicolon separated registry names (e.g. minecraft:red_flower).");
        PROPERTIES.put("blossom/itemAmount", "Enhancement items consumed per enhancement. Default 320 (5 stacks).");
        PROPERTIES.put("blossom/formula", "Falling Blossom formula (Nashorn/JS). Empty = built-in default: min(damage, durability / perDamage).\nVariables: damage (current damage), durability (effective pool: sum of maxDurability * level over undamaged armor pieces with this trait), perDamage, level (total), pieces.\nReturns: damage amount absorbed this time; final damage = damage - result.\nNo clamping: a negative result amplifies this hit.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: Math.min(damage, durability / perDamage / 2)");
        PROPERTIES.put("lifecontract/maxLevel", "Max level of Life Contract. Default 10; higher level means lower health cap and stronger reduction.");
        PROPERTIES.put("lifecontract/damageTiming", "Timing of Life Contract: 1 = raw hit (LivingAttackEvent, before armor/protection), 2 = end of LivingHurtEvent (LOWEST, after all other reductions/shields), 3 = final health write (default).");
        PROPERTIES.put("lifecontract/damageReductionScale", "Coefficient of the Life Contract reduction: anchored on the level-based reduction and applied inversely to the remaining damage fraction. final reduction = 1 - (1 - levelReduction) / scale. Default 1 = level reduction; >1 compresses damage (more reduction); <1 amplifies damage (less reduction); 0 or negative is treated as 0 (no reduction).");
        PROPERTIES.put("lifecontract/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("lifecontract/items", "Enhancement items for Life Contract; comma/semicolon separated; default golden apple.");
        PROPERTIES.put("lifecontract/formula", "Life Contract formula (Nashorn/JS). Empty = built-in default:\n  base = (level >= maxLevel) ? (1 - 1 / maxHealth) : (level / maxLevel)\n  r    = (scale <= 0) ? 0 : 1 - (1 - base) / scale\nVariables: level (total, clamped to maxLevel), maxLevel, maxHealth (the cap used for the reduction; with sans/lifeContractBeforeSans=true the sans lock is removed), scale (damageReductionScale), damage, currentHealth.\nReturns: reduction rate r; this loss *= (1 - r). Both timings (event / health write) share this formula.\nNo clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: level / maxLevel");
        PROPERTIES.put("gasmask/maxLevel", "Max level of the Gas Mask trait. Default 5.");
        PROPERTIES.put("gasmask/perLevel", "Chance per level to cancel a negative potion effect. Default 0.1 (10%).");
        PROPERTIES.put("gasmask/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("gasmask/coalAmount", "Charcoal required for one Gas Mask enhancement. Default 10.");
        PROPERTIES.put("gasmask/items", "Enhancement items for Gas Mask; comma/semicolon separated registry names.");
        PROPERTIES.put("gasmask/mode", "Default mode of Gas Mask / Super Gas Mask: 1 = negative only; 2 = negative + neutral; 3 = all effects. Can be overridden by the gmask_modeN_armor timing modifier.");
        PROPERTIES.put("gasmask/formula", "Gas Mask cancel-chance formula (Nashorn/JS). Empty = built-in default: level * perLevel.\nVariables: level (Gas Mask level), perLevel, mode (1/2/3).\nReturns: chance to cancel the potion effect; <=0 never, >=1 always. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: 1 - pow(1 - perLevel, level)");
        PROPERTIES.put("supergasmask/paperAmount", "Paper required to upgrade a max-level Gas Mask into a Super Gas Mask. Default 64.");
        PROPERTIES.put("supergasmask/items", "Enhancement items for Super Gas Mask; default paper.");
        PROPERTIES.put("supergasmask/formula", "Super Gas Mask cancel-chance formula (Nashorn/JS). Empty = built-in default: 1 (always cancel).\nVariables: level (Super Gas Mask level), mode (1/2/3).\nReturns: chance to cancel the potion effect; <=0 never, >=1 always. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: 0.9");
        PROPERTIES.put("counter/maxLevel", "Max enhancement level of the Counter trait.");
        PROPERTIES.put("counter/chance", "Chance to counter-attack when hit. Default 1.0 (100%).");
        PROPERTIES.put("counter/maxPerTick", "Max counter-attacks per tick. Default 20.");
        PROPERTIES.put("counter/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("counter/items", "Enhancement items for Counter; comma/semicolon separated registry names.");
        PROPERTIES.put("counter/formula", "Counter chance formula (Nashorn/JS). Empty = built-in default: chance.\nVariables: chance (the chance config value), level (trait level on the held tool), maxPerTick, currentCount (counters already performed this tick).\nReturns: chance to counter this hit; <=0 never, >=1 always. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: Math.min(1, 0.3 + level * 0.1)");
        PROPERTIES.put("autoattack/maxLevel", "Max enhancement level of the Auto Attack trait.");
        PROPERTIES.put("autoattack/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("autoattack/items", "Enhancement items for Auto Attack; comma/semicolon separated; default iron sword.");
        PROPERTIES.put("weaponmaster/maxLevel", "Max enhancement level of Weapon Mastery. Default 5.");
        PROPERTIES.put("weaponmaster/perLevel", "Per level fraction of the player's melee attack damage added to ranged damage. Default 0.1 (10%).");
        PROPERTIES.put("weaponmaster/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("weaponmaster/items", "Enhancement items for Weapon Mastery; comma/semicolon separated; default arrow.");
        PROPERTIES.put("weaponmaster/itemAmount", "Enhancement items consumed per enhancement. Default 64 (64 arrows).");
        PROPERTIES.put("weaponmaster/formula", "Weapon Mastery formula (Nashorn/JS). Empty = built-in default: level * perLevel * attack.\nVariables: level (level on the launcher), perLevel, attack (player's current melee attack damage), damage (raw ranged damage computed by Tinkers).\nReturns: extra damage added to the ranged hit (final damage = damage + result). No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: attack * level * 0.15");
        PROPERTIES.put("multistrike/maxLevel", "Max enhancement level. Default 20: level = pierced targets = linger ticks; each hit deals extra level hits (level + 1 hits total with the first).");
        PROPERTIES.put("multistrike/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("multistrike/items", "Enhancement items for Multi Strike; comma/semicolon separated; default bow.");
        PROPERTIES.put("multistrike/itemAmount", "Enhancement items consumed per enhancement. Default 5 (5 bows).");
        PROPERTIES.put("multistrike/damageMultiplier", "Damage multiplier of each hit relative to the previous one. Default 1.0 (equal); >1 increases, <1 decreases.");
        PROPERTIES.put("multistrike/hitsFormula", "Multi Strike: extra hits after the first one (Nashorn/JS). Empty = built-in default: level.\nVariables: level, maxLevel.\nReturns: extra hit count (floored); total hits = result + 1. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: level * 2");
        PROPERTIES.put("multistrike/damageFormula", "Multi Strike: damage of each extra hit (Nashorn/JS). Empty = built-in default: baseDamage * pow(multiplier, index).\nVariables: baseDamage (first hit), index (extra hit number, starts at 1), multiplier (damageMultiplier), level.\nReturns: damage of this extra hit; <=0 deals no damage. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: baseDamage * pow(0.8, index - 1)");
        PROPERTIES.put("multistrike/pierceFormula", "Multi Strike: how many distinct targets can be hit (Nashorn/JS). Empty = built-in default: level.\nVariables: level, maxLevel.\nReturns: target count (floored); 0 disables Multi Strike. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: max(1, floor(level / 2))");
        PROPERTIES.put("undying/enabled", "Whether the Undying trait is enabled. When off the trait is not registered and the getHealth floor hook short-circuits at runtime. Requires a game restart (the health-read hook is patched once at startup). Off by default.");
        PROPERTIES.put("undying/maxLevel", "Max enhancement level of the Undying trait.");
        PROPERTIES.put("undying/minHealth", "Minimum health locked by Undying: server-side health reads below this value return this value. Default 1.0.");
        PROPERTIES.put("undying/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("undying/items", "Enhancement items for Undying; comma/semicolon separated; default grass (minecraft:tallgrass:1).");
        PROPERTIES.put("undying/renderEnabled", "Whether the Undying wearer is rendered translucent dark. Client visual only. On by default.");
        PROPERTIES.put("undying/renderAlpha", "Render opacity of the Undying wearer. 0.32 is about two thirds of spectral (0.5); lower = more transparent.");
        PROPERTIES.put("piercingprotection/maxLevel", "Max level per armor piece. Default 4.");
        PROPERTIES.put("piercingprotection/perLevel", "Reduction per level. Default 0.06 (6%). Pieces stack.");
        PROPERTIES.put("piercingprotection/freeModifiers", "Modifier slots consumed on the first application; further upgrades are free. 0 = always free.");
        PROPERTIES.put("piercingprotection/items", "Enhancement items for Piercing Protection; comma/semicolon separated; default brick (minecraft:brick).");
        PROPERTIES.put("piercingprotection/itemAmount", "Enhancement items consumed per enhancement. Default 64 (64 bricks).");
        PROPERTIES.put("piercingprotection/formula", "Piercing Protection formula (Nashorn/JS). Empty = built-in default: level * perLevel.\nVariables: level (total), pieces (pieces worn), perLevel, damage (current event damage).\nReturns: reduction rate r; final damage = damage * (1 - r). Only applies to armor-piercing damage.\nNo clamping: negative r amplifies damage, r > 1 turns damage negative.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: level * perLevel * (damage > 50 ? 2 : 1)");
        PROPERTIES.put("starabsorb/maxLevel", "Max enhancement level; level scales the recovery ratio. Default 1.");
        PROPERTIES.put("starabsorb/baseRatio", "Recovery ratio per level: pool gain = raw damage * level * baseRatio. Default 0.5 (50% at level 1).");
        PROPERTIES.put("starabsorb/x", "Numerator factor of the per-tick heal: heal = (pool * x) / (currentHealth * y). Default 1.");
        PROPERTIES.put("starabsorb/y", "Denominator factor of the per-tick heal: heal = (pool * x) / (currentHealth * y). Default 1.");
        PROPERTIES.put("starabsorb/healByEvent", "true = use player.heal() (fires heal events, affected by other mods); false = write health directly. Default true.");
        PROPERTIES.put("starabsorb/damageTiming", "When Star Absorb captures damage (always earlier than Falling Blossom at the same stage): 1 = raw hit (attackEntityFrom entry, before armor/protection, default), 2 = LivingHurtEvent (before armor, before Falling Blossom), 3 = before the final health write (after reductions, i.e. the actual health lost).");
        PROPERTIES.put("starabsorb/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("starabsorb/items", "Enhancement items for Star Absorb; comma/semicolon separated; default Coagulated Blood (tconstruct:slime_congealed:3).");
        PROPERTIES.put("starabsorb/itemAmount", "Enhancement items consumed per enhancement. Default 64 (64 Coagulated Blood blocks).");
        PROPERTIES.put("starabsorb/gainFormula", "Star Absorb: fraction of damage moved into the recovery pool (Nashorn/JS). Empty = built-in default: level * baseRatio.\nVariables: level (total), baseRatio, damage (damage counted this time).\nReturns: ratio; pool += damage * result. No clamping (negative drains the pool).\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: 1 - pow(0.5, level)");
        PROPERTIES.put("starabsorb/healFormula", "Star Absorb: heal per tick (Nashorn/JS). Empty = built-in default: pool * x / (currentHealth * y).\nVariables: pool (recovery pool), currentHealth, maxHealth, x, y, level.\nReturns: heal this tick; still capped by the health gap and the remaining pool. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: pool * 0.05");
        PROPERTIES.put("multilayerarmor/maxLevel", "Max enhancement level. Default 10.");
        PROPERTIES.put("multilayerarmor/baseRatio", "Overflow-heal-to-shield ratio per level. Default 1.0 (100% at level 1; higher levels convert more).");
        PROPERTIES.put("multilayerarmor/maxPerLevel", "Shield cap per level. Default 20 (level 1: 20, level 10: 200).");
        PROPERTIES.put("multilayerarmor/damageTiming", "When the shield absorbs damage: 1 = raw damage (before any trait reduction); 2 = after Falling Blossom; 3 = at the final health write, consuming the shield from the raw setHealth target (default, uses the real damage); 4 = like 3 but using the clamped actual health loss after all traits.");
        PROPERTIES.put("multilayerarmor/overflowMode", "Overflow rule: 1 = above getMaxHealth; 2 = above the actual cap (restorable cap after Life Contract etc.). Default 1.");
        PROPERTIES.put("multilayerarmor/decayPerSecond", "Shield decay per second as a fraction of its current value. Default 0.01 (x0.99 per second).");
        PROPERTIES.put("multilayerarmor/freeModifiers", "Modifier slots consumed on the first application; further upgrades are free.");
        PROPERTIES.put("multilayerarmor/items", "Enhancement items for Multi-Layer Armor; comma/semicolon separated; default iron block (minecraft:iron_block).");
        PROPERTIES.put("multilayerarmor/itemAmount", "Enhancement items consumed per enhancement. Default 8 (8 iron blocks).");
        PROPERTIES.put("multilayerarmor/gainFormula", "Multi-Layer Armor: overflow heal to shield ratio (Nashorn/JS). Empty = built-in default: level * baseRatio.\nVariables: level (total), baseRatio, overflow (overflow this time), currentHealth, maxHealth.\nReturns: ratio; shield += overflow * result. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: 1 - pow(0.8, level)");
        PROPERTIES.put("multilayerarmor/capFormula", "Multi-Layer Armor: shield cap (Nashorn/JS). Empty = built-in default: level * maxPerLevel.\nVariables: level (total), maxPerLevel.\nReturns: shield pool cap. No clamping (negative = no shield).\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: level * maxPerLevel * 2");
        PROPERTIES.put("multilayerarmor/absorbFormula", "Multi-Layer Armor: damage absorbed from the shield pool (Nashorn/JS). Empty = built-in default: min(pool, damage).\nVariables: pool (current shield), damage (incoming damage), level.\nReturns: absorbed amount; capped by the current shield, otherwise no clamp (returning more than damage heals the player - your responsibility).\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: min(pool, damage * 0.5)");
        PROPERTIES.put("sans/maxLevel", "Max enhancement level of the sans trait. Default 1.");
        PROPERTIES.put("sans/freeModifiers", "Modifier slots consumed by the sans trait.");
        PROPERTIES.put("sans/items", "Enhancement items for sans; comma/semicolon separated; default bone (minecraft:bone).");
        PROPERTIES.put("sans/dodgePath", "Dodge path: 1 = cancel the hit (LivingAttackEvent, whole attack void), 2 = cancel downward health writes (no loss at setHealth), 3 = both (default).");
        PROPERTIES.put("sans/perLevel", "Divisor of the remaining non-dodge chance per level: final dodge = 1 - (1 - base) / (level * perLevel). Default 1.0 makes the level the divisor (level 2 halves the remaining chance vs level 1); 2.0 halves it again per level.");
        PROPERTIES.put("sans/maxHealthFactor", "Max-health factor: base dodge = 1 - 1/(getMaxHealth * maxHealthFactor). Default 1.0.");
        PROPERTIES.put("sans/lifeContractBeforeSans", "true (default) = Life Contract computes its reduction from the real max health before the sans lock, so sans does not zero it; false = the locked cap is used, so a max-level Life Contract loses its reduction while sans is active.");
        PROPERTIES.put("sans/saturationThreshold", "Saturation threshold (fraction of the 20-point max). Above it the remaining non-dodge chance is halved (80% -> 90%). Default 0.5.");
        PROPERTIES.put("sans/formula", "sans dodge formula (Nashorn/JS). Empty = built-in default:\n  base   = 1 - 1 / (maxHealth * maxHealthFactor)\n  chance = 1 - (1 - base) / (level * perLevel)\n  when foodLevel > 20 * saturationThreshold: chance = 1 - (1 - chance) / 2\nVariables: level, maxHealth (real cap without self-locking modifiers), maxHealthFactor, perLevel, foodLevel, saturationThreshold.\nReturns: dodge chance; <=0 never dodge, >=1 always dodge. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: 1 - 1 / (maxHealth * maxHealthFactor)");
        PROPERTIES.put("rooted/maxLevel", "Max enhancement level. 1 = target is knockback immune; 2 = also cannot move. Default 2.");
        PROPERTIES.put("rooted/freeModifiers", "Modifier slots consumed on the first application only.");
        PROPERTIES.put("rooted/items", "Enhancement items for Rooted; comma/semicolon separated; default slime block (minecraft:slime).");
        PROPERTIES.put("rooted/knockbackResistanceBonus", "Knockback resistance added to the target at level 1. The attribute caps at 1.0, so the default 10 is full immunity.");
        PROPERTIES.put("rooted/durationTicks", "Root duration in ticks, refreshed on every hit. Default 100 (5 s).");
        PROPERTIES.put("essence/maxLevel", "Max enhancement level. Default 1.");
        PROPERTIES.put("essence/freeModifiers", "Modifier slots consumed by the Essence trait.");
        PROPERTIES.put("essence/items", "Enhancement items for Essence; comma/semicolon separated; default golden sword (minecraft:golden_sword).");
        PROPERTIES.put("essence/chancePerLevel", "Chance per level to ignore interception (hit cancel, creative immunity, invulnerable flag). Default 1.0 = always triggers.");
        PROPERTIES.put("essence/canHarmCreative", "Whether Essence damage can hit creative players. Default true.");
        PROPERTIES.put("essence/formula", "Essence chance formula (Nashorn/JS). Empty = built-in default: level * chancePerLevel.\nVariables: level (higher of main/off hand), chancePerLevel.\nReturns: chance to ignore interception this time; <=0 never, >=1 always. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: 1 - pow(1 - chancePerLevel, level)");
        PROPERTIES.put("blue/maxLevel", "Max enhancement level. Default 1.");
        PROPERTIES.put("blue/freeModifiers", "Modifier slots consumed per level; 0 = free.");
        PROPERTIES.put("blue/items", "Enhancement items for Blue; comma/semicolon separated registry names. Default light blue dye (minecraft:dye:12).");
        PROPERTIES.put("blue/itemAmount", "Enhancement items consumed per enhancement. Default 320 (5 stacks).");
        PROPERTIES.put("blue/chancePerLevel", "Trigger chance per level. Default 1.0 = 100% at level 1.");
        PROPERTIES.put("blue/distancePerLevel", "Spawn distance per level (blocks): how far along the look vector the orb spawns. Default 8.");
        PROPERTIES.put("blue/stopDistance", "Distance from the player (blocks, along the look vector, orb center) where the orb stops. Default 1: it flies back from the look end to 1 block in front of you. Set equal to the spawn distance to keep it at the spawn point.");
        PROPERTIES.put("blue/speedPerLevel", "Flight speed per level (blocks/s). The orb flies to 1 block before the look end. Default 8 blocks/s.");
        PROPERTIES.put("blue/radiusPerLevel", "Pull radius per level (blocks). Default 8.");
        PROPERTIES.put("blue/pullSpeedPerLevel", "Pull speed per level (blocks/s) toward the center. Default 8; with an 8-block radius that is edge to center in 1 s.");
        PROPERTIES.put("blue/sizePerLevel", "Entity size per level (blocks, cube side). Default 0.8.");
        PROPERTIES.put("blue/damageRatioPerLevel", "Damage factor per level: an overlapping entity takes the caster's current melee attack damage * this factor per hit. Default 0.5.");
        PROPERTIES.put("blue/damageTiming", "Which attack damage Blue uses.\n1 = snapshot of the tool's attack damage at release (default): swapping weapons or gear afterwards does not change the damage;\n2 = live caster attack damage at every hit (swapping weapons changes Blue immediately).\nNote: this is the player's ATTACK_DAMAGE attribute, i.e. the tool panel attack damage (material/part/modifier/strength bonuses included); attack cooldown, jump crits and enchantment bonuses are not included (vanilla melee applies them separately).");
        PROPERTIES.put("blue/hitIntervalTicks", "Overlap damage interval in ticks. Default 5. Without hitIntervalFormula the interval = this value - (level - 1), min 1.");
        PROPERTIES.put("blue/durationTicks", "Lifetime in ticks from spawn (including flight). Default 100 (5 s). Without durationFormula the lifetime = this value * level.");
        PROPERTIES.put("blue/tearFactor", "Tear damage factor: damage per 1 point of opposed force (blocks/s). Default 0.5, i.e. two default-level Blue orbs pulling in opposite directions deal 8 damage per tick.");
        PROPERTIES.put("blue/requireHit", "Whether the orb is only released on a successful hit. Default false (released even on a miss).\nfalse: released on a swing and on a real hit (the two paths of one attack are merged into one orb);\ntrue: only a direct melee hit with the tool.\nNeither mode reacts to projectiles, lingering damage or DoT.");
        PROPERTIES.put("blue/maxActive", "Max simultaneous Blue orbs per caster. 0 = unlimited (default).");
        PROPERTIES.put("blue/pullCaster", "Whether the caster is also pulled toward the orb center. Default false.");
        PROPERTIES.put("blue/pullOtherPlayers", "Whether other players are pulled. Default true.");
        PROPERTIES.put("blue/casterPullRatio", "Extra multiplier when pulling the caster (only when pullCaster is on). Default 1.0.");
        PROPERTIES.put("blue/coreAlpha", "Particle opacity of the core point (client render). Default 0.45. One particle layer per orb per tick, so this is the opacity you actually see.");
        PROPERTIES.put("blue/outerAlpha", "Particle opacity of the outer spikes (pull-range disc, client render). Default 0.22. Lower makes the disc more transparent, leaving only the spikes.");
        PROPERTIES.put("blue/chanceFormula", "Blue trigger chance formula (Nashorn/JS). Empty = built-in default: level * chancePerLevel.\nVariables: level, maxLevel, chancePerLevel.\nReturns: release chance; <=0 never, >=1 always. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: 1 - pow(1 - chancePerLevel, level)");
        PROPERTIES.put("blue/spawnDistanceFormula", "Blue spawn distance formula (Nashorn/JS). Empty = built-in default: level * distancePerLevel.\nVariables: level, maxLevel, distancePerLevel.\nReturns: spawn distance along the look vector (blocks); negative is treated as 0.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: 8 + level * 2");
        PROPERTIES.put("blue/stopDistanceFormula", "Blue stop distance formula (Nashorn/JS). Empty = built-in default: stopDistance.\nVariables: level, maxLevel, stopDistance, spawnDistance (this spawn distance).\nReturns: distance from the player along the look vector; 0 = at the eyes; negative is treated as 0.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: spawnDistance - 1  // old \"stop 1 block before the look end\" behavior");
        PROPERTIES.put("blue/flySpeedFormula", "Blue flight speed formula (Nashorn/JS). Empty = built-in default: level * speedPerLevel.\nVariables: level, maxLevel, speedPerLevel.\nReturns: blocks/s; 0 = spawn directly at the stop point; negative is treated as 0.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.");
        PROPERTIES.put("blue/radiusFormula", "Blue pull radius formula (Nashorn/JS). Empty = built-in default: level * radiusPerLevel.\nVariables: level, maxLevel, radiusPerLevel.\nReturns: radius in blocks; negative is treated as 0.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.");
        PROPERTIES.put("blue/pullSpeedFormula", "Blue pull speed formula (Nashorn/JS). Empty = built-in default: level * pullSpeedPerLevel.\nVariables: level, maxLevel, pullSpeedPerLevel, radius (this orb's radius, handy for \"reach the center in 1 s\").\nReturns: blocks/s; negative is treated as 0.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: radius");
        PROPERTIES.put("blue/sizeFormula", "Blue entity size formula (Nashorn/JS). Empty = built-in default: level * sizePerLevel.\nVariables: level, maxLevel, sizePerLevel.\nReturns: cube side (blocks); <=0 is treated as 0.01 (hitbox minimum).\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.");
        PROPERTIES.put("blue/damageRatioFormula", "Blue damage factor formula (Nashorn/JS). Empty = built-in default: level * ratioPerLevel.\nVariables: level, maxLevel, ratioPerLevel, attackDamage (caster's current melee attack).\nReturns: damage per hit = attackDamage * result; <=0 deals no damage. No clamping.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: ratioPerLevel * sqrt(level)");
        PROPERTIES.put("blue/hitIntervalFormula", "Blue damage interval formula (Nashorn/JS). Empty = built-in default: max(1, hitIntervalTicks - (level - 1)).\nVariables: level, maxLevel, hitIntervalTicks.\nReturns: ticks (integer, floored, min 1).\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: max(1, 5 - level)");
        PROPERTIES.put("blue/durationFormula", "Blue lifetime formula (Nashorn/JS). Empty = built-in default: durationTicks * level.\nVariables: level, maxLevel, durationTicks.\nReturns: lifetime in ticks from spawn (integer, floored, min 1).\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: durationTicks + (level - 1) * 20");
        PROPERTIES.put("blue/tearDamageFormula", "Blue tear damage formula (Nashorn/JS). Empty = built-in default: opposeForce * tearFactor.\nSettled every tick while Blue orbs pull the target in different directions; ignores armor but protection still applies, and it does not consume invulnerability frames.\nVariables: opposeForce (opposed force, blocks/s = sum of forces - net force), netForce, totalForce, orbs (number of orbs tearing), level (highest among them), maxLevel, factor (tearFactor).\nReturns: tear damage this tick; <=0 deals no damage.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: opposeForce * factor * (1 + orbs * 0.25)");
        PROPERTIES.put("blue/tearHitsEntities", "Whether Blue's tear damage also hits dropped-item-like entities (dropped items, XP orbs, arrows...). Default false: tear damage only hits living entities and the non-living types that already have a hurt hitbox (Ender Crystal, boat, minecart, painting/item frame).");
        PROPERTIES.put("blue/directHitsEntities", "Whether Blue's overlap (direct) damage also hits dropped-item-like entities (dropped items, XP orbs, arrows...). Default false: only living entities and non-living types with a hurt hitbox. When on, dropped items and XP orbs lose their internal health (5) and vanish when depleted; arrows have no hurt handling and still ignore it. Do not enable it near your own dropped items.");
        PROPERTIES.put("blue/explodeOnBlock", "Whether Blue triggers an explosion every 2 ticks while touching a block (a real explosion, blocked by blast protection).\nPower = the orb's damage; actual explosion size = sqrt(power) * [explosion] radiusScale. Default false.");
        PROPERTIES.put("red/maxLevel", "Max level of Red (enhancement cap only, not used in the math).");
        PROPERTIES.put("red/freeModifiers", "How many modifier slots Red consumes.");
        PROPERTIES.put("red/items", "Enhancement items for Red. Format: registryname or registryname:meta, comma separated. Default red dye.");
        PROPERTIES.put("red/itemAmount", "Enhancement items consumed per enhancement. Default 320 (5 stacks).");
        PROPERTIES.put("red/chancePerLevel", "Trigger chance per level (100% at level 1 by default). Without chanceFormula: level * this value.");
        PROPERTIES.put("red/distancePerLevel", "End distance per level (blocks): how far the look end is from the eyes. Default 8, i.e. 8 blocks at level 1.");
        PROPERTIES.put("red/startDistance", "Spawn distance (blocks) in front of the player (then it flies out to the look end). Default 1. Opposite of Blue: Blue spawns at the end and flies back; Red spawns near the player and flies out.");
        PROPERTIES.put("red/speedPerLevel", "Flight speed per level (blocks/s). Default 1 = 1/8 of Blue.");
        PROPERTIES.put("red/radiusPerLevel", "Push radius per level (blocks). Default 8.");
        PROPERTIES.put("red/pushSpeedPerLevel", "Push speed per level (blocks/s) away from the center. Default 1 = 1/8 of Blue's pull speed.");
        PROPERTIES.put("red/sizePerLevel", "Entity size per level (blocks). Default 3.2 = 4x Blue (0.8); it defines the overlap damage hitbox, while the push radius is separate (radiusPerLevel) and does not grow with it.");
        PROPERTIES.put("red/damageRatioPerLevel", "Overlap damage factor per level: an overlapping entity takes the tool attack damage * this factor per hit. Default 2.0 = 4x Blue (0.5).");
        PROPERTIES.put("red/damageTiming", "Which attack damage Red uses: 1 = snapshot at release (default), 2 = live value at every hit.");
        PROPERTIES.put("red/hitIntervalTicks", "Overlap damage interval in ticks. Default 2. Without hitIntervalFormula it is reduced by (level - 1), min 1.");
        PROPERTIES.put("red/durationTicks", "Lifetime in ticks from spawn (including flight). Default 320 (16 s), 3.2x Blue's 100 - it needs the time because it flies at 1/8 speed.");
        PROPERTIES.put("red/tearFactor", "Tear factor of the Red channel. Default 1.0: a single level-1 Red (force 8) deals 8 damage per tick, the same as two level-1 Blue orbs pulling against each other.");
        PROPERTIES.put("red/tearOpposedMultiplier", "Max tear multiplier when forces oppose. Default 8.\nAngles <= 90 deg get no bonus; it rises smoothly to this value at 180 deg:\n  two Reds in the same direction = 16, fully opposed = (8+8)*8 = 128;\n  Blue+Red in the same direction = 16, fully opposed = (8+8)*8 = 128.");
        PROPERTIES.put("red/pushCaster", "Whether the caster is also pushed away from the Red center. Default false.");
        PROPERTIES.put("red/pushOtherPlayers", "Whether other players are pushed. Default true.");
        PROPERTIES.put("red/casterRatio", "Extra multiplier when pushing the caster (only when pushCaster is on). Default 1.0.");
        PROPERTIES.put("red/coreAlpha", "Particle opacity of the Red core point (client render). Default 0.45.");
        PROPERTIES.put("red/outerAlpha", "Particle opacity of the Red outer spikes (client render). Default 0.22.");
        PROPERTIES.put("red/requireHit", "Whether the orb is only released on a successful hit. Default false (released on a miss and on a real hit; one attack is merged into one orb).");
        PROPERTIES.put("red/maxActive", "Max simultaneous Red orbs per caster. 0 = unlimited (default).");
        PROPERTIES.put("red/chanceFormula", "Red trigger chance formula (Nashorn/JS). Empty = built-in default: level * chancePerLevel.\nVariables: level, maxLevel, chancePerLevel. No clamping.");
        PROPERTIES.put("red/spawnDistanceFormula", "Red end distance formula (blocks). Empty = level * distancePerLevel.\nVariables: level, maxLevel, distancePerLevel.");
        PROPERTIES.put("red/startDistanceFormula", "Red spawn distance formula (blocks): how far in front of the player it spawns. Empty = startDistance.\nVariables: level, maxLevel, startDistance, spawnDistance (end distance).");
        PROPERTIES.put("red/flySpeedFormula", "Red flight speed formula (blocks/s). Empty = level * speedPerLevel.");
        PROPERTIES.put("red/radiusFormula", "Red push radius formula (blocks). Empty = level * radiusPerLevel.");
        PROPERTIES.put("red/pushSpeedFormula", "Red push speed formula (blocks/s). Empty = level * pushSpeedPerLevel.");
        PROPERTIES.put("red/sizeFormula", "Red entity size formula (blocks). Empty = level * sizePerLevel.");
        PROPERTIES.put("red/damageRatioFormula", "Red damage factor formula. Empty = level * ratioPerLevel.\nVariables: level, maxLevel, ratioPerLevel, attackDamage (tool attack damage at release).");
        PROPERTIES.put("red/hitIntervalFormula", "Red damage interval formula (integer, floored). Empty = max(1, hitIntervalTicks - (level - 1)).");
        PROPERTIES.put("red/durationFormula", "Red lifetime formula (integer, floored). Empty = durationTicks * level.");
        PROPERTIES.put("red/tearDamageFormula", "Red tear damage formula. Empty = force * tearFactor * (opposed ? opposedMultiplier : 1).\nVariables: force (Red force + same-direction Blue force, blocks/s), redForce, blueForce, factor (tearFactor), opposed (0/1), opposedMultiplier, orbs, level, maxLevel.\nSettled continuously while the target is inside the radius; two opposing orbs are not required.");
        PROPERTIES.put("red/explodeOnBlock", "Whether Red triggers an explosion every 2 ticks while touching a block (real explosion).\nPower = the orb's damage; actual explosion size = sqrt(power) * [explosion] radiusScale. Default false.");
        PROPERTIES.put("red/tearHitsEntities", "Whether Red's tear damage also hits dropped-item-like entities (dropped items, XP orbs, arrows...). Default false, same rules as Blue.");
        PROPERTIES.put("red/directHitsEntities", "Whether Red's overlap (direct) damage also hits dropped-item-like entities. Default false; when on, dropped items and XP orbs take damage and vanish when depleted.");
        PROPERTIES.put("purple/maxLevel", "Max level of Purple (enhancement cap only, not used in the math).");
        PROPERTIES.put("purple/freeModifiers", "How many modifier slots Purple consumes.");
        PROPERTIES.put("purple/items", "Enhancement items for Purple. Format: registryname or registryname:meta, comma separated. Default purple dye.");
        PROPERTIES.put("purple/itemAmount", "Enhancement items consumed per enhancement. Default 320 (5 stacks).");
        PROPERTIES.put("purple/requireHit", "Whether the orb is only released on a successful hit. Default false (released on a miss and on a real hit; one attack is merged into one orb).");
        PROPERTIES.put("purple/maxActive", "Max simultaneous Purple orbs per caster. 0 = unlimited (default).");
        PROPERTIES.put("purple/chancePerLevel", "Trigger chance per level (100% at level 1 by default). Without chanceFormula: level * this value.");
        PROPERTIES.put("purple/distancePerLevel", "End distance per level (blocks): how far the look end is from the eyes. Default 8.");
        PROPERTIES.put("purple/startDistance", "Spawn distance (blocks) in front of the player. Default 1.");
        PROPERTIES.put("purple/speedPerLevel", "Flight speed per level (blocks/s). Default 1 (1 block/s).");
        PROPERTIES.put("purple/sizePerLevel", "Entity size per level (blocks). Default 1.0; this size is also the entrainment range: every entity intersecting the hitbox is dragged along (even through walls).");
        PROPERTIES.put("purple/damageRatioPerLevel", "Overlap damage factor per level: an overlapping entity takes the tool attack damage * this factor every tick.\nDefault 10 (20x Blue's 0.5, 5x Red's 2). The damage is absolute.");
        PROPERTIES.put("purple/damageTiming", "Which attack damage Purple uses: 1 = snapshot at release (default), 2 = live value at every hit.");
        PROPERTIES.put("purple/hitIntervalTicks", "Overlap damage interval in ticks. Default 1: once per tick.");
        PROPERTIES.put("purple/durationTicks", "Lifetime in ticks from spawn (including flight). Default 160 (8 s).");
        PROPERTIES.put("purple/explodeOnBlock", "Whether Purple triggers an explosion every 2 ticks while touching a block (a real explosion, blocked by blast protection).\nPower = the orb's damage; actual explosion size = sqrt(power) * [explosion] radiusScale. Default false.\nBlocks with hardness < 0 (bedrock, barrier...) do not trigger.");
        PROPERTIES.put("purple/infinityExplodeOnBlock", "Whether Unlimited Purple triggers an explosion every 2 ticks while touching a block (real explosion). Default false.\nPower = the orb's damage; actual explosion size = sqrt(power) * [explosion] radiusScale.\nIndependent switch from Purple's explodeOnBlock. Blocks with hardness < 0 do not trigger.");
        PROPERTIES.put("purple/annihilate", "Purple annihilation mode: deletes the blocks inside the orb hitbox (no drops, ignores blast resistance and hardness).\nIndependent from explodeOnBlock; when both are on, annihilation wins (this orb no longer runs edge/full-scan explosions).\nFluids are not removed. Default false.");
        PROPERTIES.put("purple/infinityAnnihilate", "Unlimited Purple annihilation mode: same rules as Purple's annihilate, independent switch. Default false.");
        PROPERTIES.put("purple/tearHitsEntities", "Whether Purple's tear damage also hits dropped-item-like entities. Default false. Note: Purple has no pull/repel force and never settles tear damage, so this switch currently does nothing; it is kept for symmetry with Blue/Red.");
        PROPERTIES.put("purple/directHitsEntities", "Whether Purple's carried (direct) damage also hits dropped-item-like entities. Default false. When on, overlapping dropped items and XP orbs take absolute damage each tick and vanish when depleted.");
        PROPERTIES.put("purple/infinityTearHitsEntities", "Whether Unlimited Purple's tear damage also hits dropped-item-like entities. Default true. Note: Unlimited Purple has no pull/repel force and never settles tear damage, so this switch currently does nothing; kept for symmetry.");
        PROPERTIES.put("purple/infinityDirectHitsEntities", "Whether Unlimited Purple's direct damage also hits dropped-item-like entities. Default true: dropped items and XP orbs inside the body or inside the 3x-size zone take damage and vanish when depleted. Beware: it can clear your own dropped items.");
        PROPERTIES.put("purple/coreAlpha", "Particle opacity of Purple (client render). Default 0.65. No spikes, just one sphere layer.");
        PROPERTIES.put("purple/infinityAlpha", "Particle opacity of Unlimited Purple (client render). Default 0.88.");
        PROPERTIES.put("purple/chanceFormula", "Purple trigger chance formula (Nashorn/JS). Empty = level * chancePerLevel.");
        PROPERTIES.put("purple/spawnDistanceFormula", "Purple end distance formula (blocks). Empty = level * distancePerLevel.");
        PROPERTIES.put("purple/startDistanceFormula", "Purple spawn distance formula (blocks). Empty = startDistance.\nVariables: level, maxLevel, startDistance, spawnDistance (end distance).");
        PROPERTIES.put("purple/flySpeedFormula", "Purple flight speed formula (blocks/s). Empty = level * speedPerLevel.");
        PROPERTIES.put("purple/sizeFormula", "Purple entity size formula (blocks). Empty = level * sizePerLevel.");
        PROPERTIES.put("purple/damageRatioFormula", "Purple damage factor formula. Empty = level * ratioPerLevel.\nVariables: level, maxLevel, ratioPerLevel, attackDamage (tool attack damage at release).");
        PROPERTIES.put("purple/hitIntervalFormula", "Purple damage interval formula (integer, floored). Empty = hitIntervalTicks.");
        PROPERTIES.put("purple/durationFormula", "Purple lifetime formula (integer, floored). Empty = durationTicks * level.");
        PROPERTIES.put("explosion/radiusScale", "Explosion size factor: actual size = sqrt(power) * this factor (ray length / crater scale; entity damage radius = 2 * size).\nPower is still the orb's damage number; the square root keeps a big power from digging a crater hundreds of blocks wide. Default 1.0: Blue 5 -> 2.2, Red 20 -> 4.5, Purple 100 -> 10, Unlimited Purple 400 -> 20.");
        PROPERTIES.put("explosion/particleLimit", "Max block positions to spawn particles for per explosion (2 particles each).\nVanilla is unlimited, which means millions of particles/packets at large power. Default 256; 0 = no block particles at all.");
        PROPERTIES.put("explosion/bodyScanIntervalTicks", "Interval (ticks) of the full sphere volume scan. Every solid block inside the orb hitbox gets a full explosion at its center (same as edge-touch explosions; fluids do not trigger).\nClears blocks fully swallowed by the orb with no reachable surface. Default 20 = 1 s.");
        PROPERTIES.put("explosion/maxPerBlock", "How many times the same block can be exploded by one orb (edge-touch and full scan share the counter).\nPast the cap the block is skipped, so blast-immune blocks do not explode every 2 ticks forever. Default 4; 0 = unlimited.");
        PROPERTIES.put("soulbound/signature", "Whether soulbound signing is enabled: record the signer on enhancement; re-enhancing with a new signer overwrites the signature without consuming items.");
        PROPERTIES.put("soulbound/protection", "Whether soulbound protection is enabled: blocks voluntary drops, disarm (Astral Sorcery/Undone), pickup by others, and recovers/re-issues dropped items.");
        PROPERTIES.put("soulbound/intercept", "Whether intercept-style disarm protection is enabled: the disarm is caught the moment the item is about to leave its slot (no drop, no fountain, no gap).");
        PROPERTIES.put("timingmode/flintItem", "Flint item used by timing-mode enhancements. Default minecraft:flint.");
        PROPERTIES.put("timingmode/enableMultiLayer", "Whether to generate timing-mode enhancements for Multi-Layer Armor (modes 1-4).");
        PROPERTIES.put("timingmode/enableBlossom", "Whether to generate timing-mode enhancements for Falling Blossom (modes 1-3).");
        PROPERTIES.put("timingmode/enableLifeContract", "Whether to generate timing-mode enhancements for Life Contract (modes 1-3).");
        PROPERTIES.put("timingmode/enableStarAbsorb", "Whether to generate timing-mode enhancements for Star Absorb (modes 1-3).");
        PROPERTIES.put("timingmode/multiLayerItems", "Enhancement item for Multi-Layer Armor timing modes (empty = no tool-station recipe). Recipe: 1 item + mode-value flints. Comma/semicolon separated.");
        PROPERTIES.put("timingmode/blossomItems", "Enhancement item for Falling Blossom timing modes (empty = no tool-station recipe).");
        PROPERTIES.put("timingmode/lifeContractItems", "Enhancement item for Life Contract timing modes (empty = no tool-station recipe).");
        PROPERTIES.put("timingmode/starAbsorbItems", "Enhancement item for Star Absorb timing modes (empty = no tool-station recipe).");
        PROPERTIES.put("timingmode/enableGasMask", "Whether to generate timing-mode enhancements for Gas Mask / Super Gas Mask (modes 1-3, shared).");
        PROPERTIES.put("timingmode/gasMaskItems", "Enhancement item for Gas Mask timing modes (empty = no tool-station recipe).");
        PROPERTIES.put("effecttable/requireOp", "Whether /foxtinkertraits reload (alias /ftt) requires OP (permission level 2).\nDefault: true on a dedicated server (only OPs can reload), false on a client/integrated server (any player can reload effects.js, convenient for single-player and tinkering).\nOn a dedicated server this is forced to true: the config file is rewritten to true at load. The permission check runs on the server only, so a normal player editing their own client config cannot affect the server.\nKeep the server OP-only: the script engine can access any Java class, so letting normal players reload equals giving them arbitrary code execution.\nRead at startup; changing it needs a game/server restart (a reload does not re-read it).");
        PROPERTIES.put("effecttable/persist", "Whether persistent storage is enabled (e.w.pcounter / e.pstore / e.wstore in scripts).\nWhen on, data is written to the main world save at data/foxtinkertraits_effects.dat and survives relog/restart;\nwhen off, these APIs read 0/empty and discard writes (normal e.counter is unaffected).\nOn by default.");
        PROPERTIES.put("death/guardMode", "Fallback mode for a death triggered while health is still above 0.\nBackground: some mods compute a target health themselves, call setHealth, decide death from the pre-write local value and then call onDeath directly without going through attackEntityFrom. This mod's health-write reduction raises that lethal write back above 0, but the other mod's local value stays 0, so the death still fires. Vanilla EntityPlayerMP#onDeath does not check the real health: it sends the death screen packet, the death message, drops the inventory and counts a death, and the respawn request is then rejected because health is above 0 - the death screen shows but clicking respawn leaves you where you were.\n1 = do nothing: a death triggered while health is above 0 is left to vanilla and the other mods.\n2 = full fallback (default): whenever a server player's real health is still above 0, the death is blocked.\nThe guard is injected at the very start of EntityPlayerMP#onDeath and returns before ForgeHooks.onLivingDeath is called, so no LivingDeathEvent is posted and the result does not depend on any event-listener priority or registration order; a LivingDeathEvent listener remains as a fallback for mods that post the event themselves and bypass onDeath.\nThe condition is: server player + real health > 0. Set it to 1 to disable the fallback.\nOnly applies to players: a mob calling onDeath while alive is a normal pattern in many mods (suicide, death animations) and blocking it would leave the mob stuck. A real death (health <= 0) is never blocked.");
        PROPERTIES.put("elytraflight/maxLevel", "Max enhancement level of Elytra Flight. Default 1: level 1 is exactly vanilla elytra handling; raising the cap lowers air drag and raises top speed per level.");
        PROPERTIES.put("elytraflight/freeModifiers", "Enhancement slots consumed per level (0 = free).");
        PROPERTIES.put("elytraflight/dragFormula", "Air drag scale formula (Nashorn/JS). Empty = built-in default pow(0.9, level - 1).\nReturn 1.0 = vanilla drag; lower = less drag and higher top speed; level 1 should return 1.0.\nVariables: level, maxLevel.\nNaN/Infinity is treated as 1.0; no clamping by default (see clampDrag).\nExample: pow(0.9, level - 1)");
        PROPERTIES.put("elytraflight/clampDrag", "Whether to clamp the drag scale to [dragMin, dragMax]. Default false: the formula result is used as-is.\nNote: without clamping a negative formula result makes drag greater than 1 (negative drag, exponential speedup), and a result near 0 makes top speed unbounded until the server movement check kicks in.");
        PROPERTIES.put("elytraflight/dragMin", "Lower bound of the drag scale, only used when clampDrag is on. Default 0.25.");
        PROPERTIES.put("elytraflight/dragMax", "Upper bound of the drag scale, only used when clampDrag is on. Default 1.0.");
        PROPERTIES.put("elytraflight/unlockPitch", "Whether gliding with this chestplate removes the vanilla pitch limit (-90..90, the \"gimbal lock\").\nDefault true: you can push the view past vertical while gliding and the physics uses the real pitch (loops / inverted flight possible).\nAfter landing the view is not snapped back to -90..90 right away: the pitch from the landing moment is kept until you turn the view back into range.\nSet false to keep the vanilla view limit.");
        PROPERTIES.put("elytraflight/invertedSpeedFactor", "Speed / acceleration cap multiplier while flying inverted (pitch beyond +/-90).\nDynamic reference: the highest speed and the average per-tick speed change reached while flying upright (|pitch| <= 90) during this gliding session. For inverted flight: total speed <= reference speed x this value, and per-tick speed change <= reference acceleration x this value. The acceleration cap is the important one: when pitch crosses +/-90 the vanilla physics pulls horizontal velocity toward the reversed look direction, producing tens of times the normal per-tick acceleration.\nThe speed reference freezes after the first inverted moment (so flipping back and forth cannot ratchet it up) and resets when a new glide starts.\n0 = uncapped. Default 2.0.");
        PROPERTIES.put("thruster/maxLevel", "Max enhancement level of Thruster. Levels linearly scale thrust acceleration, the ascent speed cap and the glide sustain speed (level 2 = 2x, level 3 = 3x); fuel consumption is unchanged. Default 3.");
        PROPERTIES.put("thruster/freeModifiers", "Enhancement slots consumed per level (0 = free). Default 0: current must stack without limit, so charging slots would run out quickly.");
        PROPERTIES.put("thruster/items", "Enhancement items for Thruster. Default minecraft:fireworks (firework rocket). Each enhancement adds current equal to the rocket flight duration (Fireworks.Flight, 1/2/3). Comma/semicolon separated.");
        PROPERTIES.put("thruster/accelPerLevel", "Vertical thrust acceleration per level in blocks/tick^2. Default 0.2; level 2 = 0.4, level 3 = 0.6. When the player has downward velocity (motionY < 0) the built-in thrust is doubled to brake the fall faster.");
        PROPERTIES.put("thruster/initialImpulse", "Launch impulse given on the first thrust of an airborne period, in blocks/tick. Default 0.08, about vanilla gravity, so it just cancels gravity; the ascent speed is built up by accelPerLevel. Re-pressing jump in midair does not give it again. Also doubled while moving downward.");
        PROPERTIES.put("thruster/maxSpeedPerLevel", "Ascending speed cap per level in blocks/tick. Default 0.6 (level 2 = 1.2, level 3 = 1.8).");
        PROPERTIES.put("thruster/rocketSpeed", "Glide-boost target speed at level 1 in blocks/tick. Default 1.5 (vanilla firework rocket feel); level 2 = 3.0, level 3 = 4.5.");
        PROPERTIES.put("thruster/hoverFuelPerSecond", "current consumed per second while thrusting. Default 4: 4 current per 1 second of thrust.");
        PROPERTIES.put("thruster/glideFuelPerSecond", "current consumed per second while glide-boosting. Default 1: 1 current = 1 second of firework acceleration. Higher levels do not increase consumption.");
        PROPERTIES.put("thruster/doubleTapTicks", "With an elytra: max tick gap between the two jump presses while sneaking (a double-tap) to unlock pure vertical thrust. The first tap may be the ground jump; you do not have to be gliding first. Default 6 (0.3 s).");
        PROPERTIES.put("slam/maxLevel", "Max enhancement level of Slam. Level N multiplies fall acceleration and the fall-damage distance by N + 1 (default 3 = 4x). Default 3.");
        PROPERTIES.put("slam/freeModifiers", "Enhancement slots consumed per level (0 = free). Default 0.");
        PROPERTIES.put("slam/items", "Enhancement items for Slam; comma/semicolon separated registry names. Default minecraft:anvil.");
        PROPERTIES.put("slam/multiplierPerLevel", "Extra multiplier per level: multiplier = 1 + level * this value. Default 1.0, i.e. level 1 = 2x, level 2 = 3x, level 3 = 4x.");
        PROPERTIES.put("slam/radius", "Horizontal radius (blocks) around the landing point in which living entities split the transferred fall damage. Default 1 (the vertical reach is about 2 blocks down).");
        PROPERTIES.put("thruster/accelFormula", "Thruster: vertical thrust acceleration per tick (Nashorn/JS). Empty = built-in: level * accelPerLevel * descendMultiplier (x2 while falling).\nVariables: level, perLevel (accelPerLevel), base (level * perLevel), motionY (current vertical speed), falling (1 = moving down), descendMultiplier (2 while falling, else 1).\nReturns: blocks/tick^2, used as-is (multiply by descendMultiplier yourself if you want the falling bonus). <=0 = no acceleration.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: base * descendMultiplier");
        PROPERTIES.put("thruster/impulseFormula", "Thruster: launch impulse given on the first thrust of an airborne period (Nashorn/JS). Empty = built-in: initialImpulse * descendMultiplier (x2 while falling).\nVariables: level, impulse (initialImpulse), base (= impulse), motionY (current vertical speed), falling (1 = moving down), descendMultiplier (2 while falling, else 1).\nReturns: blocks/tick, used as-is. <=0 = no impulse.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.");
        PROPERTIES.put("thruster/maxSpeedFormula", "Thruster: ascent speed cap while thrusting (Nashorn/JS). Empty = built-in: level * maxSpeedPerLevel.\nVariables: level, perLevel (maxSpeedPerLevel), base.\nReturns: blocks/tick. <=0 = cap 0 (cannot rise).\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.");
        PROPERTIES.put("thruster/glideSpeedFormula", "Thruster: glide-boost target speed (Nashorn/JS). Empty = built-in: level * rocketSpeed.\nVariables: level, rocketSpeed, base.\nReturns: blocks/tick. <=0 = no boost.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.");
        PROPERTIES.put("thruster/hoverFuelFormula", "Thruster: current consumed per second while thrusting (Nashorn/JS). Empty = built-in: hoverFuelPerSecond.\nVariables: level, perSecond (hoverFuelPerSecond), base.\nReturns: current per second. <=0 = no fuel use.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.");
        PROPERTIES.put("thruster/glideFuelFormula", "Thruster: current consumed per second while glide-boosting (Nashorn/JS). Empty = built-in: glideFuelPerSecond.\nVariables: level, perSecond (glideFuelPerSecond), base.\nReturns: current per second. <=0 = no fuel use.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.");
        PROPERTIES.put("slam/multiplierFormula", "Slam: level multiplier (Nashorn/JS). Empty = built-in: 1 + level * multiplierPerLevel.\nVariables: level, perLevel (multiplierPerLevel), base.\nReturns: multiplier, used for both fall acceleration and the fall-damage distance.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: 1 + level * perLevel * 1.5");
        PROPERTIES.put("slam/fallAccelFormula", "Slam: extra downward acceleration per tick while sneaking and falling (Nashorn/JS). Empty = built-in: (multiplier - 1) * 0.08.\nVariables: level, multiplier (this level's multiplier), gravity (vanilla 0.08 per tick), base.\nReturns: blocks/tick^2. <=0 = no extra acceleration.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.");
        PROPERTIES.put("slam/damageFormula", "Slam: total fall damage transferred to living entities below (Nashorn/JS), before splitting evenly. Empty = built-in: ceil((distance * multiplier - 3 - jumpBoost) * vanilla multiplier).\nVariables: level, distance, multiplier, jumpBoost, damageMultiplier, base.\nReturns: total damage (fractions allowed; split among targets). <=0 = no transfer.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.\nExample: base * 2");
        PROPERTIES.put("slam/radiusFormula", "Slam: horizontal radius (blocks) around the landing point for the damage transfer (Nashorn/JS). Empty = built-in: radius.\nVariables: level, radius, base.\nReturns: blocks. <=0 = only under the feet.\nHelpers: min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi), or use Math.*.\nShared variables (all traits): foodLevel, saturation, armor, health, maxHealth, speed, targetHealth / targetMaxHealth / targetArmor / targetSpeed (the other side of this hit: the attacker when hurt, the victim when attacking), relativeSpeed; when there is no opponent target* and relativeSpeed are 0.");
        PROPERTIES.put("sweetener/maxLevel", "Max level of Sweetener. Default 10: each level grants one modifier slot.");
        PROPERTIES.put("sweetener/slotsPerLevel", "Modifier slots granted per level. Default 1.");
        PROPERTIES.put("sweetener/items", "Enhancement items for Sweetener (shared by the tool and armor versions); comma/semicolon separated, and one enhancement consumes ALL listed items at once. Add a count with item*count (default 1); the same item may be split across several input slots. Default: 4 Ender Crystals + 1 Beacon (minecraft:end_crystal*4, minecraft:beacon). To keep only 1 Beacon, write minecraft:beacon*1 (plain minecraft:beacon is treated as a legacy value and upgraded).");
    }

    private ConfigEnglish() {
    }

    /**
     * 把英文注释追加到已有的中文注释后面。
     *
     * <p>注意：{@link FoxConfig#load(File)} 里每次启动都会用中文注释重新调用 {@code cfg.getXxx(...)}，
     * 因此这里每次都会重新拼一遍「中文 + 英文」，内容与上次相同。是否需要落盘由
     * {@link #isBilingual(File)} 判断（看磁盘上是否已经写过英文）。
     */
    static void apply(Configuration cfg) {
        for (Map.Entry<String, String> entry : CATEGORIES.entrySet()) {
            if (!cfg.hasCategory(entry.getKey())) {
                continue;
            }
            ConfigCategory category = cfg.getCategory(entry.getKey());
            String chinese = category.getComment();
            if (!alreadyHas(chinese, entry.getValue())) {
                category.setComment(join(chinese, entry.getValue()));
            }
        }
        for (Map.Entry<String, String> entry : PROPERTIES.entrySet()) {
            String key = entry.getKey();
            int slash = key.indexOf('/');
            if (slash <= 0) {
                continue;
            }
            String category = key.substring(0, slash);
            String name = key.substring(slash + 1);
            if (!cfg.hasKey(category, name)) {
                continue;
            }
            Property property = cfg.getCategory(category).get(name);
            if (property == null) {
                continue;
            }
            String chinese = property.getComment();
            if (!alreadyHas(chinese, entry.getValue())) {
                property.setComment(join(chinese, entry.getValue()));
            }
        }
    }

    /**
     * 磁盘上的配置文件是否已经包含全部英文注释（用于决定升级后要不要强制保存一次）。
     */
    static boolean isBilingual(File file) {
        if (file == null || !file.isFile()) {
            return false;
        }
        String text;
        try {
            text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return false;
        }
        for (String english : CATEGORIES.values()) {
            if (!text.contains(firstLine(english))) {
                return false;
            }
        }
        for (String english : PROPERTIES.values()) {
            if (!text.contains(firstLine(english))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 多行英文注释在 cfg 里是每行一个 {@code #}，只有第一行是连续文本，用它做存在性检查。
     */
    private static String firstLine(String english) {
        int newline = english.indexOf('\n');
        return newline < 0 ? english : english.substring(0, newline);
    }

    private static boolean alreadyHas(String chinese, String english) {
        return english == null || english.isEmpty()
                || (chinese != null && chinese.contains(english));
    }

    /**
     * Forge 在 {@code cfg.getXxx(...)} 里就已经把 {@code [range: ...] / [default: ...]} 追加到注释末尾了。
     * 英文要插在这个后缀之前，否则会变成「中文 [range] / 英文」这种中英被后缀劈开的样子。
     */
    private static final java.util.regex.Pattern MANDATORY_SUFFIX = java.util.regex.Pattern.compile(
            "\\s*\\[(?:range: [^\\]]*|default: [^\\]]*|valid values: [^\\]]*)\\]$");

    private static String join(String chinese, String english) {
        if (chinese == null || chinese.isEmpty()) {
            return english;
        }
        java.util.regex.Matcher suffix = MANDATORY_SUFFIX.matcher(chinese);
        if (suffix.find()) {
            return chinese.substring(0, suffix.start()) + "\n" + english + chinese.substring(suffix.start());
        }
        return chinese + "\n" + english;
    }
}
