// ============================================================
// 词条效果表 · 参考脚本
// 文件位置：config/foxtinkertraits/effects.js
// 改完在游戏里执行 /foxtinkertraits reload（无权限要求，不用重启）
//
// 两种写法：
//   1) 短写：常见效果一行一个；数字 = 每级数值
//   2) on(kind, opts, fn)：任意逻辑，fn 返回新值
//
// 脚本里 e 上可用的字段：
//   e.damage e.value e.original e.level e.levelMax e.current e.count e.pieces e.roll e.crit
//   e.damageType e.damageSourceClass e.damageTags e.isProjectile e.isExplosion e.isFire e.isMagic e.isAbsolute e.isUnblockable
//   e.isDirectDamage e.isIndirectDamage e.isSourcelessDamage e.isDirectMagic e.isIndirectMagic
//   e.immediateSourceId e.immediateSourceType e.immediateSourceClass
//   e.isEnchantPierce e.isArmorPierce e.isShieldPierce e.canHarmCreative e.isDifficultyScaled e.isThorns e.isCreative
//   e.attackerId e.attackerType e.attackerUid e.attackerIsUndead e.attackerIsBoss e.attackerHealth e.attackerMaxHealth
//   e.victimId e.victimType e.victimUid e.victimIsPlayer e.victimIsUndead e.victimIsBoss e.victimHealth e.victimMaxHealth
//   e.health e.maxHealth e.armor e.foodLevel e.saturation e.speed e.burning
//   e.targetHealth e.targetMaxHealth e.targetArmor e.targetSpeed e.relativeSpeed
//   e.momentum e.momentumX/Y/Z e.targetMomentum e.targetMomentumX/Y/Z
//   e.toolCutoff e.toolDamagePotential e.toolAttackStat e.toolActualAttack e.toolAttackSpeed
//   e.toolMiningSpeed e.toolHarvestLevel e.toolDurabilityMax e.toolDurabilityCurrent
//   e.toolDrawSpeed e.toolRange e.toolBonusDamage
//   e.armorDefenseTotal e.armorToughnessTotal
//   e.playerState e.attackerState e.victimState e.entityState  // 实体状态快照（health/burning/sneaking/... 见说明第 5 节）
// 方法：
//   e.attackerHasEffect("fire_resistance") e.victimHasEffect(id) e.hasEffect(id)
//   e.effectDuration(id) e.effectAmplifier(id) e.attackerEffectDuration(id) e.attackerEffectAmplifier(id)
//   e.victimEffectDuration(id) e.victimEffectAmplifier(id)
//   e.hasDamageTag("spike")
//   e.traitLevel("xxx_armor") e.maxTraitLevel("a_armor", "b_armor")
//   e.random() e.data("current") e.log("调试")
//   e.give("modid:item", 1)  // 直接给物品（格式同 giveItem；超一组自动拆组，单次上限 4096；客户端/无玩家忽略）
//   e.counter("key") e.counter("key", 1) e.counterSet("key", 0) e.counterReset("key")  // 跨 tick 计数
//   e.victimCounter("key") e.victimCounter("key", 1) e.victimCounterSet("key", 0) e.victimCounterReset("key")  // 按敌人计数（自动清理）
//   e.attackerCounter("key") e.attackerCounter("key", 1) e.attackerCounterSet("key", 0) e.attackerCounterReset("key")  // 按攻击者计数（自动清理）
//   e.time()  // 服务端世界总时间（tick），做冷却时间戳//   e.cancel() e.uncancel() e.setResult("deny") e.result()  // onForge 通用事件
//   e.setAmount(5)  // onForge 伤害/治疗类事件改数值
//   e.event e.eventName e.eventClass e.eventSide e.eventCancelable e.entity e.living e.world e.pos e.source  // onForge
//   e.x e.y e.z e.tickPhase e.entityId e.entityType e.entityHealth e.entityMaxHealth  // onForge
//   onForge("LivingHurtEvent", {trait: "...", priority: "low"}, function (e) {...})  // 见下方示例
//
// 注意：Nashorn 是 ES5.1，用 function(e){}，局部变量用 var；不支持箭头函数 / let / const。
// 本文件顶部定义的辅助函数，下面所有效果共用。
// 下面示例全部处于「注释掉」状态，去掉行首 // 即可生效。
// ============================================================

// function undeadOrBoss(e) { return e.attackerIsUndead || e.attackerIsBoss; }

