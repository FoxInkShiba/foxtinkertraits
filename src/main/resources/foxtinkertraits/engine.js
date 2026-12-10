// ============================================================
// 词条效果表引擎（内部文件，不要修改）
// 由 Java 在加载 effects.js 之前拼在最前面执行。
// 这里定义全部短写函数、注册表与分发入口。
// ============================================================
var __PRELUDE_LINES = __PRELUDE_LINES__;
var __effects = [];

function __line() {
  var st = "";
  try {
    throw new Error("line");
  } catch (err) {
    st = String(err.stack || "");
  }
  var re = /effects\.js:(\d+)/g;
  var m;
  var best = 0;
  while ((m = re.exec(st)) !== null) {
    var n = parseInt(m[1], 10);
    if (n > __PRELUDE_LINES && (best === 0 || n < best)) {
      best = n;
    }
  }
  return best > 0 ? best - __PRELUDE_LINES : 0;
}

function __add(spec, fn, when, chance) {
  spec.line = __line();
  __effects.push({s: spec, f: fn, w: when, c: chance});
}

function __count() {
  return __effects.length;
}

function __spec(i) {
  return JSON.stringify(__effects[i].s);
}

function __call(i, ctx) {
  var ef = __effects[i];
  if (ef.w != null && !ef.w(ctx)) {
    return null;
  }
  if (ef.c != null) {
    var c = (typeof ef.c === "function") ? ef.c(ctx) : ef.c;
    if (!(c > 0) || ctx.roll >= c) {
      return null;
    }
  }
  var r = ef.f(ctx);
  if (r === null || r === undefined) {
    return null;
  }
  if (typeof r === "number") {
    return String(r);
  }
  if (Object.prototype.toString.call(r) === "[object Array]") {
    var s = "";
    for (var k = 0; k < r.length; k++) {
      if (k > 0) {
        s += ";";
      }
      s += String(r[k]);
    }
    return s;
  }
  return String(r);
}

function __list(v) {
  if (v === undefined || v === null) {
    return [];
  }
  if (Object.prototype.toString.call(v) === "[object Array]") {
    return v;
  }
  return [v];
}

function __defSource(kind, opts) {
  opts = opts || {};
  // 短写和 on(...) 用同一套默认值：命中类效果默认读主手，其余读护甲
  if (kind === "extraDamage") {
    return String(opts.trigger === undefined ? "hit" : opts.trigger) === "taken" ? "armor" : "hand";
  }
  if (kind === "giveItem") {
    return String(opts.trigger === undefined ? "hit" : opts.trigger) === "hit" ? "hand" : "armor";
  }
  if (kind === "damageDealt" || kind === "panelDamage" || kind === "toolStat"
      || kind === "damageCutoff" || kind === "attackType") {
    return "hand";
  }
  return "armor";
}

function __baseSpec(kind, opts) {
  opts = opts || {};
  return {
    kind: kind,
    trait: String(opts.trait === undefined ? "" : opts.trait),
    source: String(opts.source === undefined ? __defSource(kind, opts) : opts.source),
    phase: String(opts.phase === undefined ? "" : opts.phase),
    priority: String(opts.priority === undefined ? "normal" : opts.priority),
    order: opts.order === undefined ? 0 : (opts.order | 0),
    stat: String(opts.stat === undefined ? "" : opts.stat),
    apply: String(opts.apply === undefined ? "inject" : opts.apply),
    attribute: String(opts.attribute === undefined ? "" : opts.attribute),
    operation: opts.operation === undefined ? 0 : (opts.operation | 0),
    perPiece: opts.perPiece === undefined ? true : !!opts.perPiece,
    target: String(opts.target === undefined ? "" : opts.target),
    trigger: String(opts.trigger === undefined ? "" : opts.trigger),
    potion: String(opts.potion === undefined ? "" : opts.potion),
    interval: opts.interval === undefined ? 40 : opts.interval,
    overwrite: !!opts.overwrite,
    levelMode: String(opts.levelMode === undefined ? "sum" : opts.levelMode),
    // ---- 附加伤害 / 攻击类型 / 给物品 ----
    mode: String(opts.mode === undefined ? "normal" : opts.mode),
    types: __list(opts.type),
    damageType: String(opts.damageType === undefined ? "" : opts.damageType),
    damageTags: __list(opts.tags),
    invuln: opts.invuln === undefined ? true : !!opts.invuln,
    inherit: !!opts.inherit,
    items: __list(opts.items),
    filter: opts.filter === undefined ? "all" : opts.filter,
    durationPerLevel: opts.durationPerLevel === undefined ? 0 : opts.durationPerLevel,
    amplifierPerLevel: opts.amplifierPerLevel === undefined ? 0 : opts.amplifierPerLevel,
    // ---- 通用 Forge 事件 ----
    event: String(opts.event === undefined ? "" : opts.event),
    side: String(opts.side === undefined ? "server" : opts.side)
  };
}

