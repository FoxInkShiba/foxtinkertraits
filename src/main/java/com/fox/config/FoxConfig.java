package com.fox.config;

import com.fox.formula.FormulaEngine;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import java.io.File;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

public final class FoxConfig {

    // 半神 Demigod
    public static int demigodMaxLevel = 1;
    public static float demigodPerLevel = 0.5f;
    public static boolean demigodHalveHealing = false;
    public static int demigodFreeModifiers = 1;
    public static String demigodItems = "minecraft:dragon_egg";
    /** 半神减伤公式（返回减伤率 r）。留空 = {@code level * perLevel}。 */
    public static String demigodFormula = "";

    // 芝诺的乌龟 Zeno's Turtle
    public static int turtleMaxLevel = 1;
    public static float turtlePerLevel = 0.5f;
    public static int turtleFreeModifiers = 1;
    public static double turtleMinHealth = 0.0;
    public static boolean turtleStackWithDemigod = false;
    public static String turtleItems = "minecraft:totem_of_undying";
    /** 芝诺的乌龟每次强化消耗的强化物数量。默认 5。 */
    public static int turtleItemAmount = 5;
    /** 乌龟公式（返回本次允许的最大损失比例）。留空 = {@code pow(perLevel, level)}。 */
    public static String turtleFormula = "";

    // 落花之情 Falling Blossom
    public static int blossomMaxLevel = 1;
    public static double blossomDurabilityPerDamage = 100.0;
    public static int blossomDamageTiming = 2;
    public static int blossomFreeModifiers = 1;
    public static String blossomItems = "minecraft:red_flower";
    /** 落花之情每次强化消耗的强化物数量。默认 320（5 组）。 */
    public static int blossomItemAmount = 320;
    /** 落花之情公式（返回本次抵扣的伤害量）。留空 = {@code min(damage, durability / perDamage)}。 */
    public static String blossomFormula = "";

    // 残命之契 Life Contract
    public static int lifeContractMaxLevel = 10;
    public static int lifeContractFreeModifiers = 1;
    public static int lifeContractDamageTiming = 3;
    public static float lifeContractDamageReductionScale = 1.0f;
    public static String lifeContractItems = "minecraft:golden_apple";
    /** 残命之契公式（返回减伤率 r）。留空 = 按等级算 base，再按 damageReductionScale 倒数缩放。 */
    public static String lifeContractFormula = "";

    // 防毒面具 Gas Mask
    public static int gasMaskMaxLevel = 5;
    public static float gasMaskPerLevel = 0.10f;
    public static int gasMaskFreeModifiers = 1;
    public static int gasMaskCoalAmount = 10;
    public static String gasMaskItems = "minecraft:coal:1";
    /**
     * 防毒面具/超级防毒面具的默认模式（可被「模式强化」覆盖）。
     * 1=只免疫负面；2=免疫负面+中立；3=免疫全部效果。
     */
    public static int gasMaskMode = 1;
    /** 防毒面具公式（返回取消概率）。留空 = {@code level * perLevel}。 */
    public static String gasMaskFormula = "";

    // 超级防毒面具 Super Gas Mask
    public static int superGasMaskPaperAmount = 64;
    public static String superGasMaskItems = "minecraft:paper";
    /** 超级防毒面具公式（返回取消概率）。留空 = 1（必定取消）。 */
    public static String superGasMaskFormula = "";

    // 反击 Counterstrike（工具强化）
    public static int counterMaxLevel = 1;
    public static float counterChance = 1.0f;
    public static int counterMaxPerTick = 20;
    public static int counterFreeModifiers = 1;
    public static String counterItems = "minecraft:diamond_sword";
    /** 反击概率公式。留空 = {@code chance}（直接用配置的 fixed 概率）。 */
    public static String counterFormula = "";

    // 自动攻击 Auto Attack（工具强化）
    public static int autoAttackMaxLevel = 1;
    public static int autoAttackFreeModifiers = 1;
    public static String autoAttackItems = "minecraft:iron_sword";

    // 诸武精通 Weapon Mastery（远程工具强化）
    public static int weaponMasterMaxLevel = 5;
    public static float weaponMasterPerLevel = 0.10f;
    public static int weaponMasterFreeModifiers = 1;
    public static String weaponMasterItems = "minecraft:arrow";
    /** 诸武精通每次强化消耗的强化物数量。默认 64。 */
    public static int weaponMasterItemAmount = 64;
    /** 诸武精通公式（返回额外伤害）。留空 = {@code level * perLevel * attack}。 */
    public static String weaponMasterFormula = "";

    // 多重打击 Multi Strike（投射物强化）
    public static int multiStrikeMaxLevel = 20;
    public static int multiStrikeFreeModifiers = 1;
    public static String multiStrikeItems = "minecraft:bow";
    /** 多重打击每次强化消耗的强化物数量。默认 5。 */
    public static int multiStrikeItemAmount = 5;
    public static float multiStrikeDamageMultiplier = 1.0f;
    /** 多重打击：补打次数公式（整数，向下取整）。留空 = {@code level}。 */
    public static String multiStrikeHitsFormula = "";
    /** 多重打击：每次补打伤害公式。留空 = {@code baseDamage * pow(multiplier, index)}。 */
    public static String multiStrikeDamageFormula = "";
    /** 多重打击：穿透目标数公式（整数，向下取整）。留空 = {@code level}。 */
    public static String multiStrikePierceFormula = "";

    // 甜头 Sweetener（工具强化）
    /** 最大强化等级。每级增加一个强化槽位（默认 10 级）。 */
    public static int sweetenerMaxLevel = 10;
    /** 每级增加的强化槽位数量（默认 1）。 */
    public static int sweetenerSlotsPerLevel = 1;
    /** 强化物：一次强化同时消耗全部列出的物品，条目可用 {@code 物品id*数量} 指定个数。 */
    public static final String SWEETENER_ITEMS_DEFAULT = "minecraft:end_crystal*4, minecraft:beacon";
    /** 上一版默认值，用于把旧配置文件迁移到新默认配方。 */
    private static final String SWEETENER_ITEMS_LEGACY = "minecraft:beacon";
    /** 强化物（默认 4 个末影水晶 + 1 个信标）。 */
    public static String sweetenerItems = SWEETENER_ITEMS_DEFAULT;

    // 不死 Undying
    public static boolean undyingEnabled = false;
    public static int undyingMaxLevel = 1;
    public static float undyingMinHealth = 1.0f;
    public static int undyingFreeModifiers = 1;
    public static String undyingItems = "minecraft:tallgrass:1";
    public static boolean undyingRenderEnabled = true;
    public static float undyingRenderAlpha = 0.32f;

    // 穿甲保护 Piercing Protection（盔甲强化）
    public static int piercingProtectionMaxLevel = 4;
    public static float piercingProtectionPerLevel = 0.06f;
    public static int piercingProtectionFreeModifiers = 1;
    public static String piercingProtectionItems = "minecraft:brick";
    /** 穿甲保护每次强化消耗的强化物数量。默认 64。 */
    public static int piercingProtectionItemAmount = 64;
    /** 穿甲保护公式（返回减伤率 r）。留空 = {@code level * perLevel}。 */
    public static String piercingProtectionFormula = "";

    // 吸星大法 Star Absorb（盔甲强化）
    public static int starAbsorbMaxLevel = 1;
    public static float starAbsorbBaseRatio = 0.5f;
    /** 吸星大法：伤害转恢复池的比例公式。留空 = {@code level * baseRatio}。 */
    public static String starAbsorbGainFormula = "";
    /** 吸星大法：每 tick 治疗量公式。留空 = {@code pool * x / (currentHealth * y)}。 */
    public static String starAbsorbHealFormula = "";
    public static float starAbsorbX = 1.0f;
    public static float starAbsorbY = 1.0f;
    public static boolean starAbsorbHealByEvent = true;
    public static int starAbsorbDamageTiming = 1;
    public static int starAbsorbFreeModifiers = 1;
    public static String starAbsorbItems = "tconstruct:slime_congealed:3";
    /** 吸星大法每次强化消耗的强化物数量。默认 64（凝固血块）。 */
    public static int starAbsorbItemAmount = 64;

    // 多层护甲 Multi-Layer Armor（盔甲强化）
    public static int multiLayerMaxLevel = 10;
    public static float multiLayerBaseRatio = 1.0f;
    /** 多层护甲：溢出治疗转护盾的比例公式。留空 = {@code level * baseRatio}。 */
    public static String multiLayerGainFormula = "";
    /** 多层护甲：护盾上限公式。留空 = {@code level * maxPerLevel}。 */
    public static String multiLayerCapFormula = "";
    /** 多层护甲：护盾抵扣量公式。留空 = {@code min(pool, damage)}。 */
    public static String multiLayerAbsorbFormula = "";
    public static float multiLayerMaxPerLevel = 20.0f;
    public static int multiLayerDamageTiming = 3;
    public static int multiLayerOverflowMode = 1;
    public static float multiLayerDecayPerSecond = 0.01f;
    public static int multiLayerFreeModifiers = 1;
    public static String multiLayerItems = "minecraft:iron_block";
    /** 多层护甲每次强化消耗的铁块数量。默认 8。 */
    public static int multiLayerItemAmount = 8;

    // sans（盔甲强化）
    public static int sansMaxLevel = 1;
    public static int sansFreeModifiers = 1;
    public static String sansItems = "minecraft:bone";
    /** 闪避路径：1=取消受击（LivingAttackEvent），2=取消生命值向下修改，3=两者都启用。 */
    public static int sansDodgePath = 3;
    /** 等级系数：闪避 = 基础闪避 × (等级 × perLevel)。 */
    public static float sansPerLevel = 1.0f;
    /** 最大生命值乘算系数：基础闪避 = 1 - 1/(getMaxHealth × maxHealthFactor)。 */
    public static float sansMaxHealthFactor = 1.0f;
    /** 残命之契的减伤是否按 sans 锁定前的真实生命上限计算（true 时 sans 不会把残命的减伤压成 0）。 */
    public static boolean sansLifeContractBeforeSans = true;
    /** 饱食度/饱和度加成阈值（占上限的比例，默认 0.5）。 */
    public static float sansSaturationThreshold = 0.5f;
    /** sans 闪避公式（返回闪避概率）。留空 = 由最大生命值与等级算出的两段式。 */
    public static String sansFormula = "";

    // 扎根（工具强化）
    public static int rootedMaxLevel = 2;
    public static int rootedFreeModifiers = 1;
    public static String rootedItems = "minecraft:slime";
    /** 1 级：给目标附加的击退抗性数额（属性上限 1.0，实际即免疫击退）。 */
    public static float rootedKnockbackResistanceBonus = 10.0f;
    /** 扎根持续时间（tick），每次命中刷新。默认 100 = 5 秒。 */
    public static int rootedDurationTicks = 100;

    // 本质（工具强化）
    public static int essenceMaxLevel = 1;
    public static int essenceFreeModifiers = 1;
    public static String essenceItems = "minecraft:golden_sword";
    /** 每级无视拦截的触发概率。默认 1.0 即必定触发。 */
    public static float essenceChancePerLevel = 1.0f;
    /** 本质公式（返回无视拦截的触发概率）。留空 = {@code level * chancePerLevel}。 */
    public static String essenceFormula = "";
    /** 是否可以用本质伤害创造模式玩家。 */
    public static boolean essenceCanHarmCreative = true;

    // 苍（工具强化）
    public static int blueMaxLevel = 1;
    public static int blueFreeModifiers = 1;
    public static String blueItems = "minecraft:dye:12";
    /** 苍每次强化消耗的强化物数量。默认 320（5 组）。 */
    public static int blueItemAmount = 320;
    /** 每级触发概率（未配置公式时用 {@code level × chancePerLevel}，1 级默认 100%）。 */
    public static float blueChancePerLevel = 1.0f;
    /** 每级出现距离（格）：视线末端离眼睛的距离。 */
    public static float blueDistancePerLevel = 8.0f;
    /** 停留点离玩家的距离（格）：苍球会飞到玩家正前方这么远。默认 1。 */
    public static float blueStopDistance = 1.0f;
    /** 每级飞行速度（格/秒）。 */
    public static float blueSpeedPerLevel = 8.0f;
    /** 每级吸引半径（格）。 */
    public static float blueRadiusPerLevel = 8.0f;
    /** 每级吸引速度（格/秒）：1 级 8 格/秒 = 从半径边缘 1 秒到球心。 */
    public static float bluePullSpeedPerLevel = 8.0f;
    /** 每级实体边长（格，立方体）。 */
    public static float blueSizePerLevel = 0.8f;
    /** 每级伤害系数：重合伤害 = 发射者当前近战攻击力 × 该系数。 */
    public static float blueDamageRatioPerLevel = 0.5f;
    /** 伤害取哪个时刻的攻击力：1 = 释放瞬间的工具攻击力快照（默认），2 = 每次命中现取。 */
    public static int blueDamageTiming = 1;
    /** 重合伤害间隔（tick）。 */
    public static int blueHitIntervalTicks = 5;
    /** 存在时间（tick，从生成算起）。 */
    public static int blueDurationTicks = 100;
    /** 异向撕扯伤害系数：每 1 点异向力（格/秒）造成多少伤害。默认 0.5。 */
    public static float blueTearFactor = 0.5f;
    /** 是否必须命中生物才释放（false = 挥空也放）。 */
    public static boolean blueRequireHit = false;
    /** 同一发射者同时最多存在几颗苍（0 = 不限）。 */
    public static int blueMaxActive = 0;
    /** 是否把发射者自己也吸向球心。 */
    public static boolean bluePullCaster = false;
    /** 是否牵引其他玩家。 */
    public static boolean bluePullOtherPlayers = true;
    /** 牵引发射者时额外乘的系数（仅 pullCaster 开启时生效）。 */
    public static float blueCasterPullRatio = 1.0f;
    /** 苍：触发概率公式。留空 = {@code level * chancePerLevel}。 */
    public static String blueChanceFormula = "";
    /** 苍：出现距离公式（格）。留空 = {@code level * distancePerLevel}。 */
    public static String blueDistanceFormula = "";
    /** 苍：停留点离玩家的距离公式（格）。留空 = {@code stopDistance}。 */
    public static String blueStopDistanceFormula = "";
    /** 苍：飞行速度公式（格/秒）。留空 = {@code level * speedPerLevel}。 */
    public static String blueSpeedFormula = "";
    /** 苍：吸引半径公式（格）。留空 = {@code level * radiusPerLevel}。 */
    public static String blueRadiusFormula = "";
    /** 苍：吸引速度公式（格/秒）。留空 = {@code level * pullSpeedPerLevel}。 */
    public static String bluePullSpeedFormula = "";
    /** 苍：实体边长公式（格）。留空 = {@code level * sizePerLevel}。 */
    public static String blueSizeFormula = "";
    /** 苍：伤害系数公式。留空 = {@code level * ratioPerLevel}。 */
    public static String blueDamageRatioFormula = "";
    /** 苍：伤害间隔公式（整数，向下取整）。留空 = {@code hitIntervalTicks}。 */
    public static String blueHitIntervalFormula = "";
    /** 苍：存在时间公式（整数，向下取整）。留空 = {@code durationTicks * level}。 */
    public static String blueDurationFormula = "";
    /** 苍：异向撕扯伤害公式。留空 = {@code opposeForce * tearFactor}。 */
    public static String blueTearFormula = "";
    /**
     * 苍：重合伤害（直接伤害）是否也打「掉落物之类」的实体（掉落物、经验球、箭矢等）。
     *
     * <p>默认 false：只打生物，以及末影水晶/船/矿车/挂饰这些本来就有受伤判定的非生物。
     */
    public static boolean blueDirectHitsEntities = false;
    /** 苍：撕扯伤害是否也打「掉落物之类」的实体。默认 false。 */
    public static boolean blueTearHitsEntities = false;
    /** 苍球核心光点的粒子不透明度（客户端渲染，0~1）。 */
    public static float blueCoreAlpha = 0.45f;
    /** 苍球外围光刺（吸引范围圆盘）的粒子不透明度（客户端渲染，0~1）。 */
    public static float blueOuterAlpha = 0.22f;

    // 赫（工具强化）——苍的反面：排斥、慢、高倍撕扯
    public static int redMaxLevel = 1;
    public static int redFreeModifiers = 1;
    public static String redItems = "minecraft:dye:1";
    /** 赫每次强化消耗的强化物数量。默认 320（5 组）。 */
    public static int redItemAmount = 320;
    /** 每级触发概率（未配置公式时用 {@code level × chancePerLevel}，1 级默认 100%）。 */
    public static float redChancePerLevel = 1.0f;
    /** 赫的终点距离（格）：视线末端离眼睛多远。 */
    public static float redDistancePerLevel = 8.0f;
    /** 赫的起点距离（格）：在玩家正前方多远处生成。默认 1。 */
    public static float redStartDistance = 1.0f;
    /** 每级飞行速度（格/秒）：苍的 1/8。 */
    public static float redSpeedPerLevel = 1.0f;
    /** 每级排斥半径（格）。 */
    public static float redRadiusPerLevel = 8.0f;
    /** 每级排斥速度（格/秒）：苍吸引速度的 1/8。 */
    public static float redPushSpeedPerLevel = 1.0f;
    /** 每级实体边长（格，立方体）：苍的 4 倍，排斥半径不变。 */
    public static float redSizePerLevel = 3.2f;
    /** 每级伤害系数：重合伤害 = 发射工具攻击力 × 该系数（苍的 4 倍）。 */
    public static float redDamageRatioPerLevel = 2.0f;
    /** 伤害取哪个时刻的攻击力：1 = 释放瞬间快照（默认），2 = 每次命中现取。 */
    public static int redDamageTiming = 1;
    /** 重合伤害间隔（tick）。 */
    public static int redHitIntervalTicks = 2;
    /** 存在时间（tick）：苍的 3.2 倍（配合 1/8 的速度）。默认 320 = 16 秒。 */
    public static int redDurationTicks = 320;
    /** 赫通道的撕扯系数：力度按 8/等级算，系数 1.0 时单颗 1 级赫就是每 tick 8 点。 */
    public static float redTearFactor = 1.0f;
    /** 完全对拉时的撕扯倍率（从直角开始平滑升到该值）。 */
    public static float redTearOpposedMultiplier = 8.0f;
    /** 是否必须命中生物才释放（false = 挥空也放）。 */
    public static boolean redRequireHit = false;
    /** 同一发射者同时最多存在几颗赫（0 = 不限）。 */
    public static int redMaxActive = 0;
    /** 是否把发射者自己也推离球心。 */
    public static boolean redPushCaster = false;
    /** 是否排斥其他玩家。 */
    public static boolean redPushOtherPlayers = true;
    /** 排斥发射者时额外乘的系数（仅 pushCaster 开启时生效）。 */
    public static float redCasterRatio = 1.0f;
    /** 赫球核心光点的粒子不透明度（客户端渲染，0~1）。 */
    public static float redCoreAlpha = 0.45f;
    /** 赫球外围光刺的粒子不透明度（客户端渲染，0~1）。 */
    public static float redOuterAlpha = 0.22f;
    /** 赫：触发概率公式。留空 = {@code level * chancePerLevel}。 */
    public static String redChanceFormula = "";
    /** 赫：终点距离公式（格）。留空 = {@code level * distancePerLevel}。 */
    public static String redDistanceFormula = "";
    /** 赫：起点距离公式（格）。留空 = {@code startDistance}。 */
    public static String redStartDistanceFormula = "";
    /** 赫：飞行速度公式（格/秒）。留空 = {@code level * speedPerLevel}。 */
    public static String redSpeedFormula = "";
    /** 赫：排斥半径公式（格）。留空 = {@code level * radiusPerLevel}。 */
    public static String redRadiusFormula = "";
    /** 赫：排斥速度公式（格/秒）。留空 = {@code level * pushSpeedPerLevel}。 */
    public static String redPushSpeedFormula = "";
    /** 赫：实体边长公式（格）。留空 = {@code level * sizePerLevel}。 */
    public static String redSizeFormula = "";
    /** 赫：伤害系数公式。留空 = {@code level * ratioPerLevel}。 */
    public static String redDamageRatioFormula = "";
    /** 赫：伤害间隔公式（整数，向下取整）。留空 = {@code hitIntervalTicks}。 */
    public static String redHitIntervalFormula = "";
    /** 赫：存在时间公式（整数，向下取整）。留空 = {@code durationTicks * level}。 */
    public static String redDurationFormula = "";
    /** 赫：撕扯伤害公式。留空 = {@code force * tearFactor * (opposed ? opposedMultiplier : 1)}。 */
    public static String redTearFormula = "";
    /** 苍：接触方块时每 tick 触发一次爆炸（威力 = 该球造成的伤害）。默认关。 */
    public static boolean blueExplodeOnBlock = false;
    /** 赫：接触方块时每 tick 触发一次爆炸。默认关。 */
    public static boolean redExplodeOnBlock = false;
    /** 赫：重合伤害（直接伤害）是否也打「掉落物之类」的实体。默认 false。 */
    public static boolean redDirectHitsEntities = false;
    /** 赫：撕扯伤害是否也打「掉落物之类」的实体。默认 false。 */
    public static boolean redTearHitsEntities = false;