// ---------------- 受到伤害 ----------------
// reduce("calcic_armor", "hurt", 0.2);                                  // 每级 -20%（多件等级相加）
// reduce("calcic_armor", "hurt", 0.2, {levelMode: "max"});              // 多件只生效一次（取单件最高）
// reduce("calcic_armor", "hurt", 0.05, {levelMode: "count"});           // 按强化次数叠加（锋利/急速的 current）
// reduce("calcic_armor", "hurt", 0.2, {source: "all"});                 // 护甲+主手+副手全部相加
// reduce("piercingprotection_armor", "armor", 0.04, {order: 10});       // 护甲后乘区
// reduce("blossom_armor", "health", 0.05, {order: 100, when: function (e) { return e.damage > 0; }});
// reduce("demigod_armor", "hurt", 0.1, {priority: "high", chance: 0.1, when: function (e) { return e.isFire; }});
// reduce("calcic_armor", "hurt", 0.1, {when: function (e) { return e.crit; }}); // 只挡暴击

// 高钙：完整写法（条件 / 多情况 / 概率都写在函数里）
// on("damageTaken", {trait: "calcic_armor", phase: "hurt", priority: "normal"}, function (e) {
//     var d = e.damage * Math.pow(0.8, e.level);
//     if (e.isProjectile || e.isAbsolute) {
//         d = e.damage * Math.pow(0.9, e.level);
//     }
//     if (e.attackerIsUndead || e.attackerIsBoss) {
//         d *= 0.8;
//     }
//     if (e.attackerHasEffect("fire_resistance")) {
//         d *= 0.95;
//     }
//     if (e.roll > 0.5) {
//         d *= 0.9;
//     }
//     return d;
// });

// ---------------- 造成伤害 ----------------
// amplify("multistrike", "final", 0.1, {priority: "lowest"});           // 最终伤害每级 +10%
// amplify("multistrike", "raw", 0.1);                                  // 原始伤害乘区（玩家打怪也能用）
// amplify("multistrike", "armor", 0.1, {order: 10});                   // 护甲后、保护前的攻击侧乘区
// amplify("weaponmaster", "hurt", 0.2, {when: function (e) { return e.victimIsBoss; }});
// amplify("weaponmaster", "hurt", 5, {flat: true, when: function (e) { return e.crit; }}); // 暴击额外 +5

// ---------------- 面板伤害（面板后、暴击前） ----------------
// panel("weaponmaster", 0.15, {when: function (e) { return e.victimType === "mob"; }});

// ---------------- 独立附加伤害 ----------------
// extra("weaponmaster", 2, {trigger: "hit", type: ["armor_pierce"]});    // 只穿甲，盾/抗性照常
// extra("weaponmaster", 2, {trigger: "hit", type: ["fire", "magic"]});   // 打中追加 2×等级 火+魔法
// extra("weaponmaster", 3, {trigger: "hit", phase: "hurt"});             // 护甲/保护之前抢先结算
// extra("weaponmaster", 2, {trigger: "hit", type: "bypass"});           // 直接写血，跳过所有事件/护甲；经验/掉落/图腾照常
// extra("weaponmaster", 2, {trigger: "hit", type: "silent"});           // 跳过三个伤害事件，动画/无敌帧/护甲照常
// extra("weaponmaster", 2, {trigger: "hit", type: ["only_up","magic"]});// 事件只能加伤，不能减伤/取消
// extra("weaponmaster", 3, {trigger: "hit", inherit: true, type: ["-fire"]}); // 继承原伤害，只去掉火焰标记
// extra("weaponmaster", 2, {trigger: "hit", inherit: true, type: ["magic","indirect"]}); // 间接魔法（来源本身是弹射物时）
// extra("calcic_armor", 1.5, {trigger: "taken", mode: "true", type: "magic", tags: ["spike"]});
// extra("weaponmaster", function (e) { return e.damage * 0.2; }, {trigger: "hit", invuln: true});
// extra("weaponmaster", 3, {trigger: "hit", mode: "set"});               // mode:set 时返回值 = 目标新血量
// on("extraDamage", {trait: "calcic_armor", trigger: "taken", mode: "true"}, function (e) {
//     return e.attackerMaxHealth * 0.1;   // 按攻击者最大生命反伤
// });