// -------------------- 通用入口 --------------------

function on(kind, opts, fn) {
  var spec = __baseSpec(kind, opts);
  __add(spec, fn, opts && opts.when, opts && opts.chance);
}

/**
 * 监听任意 Forge 事件。事件名写简单类名（LivingHurtEvent）或全名。
 * opts: trait（可省略，省略后不按词条等级过滤）、side（server/client/both，默认 server）、
 *       priority（highest~lowest，默认 normal）、when、chance、order。
 * 回调里：e.event 原始事件；e.cancel() / e.uncancel() / e.setResult("deny"/"allow"/"default")；
 *         伤害/治疗类事件可用 e.damage 读写数值。
 */
function onForge(eventName, opts, fn) {
  if (typeof opts === "function" && fn === undefined) {
    fn = opts;
    opts = {};
  }
  opts = opts || {};
  var spec = __baseSpec("forgeEvent", opts);
  if (opts.event === undefined) {
    spec.event = String(eventName === undefined ? "" : eventName);
  }
  __add(spec, fn, opts.when, opts.chance);
}

// -------------------- 短写 --------------------

function reduce(trait, phase, amount, opts) {
  opts = opts || {};
  var spec = __baseSpec("damageTaken", opts);
  spec.trait = trait;
  spec.phase = phase;
  var flat = !!opts.flat;
  var fn = flat
      ? function (e) { return e.damage - amount * e.level; }
      : function (e) { return e.damage * (1 - amount * e.level); };
  __add(spec, fn, opts.when, opts.chance);
}

function amplify(trait, phase, amount, opts) {
  opts = opts || {};
  var spec = __baseSpec("damageDealt", opts);
  spec.trait = trait;
  spec.phase = phase;
  var flat = !!opts.flat;
  var fn = flat
      ? function (e) { return e.damage + amount * e.level; }
      : function (e) { return e.damage * (1 + amount * e.level); };
  __add(spec, fn, opts.when, opts.chance);
}

function panel(trait, amount, opts) {
  opts = opts || {};
  var spec = __baseSpec("panelDamage", opts);
  spec.trait = trait;
  var flat = !!opts.flat;
  var fn = flat
      ? function (e) { return e.damage + amount * e.level; }
      : function (e) { return e.damage * (1 + amount * e.level); };
  __add(spec, fn, opts.when, opts.chance);
}

function stat(trait, statName, amount, opts) {
  opts = opts || {};
  var spec = __baseSpec("toolStat", opts);
  spec.trait = trait;
  spec.stat = statName;
  var mul = String(opts.mode === undefined ? "add" : opts.mode) === "mul";
  var fn = mul
      ? function (e) { return e.value * (1 + amount * e.level); }
      : function (e) { return e.value + amount * e.level; };
  __add(spec, fn, opts.when, opts.chance);
}

function cutoff(trait, amount, opts) {
  opts = opts || {};
  var spec = __baseSpec("damageCutoff", opts);
  spec.trait = trait;
  var fn = function (e) { return e.value + amount * e.level; };
  __add(spec, fn, opts.when, opts.chance);
}

function attr(trait, attributeName, amount, opts) {
  opts = opts || {};
  var spec = __baseSpec("attribute", opts);
  spec.trait = trait;
  spec.attribute = attributeName;
  var fn = function (e) { return amount * e.level; };
  __add(spec, fn, opts.when, opts.chance);
}

function __potionValue(v, e) {
  if (typeof v === "function") {
    return v(e);
  }
  return v === undefined || v === null ? 0 : v;
}