    // 茈（虚式「茈」）——无力的纯伤害场
    public static int purpleMaxLevel = 1;
    public static int purpleFreeModifiers = 1;
    public static String purpleItems = "minecraft:dye:5";
    /** 虚式「茈」每次强化消耗的强化物数量。默认 320（5 组）。 */
    public static int purpleItemAmount = 320;
    /** 每级触发概率（未配置公式时用 {@code level × chancePerLevel}）。 */
    public static float purpleChancePerLevel = 1.0f;
    /** 终点距离（格）：视线末端离眼睛多远。 */
    public static float purpleDistancePerLevel = 8.0f;
    /** 起点距离（格）：在玩家正前方多远处生成。 */
    public static float purpleStartDistance = 1.0f;
    /** 每级飞行速度（格/秒）：默认 1，和赫一样。 */
    public static float purpleSpeedPerLevel = 1.0f;
    /** 每级实体边长（格）。默认 1.0；这也是卷入范围的唯一依据。 */
    public static float purpleSizePerLevel = 1.0f;
    /** 每级伤害系数：重合伤害 = 发射工具攻击力 × 该系数。默认 10。 */
    public static float purpleDamageRatioPerLevel = 10.0f;
    /** 伤害取哪个时刻的攻击力：1 = 释放瞬间快照（默认），2 = 每次命中现取。 */
    public static int purpleDamageTiming = 1;
    /** 重合伤害间隔（tick）。默认为 1：每 tick 一次绝对伤害。 */
    public static int purpleHitIntervalTicks = 1;
    /** 存在时间（tick）。默认 160 = 8 秒。 */
    public static int purpleDurationTicks = 160;
    /** 是否必须命中生物才释放（false = 挥空也放）。 */
    public static boolean purpleRequireHit = false;
    /** 同一发射者同时最多存在几颗茈（0 = 不限）。 */
    public static int purpleMaxActive = 0;
    /** 茈：接触方块时每 tick 触发一次爆炸。默认关。 */
    public static boolean purpleExplodeOnBlock = false;
    /** 无限制「茈」：接触方块时每 tick 触发一次爆炸。默认关。 */
    public static boolean infinityExplodeOnBlock = false;
    /**
     * 虚式「茈」：湮灭模式。和爆炸是两个独立开关，开启后优先级高于爆炸（不再对这颗球做接触爆炸/遍历爆炸）。
     *
     * <p>湮灭 = 直接删掉球体碰撞箱里的方块（无掉落、无视爆炸抗性），流体不删。默认关。
     */
    public static boolean purpleAnnihilate = false;
    /** 无限制「茈」：湮灭模式。规则同 {@link #purpleAnnihilate}。默认关。 */
    public static boolean infinityAnnihilate = false;
    /** 虚式「茈」：卷入伤害（直接伤害）是否也打「掉落物之类」的实体。默认 false。 */
    public static boolean purpleDirectHitsEntities = false;
    /** 虚式「茈」：撕扯伤害是否也打「掉落物之类」的实体（虚式茈本身没有撕扯，此项目前不触发）。默认 false。 */
    public static boolean purpleTearHitsEntities = false;
    /** 无限制「茈」：直接伤害是否也打「掉落物之类」的实体。默认 true。 */
    public static boolean infinityDirectHitsEntities = true;
    /** 无限制「茈」：撕扯伤害是否也打「掉落物之类」的实体（无限制茈本身没有撕扯，此项目前不触发）。默认 true。 */
    public static boolean infinityTearHitsEntities = true;
    /** 茈的粒子不透明度（客户端渲染，0~1）。没有射线，所以只有这一层。 */
    public static float purpleCoreAlpha = 0.65f;
    /** 无限制「茈」的粒子不透明度（带射线那版）。默认 0.88。 */
    public static float infinityAlpha = 0.88f;
    /** 茈：触发概率公式。留空 = {@code level * chancePerLevel}。 */
    public static String purpleChanceFormula = "";
    /** 茈：终点距离公式（格）。留空 = {@code level * distancePerLevel}。 */
    public static String purpleDistanceFormula = "";
    /** 茈：起点距离公式（格）。留空 = {@code startDistance}。 */
    public static String purpleStartDistanceFormula = "";
    /** 茈：飞行速度公式（格/秒）。留空 = {@code level * speedPerLevel}。 */
    public static String purpleSpeedFormula = "";
    /** 茈：实体边长公式（格）。留空 = {@code level * sizePerLevel}。 */
    public static String purpleSizeFormula = "";
    /** 茈：伤害系数公式。留空 = {@code level * ratioPerLevel}。 */
    public static String purpleDamageRatioFormula = "";
    /** 茈：伤害间隔公式（整数）。留空 = {@code hitIntervalTicks}。 */
    public static String purpleHitIntervalFormula = "";
    /** 茈：存在时间公式（整数）。留空 = {@code durationTicks * level}。 */
    public static String purpleDurationFormula = "";

    // 爆炸（苍/赫/虚式茈/无限制茈 共用）
    /**
     * 爆炸尺寸系数：实际爆炸尺寸 = {@code sqrt(威力) × 该系数}（射线长度与坑的尺度；实体伤害半径是尺寸的 2 倍）。
     *
     * <p>威力仍然是该球这一次的伤害数值；开方是为了让大威力不会炸出半径几百格的坑。
     * 默认 1.0，即 苍 5 → 2.2、赫 20 → 4.5、虚式茈 100 → 10、无限制茈 400 → 20。
     */
    public static float explosionRadiusScale = 1.0f;
    /** 每次爆炸最多为多少个方块位置生成粒子（原版每个方块 2 个，大威力时是几百万个）。默认 256。 */
    public static int explosionParticleLimit = 256;
    /** 定时完全遍历球体体积的间隔（tick）：球体内部被吞住、表面又碰不到方块时靠它补掉。默认 20 = 1 秒。 */
    public static int explosionBodyScanIntervalTicks = 20;
    /**
     * 同一个方块最多被这颗球引爆几次（接触爆炸和完全遍历共用一个计数）。
     *
     * <p>达到上限后不再对这个方块引爆（爆不动的黑曜石/铁块之类不会每 2 tick 一直响）。
     * 默认 4，0 = 不限。
     */
    public static int explosionMaxPerBlock = 4;

    // 灵魂绑定署名（对匠魂本体 soulbound 的增强）
    /** 是否启用灵魂绑定署名（强化时记录强化者，重复强化可覆盖且不消耗强化物）。 */
    public static boolean soulboundSignature = true;
    /**
     * 是否启用灵魂绑定保护：防主动丢弃、防缴械（星辉/Undone）、防别人捡走、掉落物回收与补发。
     */
    public static boolean soulboundProtection = true;
    /**
     * 是否启用「拦截式」防缴械。
     *
     * <p>开启时，缴械会在「物品刚要离开栏位」的那一瞬间被拦下（栏位不动、无掉落物、无喷泉、
     * 无空窗期）；关闭则退回「只在物品掉出后保护、等空位回收」的旧行为。
     * 默认 true。
     */
    public static boolean soulboundIntercept = true;

    // 模式强化（timing mode）：用「强化物 + N 个燧石」改变词条的模式（时机）
    /** 模式强化所用的燧石物品。 */
    public static String timingModeFlintItem = "minecraft:flint";
    /** 是否为多层护甲生成模式强化（时机 1-4）。 */
    public static boolean timingModeMultiLayer = true;
    /** 是否为落花之情生成模式强化（时机 1-3）。 */
    public static boolean timingModeBlossom = true;
    /** 是否为残命之契生成模式强化（时机 1-3）。 */
    public static boolean timingModeLifeContract = true;
    /** 是否为吸星大法生成模式强化（时机 1-3）。 */
    public static boolean timingModeStarAbsorb = true;
    // 各模式强化的强化物。默认留空：不提供强化台配方，避免与原词条的强化物配方互相覆盖。
    // 如需在强化台直接打出，填入强化物（多个用逗号/分号分隔），配方为「强化物 1 个 + 模式值个燧石」。
    /** 多层护甲模式强化的强化物（默认空）。 */
    public static String timingModeMultiLayerItems = "";
    /** 落花之情模式强化的强化物（默认空）。 */
    public static String timingModeBlossomItems = "";
    /** 残命之契模式强化的强化物（默认空）。 */
    public static String timingModeLifeContractItems = "";
    /** 吸星大法模式强化的强化物（默认空）。 */
    public static String timingModeStarAbsorbItems = "";
    /** 是否为防毒面具/超级防毒面具生成模式强化（时机 1-3）。 */
    public static boolean timingModeGasMask = true;
    /** 防毒面具/超级防毒面具模式强化的强化物（默认空，两者共用一族）。 */
    public static String timingModeGasMaskItems = "";

    // 鞘翅飞行（胸甲强化）
    /** 最大强化等级。默认 1：1 级即原版鞘翅手感，提高上限可获得更快的滑翔。 */
    public static int elytraFlightMaxLevel = 1;
    /** 每级消耗的强化槽数量，0 表示不消耗。 */
    public static int elytraFlightFreeModifiers = 1;
    /**
     * 空气阻力缩放公式（Nashorn/JS）。留空 = 内置默认 {@code pow(0.9, level - 1)}。
     *
     * <p>返回值 1.0 = 原版阻力；越小阻力越低、极速越高。可用变量：level、maxLevel。
     * 结果 NaN/Infinity 按 1.0 处理；默认不夹取，{@link #elytraFlightClampDrag} 开启后才夹取。
     */
    public static String elytraFlightDragFormula = "";
    /** 是否把阻力缩放系数夹到 {@code [dragMin, dragMax]}。默认关（公式返回什么就用什么）。 */
    public static boolean elytraFlightClampDrag = false;
    /** 阻力缩放下限（仅 clampDrag 开启时生效）。 */
    public static float elytraFlightDragMin = 0.25f;
    /** 阻力缩放上限（仅 clampDrag 开启时生效）。 */
    public static float elytraFlightDragMax = 1.0f;
    /** 滑翔时是否解除原版视角俯仰限制（-90~90 的“万向锁”）。默认开。 */
    public static boolean elytraFlightUnlockPitch = true;
    /**
     * 倒飞（俯仰超出 ±90°）时的速度/加速度上限倍数。
     *
     * <p>动态基准：本次滑翔中正着飞（|pitch| ≤ 90°）达到过的最高速度和平均每 tick 速度变化量。
     * 倒飞时总速度 ≤ 基准速度 × 该值，每 tick 速度变化量 ≤ 基准加速度 × 该值：（后者才是主要限制，
     * 原版在俯仰翻过 ±90° 那一瞬间会把水平速度往反向拉，单 tick 加速度可达正常飞行的几十倍）。
     * 倒飞第一次出现后速度基准冻结，回正再倒飞不会把上限越抬越高；重新起飞时重置。
     * 0 表示不限制。默认 2.0。
     */
    public static float elytraFlightInvertedSpeedFactor = 2.0f;

    // 推进器（靴子强化）
    /** 最大强化等级。等级线性放大推进加速度、上升速度上限与滑翔维持速度（默认 3 级）。 */
    public static int thrusterMaxLevel = 3;
    /** 每级消耗的强化槽数量，0 表示不消耗。 */
    public static int thrusterFreeModifiers = 0;
    /** 强化物（默认烟花火箭）。每次强化按该火箭的飞行时长增加 current（1/2/3 秒）。 */
    public static String thrusterItems = "minecraft:fireworks";
    /** 每级每 tick 的垂直推进加速度（默认 0.2；2 级 = 2 倍，3 级 = 3 倍；有向下速度时再翻倍）。 */
    public static float thrusterAccelPerLevel = 0.2f;
    /** 刚起飞推进时给的初速度（格/tick，默认 0.08 ≈ 原版重力，刚好抵消重力；空中重新按不给；下落中翻倍）。 */
    public static float thrusterInitialImpulse = 0.08f;
    /** 每级的上升速度上限（格/tick，默认 0.6；2 级 = 1.2，3 级 = 1.8）。 */
    public static float thrusterMaxSpeedPerLevel = 0.6f;
    /** 滑翔助推的目标速度：等级 1 默认 1.5 格/tick（烟花火箭手感），等级 2 = 2 倍、等级 3 = 3 倍。 */
    public static float thrusterRocketSpeed = 1.5f;
    /** 推进模式每秒消耗的 current（默认 4：每 4 current 换 1 秒）。 */
    public static float thrusterHoverFuelPerSecond = 4.0f;
    /** 鞘翅滑翔助推每秒消耗的 current（默认 1：1 current = 1 秒烟花加速）。 */
    public static float thrusterGlideFuelPerSecond = 1.0f;
    /** 有鞘翅时，蹲下双击跳跃两次按下的最大间隔（默认 6 = 0.3 秒），用来触发纯垂直推进。 */
    public static int thrusterDoubleTapTicks = 6;
    /** 推进加速度公式（Nashorn/JS）；留空 = 内置 level × accelPerLevel，下落中再 ×2。 */
    public static String thrusterAccelFormula = "";
    /** 起飞初速度公式（Nashorn/JS）；留空 = 内置 initialImpulse，下落中再 ×2。 */
    public static String thrusterImpulseFormula = "";
    /** 上升速度上限公式（Nashorn/JS）；留空 = 内置 level × maxSpeedPerLevel。 */
    public static String thrusterMaxSpeedFormula = "";
    /** 滑翔助推目标速度公式（Nashorn/JS）；留空 = 内置 level × rocketSpeed。 */
    public static String thrusterGlideSpeedFormula = "";
    /** 推进燃料消耗公式（Nashorn/JS），返回每秒消耗；留空 = 内置 hoverFuelPerSecond。 */
    public static String thrusterHoverFuelFormula = "";
    /** 滑翔助推燃料消耗公式（Nashorn/JS），返回每秒消耗；留空 = 内置 glideFuelPerSecond。 */
    public static String thrusterGlideFuelFormula = "";

    // 下砸（护腿强化）
    /** 最大强化等级。等级 N 把下落加速度与摔落伤害距离倍数提高到 N+1 倍（默认 3 级）。 */
    public static int slamMaxLevel = 3;
    /** 每级消耗的强化槽数量，0 表示不消耗。 */
    public static int slamFreeModifiers = 0;
    /** 强化物（默认铁砧）。 */
    public static String slamItems = "minecraft:anvil";
    /** 每级额外倍率：等级 N 时倍率 = 1 + N × 该值（默认 1.0，即 1 级 2 倍、2 级 3 倍、3 级 4 倍）。 */
    public static float slamMultiplierPerLevel = 1.0f;
    /** 落地伤害转移的判定半径（水平，格）。默认 1。 */
    public static float slamRadius = 1.0f;
    /** 等级倍率公式（Nashorn/JS）；留空 = 内置 1 + level × multiplierPerLevel。 */
    public static String slamMultiplierFormula = "";
    /** 下落额外加速度公式（Nashorn/JS），返回每 tick 额外向下加速度；留空 = 内置 (倍率-1) × 重力。 */
    public static String slamFallAccelFormula = "";
    /** 转移伤害公式（Nashorn/JS），返回平分前的总伤害；留空 = 内置（距离 × 倍率 套原版摔落公式）。 */
    public static String slamDamageFormula = "";
    /** 判定半径公式（Nashorn/JS），返回水平半径（格）；留空 = 内置 radius。 */
    public static String slamRadiusFormula = "";

    // 效果表（effects.js）
    /**
     * /foxtinkertraits reload 是否需要 OP（权限等级 2）。
     *
     * <p>默认按物理端决定：<b>专用服务器 true</b>（只有 OP 能重载），
     * <b>客户端/本地 false</b>（任何玩家都能重载，方便单人改脚本）。
     *
     * <p><b>专用服务器上这项会被强制为 true</b>：加载配置时直接纠正成 true 并写盘，
     * 权限判定只在服务端完成，普通玩家改自己客户端的配置文件不会影响服务器。
     * 脚本引擎可访问任意 Java 类，放开等于把任意代码执行权交给普通玩家。
     */
    public static boolean effectCommandRequireOp = defaultRequireOpForSide();

    /**
     * 是否启用效果表的持久化存储（{@code e.pcounter} / {@code e.pstore} / {@code e.wstore}）。
     *
     * <p>数据存在主世界存档的 {@code data/foxtinkertraits_effects.dat} 里，跨登录/重启保留。
     * 关闭后这些 API 读恒 0 / 空串、写入直接丢弃（普通 {@code e.counter} 不受影响）。
     * 默认开启。
     */
    public static boolean effectStorePersist = true;

    /**
     * 有生命值却触发死亡时的兜底模式（只有两个值）。
     *
     * <p>有些模组会「自己算一个目标血量 → 直接 {@code setHealth} → 用写入前的局部变量判死 →
     * 直接调 {@code onDeath}」，完全不经过 {@code attackEntityFrom}。
     * 本模组的写入层减伤把那次致命写入抬回正数后，对方那个局部变量仍然是 0，于是死亡照样触发；
     * 而原版 {@code EntityPlayerMP#onDeath} 不检查真实血量，会发死亡界面包、死亡提示、掉背包、
     * 记死亡次数，点「重生」时又因为 {@code getHealth() > 0} 被服务端拒绝 ——
     * 表现就是「死亡界面 + 点复活还在原地」。
     *
     * <p>拦截方式：ASM 注入在 {@code EntityPlayerMP#onDeath} 方法入口直接 return（先于
     * {@code ForgeHooks.onLivingDeath}，连 {@code LivingDeathEvent} 都不会发出去，不依赖其它模组
     * 的事件监听优先级/注册顺序）；另有一个 {@code LivingDeathEvent} 监听兜底「自己发死亡事件、
     * 绕过 {@code onDeath}」的模组。
     *
     * <p>1 = 完全不干预：有生命值却触发的死亡照原版/别的模组的行为走；<br>
     * 2 = 完全干预（默认）：只要服务端玩家真实血量 &gt; 0，就拦下这次死亡。
     * 只对玩家生效：生物在血量不为 0 时调 {@code onDeath} 是很多模组的正常写法（自杀、死亡演出），
     * 拦下来会让生物卡死。真死（血量 ≤ 0）永远不拦。
     */
    public static int deathGuardMode = 2;

    private FoxConfig() {
    }

    /** 配置文件路径。进世界重新加载公式时需要重新打开它。 */
    private static File configFile;

    /**
     * 全部公式槽位共用的辅助函数说明。
     *
     * <p>Nashorn 本身没有全局 {@code min/pow}，这些短形式由 {@code FormulaEngine}
     * 在编译前注入的 PROLOGUE 提供。
     */
    private static final String FORMULA_HELPERS =
            "可用函数：min / max / pow / abs / sqrt / floor / ceil / round / log / exp / clamp(v,lo,hi)，"
                    + "也可直接写 Math.*。\n"
                    + "通用变量（所有词条可用）：foodLevel（饱食度）、saturation（饱和度）、"
                    + "armor（自身护甲值）、health（当前生命值）、maxHealth（生命上限）、"
                    + "speed（自身速度，格/秒）、fallDistance（自身当前累计摔落高度，格）、"
                    + "targetHealth / targetMaxHealth / targetArmor / targetSpeed / targetFallDistance"
                    + "（本次伤害交互的对手：被打时是攻击者，打人时是被打的目标）、"
                    + "relativeSpeed（两人速度之差的模长，格/秒）；"
                    + "没有对手时 target* 与 relativeSpeed 均为 0。\n";