// ---------------- 攻击伤害类型 / 标签 ----------------
// attackType("fiery", ["fire"], {tags: ["burn"]});                      // 主攻击改成火焰伤害
// attackType("weaponmaster", ["magic", "absolute"]);                   // 可叠加多个标记（absolute = 真伤：穿甲/盾/抗性/附魔）
// attackType("weaponmaster", ["fire"], {overwrite: true});             // 覆盖写法：清掉前面累积的标记
// attackType("weaponmaster", ["armor_pierce"]);                        // 只穿甲，盾牌仍可格挡
// attackType("weaponmaster", ["shield_pierce"]);                       // 只穿盾，护甲照减
// attackType("weaponmaster", ["enchant_bypass"]);                     // 只跳抗性/保护附魔，不穿甲/盾
// attackType("weaponmaster", ["creative"]);                           // 创造模式也吃伤害（图腾无效）
// attackType("weaponmaster", ["bypass"]);                              // 主攻击直接写血，跳过事件/护甲；经验/掉落/图腾照常
// attackType("weaponmaster", ["silent"]);                              // 主攻击跳过三个伤害事件，动画/无敌帧/护甲照常
// attackType("weaponmaster", ["only_up"]);                             // 事件只能加伤，不能减伤/取消（护甲照常）
// attackType("weaponmaster", ["only_up", "no_death_cancel"]);          // 再加：死亡事件不可取消
// attackType("weaponmaster", ["-fire", "magic"], {inherit: true});     // 继承原类型，去掉 fire 再加 magic
// on("attackType", {trait: "weaponmaster"}, function (e) {
//     return e.crit ? "magic" : "fire";
// });

// ---------------- 给物品 ----------------
// giveItem("calcic_armor", "kill", "minecraft:diamond", {chance: 0.1});
// giveItem("weaponmaster", "hit", ["ore:ingotIron", "minecraft:apple:3"]);
// giveItem("demigod_armor", "tick", "minecraft:gold_nugget", {interval: 200, count: 2});
// giveItem("calcic_armor", "kill", [
//     "minecraft:diamond:2",
//     {item: "minecraft:potion:{Potion:\"minecraft:healing\"}", weight: 2}
// ]);
// on("giveItem", {trait: "counter_armor", trigger: "hit", items: ["minecraft:apple"]},
//     function (e) { return e.level; });   // 返回数量
// 自己算掉落（多件、多次 roll、全表掉落）：在函数里用 e.give 直接给，最后 return null，
// 避免内置的随机选一项再给一次。
// on("giveItem", {trait: "shiba_peeloff", trigger: "kill", items: ["minecraft:stone"],
//                 source: "any", when: function (e) { return e.victimId === "srparasites:rupter"; }},
//     function (e) {
//         var n = 1 + Math.floor(e.random() * 5);
//         e.give("contenttweaker:sentient_circuit", n);
//         return null;
//     });

// ---------------- 通用 Forge 事件 ----------------
// onForge("LivingHurtEvent", {trait: "weaponmaster", priority: "low"}, function (e) {
//     if (e.damage > 20) e.damage = 20;                 // 伤害/治疗类事件可读写 e.damage
// });
// onForge("BlockEvent$BreakEvent", {trait: "calcic_armor"}, function (e) {
//     e.cancel();                                       // 取消事件
// });
// onForge("PlayerTickEvent", {side: "server", when: function (e) {
//     return e.tickPhase === "END";
// }}, function (e) {
//     // trait 省略 = 全局钩子；高频事件别写重逻辑
// });