/**
 * 施加药水。
 * trigger: "tick"（按 interval 周期给自己，self 默认）、"hit"（自己命中别人时，enemy 默认）、
 *          "taken"（自己被打时）；写 tick 的 enemy 按 hit 处理并告警。
 *   - hit   + target:self  → 打中别人时给自己
 *   - hit   + target:enemy → 打中别人时给被打者上 debuff
 *   - taken + target:self  → 挨打时给自己上 buff（护甲词条常见）
 *   - taken + target:enemy → 挨打时给攻击者上 debuff（攻击者是怪物也生效，不需要攻击者是玩家）
 * overwrite: true 时先移除再挂，每次命中都刷新时长（返回什么等级就是什么等级）。
 */
function potionAdd(trait, target, potionId, opts) {
  opts = opts || {};
  var spec = __baseSpec("potionAdd", opts);
  spec.trait = trait;
  spec.target = target;
  spec.potion = potionId;
  spec.trigger = String(opts.trigger === undefined ? (target === "self" ? "tick" : "hit") : opts.trigger);
  var perLvDuration = opts.durationPerLevel === undefined ? 0 : opts.durationPerLevel;
  var perLvAmp = opts.amplifierPerLevel === undefined ? 0 : opts.amplifierPerLevel;
  var fn = function (e) {
    return [__potionValue(opts.duration, e) + perLvDuration * e.level,
            __potionValue(opts.amplifier, e) + perLvAmp * e.level];
  };
  __add(spec, fn, opts.when, opts.chance);
}

function potionRemove(trait, target, potionId, opts) {
  opts = opts || {};
  var spec = __baseSpec("potionRemove", opts);
  spec.trait = trait;
  spec.target = target;
  spec.potion = potionId;
  spec.trigger = String(opts.trigger === undefined ? (target === "self" ? "tick" : "hit") : opts.trigger);
  var fn = function (e) { return [1]; };
  __add(spec, fn, opts.when, opts.chance);
}

/**
 * 直接改写目标身上已有的药水（时长/等级/移除）。
 * filter: "all" | "harmful" | "beneficial" | "neutral" | 药水 id，或它们的数组。
 * fn(e) 对每个命中的药水返回 [新时长, 新等级]；时长 <= 0 表示移除（返回空则不改）。
 * 加等级写 e.potionAmplifier + 1（可 Math.min 封顶）；改时长写 e.potionDuration ± N（tick）。
 * 等级是 0 基（0=I）；只降 1 级写 e.potionAmplifier - 1，并在 <= 0 时返回 [0,0] 驱散。
 * trigger:"tick" 的周期取 opts.interval（tick，默认 40；20 = 每秒）。
 * e 上额外可用：e.potionId e.potionDuration e.potionAmplifier e.potionHarmful e.potionBeneficial
 */
function potionEdit(trait, target, fn, opts) {
  opts = opts || {};
  if (typeof fn !== "function") {
    opts = fn || {};
    fn = null;
  }
  var spec = __baseSpec("potionEdit", opts);
  spec.trait = trait;
  spec.target = target;
  spec.trigger = String(opts.trigger === undefined ? (target === "self" ? "tick" : "hit") : opts.trigger);
  var body = fn || function (e) { return [e.potionDuration, e.potionAmplifier]; };
  __add(spec, body, opts.when, opts.chance);
}

/** 移除匹配的药水（potionEdit 的简写：时长返回 0）。 */
function potionClear(trait, target, opts) {
  opts = opts || {};
  var spec = __baseSpec("potionEdit", opts);
  spec.trait = trait;
  spec.target = target;
  spec.trigger = String(opts.trigger === undefined ? (target === "self" ? "tick" : "hit") : opts.trigger);
  var fn = function (e) { return [0, 0]; };
  __add(spec, fn, opts.when, opts.chance);
}