    /** 收集全部公式槽位：槽位键 → 公式文本。键统一取 {@code FormulaEngine} 的常量。 */
    private static Map<String, String> formulaTexts() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put(FormulaEngine.DEMIGOD, demigodFormula);
        map.put(FormulaEngine.TURTLE, turtleFormula);
        map.put(FormulaEngine.BLOSSOM, blossomFormula);
        map.put(FormulaEngine.LIFECONTRACT, lifeContractFormula);
        map.put(FormulaEngine.PIERCING, piercingProtectionFormula);
        map.put(FormulaEngine.SANS, sansFormula);
        map.put(FormulaEngine.GASMASK, gasMaskFormula);
        map.put(FormulaEngine.SUPER_GASMASK, superGasMaskFormula);
        map.put(FormulaEngine.ESSENCE, essenceFormula);
        map.put(FormulaEngine.WEAPONMASTER, weaponMasterFormula);
        map.put(FormulaEngine.COUNTER, counterFormula);
        map.put(FormulaEngine.MULTISTRIKE_HITS, multiStrikeHitsFormula);
        map.put(FormulaEngine.MULTISTRIKE_DAMAGE, multiStrikeDamageFormula);
        map.put(FormulaEngine.MULTISTRIKE_PIERCE, multiStrikePierceFormula);
        map.put(FormulaEngine.STARABSORB_GAIN, starAbsorbGainFormula);
        map.put(FormulaEngine.STARABSORB_HEAL, starAbsorbHealFormula);
        map.put(FormulaEngine.MULTILAYER_GAIN, multiLayerGainFormula);
        map.put(FormulaEngine.MULTILAYER_CAP, multiLayerCapFormula);
        map.put(FormulaEngine.MULTILAYER_ABSORB, multiLayerAbsorbFormula);
        map.put(FormulaEngine.BLUE_CHANCE, blueChanceFormula);
        map.put(FormulaEngine.BLUE_DISTANCE, blueDistanceFormula);
        map.put(FormulaEngine.BLUE_STOP, blueStopDistanceFormula);
        map.put(FormulaEngine.BLUE_SPEED, blueSpeedFormula);
        map.put(FormulaEngine.BLUE_RADIUS, blueRadiusFormula);
        map.put(FormulaEngine.BLUE_PULL, bluePullSpeedFormula);
        map.put(FormulaEngine.BLUE_SIZE, blueSizeFormula);
        map.put(FormulaEngine.BLUE_DAMAGE, blueDamageRatioFormula);
        map.put(FormulaEngine.BLUE_INTERVAL, blueHitIntervalFormula);
        map.put(FormulaEngine.BLUE_DURATION, blueDurationFormula);
        map.put(FormulaEngine.BLUE_TEAR, blueTearFormula);
        map.put(FormulaEngine.RED_CHANCE, redChanceFormula);
        map.put(FormulaEngine.RED_DISTANCE, redDistanceFormula);
        map.put(FormulaEngine.RED_START, redStartDistanceFormula);
        map.put(FormulaEngine.RED_SPEED, redSpeedFormula);
        map.put(FormulaEngine.RED_RADIUS, redRadiusFormula);
        map.put(FormulaEngine.RED_PUSH, redPushSpeedFormula);
        map.put(FormulaEngine.RED_SIZE, redSizeFormula);
        map.put(FormulaEngine.RED_DAMAGE, redDamageRatioFormula);
        map.put(FormulaEngine.RED_INTERVAL, redHitIntervalFormula);
        map.put(FormulaEngine.RED_DURATION, redDurationFormula);
        map.put(FormulaEngine.RED_TEAR, redTearFormula);
        map.put(FormulaEngine.PURPLE_CHANCE, purpleChanceFormula);
        map.put(FormulaEngine.PURPLE_DISTANCE, purpleDistanceFormula);
        map.put(FormulaEngine.PURPLE_START, purpleStartDistanceFormula);
        map.put(FormulaEngine.PURPLE_SPEED, purpleSpeedFormula);
        map.put(FormulaEngine.PURPLE_SIZE, purpleSizeFormula);
        map.put(FormulaEngine.PURPLE_DAMAGE, purpleDamageRatioFormula);
        map.put(FormulaEngine.PURPLE_INTERVAL, purpleHitIntervalFormula);
        map.put(FormulaEngine.PURPLE_DURATION, purpleDurationFormula);
        map.put(FormulaEngine.ELYTRA_DRAG, elytraFlightDragFormula);
        map.put(FormulaEngine.THRUSTER_ACCEL, thrusterAccelFormula);
        map.put(FormulaEngine.THRUSTER_IMPULSE, thrusterImpulseFormula);
        map.put(FormulaEngine.THRUSTER_MAX_SPEED, thrusterMaxSpeedFormula);
        map.put(FormulaEngine.THRUSTER_GLIDE_SPEED, thrusterGlideSpeedFormula);
        map.put(FormulaEngine.THRUSTER_HOVER_FUEL, thrusterHoverFuelFormula);
        map.put(FormulaEngine.THRUSTER_GLIDE_FUEL, thrusterGlideFuelFormula);
        map.put(FormulaEngine.SLAM_MULTIPLIER, slamMultiplierFormula);
        map.put(FormulaEngine.SLAM_ACCEL, slamFallAccelFormula);
        map.put(FormulaEngine.SLAM_DAMAGE, slamDamageFormula);
        map.put(FormulaEngine.SLAM_RADIUS, slamRadiusFormula);
        return map;
    }

    /**
     * 重新读取配置文件里的全部公式键并重新编译。
     *
     * <p>由 {@code FormulaEngine} 在玩家登录进世界时调用。只重读公式，
     * 其余配置项保持内存里的值（半路改等级上限之类不该在本局生效）。
     * 公式文本的注释只在 {@link #load(File)} 里维护，这里用空注释读取，且**不保存文件**，
     * 磁盘上的注释不会丢。
     */
    public static void reloadFormulas() {
        File file = configFile;
        if (file == null) {
            FormulaEngine.reloadAll(formulaTexts());
            return;
        }
        try {
            Configuration cfg = new Configuration(file);
            cfg.load();
            demigodFormula = readFormula(cfg, "demigod", "formula", demigodFormula);
            turtleFormula = readFormula(cfg, "turtle", "formula", turtleFormula);
            blossomFormula = readFormula(cfg, "blossom", "formula", blossomFormula);
            lifeContractFormula = readFormula(cfg, "lifecontract", "formula", lifeContractFormula);
            piercingProtectionFormula =
                    readFormula(cfg, "piercingprotection", "formula", piercingProtectionFormula);
            sansFormula = readFormula(cfg, "sans", "formula", sansFormula);
            gasMaskFormula = readFormula(cfg, "gasmask", "formula", gasMaskFormula);
            superGasMaskFormula = readFormula(cfg, "supergasmask", "formula", superGasMaskFormula);
            essenceFormula = readFormula(cfg, "essence", "formula", essenceFormula);
            weaponMasterFormula = readFormula(cfg, "weaponmaster", "formula", weaponMasterFormula);
            counterFormula = readFormula(cfg, "counter", "formula", counterFormula);
            multiStrikeHitsFormula =
                    readFormula(cfg, "multistrike", "hitsFormula", multiStrikeHitsFormula);
            multiStrikeDamageFormula =
                    readFormula(cfg, "multistrike", "damageFormula", multiStrikeDamageFormula);
            multiStrikePierceFormula =
                    readFormula(cfg, "multistrike", "pierceFormula", multiStrikePierceFormula);
            starAbsorbGainFormula =
                    readFormula(cfg, "starabsorb", "gainFormula", starAbsorbGainFormula);
            starAbsorbHealFormula =
                    readFormula(cfg, "starabsorb", "healFormula", starAbsorbHealFormula);
            multiLayerGainFormula =
                    readFormula(cfg, "multilayerarmor", "gainFormula", multiLayerGainFormula);
            multiLayerCapFormula =
                    readFormula(cfg, "multilayerarmor", "capFormula", multiLayerCapFormula);
            multiLayerAbsorbFormula =
                    readFormula(cfg, "multilayerarmor", "absorbFormula", multiLayerAbsorbFormula);
            blueChanceFormula =
                    readFormula(cfg, "blue", "chanceFormula", blueChanceFormula);
            blueDistanceFormula =
                    readFormula(cfg, "blue", "spawnDistanceFormula", blueDistanceFormula);
            blueStopDistanceFormula =
                    readFormula(cfg, "blue", "stopDistanceFormula", blueStopDistanceFormula);
            blueSpeedFormula =
                    readFormula(cfg, "blue", "flySpeedFormula", blueSpeedFormula);
            blueRadiusFormula =
                    readFormula(cfg, "blue", "radiusFormula", blueRadiusFormula);
            bluePullSpeedFormula =
                    readFormula(cfg, "blue", "pullSpeedFormula", bluePullSpeedFormula);
            blueSizeFormula =
                    readFormula(cfg, "blue", "sizeFormula", blueSizeFormula);
            blueDamageRatioFormula =
                    readFormula(cfg, "blue", "damageRatioFormula", blueDamageRatioFormula);
            blueHitIntervalFormula =
                    readFormula(cfg, "blue", "hitIntervalFormula", blueHitIntervalFormula);
            blueDurationFormula =
                    readFormula(cfg, "blue", "durationFormula", blueDurationFormula);
            blueTearFormula =
                    readFormula(cfg, "blue", "tearDamageFormula", blueTearFormula);
            redChanceFormula =
                    readFormula(cfg, "red", "chanceFormula", redChanceFormula);
            redDistanceFormula =
                    readFormula(cfg, "red", "spawnDistanceFormula", redDistanceFormula);
            redStartDistanceFormula =
                    readFormula(cfg, "red", "startDistanceFormula", redStartDistanceFormula);
            redSpeedFormula =
                    readFormula(cfg, "red", "flySpeedFormula", redSpeedFormula);
            redRadiusFormula =
                    readFormula(cfg, "red", "radiusFormula", redRadiusFormula);
            redPushSpeedFormula =
                    readFormula(cfg, "red", "pushSpeedFormula", redPushSpeedFormula);
            redSizeFormula =
                    readFormula(cfg, "red", "sizeFormula", redSizeFormula);
            redDamageRatioFormula =
                    readFormula(cfg, "red", "damageRatioFormula", redDamageRatioFormula);
            redHitIntervalFormula =
                    readFormula(cfg, "red", "hitIntervalFormula", redHitIntervalFormula);
            redDurationFormula =
                    readFormula(cfg, "red", "durationFormula", redDurationFormula);
            redTearFormula =
                    readFormula(cfg, "red", "tearDamageFormula", redTearFormula);
            purpleChanceFormula =
                    readFormula(cfg, "purple", "chanceFormula", purpleChanceFormula);
            purpleDistanceFormula =
                    readFormula(cfg, "purple", "spawnDistanceFormula", purpleDistanceFormula);
            purpleStartDistanceFormula =
                    readFormula(cfg, "purple", "startDistanceFormula", purpleStartDistanceFormula);
            purpleSpeedFormula =
                    readFormula(cfg, "purple", "flySpeedFormula", purpleSpeedFormula);
            purpleSizeFormula =
                    readFormula(cfg, "purple", "sizeFormula", purpleSizeFormula);
            purpleDamageRatioFormula =
                    readFormula(cfg, "purple", "damageRatioFormula", purpleDamageRatioFormula);
            purpleHitIntervalFormula =
                    readFormula(cfg, "purple", "hitIntervalFormula", purpleHitIntervalFormula);
            purpleDurationFormula =
                    readFormula(cfg, "purple", "durationFormula", purpleDurationFormula);
            elytraFlightDragFormula =
                    readFormula(cfg, "elytraflight", "dragFormula", elytraFlightDragFormula);
            thrusterAccelFormula =
                    readFormula(cfg, "thruster", "accelFormula", thrusterAccelFormula);
            thrusterImpulseFormula =
                    readFormula(cfg, "thruster", "impulseFormula", thrusterImpulseFormula);
            thrusterMaxSpeedFormula =
                    readFormula(cfg, "thruster", "maxSpeedFormula", thrusterMaxSpeedFormula);
            thrusterGlideSpeedFormula =
                    readFormula(cfg, "thruster", "glideSpeedFormula", thrusterGlideSpeedFormula);
            thrusterHoverFuelFormula =
                    readFormula(cfg, "thruster", "hoverFuelFormula", thrusterHoverFuelFormula);
            thrusterGlideFuelFormula =
                    readFormula(cfg, "thruster", "glideFuelFormula", thrusterGlideFuelFormula);
            slamMultiplierFormula =
                    readFormula(cfg, "slam", "multiplierFormula", slamMultiplierFormula);
            slamFallAccelFormula =
                    readFormula(cfg, "slam", "fallAccelFormula", slamFallAccelFormula);
            slamDamageFormula =
                    readFormula(cfg, "slam", "damageFormula", slamDamageFormula);
            slamRadiusFormula =
                    readFormula(cfg, "slam", "radiusFormula", slamRadiusFormula);
        } catch (Throwable ignored) {
            // 读取失败（文件被占用、语法错误等）：沿用内存里的公式文本。
        } finally {
            FormulaEngine.reloadAll(formulaTexts());
        }
    }

    private static String readFormula(Configuration cfg, String category, String name, String fallback) {
        return cfg.getString(name, category, fallback, "");
    }

    public static void load(File file) {
        configFile = file;
        Configuration cfg = new Configuration(file);
        cfg.load();

        migrateProperty(cfg, "minHealth", "turtle", "turtle", "minHealth");
        migrateProperty(cfg, "durabilityPerDamage", "blossom", "blossom", "durabilityPerDamage");
        removeProperty(cfg, "blossom", "durabilityCost");
        removeProperty(cfg, "blossom", "usePercentDurabilityCost");
        removeProperty(cfg, "blossom", "minDurabilityRatio");
        removeProperty(cfg, "durabilityCost", "blossom");
        removeProperty(cfg, "minDurabilityRatio", "blossom");
        removeProperty(cfg, "usePercentDurabilityCost", "blossom");

        demigodMaxLevel = cfg.getInt(
                "maxLevel", "demigod", demigodMaxLevel, 1, 100,
                "半神词条的最大强化等级。"
        );
        demigodPerLevel = cfg.getFloat(
                "perLevel", "demigod", demigodPerLevel, 0f, 1f,
                "半神每级对生命值修改的削减比例（作用于损失量，开启 halveHealing 时也作用于增加量）。"
        );
        demigodHalveHealing = cfg.getBoolean(
                "halveHealing", "demigod", demigodHalveHealing,
                "是否对生命值的增加量（回血）也按同样比例削减。默认关闭（只削减损失量）。"
        );
        demigodFreeModifiers = cfg.getInt(
                "freeModifiers", "demigod", demigodFreeModifiers, 0, 100,
                "半神每级消耗的强化槽数量，0 表示不消耗。"
        );
        demigodItems = cfg.getString(
                "items", "demigod", demigodItems,
                "半神词条的强化物，多个物品用逗号或分号分隔，填物品注册名（如 minecraft:dragon_egg）。"
        );
        demigodFormula = cfg.getString(
                "formula", "demigod", demigodFormula,
                "半神减伤公式（Nashorn/JS）。留空 = 内置默认：level * perLevel。\n"
                        + "可用变量：level（合计等级）、perLevel、loss（本次生命修改量，治疗时为负）、"
                        + "currentHealth、isHeal（受伤 0 / 治疗 1）、halveHealing（配置值 0/1）。\n"
                        + "返回值：减伤率 r。受伤时 loss *= (1 - r)；治疗时仅当 halveHealing 开启才按同一式子削减。\n"
                        + "不做数值夹取：r 为负表示放大这次修改（例如回血更多），r > 1 表示反向。\n"
                        + FORMULA_HELPERS
                        + "示例：level * perLevel * 2"
        );

        turtleMaxLevel = cfg.getInt(
                "maxLevel", "turtle", turtleMaxLevel, 1, 100,
                "芝诺的乌龟词条的最大强化等级。"
        );
        turtlePerLevel = cfg.getFloat(
                "perLevel", "turtle", turtlePerLevel, 0f, 1f,
                "芝诺的乌龟每级允许单次扣除当前生命值的比例上限。"
        );
        turtleFreeModifiers = cfg.getInt(
                "freeModifiers", "turtle", turtleFreeModifiers, 0, 100,
                "芝诺的乌龟每级消耗的强化槽数量，0 表示不消耗。"
        );
        Property turtleMinHealthProp = cfg.get(
                "turtle", "minHealth", 0.0,
                "乌龟生效所需的最小生命值。当玩家当前生命值低于此值时，乌龟词条不生效（半神不受影响）。",
                0.0, Double.MAX_VALUE
        );
        turtleMinHealth = turtleMinHealthProp.getDouble();
        turtleStackWithDemigod = cfg.getBoolean(
                "stackWithDemigod", "turtle", turtleStackWithDemigod,
                "乌龟生效时是否同时让半神生效。默认关闭；开启后先按半神减少本次掉血，再由乌龟限制单次最大掉血。"
        );
        turtleItems = cfg.getString(
                "items", "turtle", turtleItems,
                "芝诺的乌龟词条的强化物，多个物品用逗号或分号分隔，填物品注册名（如 minecraft:totem_of_undying）。"
        );
        turtleItemAmount = cfg.getInt(
                "itemAmount", "turtle", turtleItemAmount, 1, 320,
                "芝诺的乌龟每次强化消耗的强化物数量。默认 5。"
        );
        turtleFormula = cfg.getString(
                "formula", "turtle", turtleFormula,
                "芝诺的乌龟公式（Nashorn/JS）。留空 = 内置默认：pow(perLevel, level)。\n"
                        + "可用变量：level（合计等级）、perLevel、currentHealth、loss（本次损失量）、"
                        + "ratio（内置默认式的计算结果 pow(perLevel, level)）。\n"
                        + "返回值：本次允许的最大损失比例 r，单次掉血不超过 currentHealth * r。\n"
                        + "不做数值夹取：r < 0 会让目标回血，r > 1 等于不设上限。\n"
                        + FORMULA_HELPERS
                        + "示例：Math.min(1, level * 0.1)"
        );

        blossomMaxLevel = cfg.getInt(
                "maxLevel", "blossom", blossomMaxLevel, 1, 100,
                "落花之情词条的最大强化等级。每级使该件盔甲的耐久上限按倍数计入减伤池。"
        );
        Property blossomPerDamageProp = cfg.get(
                "blossom", "durabilityPerDamage", 100.0,
                "每多少点耐久上限可抵扣 1 点伤害（固定减伤）。默认 100，即 100 耐久 = 1 点减伤。",
                0.0000000000000001, Double.MAX_VALUE
        );
        blossomDurabilityPerDamage = blossomPerDamageProp.getDouble();
        blossomDamageTiming = cfg.getInt(
                "damageTiming", "blossom", blossomDamageTiming, 1, 3,
                "落花之情的减伤时机：1=原始攻击（LivingAttackEvent，护甲和保护前），2=LivingHurtEvent（默认，与事件型保护同阶段），3=最终生命值写入（与半神、乌龟同阶段）。"
        );
        blossomFreeModifiers = cfg.getInt(
                "freeModifiers", "blossom", blossomFreeModifiers, 0, 100,
                "落花之情每级消耗的强化槽数量，0 表示不消耗。"
        );
        blossomItems = cfg.getString(
                "items", "blossom", blossomItems,
                "落花之情词条的强化物，多个物品用逗号或分号分隔，填物品注册名（如 minecraft:red_flower）。"
        );
        blossomItemAmount = cfg.getInt(
                "itemAmount", "blossom", blossomItemAmount, 1, 320,
                "落花之情每次强化消耗的强化物数量。默认 320（5 组）。"
        );
        blossomFormula = cfg.getString(
                "formula", "blossom", blossomFormula,
                "落花之情公式（Nashorn/JS）。留空 = 内置默认：min(damage, durability / perDamage)。\n"
                        + "可用变量：damage（当前待减伤害）、durability（有效耐久池：未损坏且带该词条的护甲"
                        + "「最大耐久 × 等级」之和）、perDamage、level（合计等级）、pieces（件数）。\n"
                        + "返回值：本次要抵扣的伤害量（绝对值），最终伤害 = damage - 返回值。\n"
                        + "不做数值夹取：返回负值等于把这次伤害放大。\n"
                        + FORMULA_HELPERS
                        + "示例：Math.min(damage, durability / perDamage / 2)"
        );

        lifeContractMaxLevel = cfg.getInt(
                "maxLevel", "lifecontract", lifeContractMaxLevel, 1, 100,
                "残命之契词条的最大强化等级。默认 10 级；等级越高，生命值上限越低，伤害减免越高。"
        );
        lifeContractDamageTiming = cfg.getInt(
                "damageTiming", "lifecontract", lifeContractDamageTiming, 1, 3,
                "残命之契的减伤时机：1=原始攻击（LivingAttackEvent，护甲和保护前），"
                        + "2=LivingHurtEvent 的最后（LOWEST 优先级，其它减伤/护盾都处理完之后），"
                        + "3=最终生命值写入（默认）。"
        );
        lifeContractDamageReductionScale = cfg.getFloat(
                "damageReductionScale", "lifecontract", lifeContractDamageReductionScale, -255f, 255f,
                "残命之契伤害减免的系数：以「按等级算出的减伤」为锚点，对剩余承伤比例做倒数缩放。"
                        + "最终减伤 = 1 - (1 - 等级减伤) / 系数。默认 1 即等于等级减伤；"
                        + "大于 1 压缩承伤（提高减伤）；小于 1 放大承伤（降低减伤）；"
                        + "0 或负值按 0 处理（不减伤）。"
        );
        lifeContractFreeModifiers = cfg.getInt(
                "freeModifiers", "lifecontract", lifeContractFreeModifiers, 0, 100,
                "残命之契每级消耗的强化槽数量，0 表示不消耗。"
        );
        lifeContractItems = cfg.getString(
                "items", "lifecontract", lifeContractItems,
                "残命之契词条的强化物，多个物品用逗号或分号分隔，默认金苹果。"
        );
        lifeContractFormula = cfg.getString(
                "formula", "lifecontract", lifeContractFormula,
                "残命之契公式（Nashorn/JS）。留空 = 内置默认：\n"
                        + "  base = (level >= maxLevel) ? (1 - 1 / maxHealth) : (level / maxLevel)\n"
                        + "  r    = (scale <= 0) ? 0 : 1 - (1 - base) / scale\n"
                        + "可用变量：level（合计等级，已夹到 maxLevel 以内）、maxLevel、maxHealth"
                        + "（本节减伤使用的生命上限，sans/lifeContractBeforeSans=true 时已剔除 sans 的锁定）、"
                        + "scale（damageReductionScale）、damage、currentHealth。\n"
                        + "返回值：减伤率 r，本次损失 *= (1 - r)。两种时机（事件 / 血量写入）共用同一个公式。\n"
                        + "不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：level / maxLevel"
        );

        gasMaskMaxLevel = cfg.getInt(
                "maxLevel", "gasmask", gasMaskMaxLevel, 1, 100,
                "防毒面具词条的最大强化等级。默认 5 级。"
        );
        gasMaskPerLevel = cfg.getFloat(
                "perLevel", "gasmask", gasMaskPerLevel, 0f, 1f,
                "防毒面具每级取消负面效果的几率。默认 0.1（10%）。"
        );
        gasMaskFreeModifiers = cfg.getInt(
                "freeModifiers", "gasmask", gasMaskFreeModifiers, 0, 100,
                "防毒面具每级消耗的强化槽数量，0 表示不消耗。"
        );
        gasMaskCoalAmount = cfg.getInt(
                "coalAmount", "gasmask", gasMaskCoalAmount, 1, 64,
                "防毒面具强化所需的木炭数量。默认 10。"
        );
        gasMaskItems = cfg.getString(
                "items", "gasmask", gasMaskItems,
                "防毒面具词条的强化物，多个物品用逗号或分号分隔。"
        );
        gasMaskMode = cfg.getInt(
                "mode", "gasmask", gasMaskMode, 1, 3,
                "防毒面具/超级防毒面具的默认模式：1=只免疫负面；2=免疫负面+中立；3=免疫全部效果。"
                        + "可被「模式强化」gasmask_modeN_armor 覆盖。"
        );
        gasMaskFormula = cfg.getString(
                "formula", "gasmask", gasMaskFormula,
                "防毒面具取消概率公式（Nashorn/JS）。留空 = 内置默认：level * perLevel。\n"
                        + "可用变量：level（防毒面具等级）、perLevel、mode（当前模式 1/2/3）。\n"
                        + "返回值：取消该药水效果施加的概率。≤0 不取消，≥1 必定取消。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：1 - pow(1 - perLevel, level)"
        );

        // 超级防毒面具
        superGasMaskPaperAmount = cfg.getInt(
                "paperAmount", "supergasmask", superGasMaskPaperAmount, 1, 64,
                "满级防毒面具升级为超级防毒面具所需的纸数量。默认 64。"
        );
        superGasMaskItems = cfg.getString(
                "items", "supergasmask", superGasMaskItems,
                "超级防毒面具词条的强化物，默认纸。"
        );
        superGasMaskFormula = cfg.getString(
                "formula", "supergasmask", superGasMaskFormula,
                "超级防毒面具取消概率公式（Nashorn/JS）。留空 = 内置默认：1（必定取消）。\n"
                        + "可用变量：level（超级防毒面具等级）、mode（当前模式 1/2/3）。\n"
                        + "返回值：取消该药水效果施加的概率。≤0 不取消，≥1 必定取消。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：0.9"
        );

        counterMaxLevel = cfg.getInt(
                "maxLevel", "counter", counterMaxLevel, 1, 100,
                "反击词条的最大强化等级。"
        );
        counterChance = cfg.getFloat(
                "chance", "counter", counterChance, 0f, 1f,
                "受击时触发反击的几率。默认 1.0（100%）。"
        );
        counterMaxPerTick = cfg.getInt(
                "maxPerTick", "counter", counterMaxPerTick, 1, 1000,
                "每 tick 最多触发的反击次数。默认 20。"
        );
        counterFreeModifiers = cfg.getInt(
                "freeModifiers", "counter", counterFreeModifiers, 0, 100,
                "反击词条每级消耗的强化槽数量，0 表示不消耗。"
        );
        counterItems = cfg.getString(
                "items", "counter", counterItems,
                "反击词条的强化物，多个物品用逗号或分号分隔。"
        );
        counterFormula = cfg.getString(
                "formula", "counter", counterFormula,
                "反击概率公式（Nashorn/JS）。留空 = 内置默认：chance（直接用 chance 配置值）。\n"
                        + "可用变量：chance（chance 配置值）、level（手持工具上的词条等级）、"
                        + "maxPerTick、currentCount（本 tick 已反击次数）。\n"
                        + "返回值：本次触发反击的概率。≤0 不反击，≥1 必定反击。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：Math.min(1, 0.3 + level * 0.1)"
        );

        autoAttackMaxLevel = cfg.getInt(
                "maxLevel", "autoattack", autoAttackMaxLevel, 1, 100,
                "自动攻击词条的最大强化等级。"
        );
        autoAttackFreeModifiers = cfg.getInt(
                "freeModifiers", "autoattack", autoAttackFreeModifiers, 0, 100,
                "自动攻击词条每级消耗的强化槽数量，0 表示不消耗。"
        );
        autoAttackItems = cfg.getString(
                "items", "autoattack", autoAttackItems,
                "自动攻击词条的强化物，多个物品用逗号或分号分隔，默认铁剑。"
        );

        weaponMasterMaxLevel = cfg.getInt(
                "maxLevel", "weaponmaster", weaponMasterMaxLevel, 1, 100,
                "诸武精通词条的最大强化等级。默认 5 级。"
        );
        weaponMasterPerLevel = cfg.getFloat(
                "perLevel", "weaponmaster", weaponMasterPerLevel, 0f, 1f,
                "诸武精通每级使远程伤害额外获得玩家近战攻击力的比例。默认 0.1（10%）。"
        );
        weaponMasterFreeModifiers = cfg.getInt(
                "freeModifiers", "weaponmaster", weaponMasterFreeModifiers, 0, 100,
                "诸武精通每级消耗的强化槽数量，0 表示不消耗。"
        );
        weaponMasterItems = cfg.getString(
                "items", "weaponmaster", weaponMasterItems,
                "诸武精通词条的强化物，多个物品用逗号或分号分隔，默认箭。"
        );
        weaponMasterItemAmount = cfg.getInt(
                "itemAmount", "weaponmaster", weaponMasterItemAmount, 1, 320,
                "诸武精通每次强化消耗的强化物数量。默认 64。"
        );
        weaponMasterFormula = cfg.getString(
                "formula", "weaponmaster", weaponMasterFormula,
                "诸武精通公式（Nashorn/JS）。留空 = 内置默认：level * perLevel * attack。\n"
                        + "可用变量：level（发射器上的等级）、perLevel、attack（玩家当前近战攻击力）、"
                        + "damage（匠魂算出的原始远程伤害）。\n"
                        + "返回值：额外叠加到远程伤害上的数值，最终伤害 = damage + 返回值。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：attack * level * 0.15"
        );

        multiStrikeMaxLevel = cfg.getInt(
                "maxLevel", "multistrike", multiStrikeMaxLevel, 1, 100,
                "多重打击词条的最大强化等级。默认 20 级：等级即穿透目标数，也即滞留 tick 数；"
                        + "每次命中额外打出等级次伤害（连同首次命中共等级+1次）。"
        );
        multiStrikeFreeModifiers = cfg.getInt(
                "freeModifiers", "multistrike", multiStrikeFreeModifiers, 0, 100,
                "多重打击每级消耗的强化槽数量，0 表示不消耗。"
        );
        multiStrikeItems = cfg.getString(
                "items", "multistrike", multiStrikeItems,
                "多重打击词条的强化物，多个物品用逗号或分号分隔，默认弓。"
        );
        multiStrikeItemAmount = cfg.getInt(
                "itemAmount", "multistrike", multiStrikeItemAmount, 1, 320,
                "多重打击每次强化消耗的强化物数量。默认 5。"
        );
        multiStrikeDamageMultiplier = cfg.getFloat(
                "damageMultiplier", "multistrike", multiStrikeDamageMultiplier, 0f, 100f,
                "多重打击每次伤害相对上一次的倍率。默认 1.0（每次等量）；大于 1 递增，小于 1 递减。"
        );
        multiStrikeHitsFormula = cfg.getString(
                "hitsFormula", "multistrike", multiStrikeHitsFormula,
                "多重打击：首次命中后还要补打几次（Nashorn/JS）。留空 = 内置默认：level。\n"
                        + "可用变量：level（词条等级）、maxLevel（maxLevel 配置值）。\n"
                        + "返回值：补打次数，向下取整；连同首次命中合计 返回值 + 1 次伤害。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：level * 2"
        );
        multiStrikeDamageFormula = cfg.getString(
                "damageFormula", "multistrike", multiStrikeDamageFormula,
                "多重打击：每次补打的伤害（Nashorn/JS）。留空 = 内置默认：baseDamage * pow(multiplier, index)。\n"
                        + "可用变量：baseDamage（首次命中伤害）、index（第几次补打，从 1 开始）、"
                        + "multiplier（damageMultiplier 配置值）、level。\n"
                        + "返回值：本次补打的伤害数值。不做数值夹取（返回 ≤0 时该次不造成伤害）。\n"
                        + FORMULA_HELPERS
                        + "示例：baseDamage * pow(0.8, index - 1)"
        );
        multiStrikePierceFormula = cfg.getString(
                "pierceFormula", "multistrike", multiStrikePierceFormula,
                "多重打击：最多对几个不同目标触发多重打击（Nashorn/JS）。留空 = 内置默认：level。\n"
                        + "可用变量：level（词条等级）、maxLevel（maxLevel 配置值）。\n"
                        + "返回值：穿透目标数，向下取整；0 表示不多重打击。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：max(1, floor(level / 2))"
        );

        // 甜头
        sweetenerMaxLevel = cfg.getInt(
                "maxLevel", "sweetener", sweetenerMaxLevel, 1, 100,
                "甜头词条的最大强化等级。默认 10 级：每级增加一个强化槽位。"
        );
        sweetenerSlotsPerLevel = cfg.getInt(
                "slotsPerLevel", "sweetener", sweetenerSlotsPerLevel, 0, 64,
                "甜头每级增加的强化槽位数量。默认 1。"
        );
        // 甜头上一版默认是 1 个信标：值仍是旧默认就直接换成新默认配方。
        // 想保留「只吃 1 个信标」请写成 minecraft:beacon*1（与旧默认值不同，不会再被迁移）。
        if (cfg.hasKey("sweetener", "items")
                && SWEETENER_ITEMS_LEGACY.equals(cfg.getString("items", "sweetener", "", "").trim())) {
            cfg.getCategory("sweetener").remove("items");
        }
        sweetenerItems = cfg.getString(
                "items", "sweetener", sweetenerItems,
                "甜头词条的强化物，工具版与盔甲版共用；默认 4 个末影水晶 + 1 个信标"
                        + "（minecraft:end_crystal*4, minecraft:beacon）。\n"
                        + "多个物品用逗号或分号分隔，一次强化要同时消耗全部列出的物品；\n"
                        + "条目可用 物品id*数量 指定个数（不写数量时为 1），同一种物品可以放在多个输入格子里。\n"
                        + "只想要 1 个信标请写 minecraft:beacon*1（直接写 minecraft:beacon 会被当成旧版配置自动升级）。"
        );

        undyingEnabled = cfg.getBoolean(
                "enabled", "undying", undyingEnabled,
                "是否启用不死词条。关闭时不会注册该词条，getHealth 下限钩子也会在运行期短路。"
                        + "修改此项后需要重启游戏（血量读取钩子只在启动时改写一次字节码）。默认关闭。"
        );
        undyingMaxLevel = cfg.getInt(
                "maxLevel", "undying", undyingMaxLevel, 1, 100,
                "不死词条的最大强化等级。"
        );
        undyingMinHealth = cfg.getFloat(
                "minHealth", "undying", undyingMinHealth, 0f, 1024f,
                "不死词条锁定的最低生命值。服务端读取生命值低于该值时，读取结果按该值返回。默认 1.0。"
        );
        undyingFreeModifiers = cfg.getInt(
                "freeModifiers", "undying", undyingFreeModifiers, 0, 100,
                "不死词条每级消耗的强化槽数量，0 表示不消耗。"
        );
        undyingItems = cfg.getString(
                "items", "undying", undyingItems,
                "不死词条的强化物，多个物品用逗号或分号分隔，默认草（minecraft:tallgrass:1）。"
        );
        undyingRenderEnabled = cfg.getBoolean(
                "renderEnabled", "undying", undyingRenderEnabled,
                "是否让不死词条的穿戴者渲染成半透明暗色。只影响客户端外观。默认开启。"
        );
        undyingRenderAlpha = cfg.getFloat(
                "renderAlpha", "undying", undyingRenderAlpha, 0.05f, 1f,
                "不死词条穿戴者的渲染不透明度。0.32 约为幽灵模式（0.5）的三分之二，数值越小越透明。"
        );

        piercingProtectionMaxLevel = cfg.getInt(
                "maxLevel", "piercingprotection", piercingProtectionMaxLevel, 1, 100,
                "穿甲保护词条的单件最大强化等级。默认 4 级。"
        );
        piercingProtectionPerLevel = cfg.getFloat(
                "perLevel", "piercingprotection", piercingProtectionPerLevel, 0f, 1f,
                "穿甲保护每级的减免比例。默认 0.06（6%）。多件盔甲各自生效并累加。"
        );
        piercingProtectionFreeModifiers = cfg.getInt(
                "freeModifiers", "piercingprotection", piercingProtectionFreeModifiers, 0, 100,
                "穿甲保护第一次应用消耗的强化槽数量，后续升级不再消耗，0 表示完全不消耗。"
        );
        piercingProtectionItems = cfg.getString(
                "items", "piercingprotection", piercingProtectionItems,
                "穿甲保护词条的强化物，多个物品用逗号或分号分隔，默认砖块（minecraft:brick）。"
        );
        piercingProtectionItemAmount = cfg.getInt(
                "itemAmount", "piercingprotection", piercingProtectionItemAmount, 1, 320,
                "穿甲保护每次强化消耗的强化物数量。默认 64。"
        );
        piercingProtectionFormula = cfg.getString(
                "formula", "piercingprotection", piercingProtectionFormula,
                "穿甲保护公式（Nashorn/JS）。留空 = 内置默认：level * perLevel。\n"
                        + "可用变量：level（全身合计等级）、pieces（穿戴件数）、perLevel、damage（当前事件伤害）。\n"
                        + "返回值：减伤率 r，最终伤害 = damage * (1 - r)。只对「无视护甲」的伤害生效。\n"
                        + "不做数值夹取：r 为负会放大伤害，r > 1 会让伤害变成负数。\n"
                        + FORMULA_HELPERS
                        + "示例：level * perLevel * (damage > 50 ? 2 : 1)"
        );

        starAbsorbMaxLevel = cfg.getInt(
                "maxLevel", "starabsorb", starAbsorbMaxLevel, 1, 100,
                "吸星大法词条的最大强化等级。等级会放大恢复比例。默认 1 级。"
        );
        starAbsorbBaseRatio = cfg.getFloat(
                "baseRatio", "starabsorb", starAbsorbBaseRatio, 0f, 100f,
                "吸星大法每级的恢复比例。恢复池累加量 = 原始伤害 × 等级 × baseRatio。默认 0.5（1 级恢复 50%）。"
        );
        starAbsorbX = cfg.getFloat(
                "x", "starabsorb", starAbsorbX, 0f, 1000f,
                "每 tick 恢复量的分子系数：heal = (池子 × x) / (当前生命值 × y)。默认 1。"
        );
        starAbsorbY = cfg.getFloat(
                "y", "starabsorb", starAbsorbY, 0.0001f, 1000f,
                "每 tick 恢复量的分母系数：heal = (池子 × x) / (当前生命值 × y)。默认 1。"
        );
        starAbsorbHealByEvent = cfg.getBoolean(
                "healByEvent", "starabsorb", starAbsorbHealByEvent,
                "true 使用 player.heal()（会触发治疗事件，受其它模组影响）；false 直接写入生命值。默认 true。"
        );
        starAbsorbDamageTiming = cfg.getInt(
                "damageTiming", "starabsorb", starAbsorbDamageTiming, 1, 3,
                "吸星大法获取伤害的时机（均早于落花之情同阶段）：1=原始攻击（attackEntityFrom 入口，护甲和保护前，默认），"
                        + "2=LivingHurtEvent（护甲前，排在落花之情之前），3=最终生命值写入前（减伤后，即实际掉血量）。"
        );
        starAbsorbFreeModifiers = cfg.getInt(
                "freeModifiers", "starabsorb", starAbsorbFreeModifiers, 0, 100,
                "吸星大法每级消耗的强化槽数量，0 表示不消耗。"
        );
        starAbsorbItems = cfg.getString(
                "items", "starabsorb", starAbsorbItems,
                "吸星大法词条的强化物，多个物品用逗号或分号分隔，"
                        + "默认凝固血块（tconstruct:slime_congealed:3）。"
        );
        starAbsorbItemAmount = cfg.getInt(
                "itemAmount", "starabsorb", starAbsorbItemAmount, 1, 320,
                "吸星大法每次强化消耗的强化物数量。默认 64。"
        );
        starAbsorbGainFormula = cfg.getString(
                "gainFormula", "starabsorb", starAbsorbGainFormula,
                "吸星大法：伤害转入恢复池的比例（Nashorn/JS）。留空 = 内置默认：level * baseRatio。\n"
                        + "可用变量：level（合计等级）、baseRatio、damage（本次计入的伤害量）。\n"
                        + "返回值：比例；池子累加量 = damage * 返回值。不做数值夹取（负值会扣池子）。\n"
                        + FORMULA_HELPERS
                        + "示例：1 - pow(0.5, level)"
        );
        starAbsorbHealFormula = cfg.getString(
                "healFormula", "starabsorb", starAbsorbHealFormula,
                "吸星大法：每 tick 治疗量（Nashorn/JS）。留空 = 内置默认：pool * x / (currentHealth * y)。\n"
                        + "可用变量：pool（恢复池）、currentHealth、maxHealth、x、y、level。\n"
                        + "返回值：本 tick 的治疗量；仍会被「血量缺口」和「池子余量」兜底截断。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：pool * 0.05"
        );

        multiLayerMaxLevel = cfg.getInt(
                "maxLevel", "multilayerarmor", multiLayerMaxLevel, 1, 100,
                "多层护甲词条的最大强化等级。默认 10 级。"
        );
        multiLayerBaseRatio = cfg.getFloat(
                "baseRatio", "multilayerarmor", multiLayerBaseRatio, 0f, 100f,
                "多层护甲每级的溢出治疗转换比例。默认 1.0（1 级即 100% 转换，等级越高转换越多）。"
        );
        multiLayerMaxPerLevel = cfg.getFloat(
                "maxPerLevel", "multilayerarmor", multiLayerMaxPerLevel, 0f, 100000f,
                "多层护甲每级的护盾上限。默认 20（1 级上限 20，10 级上限 200）。"
        );
        multiLayerDamageTiming = cfg.getInt(
                "damageTiming", "multilayerarmor", multiLayerDamageTiming, 1, 4,
                "多层护甲用护盾抵挡伤害的时机：1=抵挡原始伤害（所有词条减伤之前）；"
                        + "2=落花之情之后抵挡伤害；"
                        + "3=最终生命值写入阶段，按 setHealth 的原始目标值消耗护盾（默认，能按真实伤害量扣护盾）；"
                        + "4=同 3，但按各词条处理并 clamp 后的实际掉血量消耗护盾。"
        );
        multiLayerOverflowMode = cfg.getInt(
                "overflowMode", "multilayerarmor", multiLayerOverflowMode, 1, 2,
                "多层护甲的溢出判定：1=超出生命值上限（getMaxHealth）的部分，"
                        + "2=超出实际上限（残命之契等限制后可恢复的上限）的部分。默认 1。"
        );
        multiLayerDecayPerSecond = cfg.getFloat(
                "decayPerSecond", "multilayerarmor", multiLayerDecayPerSecond, 0f, 1f,
                "多层护甲护盾每秒按当前值衰减的比例。默认 0.01（每秒 × 0.99）。"
        );
        multiLayerFreeModifiers = cfg.getInt(
                "freeModifiers", "multilayerarmor", multiLayerFreeModifiers, 0, 100,
                "多层护甲第一次应用消耗的强化槽数量，后续升级不再消耗。"
        );
        multiLayerItems = cfg.getString(
                "items", "multilayerarmor", multiLayerItems,
                "多层护甲词条的强化物，多个物品用逗号或分号分隔，默认铁块（minecraft:iron_block）。"
        );
        multiLayerItemAmount = cfg.getInt(
                "itemAmount", "multilayerarmor", multiLayerItemAmount, 1, 320,
                "多层护甲每次强化消耗的强化物数量。默认 8（8 个铁块）。"
        );
        multiLayerGainFormula = cfg.getString(
                "gainFormula", "multilayerarmor", multiLayerGainFormula,
                "多层护甲：溢出治疗转护盾的比例（Nashorn/JS）。留空 = 内置默认：level * baseRatio。\n"
                        + "可用变量：level（合计等级）、baseRatio、overflow（本次溢出量）、"
                        + "currentHealth、maxHealth。\n"
                        + "返回值：比例；本次护盾增量 = overflow * 返回值。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：1 - pow(0.8, level)"
        );
        multiLayerCapFormula = cfg.getString(
                "capFormula", "multilayerarmor", multiLayerCapFormula,
                "多层护甲：护盾上限（Nashorn/JS）。留空 = 内置默认：level * maxPerLevel。\n"
                        + "可用变量：level（合计等级）、maxPerLevel。\n"
                        + "返回值：护盾池上限。不做数值夹取（负值等于没有护盾）。\n"
                        + FORMULA_HELPERS
                        + "示例：level * maxPerLevel * 2"
        );
        multiLayerAbsorbFormula = cfg.getString(
                "absorbFormula", "multilayerarmor", multiLayerAbsorbFormula,
                "多层护甲：本次从护盾池抵扣多少伤害（Nashorn/JS）。留空 = 内置默认：min(pool, damage)。\n"
                        + "可用变量：pool（当前护盾）、damage（本次要抵的伤害）、level。\n"
                        + "返回值：抵扣量；会按「不超过当前护盾」兜底，其余不做夹取"
                        + "（返回大于伤害会变成治疗，由配置者自负）。\n"
                        + FORMULA_HELPERS
                        + "示例：min(pool, damage * 0.5)"
        );

        sansMaxLevel = cfg.getInt(
                "maxLevel", "sans", sansMaxLevel, 1, 100,
                "sans 词条的最大强化等级，默认 1 级。"
        );
        sansFreeModifiers = cfg.getInt(
                "freeModifiers", "sans", sansFreeModifiers, 0, 100,
                "sans 词条消耗的强化槽数量。"
        );
        sansItems = cfg.getString(
                "items", "sans", sansItems,
                "sans 词条的强化物，多个物品用逗号或分号分隔，默认骨头（minecraft:bone）。"
        );
        sansDodgePath = cfg.getInt(
                "dodgePath", "sans", sansDodgePath, 1, 3,
                "sans 的闪避路径：1=取消受击（LivingAttackEvent，整个攻击作废），"
                        + "2=取消生命值向下修改（setHealth 阶段不掉血），3=两者都启用（默认）。"
        );
        sansPerLevel = cfg.getFloat(
                "perLevel", "sans", sansPerLevel, 0f, 100f,
                "每级把「未闪避率」除以多少：最终闪避 = 1 - (1 - 基础闪避) / (等级 × perLevel)。"
                        + "默认 1.0 时等级即除数（2 级相对 1 级未闪避率减半）；"
                        + "设为 2.0 时每级未闪避率再减半。"
        );
        sansMaxHealthFactor = cfg.getFloat(
                "maxHealthFactor", "sans", sansMaxHealthFactor, 0f, 100f,
                "最大生命值乘算系数：基础闪避 = 1 - 1/(getMaxHealth × maxHealthFactor)，默认 1.0。"
        );
        sansLifeContractBeforeSans = cfg.getBoolean(
                "lifeContractBeforeSans", "sans", sansLifeContractBeforeSans,
                "残命之契的减伤是否按 sans 锁定前的真实生命上限计算。"
                        + "true（默认）=剔除 sans 的生命上限锁定后计算，残命之契能获得正常减伤；"
                        + "false=按 sans 锁定后的上限计算，满级残命之契的减伤会被压成 0。"
        );
        sansSaturationThreshold = cfg.getFloat(
                "saturationThreshold", "sans", sansSaturationThreshold, 0f, 1f,
                "饱食度加成阈值（占饱食度上限 20 的比例）。饱食度高于该值时，"
                        + "闪避概率的补集减半（80%→90%）。默认 0.5。"
        );
        sansFormula = cfg.getString(
                "formula", "sans", sansFormula,
                "sans 闪避公式（Nashorn/JS）。留空 = 内置默认：\n"
                        + "  base    = 1 - 1 / (maxHealth * maxHealthFactor)\n"
                        + "  chance  = 1 - (1 - base) / (level * perLevel)\n"
                        + "  foodLevel > 20 * saturationThreshold 时 chance = 1 - (1 - chance) / 2\n"
                        + "可用变量：level、maxHealth（已剔除自身锁定修饰符的真实上限）、maxHealthFactor、"
                        + "perLevel、foodLevel、saturationThreshold。\n"
                        + "返回值：闪避概率。≤0 必定不闪避，≥1 必定闪避。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：1 - 1 / (maxHealth * maxHealthFactor)"
        );

        rootedMaxLevel = cfg.getInt(
                "maxLevel", "rooted", rootedMaxLevel, 1, 100,
                "扎根词条的最大强化等级。1 级：目标免疫击退；2 级：额外无法移动。默认 2。"
        );
        rootedFreeModifiers = cfg.getInt(
                "freeModifiers", "rooted", rootedFreeModifiers, 0, 100,
                "扎根词条的强化槽消耗，仅第一次应用时消耗。"
        );
        rootedItems = cfg.getString(
                "items", "rooted", rootedItems,
                "扎根词条的强化物，多个物品用逗号或分号分隔，默认粘液块（minecraft:slime）。"
        );
        rootedKnockbackResistanceBonus = cfg.getFloat(
                "knockbackResistanceBonus", "rooted", rootedKnockbackResistanceBonus, 0f, 100f,
                "1 级时施加给目标的击退抗性数额。击退抗性属性上限为 1.0，"
                        + "因此默认值 10 即完全免疫击退。"
        );
        rootedDurationTicks = cfg.getInt(
                "durationTicks", "rooted", rootedDurationTicks, 1, 100000,
                "扎根持续时间（tick），每次命中刷新。默认 100（5 秒）。"
        );

        essenceMaxLevel = cfg.getInt(
                "maxLevel", "essence", essenceMaxLevel, 1, 100,
                "本质词条的最大强化等级，默认 1 级。"
        );
        essenceFreeModifiers = cfg.getInt(
                "freeModifiers", "essence", essenceFreeModifiers, 0, 100,
                "本质词条的强化槽消耗。"
        );
        essenceItems = cfg.getString(
                "items", "essence", essenceItems,
                "本质词条的强化物，多个物品用逗号或分号分隔，默认金剑（minecraft:golden_sword）。"
        );
        essenceChancePerLevel = cfg.getFloat(
                "chancePerLevel", "essence", essenceChancePerLevel, 0f, 1f,
                "本质每级无视拦截（取消受击、创造免伤、invulnerable 标志）的触发概率。"
                        + "默认 1.0 即必定触发。"
        );
        essenceCanHarmCreative = cfg.getBoolean(
                "canHarmCreative", "essence", essenceCanHarmCreative,
                "是否可以用本质伤害创造模式玩家。默认 true。"
        );
        essenceFormula = cfg.getString(
                "formula", "essence", essenceFormula,
                "本质触发概率公式（Nashorn/JS）。留空 = 内置默认：level * chancePerLevel。\n"
                        + "可用变量：level（主/副手中较高等级）、chancePerLevel。\n"
                        + "返回值：本次无视拦截（取消受击、创造免伤、无敌标志）的概率。\n"
                        + "≤0 不触发，≥1 必定触发。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：1 - pow(1 - chancePerLevel, level)"
        );

        // ------------------------------------------------------------------
        // 苍（Blue）
        // ------------------------------------------------------------------
        blueMaxLevel = cfg.getInt(
                "maxLevel", "blue", blueMaxLevel, 1, 100,
                "苍词条的最大强化等级。默认 1 级。"
        );
        blueFreeModifiers = cfg.getInt(
                "freeModifiers", "blue", blueFreeModifiers, 0, 100,
                "苍每级消耗的强化槽数量，0 表示不消耗。"
        );
        blueItems = cfg.getString(
                "items", "blue", blueItems,
                "苍词条的强化物，多个物品用逗号或分号分隔，填物品注册名。"
                        + "默认淡蓝色染料（minecraft:dye:12）。"
        );
        blueItemAmount = cfg.getInt(
                "itemAmount", "blue", blueItemAmount, 1, 320,
                "苍每次强化消耗的强化物数量。默认 320（5 组）。"
        );
        blueChancePerLevel = cfg.getFloat(
                "chancePerLevel", "blue", blueChancePerLevel, 0f, 100f,
                "苍每级的触发概率。默认 1.0，即 1 级 100% 触发。"
        );
        blueDistancePerLevel = cfg.getFloat(
                "distancePerLevel", "blue", blueDistancePerLevel, 0f, 10000f,
                "苍每级的出现距离（格）：在视线方向这么远的位置生成苍球。默认 8。"
        );
        blueStopDistance = cfg.getFloat(
                "stopDistance", "blue", blueStopDistance, 0f, 10000f,
                "苍球停留点离玩家的距离（格，沿视线方向，指球心）：默认 1，即从视线末端飞回你正前方 1 格。"
                        + "设为和出现距离一样则停在生成点不动。"
        );
        blueSpeedPerLevel = cfg.getFloat(
                "speedPerLevel", "blue", blueSpeedPerLevel, 0f, 10000f,
                "苍每级的飞行速度（格/秒）。苍球朝「视线末端前 1 格」飞，默认 8 格/秒。"
        );
        blueRadiusPerLevel = cfg.getFloat(
                "radiusPerLevel", "blue", blueRadiusPerLevel, 0f, 10000f,
                "苍每级的吸引半径（格）。默认 8。"
        );
        bluePullSpeedPerLevel = cfg.getFloat(
                "pullSpeedPerLevel", "blue", bluePullSpeedPerLevel, 0f, 10000f,
                "苍每级的吸引速度（格/秒）：把半径内的实体拉向球心的速度。"
                        + "默认 8，配合 8 格半径即「1 秒从半径边缘吸到球心」。"
        );
        blueSizePerLevel = cfg.getFloat(
                "sizePerLevel", "blue", blueSizePerLevel, 0.01f, 10000f,
                "苍每级的实体边长（格，长宽高相同的立方体）。默认 0.8。"
        );
        blueDamageRatioPerLevel = cfg.getFloat(
                "damageRatioPerLevel", "blue", blueDamageRatioPerLevel, 0f, 1000f,
                "苍每级的伤害系数：与球重合的实体每次受伤 = 发射者当前近战攻击力 × 该系数。默认 0.5。"
        );
        blueDamageTiming = cfg.getInt(
                "damageTiming", "blue", blueDamageTiming, 1, 2,
                "苍的伤害用哪个时刻的攻击力。\n"
                        + "1 = 释放瞬间那把工具的攻击力快照（默认）：之后换武器、丢装备都不影响伤害；\n"
                        + "2 = 每次命中时现取发射者当前的攻击力（换武器会立刻改变苍的伤害）。\n"
                        + "注意：这里的「攻击力」是玩家的 ATTACK_DAMAGE 属性值，也就是工具面板攻击力"
                        + "（材料/部件/强化/力量药水等属性加成都在里面）；"
                        + "不含攻速冷却系数、跳劈暴击和附魔加成，那些是原版近战攻击里另外乘的。"
        );
        blueHitIntervalTicks = cfg.getInt(
                "hitIntervalTicks", "blue", blueHitIntervalTicks, 1, 72000,
                "苍的重合伤害间隔（tick）。默认 5。"
                        + "未填 hitIntervalFormula 时，实际间隔 = 该值 - (等级 - 1)，最低 1。"
        );
        blueDurationTicks = cfg.getInt(
                "durationTicks", "blue", blueDurationTicks, 1, 72000,
                "苍的存在时间（tick，从生成算起，含飞行）。默认 100（5 秒）。"
                        + "未填 durationFormula 时，实际时长 = 该值 × 等级。"
        );
        blueTearFactor = cfg.getFloat(
                "tearFactor", "blue", blueTearFactor, 0f, 1000f,
                "异向撕扯伤害系数：每 1 点异向力（格/秒）造成多少伤害。默认 0.5，"
                        + "即两个默认等级、方向相反的苍拉扯时每 tick 8 点。"
        );
        blueRequireHit = cfg.getBoolean(
                "requireHit", "blue", blueRequireHit,
                "是否必须命中生物才释放。默认 false（挥空也放）。\n"
                        + "false：挥空会放，真的打中也会放（同一次攻击的两条上报路径会去重成一颗）；\n"
                        + "true：只有直接用带苍的工具近战命中生物才放。\n"
                        + "两种模式都不认投射物、滞留补伤、DoT 这类间接伤害。"
        );
        blueMaxActive = cfg.getInt(
                "maxActive", "blue", blueMaxActive, 0, 1000,
                "同一发射者同时最多存在几颗苍。0 = 不限（默认）。"
        );
        bluePullCaster = cfg.getBoolean(
                "pullCaster", "blue", bluePullCaster,
                "是否把发射者自己也吸向苍的球心。默认 false。"
        );
        bluePullOtherPlayers = cfg.getBoolean(
                "pullOtherPlayers", "blue", bluePullOtherPlayers,
                "是否牵引其他玩家。默认 true。"
        );
        blueCasterPullRatio = cfg.getFloat(
                "casterPullRatio", "blue", blueCasterPullRatio, 0f, 1000f,
                "牵引发射者时的额外系数（仅 pullCaster 开启时生效）。默认 1.0。"
        );
        blueCoreAlpha = cfg.getFloat(
                "coreAlpha", "blue", blueCoreAlpha, 0f, 1f,
                "苍球核心光点的粒子不透明度（客户端渲染）。默认 0.45。"
                        + "每 tick 每颗球只有一层粒子，所以这个值就是肉眼看到的不透明度。"
        );
        blueOuterAlpha = cfg.getFloat(
                "outerAlpha", "blue", blueOuterAlpha, 0f, 1f,
                "苍球外围光刺（吸引范围圆盘）的粒子不透明度（客户端渲染）。默认 0.22。"
                        + "调小可以让圆盘更通透，只留光刺的轮廓。"
        );
        redMaxLevel = cfg.getInt(
                "maxLevel", "red", redMaxLevel, 1, 100,
                "赫的最大等级（只限制强化上限，不参与计算）。"
        );
        redFreeModifiers = cfg.getInt(
                "freeModifiers", "red", redFreeModifiers, 0, 100,
                "赫占用几个强化槽。"
        );
        redItems = cfg.getString(
                "items", "red", redItems,
                "赫的强化物。格式：registryname 或 registryname:meta，多个用逗号分隔。默认红色染料。"
        );
        redItemAmount = cfg.getInt(
                "itemAmount", "red", redItemAmount, 1, 320,
                "赫每次强化消耗的强化物数量。默认 320（5 组）。"
        );
        redChancePerLevel = cfg.getFloat(
                "chancePerLevel", "red", redChancePerLevel, 0f, 100f,
                "赫每级的触发概率（1 级默认 100%）。未填 chanceFormula 时用 level × 该值。"
        );
        redDistancePerLevel = cfg.getFloat(
                "distancePerLevel", "red", redDistancePerLevel, 0f, 10000f,
                "赫每级的终点距离（格）：视线末端离眼睛多远。默认 8，即 1 级 8 格。"
        );
        redStartDistance = cfg.getFloat(
                "startDistance", "red", redStartDistance, 0f, 10000f,
                "赫的起点距离（格）：在玩家正前方多远处生成（之后朝视线末端飞出去）。默认 1。"
                        + "和苍相反：苍是「末端生成 → 飞回玩家」，赫是「玩家附近生成 → 飞向末端」。"
        );
        redSpeedPerLevel = cfg.getFloat(
                "speedPerLevel", "red", redSpeedPerLevel, 0f, 10000f,
                "赫每级的飞行速度（格/秒）。默认 1，是苍的 1/8。"
        );
        redRadiusPerLevel = cfg.getFloat(
                "radiusPerLevel", "red", redRadiusPerLevel, 0f, 10000f,
                "赫每级的排斥半径（格）。默认 8。"
        );
        redPushSpeedPerLevel = cfg.getFloat(
                "pushSpeedPerLevel", "red", redPushSpeedPerLevel, 0f, 10000f,
                "赫每级的排斥速度（格/秒）：把半径内的实体推离球心的速度。默认 1，是苍吸引速度的 1/8。"
        );
        redSizePerLevel = cfg.getFloat(
                "sizePerLevel", "red", redSizePerLevel, 0.01f, 10000f,
                "赫每级的实体边长（格）。默认 3.2，是苍（0.8）的 4 倍"
                        + "——它决定重合伤害的碰撞范围，排斥半径另由 radiusPerLevel 控制、不跟着变大。"
        );
        redDamageRatioPerLevel = cfg.getFloat(
                "damageRatioPerLevel", "red", redDamageRatioPerLevel, 0f, 1000f,
                "赫每级的重合伤害系数：与球重合的实体每次受伤 = 发射工具攻击力 × 该系数。"
                        + "默认 2.0，即苍（0.5）的 4 倍。"
        );
        redDamageTiming = cfg.getInt(
                "damageTiming", "red", redDamageTiming, 1, 2,
                "赫的伤害用哪个时刻的攻击力。1 = 释放瞬间快照（默认），2 = 每次命中现取。"
        );
        // 旧版默认间隔是 5；升级到 2 时把仍是旧默认值 5 的配置项删掉，让它取新默认。
        // 手动改成别的值（1/3/…）的不动；确实是 5 又不想迁移就重启后再手动改回 5。
        if (cfg.hasKey("red", "hitIntervalTicks")
                && cfg.getCategory("red").get("hitIntervalTicks").getInt() == 5) {
            cfg.getCategory("red").remove("hitIntervalTicks");
        }
        redHitIntervalTicks = cfg.getInt(
                "hitIntervalTicks", "red", redHitIntervalTicks, 1, 72000,
                "赫的重合伤害间隔（tick）。默认 2。未填 hitIntervalFormula 时还要减 (等级 - 1)，最低 1。"
        );
        redDurationTicks = cfg.getInt(
                "durationTicks", "red", redDurationTicks, 1, 72000,
                "赫的存在时间（tick，从生成算起，含飞行）。默认 800，是苍的 8 倍"
                        + "（因为飞行只剩 1/8 速度，要给它时间飞到视线末端）。"
        );
        redTearFactor = cfg.getFloat(
                "tearFactor", "red", redTearFactor, 0f, 1000f,
                "赫通道的撕扯系数。默认 1.0：单颗 1 级赫（力度 8）= 每 tick 8 点，"
                        + "和两个 1 级苍对拉的 8 点相同。"
        );
        redTearOpposedMultiplier = cfg.getFloat(
                "tearOpposedMultiplier", "red", redTearOpposedMultiplier, 0f, 1000f,
                "多股力对立时的最高撕扯倍率。默认 8。\n"
                        + "夹角 ≤90° 不加成，从 90° 平滑升到 180° 时的该倍率：\n"
                        + "  2 颗赫同向 = 16、完全对拉 = (8+8)×8 = 128；\n"
                        + "  苍+赫同向 = 16、完全对拉 = (8+8)×8 = 128。"
        );
        redPushCaster = cfg.getBoolean(
                "pushCaster", "red", redPushCaster,
                "是否把发射者自己也推离赫的球心。默认 false。"
        );
        redPushOtherPlayers = cfg.getBoolean(
                "pushOtherPlayers", "red", redPushOtherPlayers,
                "是否排斥其他玩家。默认 true。"
        );
        redCasterRatio = cfg.getFloat(
                "casterRatio", "red", redCasterRatio, 0f, 1000f,
                "排斥发射者时的额外系数（仅 pushCaster 开启时生效）。默认 1.0。"
        );
        redCoreAlpha = cfg.getFloat(
                "coreAlpha", "red", redCoreAlpha, 0f, 1f,
                "赫球核心光点的粒子不透明度（客户端渲染）。默认 0.45。"
        );
        redOuterAlpha = cfg.getFloat(
                "outerAlpha", "red", redOuterAlpha, 0f, 1f,
                "赫球外围光刺的粒子不透明度（客户端渲染）。默认 0.22。"
        );
        redRequireHit = cfg.getBoolean(
                "requireHit", "red", redRequireHit,
                "是否必须命中生物才释放。默认 false（挥空也放，打中也会放，同一次攻击去重成一颗）。"
        );
        redMaxActive = cfg.getInt(
                "maxActive", "red", redMaxActive, 0, 1000,
                "同一发射者同时最多存在几颗赫。0 = 不限（默认）。"
        );
        redChanceFormula = cfg.getString(
                "chanceFormula", "red", redChanceFormula,
                "赫的触发概率公式（Nashorn/JS）。留空 = 内置默认：level * chancePerLevel。\n"
                        + "可用变量：level、maxLevel、chancePerLevel。不做数值夹取。"
        );
        redDistanceFormula = cfg.getString(
                "spawnDistanceFormula", "red", redDistanceFormula,
                "赫的终点距离公式（格）。留空 = level * distancePerLevel。\n"
                        + "可用变量：level、maxLevel、distancePerLevel。"
        );
        redStartDistanceFormula = cfg.getString(
                "startDistanceFormula", "red", redStartDistanceFormula,
                "赫的起点距离公式（格）：在玩家正前方多远处生成。留空 = startDistance。\n"
                        + "可用变量：level、maxLevel、startDistance、spawnDistance（终点距离）。"
        );
        redSpeedFormula = cfg.getString(
                "flySpeedFormula", "red", redSpeedFormula,
                "赫的飞行速度公式（格/秒）。留空 = level * speedPerLevel。"
        );
        redRadiusFormula = cfg.getString(
                "radiusFormula", "red", redRadiusFormula,
                "赫的排斥半径公式（格）。留空 = level * radiusPerLevel。"
        );
        redPushSpeedFormula = cfg.getString(
                "pushSpeedFormula", "red", redPushSpeedFormula,
                "赫的排斥速度公式（格/秒）。留空 = level * pushSpeedPerLevel。"
        );
        redSizeFormula = cfg.getString(
                "sizeFormula", "red", redSizeFormula,
                "赫的实体边长公式（格）。留空 = level * sizePerLevel。"
        );
        redDamageRatioFormula = cfg.getString(
                "damageRatioFormula", "red", redDamageRatioFormula,
                "赫的伤害系数公式。留空 = level * ratioPerLevel。\n"
                        + "可用变量：level、maxLevel、ratioPerLevel、attackDamage（释放时工具攻击力）。"
        );
        redHitIntervalFormula = cfg.getString(
                "hitIntervalFormula", "red", redHitIntervalFormula,
                "赫的伤害间隔公式（整数，向下取整）。留空 = max(1, hitIntervalTicks - (level - 1))。"
        );
        redDurationFormula = cfg.getString(
                "durationFormula", "red", redDurationFormula,
                "赫的存在时间公式（整数，向下取整）。留空 = durationTicks * level。"
        );
        redTearFormula = cfg.getString(
                "tearDamageFormula", "red", redTearFormula,
                "赫的撕扯伤害公式。留空 = force * tearFactor * (opposed ? opposedMultiplier : 1)。\n"
                        + "可用变量：force（赫力 + 同向苍力，格/秒）、redForce、blueForce、factor（tearFactor）、"
                        + "opposed（0/1）、opposedMultiplier、orbs、level、maxLevel。\n"
                        + "只要目标在赫的半径内就一直结算，不需要两个球对抗。"
        );
        blueExplodeOnBlock = cfg.getBoolean(
                "explodeOnBlock", "blue", blueExplodeOnBlock,
                "苍接触方块时是否每 2 tick 触发一次爆炸（真爆炸，会被防爆/爆炸保护拦住）。\n"
                        + "威力 = 该球这一次造成的伤害，实际爆炸尺寸 = sqrt(威力) × [explosion] radiusScale。默认 false。"
        );
        redExplodeOnBlock = cfg.getBoolean(
                "explodeOnBlock", "red", redExplodeOnBlock,
                "赫接触方块时是否每 2 tick 触发一次爆炸（真爆炸）。\n"
                        + "威力 = 该球这一次造成的伤害，实际爆炸尺寸 = sqrt(威力) × [explosion] radiusScale。默认 false。"
        );
        blueDirectHitsEntities = cfg.getBoolean(
                "directHitsEntities", "blue", blueDirectHitsEntities,
                "苍的重合伤害（直接伤害）是否也打「掉落物之类」的实体。\n"
                        + "默认 false：只打生物，以及末影水晶、船、矿车、画/物品展示框这些本来就有受伤判定的非生物。\n"
                        + "开启后掉落物、经验球、箭矢等也会被这条伤害命中：掉落物/经验球有内部血量，被打空就消失；\n"
                        + "没有受伤判定的实体（箭矢等）仍然不会掉血。注意别在自家掉落物旁边开。"
        );
        blueTearHitsEntities = cfg.getBoolean(
                "tearHitsEntities", "blue", blueTearHitsEntities,
                "苍的撕扯伤害是否也打「掉落物之类」的实体。\n"
                        + "默认 false：撕扯只打生物和有受伤判定的非生物。开启后掉落物/经验球等也会被撕掉。"
        );
        redDirectHitsEntities = cfg.getBoolean(
                "directHitsEntities", "red", redDirectHitsEntities,
                "赫的重合伤害（直接伤害）是否也打「掉落物之类」的实体。\n"
                        + "默认 false。规则同苍：开启后掉落物、经验球、箭矢等也会被这条伤害命中"
                        + "（掉落物/经验球有内部血量，被打空就消失）。"
        );
        redTearHitsEntities = cfg.getBoolean(
                "tearHitsEntities", "red", redTearHitsEntities,
                "赫的撕扯伤害是否也打「掉落物之类」的实体。默认 false。"
        );
        purpleMaxLevel = cfg.getInt(
                "maxLevel", "purple", purpleMaxLevel, 1, 100,
                "虚式「茈」的最大等级（只限制强化上限，不参与计算）。"
        );
        purpleFreeModifiers = cfg.getInt(
                "freeModifiers", "purple", purpleFreeModifiers, 0, 100,
                "虚式「茈」占用几个强化槽。"
        );
        purpleItems = cfg.getString(
                "items", "purple", purpleItems,
                "虚式「茈」的强化物。格式：registryname 或 registryname:meta，多个用逗号分隔。默认紫色染料。"
        );
        purpleItemAmount = cfg.getInt(
                "itemAmount", "purple", purpleItemAmount, 1, 320,
                "虚式「茈」每次强化消耗的强化物数量。默认 320（5 组）。"
        );
        purpleRequireHit = cfg.getBoolean(
                "requireHit", "purple", purpleRequireHit,
                "是否必须命中生物才释放。默认 false（挥空也放，打中也放，同一次攻击去重成一颗）。"
        );
        purpleMaxActive = cfg.getInt(
                "maxActive", "purple", purpleMaxActive, 0, 1000,
                "同一发射者同时最多存在几颗茈。0 = 不限（默认）。"
        );
        purpleChancePerLevel = cfg.getFloat(
                "chancePerLevel", "purple", purpleChancePerLevel, 0f, 100f,
                "茈每级的触发概率（1 级默认 100%）。未填 chanceFormula 时用 level × 该值。"
        );
        purpleDistancePerLevel = cfg.getFloat(
                "distancePerLevel", "purple", purpleDistancePerLevel, 0f, 10000f,
                "茈每级的终点距离（格）：视线末端离眼睛多远。默认 8。"
        );
        purpleStartDistance = cfg.getFloat(
                "startDistance", "purple", purpleStartDistance, 0f, 10000f,
                "茈的起点距离（格）：在玩家正前方多远处生成。默认 1。"
        );
        purpleSpeedPerLevel = cfg.getFloat(
                "speedPerLevel", "purple", purpleSpeedPerLevel, 0f, 10000f,
                "茈每级的飞行速度（格/秒）。默认 1（1 秒 1 格）。"
        );
        purpleSizePerLevel = cfg.getFloat(
                "sizePerLevel", "purple", purpleSizePerLevel, 0.01f, 10000f,
                "茈每级的实体边长（格）。默认 1.0——这个边长同时也是「卷入范围」：\n"
                        + "与它碰撞箱相交的所有实体都会被卷住、跟着它走（包括穿墙）。"
        );
        purpleDamageRatioPerLevel = cfg.getFloat(
                "damageRatioPerLevel", "purple", purpleDamageRatioPerLevel, 0f, 1000f,
                "茈每级的重合伤害系数：与球重合的实体每 tick 受伤 = 发射工具攻击力 × 该系数。\n"
                        + "默认 10（苍 0.5、赫 2 的 20 倍 / 5 倍）。伤害是绝对伤害。"
        );
        purpleDamageTiming = cfg.getInt(
                "damageTiming", "purple", purpleDamageTiming, 1, 2,
                "茈的伤害用哪个时刻的攻击力。1 = 释放瞬间快照（默认），2 = 每次命中现取。"
        );
        purpleHitIntervalTicks = cfg.getInt(
                "hitIntervalTicks", "purple", purpleHitIntervalTicks, 1, 72000,
                "茈的重合伤害间隔（tick）。默认 1：每 tick 一次。"
        );
        purpleDurationTicks = cfg.getInt(
                "durationTicks", "purple", purpleDurationTicks, 1, 72000,
                "茈的存在时间（tick，从生成算起，含飞行）。默认 160 = 8 秒。"
        );
        purpleExplodeOnBlock = cfg.getBoolean(
                "explodeOnBlock", "purple", purpleExplodeOnBlock,
                "虚式「茈」接触方块时是否每 2 tick 触发一次爆炸（真爆炸，会被防爆/爆炸保护拦住）。\n"
                        + "威力 = 该球这一次造成的伤害，实际爆炸尺寸 = sqrt(威力) × [explosion] radiusScale。默认 false。\n"
                        + "硬度 < 0 的方块（基岩、屏障等）不会触发。"
        );
        infinityExplodeOnBlock = cfg.getBoolean(
                "infinityExplodeOnBlock", "purple", infinityExplodeOnBlock,
                "无限制「茈」接触方块时是否每 2 tick 触发一次爆炸（真爆炸）。默认 false。\n"
                        + "威力 = 该球这一次造成的伤害，实际爆炸尺寸 = sqrt(威力) × [explosion] radiusScale。\n"
                        + "和虚式「茈」的 explodeOnBlock 是两个独立开关。硬度 < 0 的方块不会触发。"
        );
        purpleAnnihilate = cfg.getBoolean(
                "annihilate", "purple", purpleAnnihilate,
                "虚式「茈」的湮灭模式：直接删除球体碰撞箱里的方块（无掉落、无视爆炸抗性和硬度）。\n"
                        + "和 explodeOnBlock 是两个独立开关，同时开启时湮灭优先（这颗球不再执行接触爆炸/遍历爆炸）。\n"
                        + "流体不删。默认 false。"
        );
        infinityAnnihilate = cfg.getBoolean(
                "infinityAnnihilate", "purple", infinityAnnihilate,
                "无限制「茈」的湮灭模式：规则同虚式「茈」的 annihilate，两个开关互相独立。默认 false。"
        );
        purpleDirectHitsEntities = cfg.getBoolean(
                "directHitsEntities", "purple", purpleDirectHitsEntities,
                "虚式「茈」的卷入伤害（直接伤害）是否也打「掉落物之类」的实体。默认 false。\n"
                        + "开启后与球相交的掉落物、经验球、箭矢等也会每 tick 吃绝对伤害"
                        + "（掉落物/经验球有内部血量，被打空就消失）。"
        );
        purpleTearHitsEntities = cfg.getBoolean(
                "tearHitsEntities", "purple", purpleTearHitsEntities,
                "虚式「茈」的撕扯伤害是否也打「掉落物之类」的实体。默认 false。\n"
                        + "注意：虚式茈没有吸引/排斥力，本来就不结算撕扯伤害，这一项目前不会触发；"
                        + "保留它是为了和苍/赫的配置保持对称。"
        );
        infinityDirectHitsEntities = cfg.getBoolean(
                "infinityDirectHitsEntities", "purple", infinityDirectHitsEntities,
                "无限制「茈」的直接伤害是否也打「掉落物之类」的实体。默认 true。\n"
                        + "开启后球体内/边长×3 范围内的掉落物、经验球、箭矢等也会被这条伤害命中"
                        + "（掉落物/经验球有内部血量，被打空就消失）。\n"
                        + "被它卷进去的掉落物会被清掉，注意别在自家掉落物旁边融合。"
        );
        infinityTearHitsEntities = cfg.getBoolean(
                "infinityTearHitsEntities", "purple", infinityTearHitsEntities,
                "无限制「茈」的撕扯伤害是否也打「掉落物之类」的实体。默认 true。\n"
                        + "注意：无限制茈没有吸引/排斥力，本来就不结算撕扯伤害，这一项目前不会触发；"
                        + "保留它是为了和苍/赫的配置保持对称。"
        );
        explosionRadiusScale = cfg.getFloat(
                "radiusScale", "explosion", explosionRadiusScale, 0f, 100f,
                "爆炸尺寸系数：实际爆炸尺寸 = sqrt(威力) × 该系数（射线长度/坑的尺度；实体伤害半径 = 2×尺寸）。\n"
                        + "威力仍是该球这一次的伤害数值；开方后 苍 5 → 2.2、赫 20 → 4.5、\n"
                        + "虚式茈 100 → 10、无限制茈 400 → 20。默认 1.0。"
        );
        explosionParticleLimit = cfg.getInt(
                "particleLimit", "explosion", explosionParticleLimit, 0, 100000,
                "每次爆炸最多为多少个方块位置生成粒子（每个位置 2 颗）。\n"
                        + "原版不限制，大威力时是几百万个粒子/数据包。默认 256，0 = 完全不生成方块粒子。"
        );
        explosionBodyScanIntervalTicks = cfg.getInt(
                "bodyScanIntervalTicks", "explosion", explosionBodyScanIntervalTicks, 1, 72000,
                "定时完全遍历球体体积的间隔（tick）。遍历球体碰撞箱，里面的每个实心方块都在\n"
                        + "那个方块中心引爆一次完整爆炸（和边缘触碰的爆炸一样；流体不触发）。\n"
                        + "用来清掉被整个吞住、表面碰不到的方块。默认 20 = 1 秒。"
        );
        explosionMaxPerBlock = cfg.getInt(
                "maxPerBlock", "explosion", explosionMaxPerBlock, 0, 1000,
                "同一个方块最多被同一颗球引爆几次（接触爆炸和完全遍历共用计数）。\n"
                        + "达到上限后就不再对这个方块引爆，避免爆不动的方块被每 2 tick 一直炸。默认 4，0 = 不限。"
        );
        purpleCoreAlpha = cfg.getFloat(
                "coreAlpha", "purple", purpleCoreAlpha, 0f, 1f,
                "虚式「茈」的粒子不透明度（客户端渲染）。默认 0.65。没有射线，只有一层光球。"
        );
        infinityAlpha = cfg.getFloat(
                "infinityAlpha", "purple", infinityAlpha, 0f, 1f,
                "无限制「茈」的粒子不透明度（客户端渲染）。默认 0.88。"
        );
        purpleChanceFormula = cfg.getString(
                "chanceFormula", "purple", purpleChanceFormula,
                "茈的触发概率公式（Nashorn/JS）。留空 = level * chancePerLevel。"
        );
        purpleDistanceFormula = cfg.getString(
                "spawnDistanceFormula", "purple", purpleDistanceFormula,
                "茈的终点距离公式（格）。留空 = level * distancePerLevel。"
        );
        purpleStartDistanceFormula = cfg.getString(
                "startDistanceFormula", "purple", purpleStartDistanceFormula,
                "茈的起点距离公式（格）。留空 = startDistance。\n"
                        + "可用变量：level、maxLevel、startDistance、spawnDistance（终点距离）。"
        );
        purpleSpeedFormula = cfg.getString(
                "flySpeedFormula", "purple", purpleSpeedFormula,
                "茈的飞行速度公式（格/秒）。留空 = level * speedPerLevel。"
        );
        purpleSizeFormula = cfg.getString(
                "sizeFormula", "purple", purpleSizeFormula,
                "茈的实体边长公式（格）。留空 = level * sizePerLevel。"
        );
        purpleDamageRatioFormula = cfg.getString(
                "damageRatioFormula", "purple", purpleDamageRatioFormula,
                "茈的伤害系数公式。留空 = level * ratioPerLevel。\n"
                        + "可用变量：level、maxLevel、ratioPerLevel、attackDamage（释放时工具攻击力）。"
        );
        purpleHitIntervalFormula = cfg.getString(
                "hitIntervalFormula", "purple", purpleHitIntervalFormula,
                "茈的伤害间隔公式（整数，向下取整）。留空 = hitIntervalTicks。"
        );
        purpleDurationFormula = cfg.getString(
                "durationFormula", "purple", purpleDurationFormula,
                "茈的存在时间公式（整数，向下取整）。留空 = durationTicks * level。"
        );
        blueChanceFormula = cfg.getString(
                "chanceFormula", "blue", blueChanceFormula,
                "苍的触发概率公式（Nashorn/JS）。留空 = 内置默认：level * chancePerLevel。\n"
                        + "可用变量：level（等级）、maxLevel、chancePerLevel。\n"
                        + "返回值：本次释放概率。≤0 不释放，≥1 必定释放。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：1 - pow(1 - chancePerLevel, level)"
        );
        blueDistanceFormula = cfg.getString(
                "spawnDistanceFormula", "blue", blueDistanceFormula,
                "苍的出现距离公式（Nashorn/JS）。留空 = 内置默认：level * distancePerLevel。\n"
                        + "可用变量：level、maxLevel、distancePerLevel。\n"
                        + "返回值：视线方向生成苍球的距离（格）。负值按 0 处理（几何下限）。\n"
                        + FORMULA_HELPERS
                        + "示例：8 + level * 2"
        );
        blueStopDistanceFormula = cfg.getString(
                "stopDistanceFormula", "blue", blueStopDistanceFormula,
                "苍的停留点距离公式（Nashorn/JS）。留空 = 内置默认：stopDistance。\n"
                        + "可用变量：level、maxLevel、stopDistance、spawnDistance（本次出现距离）。\n"
                        + "返回值：停留点离玩家多少格（沿视线方向）。0 = 停在玩家眼睛位置，"
                        + "负值按 0 处理。\n"
                        + FORMULA_HELPERS
                        + "示例：spawnDistance - 1  // 改成「停在视线末端前 1 格」的旧行为"
        );
        blueSpeedFormula = cfg.getString(
                "flySpeedFormula", "blue", blueSpeedFormula,
                "苍的飞行速度公式（Nashorn/JS）。留空 = 内置默认：level * speedPerLevel。\n"
                        + "可用变量：level、maxLevel、speedPerLevel。\n"
                        + "返回值：格/秒。0 表示原地生成（直接出现在停留点）。负值按 0 处理。\n"
                        + FORMULA_HELPERS
        );
        blueRadiusFormula = cfg.getString(
                "radiusFormula", "blue", blueRadiusFormula,
                "苍的吸引半径公式（Nashorn/JS）。留空 = 内置默认：level * radiusPerLevel。\n"
                        + "可用变量：level、maxLevel、radiusPerLevel。\n"
                        + "返回值：吸引半径（格）。负值按 0 处理。\n"
                        + FORMULA_HELPERS
        );
        bluePullSpeedFormula = cfg.getString(
                "pullSpeedFormula", "blue", bluePullSpeedFormula,
                "苍的吸引速度公式（Nashorn/JS）。留空 = 内置默认：level * pullSpeedPerLevel。\n"
                        + "可用变量：level、maxLevel、pullSpeedPerLevel、radius（本次半径，便于写「1 秒吸到中心」）。\n"
                        + "返回值：格/秒。负值按 0 处理。\n"
                        + FORMULA_HELPERS
                        + "示例：radius"
        );
        blueSizeFormula = cfg.getString(
                "sizeFormula", "blue", blueSizeFormula,
                "苍的实体边长公式（Nashorn/JS）。留空 = 内置默认：level * sizePerLevel。\n"
                        + "可用变量：level、maxLevel、sizePerLevel。\n"
                        + "返回值：立方体边长（格）。≤0 按 0.01 处理（碰撞箱下限）。\n"
                        + FORMULA_HELPERS
        );
        blueDamageRatioFormula = cfg.getString(
                "damageRatioFormula", "blue", blueDamageRatioFormula,
                "苍的伤害系数公式（Nashorn/JS）。留空 = 内置默认：level * ratioPerLevel。\n"
                        + "可用变量：level、maxLevel、ratioPerLevel、attackDamage（发射者当前近战攻击力）。\n"
                        + "返回值：每次伤害 = attackDamage × 返回值。≤0 时不造成伤害。不做数值夹取。\n"
                        + FORMULA_HELPERS
                        + "示例：ratioPerLevel * sqrt(level)"
        );
        blueHitIntervalFormula = cfg.getString(
                "hitIntervalFormula", "blue", blueHitIntervalFormula,
                "苍的伤害间隔公式（Nashorn/JS）。留空 = 内置默认：max(1, hitIntervalTicks - (level - 1))。\n"
                        + "可用变量：level、maxLevel、hitIntervalTicks。\n"
                        + "返回值：tick 数（整数，向下取整，最小 1）。\n"
                        + FORMULA_HELPERS
                        + "示例：max(1, 5 - level)"
        );
        blueDurationFormula = cfg.getString(
                "durationFormula", "blue", blueDurationFormula,
                "苍的存在时间公式（Nashorn/JS）。留空 = 内置默认：durationTicks * level。\n"
                        + "可用变量：level、maxLevel、durationTicks。\n"
                        + "返回值：从生成算起的存活 tick 数（整数，向下取整，最小 1）。\n"
                        + FORMULA_HELPERS
                        + "示例：durationTicks + (level - 1) * 20"
        );
        blueTearFormula = cfg.getString(
                "tearDamageFormula", "blue", blueTearFormula,
                "苍的异向撕扯伤害公式（Nashorn/JS）。留空 = 内置默认：opposeForce * tearFactor。\n"
                        + "被多个苍往不同方向拉扯时每 tick 结算一次；无视护甲，但保护附魔照常生效，"
                        + "且不占无敌帧。\n"
                        + "可用变量：opposeForce（异向力，格/秒 = 各球力度之和 − 净合力）、"
                        + "netForce（净合力，格/秒）、totalForce（力度之和，格/秒）、"
                        + "orbs（参与拉扯的苍数）、level（其中最高等级）、maxLevel、factor（tearFactor）。\n"
                        + "返回值：本次撕扯伤害。≤0 不造成伤害。\n"
                        + FORMULA_HELPERS
                        + "示例：opposeForce * factor * (1 + orbs * 0.25)"
        );

        soulboundSignature = cfg.getBoolean(
                "signature", "soulbound", soulboundSignature,
                "是否启用灵魂绑定署名：强化时记录强化者，重复强化可用新强化者覆盖署名且不消耗强化物。"
        );
        soulboundProtection = cfg.getBoolean(
                "protection", "soulbound", soulboundProtection,
                "是否启用灵魂绑定保护：防主动丢弃、防缴械（星辉/Undone）、防别人捡走、掉落物回收与补发。"
        );
        soulboundIntercept = cfg.getBoolean(
                "intercept", "soulbound", soulboundIntercept,
                "是否启用拦截式防缴械：缴械在物品刚要离开栏位时就被拦下（无掉落物、无喷泉、无空窗期）。"
        );

        timingModeFlintItem = cfg.getString(
                "flintItem", "timingmode", timingModeFlintItem,
                "模式强化所用的燧石物品。默认 minecraft:flint。"
        );
        timingModeMultiLayer = cfg.getBoolean(
                "enableMultiLayer", "timingmode", timingModeMultiLayer,
                "是否为多层护甲生成模式强化（时机模式 1-4）。"
        );
        timingModeBlossom = cfg.getBoolean(
                "enableBlossom", "timingmode", timingModeBlossom,
                "是否为落花之情生成模式强化（时机模式 1-3）。"
        );
        timingModeLifeContract = cfg.getBoolean(
                "enableLifeContract", "timingmode", timingModeLifeContract,
                "是否为残命之契生成模式强化（时机模式 1-3）。"
        );
        timingModeStarAbsorb = cfg.getBoolean(
                "enableStarAbsorb", "timingmode", timingModeStarAbsorb,
                "是否为吸星大法生成模式强化（时机模式 1-3）。"
        );
        timingModeMultiLayerItems = cfg.getString(
                "multiLayerItems", "timingmode", timingModeMultiLayerItems,
                "多层护甲模式强化的强化物（默认空=不提供强化台配方）。"
                        + "填入后配方为：该强化物 1 个 + 模式值个燧石。多个用逗号或分号分隔。"
        );
        timingModeBlossomItems = cfg.getString(
                "blossomItems", "timingmode", timingModeBlossomItems,
                "落花之情模式强化的强化物（默认空=不提供强化台配方）。"
        );
        timingModeLifeContractItems = cfg.getString(
                "lifeContractItems", "timingmode", timingModeLifeContractItems,
                "残命之契模式强化的强化物（默认空=不提供强化台配方）。"
        );
        timingModeStarAbsorbItems = cfg.getString(
                "starAbsorbItems", "timingmode", timingModeStarAbsorbItems,
                "吸星大法模式强化的强化物（默认空=不提供强化台配方）。"
        );
        timingModeGasMask = cfg.getBoolean(
                "enableGasMask", "timingmode", timingModeGasMask,
                "是否为防毒面具/超级防毒面具生成模式强化（模式 1-3，两者共用）。"
        );
        timingModeGasMaskItems = cfg.getString(
                "gasMaskItems", "timingmode", timingModeGasMaskItems,
                "防毒面具/超级防毒面具模式强化的强化物（默认空=不提供强化台配方）。"
        );

        // 鞘翅飞行
        elytraFlightMaxLevel = cfg.getInt(
                "maxLevel", "elytraflight", elytraFlightMaxLevel, 1, 100,
                "鞘翅飞行词条的最大强化等级。默认 1 级：1 级就是原版鞘翅手感；"
                        + "提高后每级降低空气阻力、提升极速。"
        );
        elytraFlightFreeModifiers = cfg.getInt(
                "freeModifiers", "elytraflight", elytraFlightFreeModifiers, 0, 100,
                "鞘翅飞行每级消耗的强化槽数量，0 表示不消耗。"
        );
        elytraFlightDragFormula = cfg.getString(
                "dragFormula", "elytraflight", elytraFlightDragFormula,
                "空气阻力缩放公式（Nashorn/JS）。留空 = 内置默认：pow(0.9, level - 1)。\n"
                        + "返回值 1.0 = 原版阻力；越小阻力越低、极速越高；1 级应返回 1.0。\n"
                        + "可用变量：level（词条等级）、maxLevel（maxLevel 配置值）。\n"
                        + "返回 NaN/Infinity 按 1.0 处理；默认不做数值夹取（见 clampDrag）。\n"
                        + FORMULA_HELPERS
                        + "示例：pow(0.9, level - 1)"
        );
        elytraFlightClampDrag = cfg.getBoolean(
                "clampDrag", "elytraflight", elytraFlightClampDrag,
                "是否把阻力缩放系数夹到 [dragMin, dragMax]。默认 false：公式返回什么就用什么。\n"
                        + "注意：不夹取时，公式返回负数会让阻力大于 1（负阻力、速度指数增长），"
                        + "返回接近 0 会让极速无限升高并顶到服务端移动检查阈值。"
        );
        elytraFlightDragMin = cfg.getFloat(
                "dragMin", "elytraflight", elytraFlightDragMin, -100f, 100f,
                "阻力缩放下限，仅在 clampDrag 开启时生效。默认 0.25。"
        );
        elytraFlightDragMax = cfg.getFloat(
                "dragMax", "elytraflight", elytraFlightDragMax, -100f, 100f,
                "阻力缩放上限，仅在 clampDrag 开启时生效。默认 1.0。"
        );
        elytraFlightUnlockPitch = cfg.getBoolean(
                "unlockPitch", "elytraflight", elytraFlightUnlockPitch,
                "穿本词条胸甲滑翔时，是否解除原版视角俯仰限制（-90~90 的“万向锁”）。\n"
                        + "默认 true：滑翔中可把头抬/压过垂直角度，物理也会按真实俯仰计算（可倒飞/翻跟头）。\n"
                        + "落地后不会立刻把视角夹回 -90~90：先保留落地瞬间的俯仰，视角自己转回范围内才恢复夹取。\n"
                        + "关闭则保持原版 -90~90 视角限制。"
        );
        elytraFlightInvertedSpeedFactor = cfg.getFloat(
                "invertedSpeedFactor", "elytraflight", elytraFlightInvertedSpeedFactor, 0f, 100f,
                "倒飞（俯仰超出 ±90°）时的速度上限倍数。\n"
                        + "动态基准：本次滑翔中正着飞（|pitch| ≤ 90°）达到过的最高速度；上限 = 基准 × 该值。\n"
                        + "第一次倒飞后基准冻结（回正再倒飞不会越抬越高），重新起飞时重置。\n"
                        + "0 = 不限制。默认 2.0。"
        );

        // 推进器
        thrusterMaxLevel = cfg.getInt(
                "maxLevel", "thruster", thrusterMaxLevel, 1, 100,
                "推进器词条的最大强化等级。等级线性放大推进加速度、上升速度上限与滑翔维持速度"
                        + "（2 级 = 2 倍，3 级 = 3 倍），燃料消耗和起飞初速度不变。默认 3 级。"
        );
        thrusterFreeModifiers = cfg.getInt(
                "freeModifiers", "thruster", thrusterFreeModifiers, 0, 100,
                "推进器每级消耗的强化槽数量，0 表示不消耗。默认 0：current 要能无限叠加，"
                        + "每条强化都吃槽位会很快用光。"
        );
        thrusterItems = cfg.getString(
                "items", "thruster", thrusterItems,
                "推进器的强化物。默认 minecraft:fireworks（烟花火箭）。"
                        + "每次强化按该火箭的飞行时长（Fireworks.Flight，1/2/3）增加 current。"
                        + "多个物品用逗号或分号分隔。"
        );
        thrusterAccelPerLevel = cfg.getFloat(
                "accelPerLevel", "thruster", thrusterAccelPerLevel, 0f, 100f,
                "推进模式每级每 tick 的垂直推进加速度（格/tick²）。默认 0.2；"
                        + "2 级就是 2 倍（0.4），3 级 3 倍（0.6）。"
                        + "玩家有向下速度（motionY < 0）时内置推力再翻倍，用来更快刹住下坠。"
        );
        thrusterInitialImpulse = cfg.getFloat(
                "initialImpulse", "thruster", thrusterInitialImpulse, 0f, 100f,
                "刚起飞推进时给的初速度（格/tick）。默认 0.08 ≈ 原版重力，刚好抵消重力；"
                        + "空中松开再重新按不会重复给，上升速度靠 accelPerLevel 逐渐加上去。"
                        + "有向下速度时同样翻倍。"
        );
        thrusterMaxSpeedPerLevel = cfg.getFloat(
                "maxSpeedPerLevel", "thruster", thrusterMaxSpeedPerLevel, 0f, 100f,
                "推进模式每级的上升速度上限（格/tick）。默认 0.6。"
        );
        thrusterRocketSpeed = cfg.getFloat(
                "rocketSpeed", "thruster", thrusterRocketSpeed, 0f, 100f,
                "鞘翅滑翔助推的目标速度（等级 1，格/tick）。默认 1.5（原版烟花火箭手感）；"
                        + "等级 2 就是 2 倍（3.0）。"
        );
        thrusterHoverFuelPerSecond = cfg.getFloat(
                "hoverFuelPerSecond", "thruster", thrusterHoverFuelPerSecond, 0f, 1000f,
                "推进模式每秒消耗的 current。默认 4：每 4 current 换 1 秒推进。"
        );
        thrusterGlideFuelPerSecond = cfg.getFloat(
                "glideFuelPerSecond", "thruster", thrusterGlideFuelPerSecond, 0f, 1000f,
                "鞘翅滑翔助推每秒消耗的 current。默认 1：1 current = 1 秒烟花加速。"
                        + "提高等级不会加快消耗。"
        );
        thrusterDoubleTapTicks = cfg.getInt(
                "doubleTapTicks", "thruster", thrusterDoubleTapTicks, 1, 100,
                "有鞘翅时，蹲下双击跳跃（两次跳跃按下）的最大间隔（tick），在这个间隔内算双击、"
                        + "解锁纯垂直推进。第一下就是地面起跳也可以，不要求先进入鞘翅滑翔。"
                        + "默认 6（0.3 秒）。"
        );
        thrusterAccelFormula = cfg.getString(
                "accelFormula", "thruster", thrusterAccelFormula,
                "推进器：推进模式每 tick 的垂直加速度公式（Nashorn/JS）。留空 = 内置默认："
                        + "level × accelPerLevel × descendMultiplier（下落中 ×2）。\n"
                        + "可用变量：level（词条等级）、perLevel（accelPerLevel）、base（level × perLevel）、"
                        + "motionY（当前垂直速度）、falling（1 = 正在下落）、descendMultiplier（下落 2 / 其它 1）。\n"
                        + "返回值：格/tick²，按原样使用（需要下落翻倍就自己乘 descendMultiplier）。≤0 视为不加速。\n"
                        + FORMULA_HELPERS
                        + "示例：base * descendMultiplier"
        );
        thrusterImpulseFormula = cfg.getString(
                "impulseFormula", "thruster", thrusterImpulseFormula,
                "推进器：刚起飞推进时给的初速度公式（Nashorn/JS）。留空 = 内置默认："
                        + "initialImpulse × descendMultiplier（下落中 ×2）。\n"
                        + "可用变量：level（词条等级）、impulse（initialImpulse）、base（= impulse）、"
                        + "motionY（当前垂直速度）、falling（1 = 正在下落）、descendMultiplier（下落 2 / 其它 1）。\n"
                        + "返回值：格/tick，按原样使用。≤0 视为不给初速度。\n"
                        + FORMULA_HELPERS
        );
        thrusterMaxSpeedFormula = cfg.getString(
                "maxSpeedFormula", "thruster", thrusterMaxSpeedFormula,
                "推进器：推进模式上升速度上限公式（Nashorn/JS）。留空 = 内置默认：level × maxSpeedPerLevel。\n"
                        + "可用变量：level（词条等级）、perLevel（maxSpeedPerLevel）、base（内置结果）。\n"
                        + "返回值：格/tick。≤0 表示上升上限为 0（推不动，不能依赖它上升）。\n"
                        + FORMULA_HELPERS
        );
        thrusterGlideSpeedFormula = cfg.getString(
                "glideSpeedFormula", "thruster", thrusterGlideSpeedFormula,
                "推进器：鞘翅滑翔助推的目标速度公式（Nashorn/JS）。留空 = 内置默认：level × rocketSpeed。\n"
                        + "可用变量：level（词条等级）、rocketSpeed、base（内置结果）。\n"
                        + "返回值：格/tick。≤0 视为不助推。\n"
                        + FORMULA_HELPERS
        );
        thrusterHoverFuelFormula = cfg.getString(
                "hoverFuelFormula", "thruster", thrusterHoverFuelFormula,
                "推进器：推进模式每秒消耗的 current 公式（Nashorn/JS）。留空 = 内置默认：hoverFuelPerSecond。\n"
                        + "可用变量：level（词条等级）、perSecond（hoverFuelPerSecond）、base（内置结果）。\n"
                        + "返回值：每秒消耗的 current。≤0 视为不耗油。\n"
                        + FORMULA_HELPERS
        );
        thrusterGlideFuelFormula = cfg.getString(
                "glideFuelFormula", "thruster", thrusterGlideFuelFormula,
                "推进器：鞘翅滑翔助推每秒消耗的 current 公式（Nashorn/JS）。留空 = 内置默认：glideFuelPerSecond。\n"
                        + "可用变量：level（词条等级）、perSecond（glideFuelPerSecond）、base（内置结果）。\n"
                        + "返回值：每秒消耗的 current。≤0 视为不耗油。\n"
                        + FORMULA_HELPERS
        );

        // 下砸
        slamMaxLevel = cfg.getInt(
                "maxLevel", "slam", slamMaxLevel, 1, 100,
                "下砸词条的最大强化等级。等级 N 把下落加速度与摔落伤害的距离倍数提高到 N+1 倍"
                        + "（默认 3 级 = 4 倍）。默认 3 级。"
        );
        slamFreeModifiers = cfg.getInt(
                "freeModifiers", "slam", slamFreeModifiers, 0, 100,
                "下砸每级消耗的强化槽数量，0 表示不消耗。默认 0。"
        );
        slamItems = cfg.getString(
                "items", "slam", slamItems,
                "下砸的强化物。默认 minecraft:anvil（铁砧）。多个物品用逗号或分号分隔。"
        );
        slamMultiplierPerLevel = cfg.getFloat(
                "multiplierPerLevel", "slam", slamMultiplierPerLevel, 0f, 100f,
                "下砸每级的额外倍率：等级 N 时的倍率 = 1 + N × 该值。"
                        + "默认 1.0，即 1 级 2 倍、2 级 3 倍、3 级 4 倍。"
        );
        slamRadius = cfg.getFloat(
                "radius", "slam", slamRadius, 0f, 100f,
                "落地伤害转移的判定半径（水平，格）：落点附近这个范围内的活体会平分转移的摔落伤害，"
                        + "向下的判定范围约 2 格。默认 1。"
        );
        slamMultiplierFormula = cfg.getString(
                "multiplierFormula", "slam", slamMultiplierFormula,
                "下砸：等级倍率公式（Nashorn/JS）。留空 = 内置默认：1 + level × multiplierPerLevel。\n"
                        + "可用变量：level（词条等级）、perLevel（multiplierPerLevel）、base（内置结果）。\n"
                        + "返回值：倍率；同时用于下落加速和摔落伤害的距离倍数。\n"
                        + FORMULA_HELPERS
                        + "示例：1 + level * perLevel * 1.5"
        );
        slamFallAccelFormula = cfg.getString(
                "fallAccelFormula", "slam", slamFallAccelFormula,
                "下砸：下落时每 tick 额外补的向下加速度公式（Nashorn/JS）。"
                        + "留空 = 内置默认：(倍率 − 1) × 0.08。\n"
                        + "可用变量：level、multiplier（本次倍率）、gravity（原版每 tick 重力 0.08）、base（内置结果）。\n"
                        + "返回值：格/tick²。≤0 视为不额外加速。\n"
                        + FORMULA_HELPERS
                        + "示例：(multiplier - 1) * gravity"
        );
        slamDamageFormula = cfg.getString(
                "damageFormula", "slam", slamDamageFormula,
                "下砸：转移给落点下方活体的总伤害公式（Nashorn/JS），平分前。"
                        + "留空 = 内置默认：ceil((距离 × 倍率 − 3 − 跳跃提升) × 原版倍率)。\n"
                        + "可用变量：level、distance（本次摔落距离）、multiplier（倍率）、"
                        + "jumpBoost（跳跃提升减免）、damageMultiplier（原版摔落伤害倍率）、base（内置结果）。\n"
                        + "返回值：总伤害（小数可以，平分给每个目标）。≤0 视为不转移。\n"
                        + FORMULA_HELPERS
                        + "示例：base * 2"
        );
        slamRadiusFormula = cfg.getString(
                "radiusFormula", "slam", slamRadiusFormula,
                "下砸：落地伤害转移的判定半径公式（Nashorn/JS，水平，格）。留空 = 内置默认：radius。\n"
                        + "可用变量：level（词条等级）、radius（配置的 radius）、base（内置结果）。\n"
                        + "返回值：格。≤0 只判定脚下。\n"
                        + FORMULA_HELPERS
        );

        effectCommandRequireOp = cfg.getBoolean(
                "requireOp", "effecttable", effectCommandRequireOp,
                "是否要求执行 /foxtinkertraits reload（别名 /ftt）的玩家拥有 OP（权限等级 2）。\n"
                        + "默认：专用服务器 true（只有 OP 能执行），客户端/本地 false（任何玩家都能执行，"
                        + "方便单人/自用环境改完脚本直接生效）。\n"
                        + "专用服务器上这项会被强制为 true（加载时改回 true 并写盘）：权限判定只在服务端进行，"
                        + "普通玩家改自己客户端的配置文件不会影响服务器，也不能靠把本地配置改成 false 放开重载。\n"
                        + "公开服务器必须保持 OP-only —— 脚本引擎能访问任意 Java 类，"
                        + "允许普通玩家重载等于把任意代码执行权交给他们。\n"
                        + "该开关在启动时读取，改动需要重启游戏/服务器（/ftt reload 本身不会重读它）。"
        );
        // 专用服务器强制 OP：即使配置文件写着 false 也改回 true 并写盘，避免“本地配置一改就能重载”。
        if (defaultRequireOpForSide() && !effectCommandRequireOp) {
            effectCommandRequireOp = true;
            Property requireOpProperty = cfg.getCategory("effecttable").get("requireOp");
            if (requireOpProperty != null) {
                requireOpProperty.set(true);
            }
        }
        effectStorePersist = cfg.getBoolean(
                "persist", "effecttable", effectStorePersist,
                "是否启用持久化存储（脚本里的 e.pcounter / e.pstore / e.wstore）。\n"
                        + "开启时数据写进主世界存档的 data/foxtinkertraits_effects.dat，跨登录/重启保留；\n"
                        + "关闭后这些 API 读恒 0 / 空串、写入直接丢弃（普通 e.counter 不受影响）。\n"
                        + "默认开启。"
        );

        deathGuardMode = cfg.getInt(
                "guardMode", "death", deathGuardMode, 1, 2,
                "有生命值却触发死亡时的兜底模式。\n"
                        + "背景：有些模组会「自己算一个目标血量 → 直接 setHealth → 用写入前的局部变量判死 → "
                        + "直接调 onDeath」，完全不经过 attackEntityFrom。"
                        + "本模组的生命值写入减伤把那次致命写入抬回正数后，对方那个局部变量仍是 0，死亡照样触发；"
                        + "而原版 EntityPlayerMP#onDeath 不检查真实血量，会发死亡界面包、死亡提示、掉背包、记死亡次数，"
                        + "点「重生」时又因为真实血量 > 0 被服务端拒绝 —— 表现是「死亡界面 + 点复活还在原地」。\n"
                        + "1 = 完全不干预：有生命值却触发的死亡照原版/别的模组的行为走。\n"
                        + "2 = 完全干预（默认）：只要服务端玩家真实血量 > 0，就拦下这次死亡。\n"
                        + "拦截在 ASM 注入的 EntityPlayerMP#onDeath 方法入口直接返回：先于任何死亡事件监听，"
                        + "连 LivingDeathEvent 都不会发出，因此不受别的模组监听优先级/注册顺序影响；"
                        + "另有一个事件监听兜底「自己发死亡事件、绕过 onDeath」的模组。\n"
                        + "判定条件是「服务端玩家 + 真实血量 > 0」；不想被干预就设 1。\n"
                        + "只对玩家生效：生物在血量不为 0 时调 onDeath 是很多模组的正常写法（自杀、死亡演出），"
                        + "拦下来会让生物卡死。真死（血量 ≤ 0）永远不拦。"
        );

        organizeCategory(cfg, "effecttable",
                "效果表（effects.js）：词条脚本的运行时配置。改完脚本用 /foxtinkertraits reload 热重载。",
                "requireOp", "persist");

        organizeCategory(cfg, "death",
                "死亡兜底：有生命值却触发死亡时取消死亡事件（防止别的模组绕过真实血量判死）。",
                "guardMode");

        organizeCategory(cfg, "demigod", "半神：盔甲强化。",
                "maxLevel", "freeModifiers", "items", "perLevel", "halveHealing", "formula");
        organizeCategory(cfg, "turtle", "芝诺的乌龟：盔甲强化，需要半神前置。",
                "maxLevel", "freeModifiers", "items", "itemAmount", "perLevel", "minHealth", "stackWithDemigod", "formula");
        organizeCategory(cfg, "blossom", "落花之情：未损坏的盔甲按耐久上限提供定值减伤，多件叠加，不额外消耗耐久。",
                "maxLevel", "freeModifiers", "items", "itemAmount", "durabilityPerDamage", "damageTiming", "formula");
        organizeCategory(cfg, "lifecontract", "残命之契：限制玩家当前生命值，并按等级提供伤害减免。",
                "maxLevel", "freeModifiers", "items", "damageTiming", "damageReductionScale", "formula");
        organizeCategory(cfg, "gasmask", "防毒面具：头盔专属强化。模式 1=只免疫负面；2=免疫负面+中立；3=免疫全部效果。",
                "maxLevel", "freeModifiers", "items", "coalAmount", "perLevel", "mode", "formula");
        organizeCategory(cfg, "supergasmask", "超级防毒面具：头盔专属强化，默认 100% 取消符合条件的药水效果施加（模式与防毒面具共用）。",
                "items", "paperAmount", "formula");
        organizeCategory(cfg, "soulbound", "灵魂绑定署名（对匠魂本体 soulbound 的增强）：强化时记录强化者，重复强化可覆盖署名。",
                "signature", "protection", "intercept");
        organizeCategory(cfg, "counter", "反击：匠魂工具强化，手持于主手或副手时生效。",
                "maxLevel", "freeModifiers", "items", "chance", "maxPerTick", "formula");
        organizeCategory(cfg, "autoattack", "自动攻击：按住左键时，按照工具攻击速度自动攻击准星目标。",
                "maxLevel", "freeModifiers", "items");
        organizeCategory(cfg, "weaponmaster", "诸武精通：远程工具强化，发射的匠魂投射物命中时每级额外获得玩家近战攻击力的配置比例。",
                "maxLevel", "freeModifiers", "items", "itemAmount", "perLevel", "formula");
        organizeCategory(cfg, "multistrike", "多重打击：投射物强化。命中生物后滞留并多次造成伤害，然后继续飞行，等级决定穿透目标数、滞留 tick 数与额外伤害次数。",
                "maxLevel", "freeModifiers", "items", "itemAmount", "damageMultiplier",
                "hitsFormula", "damageFormula", "pierceFormula");
        organizeCategory(cfg, "sweetener", "甜头：工具/盔甲强化。每次强化增加强化槽位，且强化本身不消耗强化槽；默认 10 级，每级 +1 个槽位；默认配方 4 个末影水晶 + 1 个信标。工具版与盔甲版共用本分类配置。",
                "maxLevel", "items", "slotsPerLevel");
        organizeCategory(cfg, "undying", "不死：盔甲强化。穿戴时服务端读取生命值不会低于配置下限，并渲染为半透明暗色。",
                "enabled", "maxLevel", "freeModifiers", "items", "minHealth", "renderEnabled", "renderAlpha");
        organizeCategory(cfg, "piercingprotection", "穿甲保护：盔甲强化。减免无视护甲的伤害（凋零、魔法、摔落、着火、溺水等），多件盔甲各自生效并累加。",
                "maxLevel", "freeModifiers", "items", "itemAmount", "perLevel", "formula");
        organizeCategory(cfg, "starabsorb", "吸星大法：盔甲强化。受伤后把原始伤害的一部分记入恢复池，之后每 tick 缓慢治疗回来；多件盔甲合并计算，死亡时清空池子。",
                "maxLevel", "freeModifiers", "items", "itemAmount", "baseRatio", "damageTiming", "x", "y", "healByEvent",
                "gainFormula", "healFormula");
        organizeCategory(cfg, "multilayerarmor", "多层护甲：盔甲强化。把溢出治疗按比例转为独立护盾池，在指定时机抵挡伤害，并逐一秒衰减；护盾以原版黄心样式显示。",
                "maxLevel", "freeModifiers", "items", "itemAmount", "baseRatio", "maxPerLevel", "damageTiming", "overflowMode", "decayPerSecond",
                "gainFormula", "capFormula", "absorbFormula");
        organizeCategory(cfg, "sans", "sans：盔甲强化。需同一件盔甲上的残命之契达到满级才能强化。装备后生命上限锁定为 1，并按最大生命值换取闪避概率；饱食度超过上限一半时闪避概率提升。",
                "maxLevel", "freeModifiers", "items", "dodgePath", "perLevel", "maxHealthFactor", "lifeContractBeforeSans", "saturationThreshold", "formula");
        organizeCategory(cfg, "rooted", "扎根：工具强化。命中的目标会被扎根一段时间：1 级免疫击退，2 级额外无法移动；每次命中刷新持续时间。",
                "maxLevel", "freeModifiers", "items", "knockbackResistanceBonus", "durationTicks");
        organizeCategory(cfg, "essence", "本质：工具强化。有概率无视取消受击（如冠军强敌的保护）、创造模式免伤与 invulnerable 无敌标志。",
                "maxLevel", "freeModifiers", "items", "chancePerLevel", "canHarmCreative", "formula");
        organizeCategory(cfg, "blue", "苍：工具强化。攻击（默认挥空也算）时有概率在视线末端生成苍球；苍球飞向视线末端前 1 格后停住，期间吸引周围实体，并让与球重合的实体周期性受伤。",
                "maxLevel", "freeModifiers", "items", "itemAmount", "requireHit", "maxActive",
                "chancePerLevel", "distancePerLevel", "stopDistance", "speedPerLevel", "radiusPerLevel",
                "pullSpeedPerLevel", "sizePerLevel", "damageRatioPerLevel", "damageTiming",
                "hitIntervalTicks", "durationTicks", "tearFactor",
                "pullCaster", "pullOtherPlayers", "casterPullRatio",
                "coreAlpha", "outerAlpha",
                "chanceFormula", "spawnDistanceFormula", "stopDistanceFormula", "flySpeedFormula", "radiusFormula",
                "pullSpeedFormula", "sizeFormula", "damageRatioFormula",
                "hitIntervalFormula", "durationFormula", "tearDamageFormula",
                "explodeOnBlock", "tearHitsEntities", "directHitsEntities");
        organizeCategory(cfg, "red", "赫：工具强化。苍的反面——在玩家前方生成、朝视线末端飞出去，"
                        + "把周围实体缓慢推离球心，并让半径内的活体持续承受高倍撕扯伤害（排斥即撕，"
                        + "8 倍系数；苍与赫异向对拉再翻 8 倍）。",
                "maxLevel", "freeModifiers", "items", "itemAmount", "requireHit", "maxActive",
                "chancePerLevel", "distancePerLevel", "startDistance", "speedPerLevel", "radiusPerLevel",
                "pushSpeedPerLevel", "sizePerLevel", "damageRatioPerLevel", "damageTiming",
                "hitIntervalTicks", "durationTicks", "tearFactor", "tearOpposedMultiplier",
                "pushCaster", "pushOtherPlayers", "casterRatio", "coreAlpha", "outerAlpha",
                "chanceFormula", "spawnDistanceFormula", "startDistanceFormula", "flySpeedFormula",
                "radiusFormula", "pushSpeedFormula", "sizeFormula", "damageRatioFormula",
                "hitIntervalFormula", "durationFormula", "tearDamageFormula", "explodeOnBlock",
                "tearHitsEntities", "directHitsEntities");
        organizeCategory(cfg, "purple", "虚式「茈」：工具强化。没有吸力/斥力/撕扯，"
                        + "在玩家前方生成、朝视线末端飞出去；与它重合的实体被卷入并跟着它走（可穿墙），"
                        + "每 tick 受到一次绝对伤害（跳护甲、保护附魔、抗性、吸收）。",
                "maxLevel", "freeModifiers", "items", "itemAmount", "requireHit", "maxActive",
                "chancePerLevel", "distancePerLevel", "startDistance", "speedPerLevel",
                "sizePerLevel", "damageRatioPerLevel", "damageTiming",
                "hitIntervalTicks", "durationTicks", "explodeOnBlock", "infinityExplodeOnBlock",
                "annihilate", "infinityAnnihilate", "coreAlpha",
                "tearHitsEntities", "directHitsEntities",
                "infinityTearHitsEntities", "infinityDirectHitsEntities",
                "chanceFormula", "spawnDistanceFormula", "startDistanceFormula", "flySpeedFormula",
                "sizeFormula", "damageRatioFormula", "hitIntervalFormula", "durationFormula");
        organizeCategory(cfg, "explosion", "爆炸：苍/赫/虚式茈/无限制茈 接触方块时共用。"
                        + "实际爆炸尺寸 = sqrt(威力) × radiusScale，威力仍是该球这一次的伤害数值；"
                        + "每 2 tick 在接触到的方块中心引爆一次完整爆炸，"
                        + "另外按 bodyScanIntervalTicks 完全遍历球体、在每个实心方块中心再各引爆一次"
                        + "（流体不触发），同一个方块最多引爆 maxPerBlock 次；粒子按 particleLimit 限流。",
                "radiusScale", "particleLimit", "bodyScanIntervalTicks", "maxPerBlock");
        organizeCategory(cfg, "elytraflight", "鞘翅飞行：胸甲专属强化，配方为 1 个鞘翅 + 2 个骑士史莱姆锭。"
                        + "穿戴后按原版鞘翅的方式起飞滑翔（跳跃键、落地/卸下即停、烟花可助推、每秒消耗胸甲 1 点耐久）；"
                        + "等级只影响空气阻力。"
                        + "解锁俯仰后改用 double 精度计算视线方向：原版 1.12.2 的 sin/cos 查找表在特定角度会返回精确 0，"
                        + "会让滑翔物理出现 0/0、位置 X/Z 变成 NaN，进而被判非法移动包踢人。",
                "maxLevel", "freeModifiers", "dragFormula", "clampDrag", "dragMin", "dragMax",
                "unlockPitch", "invertedSpeedFactor");
        organizeCategory(cfg, "thruster", "推进器：靴子专属强化，默认强化物为烟花火箭。"
                        + "没鞘翅时起跳后在空中再双击跳跃解锁、按住跳跃推进；有鞘翅时蹲下双击跳跃解锁纯垂直推进"
                        + "（鞘翅飞行仍按原版按住跳跃触发）；滑翔时自动消耗 current 做烟花火箭式助推维持速度。"
                        + "等级线性放大推进加速度、初速度、上升速度上限与滑翔维持速度，current 无上限。"
                        + "玩家有向下速度时内置推力与初速度翻倍，下坠中重新推进更快刹住。",
                "maxLevel", "freeModifiers", "items", "accelPerLevel", "initialImpulse",
                "maxSpeedPerLevel", "rocketSpeed", "hoverFuelPerSecond", "glideFuelPerSecond",
                "doubleTapTicks",
                "accelFormula", "impulseFormula", "maxSpeedFormula", "glideSpeedFormula",
                "hoverFuelFormula", "glideFuelFormula");
        organizeCategory(cfg, "slam", "下砸：护腿专属强化，默认强化物为铁砧。"
                        + "蹲下下落时向下加速度提高到（等级 + 1）倍（向上跳不受影响，自身摔落伤害不增加）；"
                        + "按住跳跃键也照常加速，只有推进器真的在推进时让路（推进器优先）；"
                        + "鞘翅滑翔与水中照常生效。"
                        + "加速下落时不再结算 1 点档（摔落距离 3~4 格）的摔落伤害，避免加速改变原版落地 tick、"
                        + "把 3 格跳下从 0 血变成 1 血；更高的摔落伤害照常计算。"
                        + "落地时若摔落距离已过原版伤害阈值且落点下方半径内有活体，"
                        + "这份摔落伤害会由它们平分，并按（摔落距离 × 等级倍率）放大，伤害来源记为玩家；"
                        + "没有活体时玩家正常吃摔落伤害。伤害转移不要求蹲下。",
                "maxLevel", "freeModifiers", "items", "multiplierPerLevel", "radius",
                "multiplierFormula", "fallAccelFormula", "damageFormula", "radiusFormula");
        organizeCategory(cfg, "timingmode", "模式强化：用「强化物 + N 个燧石」在强化台上改变词条的模式（时机），不消耗强化槽。默认不提供强化物，避免与原词条配方互相覆盖。",
                "flintItem",
                "enableMultiLayer", "enableBlossom", "enableLifeContract", "enableStarAbsorb", "enableGasMask",
                "multiLayerItems", "blossomItems", "lifeContractItems", "starAbsorbItems", "gasMaskItems");

        // 追加英文注释：中文注释保留在各 cfg.getXxx(...) 调用处，这里只补英文，
        // 让生成的 cfg 变成「中文 + 英文」双语言。升级后第一次启动会强制保存一次。
        ConfigEnglish.apply(cfg);
        boolean englishCommentsAdded = !ConfigEnglish.isBilingual(file);

        if (cfg.hasChanged() || englishCommentsAdded) {
            cfg.save();
        }
        // 公式文本已经全部读进静态字段，这里统一编译一次。
        // 玩家登录进世界时还会再重读一次（见 FormulaEngine#onPlayerLoggedIn）。
        FormulaEngine.reloadAll(formulaTexts());
    }

    /**
     * 读取配置时的默认值：专用服务器默认要求 OP，客户端/本地默认放行。
     *
     * <p>纯客户端环境（以及离线 harness）里没有服务端代理，取不到物理端就退回 false。
     */
    private static boolean defaultRequireOpForSide() {
        try {
            return net.minecraftforge.fml.common.FMLCommonHandler.instance().getSide()
                    == net.minecraftforge.fml.relauncher.Side.SERVER;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void organizeCategory(Configuration cfg, String category, String comment, String... properties) {
        cfg.setCategoryComment(category, comment);
        // 注意：必须传一个<b>可变</b>的 list。
        //
        // Forge 的 ConfigCategory#setPropertyOrder 会把「不在列表里、但实际存在的」配置项
        // 追加进传入的这个 list（propertyOrder.add(s)）。Arrays.asList 返回的是固定大小
        // 视图，一旦有配置项漏写就会抛 UnsupportedOperationException 直接崩启动。
        // 这里包一层 ArrayList，即使将来新增配置项忘了同步列表也不会崩（最坏只是排序不生效）。
        cfg.setCategoryPropertyOrder(category, new java.util.ArrayList<>(Arrays.asList(properties)));
    }

    private static void migrateProperty(Configuration cfg, String oldCategory, String oldName,
                                        String category, String name) {
        if (!cfg.hasKey(oldCategory, oldName)) {
            return;
        }
        // 修正旧版 get(category, key) 参数颠倒产生的分类，已存在的新配置优先。
        if (!cfg.hasKey(category, name)) {
            cfg.renameProperty(oldCategory, oldName, name);
            cfg.moveProperty(oldCategory, name, category);
        } else {
            cfg.getCategory(oldCategory).remove(oldName);
        }
        removeEmptyCategory(cfg, oldCategory);
    }

    private static void removeProperty(Configuration cfg, String category, String name) {
        if (cfg.hasKey(category, name)) {
            cfg.getCategory(category).remove(name);
            removeEmptyCategory(cfg, category);
        }
    }

    private static void removeEmptyCategory(Configuration cfg, String category) {
        if (cfg.hasCategory(category) && cfg.getCategory(category).isEmpty()
                && cfg.getCategory(category).getChildren().isEmpty()) {
            cfg.removeCategory(cfg.getCategory(category));
        }
    }
}