// ---------------- 跨 tick 计数器 / 延迟生效 ----------------
// 计数器按「玩家 + 当前词条」隔离，跨 tick 保留；退出登录/重启服务器归零。
// victimCounter 按当前被打者自动分桶，敌人死亡或 10 分钟没写入会自动清理。
// on("potionAdd", {trait: "demigod_armor", target: "self", potion: "minecraft:speed",
//                  trigger: "tick", interval: 20}, function (e) {
//     if (e.counter("delay", 1) < 5) return null;     // 每秒 +1，满 5 秒才生效
//     e.counterSet("delay", 0);                       // 清零 → 之后每 5 秒触发一次
//     return [100, 0];
// });
// on("extraDamage", {trait: "weaponmaster", trigger: "hit", type: "absolute"}, function (e) {
//     if (e.counter("combo", 1) < 3) return 0;        // 连续命中 3 次
//     e.counterReset("combo");
//     return 4;                                       // 追加 4 点真伤
// });
// on("extraDamage", {trait: "weaponmaster", trigger: "hit"}, function (e) {
//     if (e.time() - e.counter("last") < 60) return 0; // 3 秒冷却（用世界时间做绝对时间戳）
//     e.counterSet("last", e.time());
//     return 6;
// });
// on("damageDealt", {trait: "weaponmaster", phase: "final"}, function (e) {
//     if (e.victimUid === "") return e.damage;
//     if (e.victimCounter("combo") < 3) {             // 按单个敌人计数（死亡/过期自动清）
//         e.victimCounter("combo", 1);
//         return e.damage;
//     }
//     e.victimCounterReset("combo");
//     return e.damage * 2;                            // 连续命中 3 次后下一次伤害 ×2
// });
// on("damageTaken", {trait: "shiba_ss", phase: "final"}, function (e) {
//     if (e.attackerUid === "") return e.damage;
//     var hits = e.attackerCounter("hits", 1);        // 按攻击者计数（死亡/过期自动清）
//     return hits >= 2 ? e.damage * 0.95 : e.damage;
// });

// ---------------- 面板属性 ----------------
// stat("weaponmaster", "attack", 2);                                    // 面板攻击 +2/级（读时注入）
// stat("weaponmaster", "attack", 2, {source: "hands"});                 // 主副手等级相加（默认 hand 取较高）
// stat("counter", "durability", 0.2, {apply: "nbt", mode: "mul"});       // 耐久上限 ×(1+0.2×等级)，真改 NBT
// stat("piercingprotection_armor", "defense", 1);                       // 护甲值 +1/级
// stat("weaponmaster", "drawSpeed", 0.1);                               // 拉弓速度 +0.1/级
// stat("weaponmaster", "range", 0.1);                                   // 射程
// stat("weaponmaster", "bonusDamage", 2);                               // 弹射物附加伤害

// ---------------- 伤害衰减阈值 ----------------
// cutoff("weaponmaster", 10);                                          // 阈值 +10/级（默认 15）

// ---------------- 玩家属性修饰符 ----------------
// attr("multilayerarmor_armor", "generic.knockbackResistance", 0.02);   // 每件护甲按自身等级给
// attr("demigod_armor", "generic.maxHealth", 2, {operation: 0, perPiece: false});
// attr("counter", "generic.attackSpeed", 0.05, {operation: 1});

// ---------------- 药水（支持全部已注册药水） ----------------
// potionAdd("sans_armor", "enemy", "minecraft:weakness", {duration: 100, amplifier: 0, chance: 0.3, priority: "low"});
// potionAdd("demigod_armor", "self", "minecraft:regeneration", {duration: 60, interval: 40});
// potionAdd("calcic_armor", "enemy", "minecraft:wither", {duration: 100, amplifier: 0,
//     durationPerLevel: 20, amplifierPerLevel: 1});
// potionRemove("sans_armor", "enemy", "minecraft:speed", {chance: 0.3, priority: "low"});
// potionAdd("healo", "self", "minecraft:strength", {trigger: "hit", duration: 200, overwrite: true,
//     amplifier: function (e) { return Math.min(4, e.counter("strLv", 1) - 1); }}); // 命中给自己叠力量，每次刷新时长

// ---------------- 改写身上已有的药水 ----------------
// potionClear("calcic_armor", "self", {filter: "harmful"});             // 清掉所有负面
// potionEdit("demigod_armor", "self", function (e) {                    // 增益时长 +100
//     return [e.potionDuration + 100 + 20 * e.level, e.potionAmplifier];
// }, {filter: "beneficial"});
// potionEdit("sans_armor", "self", function (e) {                       // 负面等级 -1、时长减半
//     return [e.potionDuration / 2, Math.max(0, e.potionAmplifier - 1)];
// }, {filter: ["harmful"]});
// potionEdit("trait", "self", function (e) {                            // 每秒速度降 1 级，I 级时驱散
//     if (e.potionAmplifier <= 0) return [0, 0];
//     return [e.potionDuration, e.potionAmplifier - 1];
// }, {filter: "speed", trigger: "tick", interval: 20});
// potionEdit("calcic_armor", "enemy", function (e) {                    // 命中时翻倍中毒/凋零
//     return [e.potionDuration * 2, e.potionAmplifier];
// }, {filter: ["minecraft:poison", "minecraft:wither"]});