// -------------------- 跨 tick 计数器 --------------------
/**
 * 计数器方法挂在 e 上，按「玩家 + 当前词条」隔离，跨 tick 保留：
 *   e.counter("key")        读当前值（没有则 0）
 *   e.counter("key", 1)     加 1 并返回新值（delta 可为负）
 *   e.counterSet("key", 0)  直接设为 0 并返回
 *   e.counterReset("key")   删除（之后读回 0）
 * 只在服务端内存里：退出登录/重启服务器会归零；死亡重生保留。
 * 同名 key 在不同词条之间互不影响；同一词条的不同效果共用同名 key。
 * e.time() 是服务端世界总时间（tick），可做冷却用的绝对时间戳。
 *
 * 延迟生效示例（等 5 秒再给速度，给完清零）：
 *   on("potionAdd", {trait: "t", target: "self", potion: "minecraft:speed",
 *                    trigger: "tick", interval: 20}, function (e) {
 *       var n = e.counter("delay", 1);
 *       if (n < 5) return null;
 *       e.counterSet("delay", 0);
 *       return [100, 0];
 *   });
 * 注意：count*n 的触发频率由 interval 决定（interval:20 = 每秒 +1）。
 *
 * 需要在退出登录/重启后仍然保留的数据用持久化存储（写进存档，跨存档维度共享）：
 *   e.pcounter("k") / e.pcounter("k", 1) / e.pcounterSet / e.pcounterReset   玩家+词条 持久计数器
 *   e.pstore("k") / e.pstore("k", value) / e.pstoreReset                    玩家+词条 持久文本
 *   e.wstore("k") / e.wstore("k", value) / e.wstoreReset                    世界级 持久文本
 * 读文本是字符串（数字运算写 Number(...)）；服务端才有数据，toolStat 等客户端回调里恒为 0/空串。
 */

// -------------------- 附加伤害 / 攻击类型 / 给物品 --------------------
/**
 * 独立附加伤害（尖刺/粉碎那类）。
 * opts:
 *   trigger: "hit"（打中别人，默认）| "taken"（被打时反击）
 *   mode: "normal"（走完整攻击流程，默认）| "true"（直接扣血，无视护甲）| "set"（直接把目标血量设成返回值）
 *   type: "fire" / ["fire","magic"] / ["absolute"]（真伤）/ ["armor_pierce"] / ["shield_pierce"] / ["unblockable"] / ["indirect"]
 *   tags: ["custom"]（任意标签，脚本里用 e.hasDamageTag("custom") 判断）
 *   damageType: 死亡信息用的伤害 id（留空自动 player/mob）
 *   invuln: true（默认，造成伤害后再清一次无敌帧）| false
 * amount 按 e.level 相乘，也可以用函数自己算。
 */
function extra(trait, amount, opts) {
  opts = opts || {};
  var spec = __baseSpec("extraDamage", opts);
  spec.trait = trait;
  spec.trigger = String(opts.trigger === undefined ? "hit" : opts.trigger);
  if (opts.source === undefined) {
    spec.source = spec.trigger === "taken" ? "armor" : "hand";
  }
  var fn = (typeof amount === "function")
      ? function (e) { return amount(e); }
      : function (e) { return amount * e.level; };
  __add(spec, fn, opts.when, opts.chance);
}

/**
 * 修改本次主攻击的伤害类型/标签（只影响主攻击，不影响附加伤害）。
 * 支持匠魂近战、匠魂远程（箭矢/手里剑/回旋镖）和匠魂进化法杖。
 * types 可以是字符串/数组，也可以是函数 e -> "fire" 或 ["fire","magic"]。
 */
function attackType(trait, types, opts) {
  opts = opts || {};
  var spec = __baseSpec("attackType", opts);
  spec.trait = trait;
  spec.types = __list(opts.type === undefined ? types : opts.type);
  var fn = (typeof types === "function")
      ? function (e) { return types(e); }
      : function (e) { return ""; };
  __add(spec, fn, opts.when, opts.chance);
}

/**
 * 给玩家物品。items 支持：
 *   "minecraft:apple"
 *   "minecraft:apple:3"                （3 个）
 *   "minecraft:wool:14:2"              （meta 14，2 个）
 *   "minecraft:potion:{Potion:\"minecraft:healing\"}"   （SNBT）
 *   "ore:ingotIron"                    （矿辞随机）
 *   ["modid:a", {item:"modid:b", weight:3}]            （数组/权重随机）
 * trigger: hit | taken | kill | tick | block
 */
function giveItem(trait, trigger, items, opts) {
  opts = opts || {};
  var spec = __baseSpec("giveItem", opts);
  spec.trait = trait;
  spec.trigger = String(opts.trigger === undefined ? trigger : opts.trigger);
  spec.items = __list(opts.items === undefined ? items : opts.items);
  if (opts.source === undefined) {
    spec.source = spec.trigger === "hit" ? "hand" : "armor";
  }
  var cnt = opts.count;
  var fn = function (e) {
    if (typeof cnt === "function") {
      return cnt(e);
    }
    return cnt === undefined ? 0 : cnt;
  };
  __add(spec, fn, opts.when, opts.chance);
}
