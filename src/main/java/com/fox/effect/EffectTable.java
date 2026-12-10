package com.fox.effect;

import com.fox.formula.FormulaContext;
import com.fox.formula.Vars;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import slimeknights.tconstruct.library.tools.ToolCore;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

import javax.script.Invocable;
import javax.script.ScriptContext;
import javax.script.ScriptEngine;
import javax.script.SimpleScriptContext;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 效果表：运行时读取 config/foxtinkertraits/effects.js（Nashorn 脚本），
 * 把「注册 → 分派」做成一整套，不需要打包模组。
 *
 * <p>脚本只负责声明；具体的数学/条件/概率全部在脚本里由引擎预置函数处理。
 * 这里只负责：读文件、执行脚本、按「类型 / 乘区 / 优先级 / order」分组、触发时调用。
 */
public final class EffectTable {

    private static final Logger LOG = LogManager.getLogger("FoxTinkerTraits/Effects");
    private static final Random RANDOM = new Random();

    /** 配置目录：config/foxtinkertraits/。 */
    private static File dir;
    private static File scriptFile;

    /** 服务端引擎（伤害/生命/药水/事件等全部服务端逻辑）。 */
    private static volatile ScriptEngine engine;
    private static volatile Invocable invocable;
    /** 客户端引擎：只给 toolStat 面板注入用，独立实例 + 独立锁，避免客户端读面板阻塞服务端战斗。 */
    private static volatile ScriptEngine clientEngine;
    private static volatile Invocable clientInvocable;
    private static volatile boolean loaded;

    /** 调试：只把这个词条的每次触发打到日志（空 = 关闭，"*" = 全部）。 */
    private static volatile String traceTrait = "";

    private static final ThreadLocal<EffectContext> TL = ThreadLocal.withInitial(EffectContext::new);

    /** 服务端攻击上下文：health 阶段靠它拿回「这次伤害是谁打的」（attackEntityFrom → setHealth 同线程）。 */
    private static final ThreadLocal<java.util.ArrayDeque<DamageContext>> DAMAGE_CONTEXT =
            ThreadLocal.withInitial(java.util.ArrayDeque::new);

    private static final class DamageContext {
        final EntityLivingBase victim;
        final DamageSource source;

        DamageContext(EntityLivingBase victim, DamageSource source) {
            this.victim = victim;
            this.source = source;
        }
    }

    // ------------------------------------------------------------------
    // 枚举
    // ------------------------------------------------------------------

    public enum Kind {
        DAMAGE_TAKEN, DAMAGE_DEALT, PANEL_DAMAGE, TOOL_STAT, DAMAGE_CUTOFF,
        ATTRIBUTE, POTION_ADD, POTION_REMOVE,
        /** 直接改写目标身上已有的药水（时长/等级/移除）。 */
        POTION_EDIT,
        /** 独立附加伤害（尖刺/粉碎那类）。 */
        EXTRA_DAMAGE,
        /** 修改本次攻击的伤害类型/标签。 */
        ATTACK_TYPE,
        /** 给玩家物品（支持矿辞、数组随机、SNBT）。 */
        GIVE_ITEM,
        /** 通用 Forge 事件监听。 */
        FORGE_EVENT
    }

    public enum Phase {
        RAW, HURT, ARMOR, FINAL, HEALTH;

        static Phase parse(String s) {
            if (s == null) {
                return null;
            }
            switch (s.toLowerCase(Locale.ROOT)) {
                case "raw": return RAW;
                case "hurt": return HURT;
                case "armor": return ARMOR;
                case "final": return FINAL;
                case "health": return HEALTH;
                default: return null;
            }
        }
    }

    /** 一条效果（脚本里的一次注册）。 */
    static final class Effect {
        int index;
        Kind kind;
        String trait = "";
        String source = "";
        Phase phase;
        EventPriority priority = EventPriority.NORMAL;
        long order;
        String stat = "";
        String apply = "inject";
        String attribute = "";
        int operation;
        boolean perPiece = true;
        String target = "";
        String trigger = "";
        String potion = "";
        long interval = 40L;
        boolean overwrite;
        /** sum=等级合计（默认）/ max=单件最高 / count=强化次数合计 */
        String levelMode = "sum";
        /** extraDamage 用：normal=走攻击流程 / true=直接扣血 / set=直接设血。 */
        String mode = "normal";
        /** 伤害标志位/自定义标签（fire/magic/projectile/explosion/absolute/unblockable）。 */
        String[] types = new String[0];
        /** 伤害类型的 id（死亡信息用，留空则用 player/mob）。 */
        String damageTypeName = "";
        /** 纯自定义标签。 */
        String[] damageTags = new String[0];
        /** 造成伤害后是否把无敌帧再清零（默认 true）。 */
        boolean invuln = true;
        /** 继承原伤害源的类型/标记（attackType / extraDamage 用）。 */
        boolean inheritSource;
        /** giveItem 的候选项。 */
        java.util.List<ItemSpec.Entry> items = Collections.emptyList();
        /** onForge：事件类名（简单名或全名）与逻辑端。 */
        String forgeEvent = "";
        String forgeSide = "server";
        /** 药水：每级额外时长 / 额外等级。 */
        long durationPerLevel;
        int amplifierPerLevel;
        /** potionEdit 的筛选：all / harmful / beneficial / neutral / 药水 id（可逗号分隔）。 */
        String potionFilter = "all";
        int line;

        String where() {
            return "effects.js:" + line + " (" + trait + ")";
        }
    }

    // ------------------------------------------------------------------
    // 分组
    // ------------------------------------------------------------------

    private static volatile Map<Phase, EnumMap<EventPriority, List<Effect>>> taken = emptyByPhase();
    private static volatile Map<Phase, EnumMap<EventPriority, List<Effect>>> dealt = emptyByPhase();
    private static volatile List<Effect> armorList = Collections.emptyList();
    private static volatile List<Effect> healthList = Collections.emptyList();
    private static volatile List<Effect> panelList = Collections.emptyList();
    private static volatile List<Effect> cutoffList = Collections.emptyList();
    private static volatile Map<String, List<Effect>> statInject = Collections.emptyMap();
    private static volatile List<Effect> statNbt = Collections.emptyList();
    private static volatile List<Effect> attributeList = Collections.emptyList();
    private static volatile Map<EventPriority, List<Effect>> potionHitAdd = emptyByPriority();
    private static volatile Map<EventPriority, List<Effect>> potionHitRemove = emptyByPriority();
    private static volatile List<Effect> potionSelfAdd = Collections.emptyList();
    private static volatile List<Effect> potionSelfRemove = Collections.emptyList();
    private static volatile List<Effect> potionSelfEdit = Collections.emptyList();
    private static volatile Map<EventPriority, List<Effect>> potionHitEdit = emptyByPriority();
    /** 受击时（自己被怪打）按被击者词条施加/驱散药水；target=self 给自己，enemy 给攻击者。 */
    private static volatile Map<EventPriority, List<Effect>> potionTakenAdd = emptyByPriority();
    private static volatile Map<EventPriority, List<Effect>> potionTakenRemove = emptyByPriority();
    private static volatile Map<EventPriority, List<Effect>> potionTakenEdit = emptyByPriority();
    private static volatile List<Effect> extraHit = Collections.emptyList();
    private static volatile List<Effect> extraTaken = Collections.emptyList();
    private static volatile List<Effect> attackTypeList = Collections.emptyList();
    private static volatile List<Effect> giveHit = Collections.emptyList();
    private static volatile List<Effect> giveTaken = Collections.emptyList();
    private static volatile List<Effect> giveKill = Collections.emptyList();
    private static volatile List<Effect> giveTick = Collections.emptyList();
    private static volatile List<Effect> giveBlock = Collections.emptyList();
    /** onForge：按优先级 + 事件名分组；server/client 各一份（side:both 两边都加）。 */
    private static volatile Map<EventPriority, Map<String, List<Effect>>> forgeServer = emptyForge();
    private static volatile Map<EventPriority, Map<String, List<Effect>>> forgeClient = emptyForge();
    private static volatile List<Effect> forgeAll = Collections.emptyList();

    /** 本次攻击是否为匠魂暴击（ToolHelper 计算后由合成词条传进来）。 */
    private static final ThreadLocal<Boolean> CRIT = new ThreadLocal<>();
    /** 本次攻击要替换的伤害类型（由 attackType 效果在面板阶段写入）。 */
    private static final ThreadLocal<PendingType> PENDING_TYPE = new ThreadLocal<>();
    /** 附加伤害递归深度：附加伤害自己再触发事件时不再连锁附加。 */
    private static final ThreadLocal<Integer> EXTRA_DEPTH = ThreadLocal.withInitial(() -> 0);
    /** 生命值写入阶段递归深度：脚本在 health 阶段里调 e.setHealth 时不再嵌套结算。 */
    private static final ThreadLocal<Integer> HEALTH_DEPTH = ThreadLocal.withInitial(() -> 0);

    private static final class PendingType {
        String name;
        String[] flags;
        String[] tags;
        boolean inherit;
    }

    private static Map<Phase, EnumMap<EventPriority, List<Effect>>> emptyByPhase() {
        Map<Phase, EnumMap<EventPriority, List<Effect>>> map = new EnumMap<>(Phase.class);
        for (Phase p : Phase.values()) {
            map.put(p, emptyByPriority());
        }
        return map;
    }

    private static EnumMap<EventPriority, List<Effect>> emptyByPriority() {
        EnumMap<EventPriority, List<Effect>> map = new EnumMap<>(EventPriority.class);
        for (EventPriority p : EventPriority.values()) {
            map.put(p, new ArrayList<Effect>());
        }
        return map;
    }

    private static Map<EventPriority, Map<String, List<Effect>>> emptyForge() {
        Map<EventPriority, Map<String, List<Effect>>> map = new EnumMap<>(EventPriority.class);
        for (EventPriority p : EventPriority.values()) {
            map.put(p, new LinkedHashMap<String, List<Effect>>());
        }
        return map;
    }

    // ------------------------------------------------------------------
    // 生命周期
    // ------------------------------------------------------------------

    private EffectTable() {
    }

    /** preInit 调用：确定路径并在缺文件时生成参考脚本。 */
    public static void init(File configDir) {
        dir = new File(configDir, "foxtinkertraits");
        if (!dir.exists() && !dir.mkdirs()) {
            LOG.warn("[效果表] 无法创建配置目录 {}", dir);
        }
        scriptFile = new File(dir, "effects.js");
        if (!scriptFile.exists()) {
            byte[] bytes = readResource("/foxtinkertraits/effects.js");
            if (bytes != null) {
                try {
                    Files.write(scriptFile.toPath(), bytes);
                    LOG.info("[效果表] 已生成参考脚本 {}", scriptFile);
                } catch (Throwable t) {
                    LOG.warn("[效果表] 生成参考脚本失败：{}", rootMessage(t));
                }
            }
        }
    }

    private static ScriptEngine engine() {
        return engine;
    }

    /** 重新读取并执行 effects.js；成功后原子替换整张表。 */
    public static synchronized boolean reload() {
        long start = System.currentTimeMillis();
        if (scriptFile == null) {
            LOG.warn("[效果表] 尚未初始化（缺少配置目录），跳过加载");
            return false;
        }
        String prelude = readText(readResource("/foxtinkertraits/engine.js"));
        String userText = readText(readFile(scriptFile));
        if (prelude == null || userText == null) {
            LOG.error("[效果表] 读取脚本失败：{}", scriptFile);
            return false;
        }
        // 去掉尾部换行后再拼接：用户脚本第 1 行 = prelude 行数 + 1，
        // __line() 里用「绝对行号 - prelude 行数」就能得到用户文件行号。
        while (prelude.endsWith("\n") || prelude.endsWith("\r")) {
            prelude = prelude.substring(0, prelude.length() - 1);
        }
        final int preludeLines = countLines(prelude) + 1;
        prelude = prelude.replace("__PRELUDE_LINES__", Integer.toString(preludeLines));

        ScriptEngine eng = createEngine();
        if (eng == null) {
            LOG.error("[效果表] 当前环境没有 Nashorn，效果表不可用（需要 Java 8 运行环境）");
            return false;
        }
        // 客户端物理端额外建一个引擎专门跑面板（toolStat）注入，
        // 避免客户端线程读面板时和服务端战斗抢同一把脚本锁。
        ScriptEngine clientEng = null;
        try {
            Side physicalSide = FMLCommonHandler.instance().getSide();
            if (physicalSide != null && physicalSide.isClient()) {
                clientEng = createEngine();
            }
        } catch (Throwable ignored) {
            // 离线/未初始化环境没有 FML side：只用服务端引擎
        }

        List<Effect> effects = new ArrayList<>();
        try {
            // 必须用引擎自己的 ScriptContext 求值：否则函数会定义在临时上下文里，
            // 后面 Invocable.invokeFunction("__count"/"__spec"/"__call") 找不到。
            ScriptContext sc = eng.getContext();
            sc.setAttribute(ScriptEngine.FILENAME, "effects.js", ScriptContext.ENGINE_SCOPE);
            eng.eval(prelude + "\n" + userText, sc);
            if (clientEng != null) {
                ScriptContext csc = clientEng.getContext();
                csc.setAttribute(ScriptEngine.FILENAME, "effects.js", ScriptContext.ENGINE_SCOPE);
                clientEng.eval(prelude + "\n" + userText, csc);
            }
            Invocable inv = (Invocable) eng;
            int count = ((Number) inv.invokeFunction("__count")).intValue();
            for (int i = 0; i < count; i++) {
                Object raw = inv.invokeFunction("__spec", i);
                String json = raw == null ? null : raw.toString();
                if (json == null || json.isEmpty()) {
                    throw new IllegalArgumentException("第 " + (i + 1) + " 条注册没有说明");
                }
                JsonObject obj = new JsonParser().parse(json).getAsJsonObject();
                Effect e = new Effect();
                e.index = i;
                e.line = obj.has("line") ? obj.get("line").getAsInt() : 0;
                e.kind = parseKind(str(obj, "kind"));
                e.trait = str(obj, "trait");
                e.source = defaultSource(str(obj, "source"), e.kind);
                e.phase = Phase.parse(str(obj, "phase"));
                e.priority = parsePriority(str(obj, "priority"));
                e.order = obj.has("order") ? obj.get("order").getAsLong() : 0L;
                e.stat = str(obj, "stat");
                e.apply = str(obj, "apply").isEmpty() ? "inject" : str(obj, "apply");
                e.attribute = str(obj, "attribute");
                e.operation = obj.has("operation") ? obj.get("operation").getAsInt() : 0;
                e.perPiece = !obj.has("perPiece") || obj.get("perPiece").getAsBoolean();
                e.target = str(obj, "target");
                e.trigger = str(obj, "trigger");
                e.potion = str(obj, "potion");
                e.interval = obj.has("interval") ? obj.get("interval").getAsLong() : 40L;
                e.overwrite = obj.has("overwrite") && obj.get("overwrite").getAsBoolean();
                e.levelMode = obj.has("levelMode") && !str(obj, "levelMode").isEmpty()
                        ? str(obj, "levelMode") : "sum";
                e.mode = obj.has("mode") && !str(obj, "mode").isEmpty() ? str(obj, "mode") : "normal";
                e.types = splitTokens(strArray(obj, "types"));
                e.damageTypeName = str(obj, "damageType");
                e.damageTags = splitTokens(strArray(obj, "damageTags"));
                e.invuln = !obj.has("invuln") || obj.get("invuln").getAsBoolean();
                e.inheritSource = obj.has("inherit") && obj.get("inherit").getAsBoolean();
                e.items = ItemSpec.parseList(array(obj, "items"));
                e.durationPerLevel = obj.has("durationPerLevel") ? obj.get("durationPerLevel").getAsLong() : 0L;
                e.amplifierPerLevel = obj.has("amplifierPerLevel") ? obj.get("amplifierPerLevel").getAsInt() : 0;
                e.potionFilter = obj.has("filter") ? joinFilter(obj.get("filter")) : "all";
                e.forgeEvent = str(obj, "event");
                e.forgeSide = str(obj, "side").isEmpty() ? "server" : str(obj, "side");
                validate(e);
                effects.add(e);
            }
        } catch (Throwable t) {
            LOG.error("[效果表] 加载失败（保留上一次成功的表，没有启用任何新效果）：{}", rootMessage(t));
            int userLine = -1;
            if (t instanceof javax.script.ScriptException) {
                userLine = ((javax.script.ScriptException) t).getLineNumber() - preludeLines;
            }
            if (userLine <= 0) {
                for (StackTraceElement el : t.getStackTrace()) {
                    if ("effects.js".equals(el.getFileName())) {
                        userLine = el.getLineNumber() - preludeLines;
                        break;
                    }
                }
            }
            LOG.error("[效果表] 出错位置：effects.js:{}（用户脚本行号）", Math.max(userLine, 0));
            return false;
        }

        build(eng, clientEng, effects);
        loaded = true;
        LOG.info("[效果表] 重载完成：{} 条效果，耗时 {} ms", effects.size(), System.currentTimeMillis() - start);
        reloadOnlinePlayers();
        return true;
    }

    public static boolean isLoaded() {
        return loaded;
    }

    public static int count() {
        int n = 0;
        for (Map.Entry<Phase, EnumMap<EventPriority, List<Effect>>> e : taken.entrySet()) {
            for (List<Effect> l : e.getValue().values()) {
                n += l.size();
            }
        }
        for (Map.Entry<Phase, EnumMap<EventPriority, List<Effect>>> e : dealt.entrySet()) {
            for (List<Effect> l : e.getValue().values()) {
                n += l.size();
            }
        }
        n += armorList.size() + healthList.size() + panelList.size() + cutoffList.size()
                + statNbt.size() + attributeList.size() + potionSelfAdd.size() + potionSelfRemove.size()
                + extraHit.size() + extraTaken.size() + attackTypeList.size()
                + giveHit.size() + giveTaken.size() + giveKill.size() + giveTick.size() + giveBlock.size()
                + potionSelfEdit.size() + forgeAll.size();
        for (List<Effect> l : statInject.values()) {
            n += l.size();
        }
        for (List<Effect> l : potionHitAdd.values()) {
            n += l.size();
        }
        for (List<Effect> l : potionHitRemove.values()) {
            n += l.size();
        }
        for (List<Effect> l : potionHitEdit.values()) {
            n += l.size();
        }
        for (List<Effect> l : potionTakenAdd.values()) {
            n += l.size();
        }
        for (List<Effect> l : potionTakenRemove.values()) {
            n += l.size();
        }
        for (List<Effect> l : potionTakenEdit.values()) {
            n += l.size();
        }
        return n;
    }

    // ------------------------------------------------------------------
    // 校验 / 分组
    // ------------------------------------------------------------------

    private static Kind parseKind(String kind) {
        switch (kind) {
            case "damageTaken": return Kind.DAMAGE_TAKEN;
            case "damageDealt": return Kind.DAMAGE_DEALT;
            case "panelDamage": return Kind.PANEL_DAMAGE;
            case "toolStat": return Kind.TOOL_STAT;
            case "damageCutoff": return Kind.DAMAGE_CUTOFF;
            case "attribute": return Kind.ATTRIBUTE;
            case "potionAdd": return Kind.POTION_ADD;
            case "potionRemove": return Kind.POTION_REMOVE;
            case "potionEdit": return Kind.POTION_EDIT;
            case "extraDamage": return Kind.EXTRA_DAMAGE;
            case "attackType": return Kind.ATTACK_TYPE;
            case "giveItem": return Kind.GIVE_ITEM;
            case "forgeEvent": return Kind.FORGE_EVENT;
            default: throw new IllegalArgumentException("未知 type：" + kind);
        }
    }

    private static EventPriority parsePriority(String s) {
        if (s == null || s.isEmpty()) {
            return EventPriority.NORMAL;
        }
        switch (s.toLowerCase(Locale.ROOT)) {
            case "highest": return EventPriority.HIGHEST;
            case "high": return EventPriority.HIGH;
            case "normal": return EventPriority.NORMAL;
            case "low": return EventPriority.LOW;
            case "lowest": return EventPriority.LOWEST;
            default: throw new IllegalArgumentException("未知 priority：" + s);
        }
    }

    private static String defaultSource(String source, Kind kind) {
        if (source != null && !source.isEmpty()) {
            return source;
        }
        switch (kind) {
            case DAMAGE_DEALT:
            case PANEL_DAMAGE:
            case TOOL_STAT:
            case DAMAGE_CUTOFF:
                return "hand";
            default:
                return "armor";
        }
    }

    private static void validate(Effect e) throws IllegalArgumentException {
        if ((e.trait == null || e.trait.isEmpty()) && e.kind != Kind.FORGE_EVENT) {
            throw new IllegalArgumentException("缺少 trait（effects.js:" + e.line + "）");
        }
        if (!e.source.equals("armor") && !e.source.equals("hand") && !e.source.equals("mainhand")
                && !e.source.equals("offhand") && !e.source.equals("any")
                && !e.source.equals("hands") && !e.source.equals("all")) {
            throw new IllegalArgumentException("未知 source：" + e.source + "（effects.js:" + e.line + "）");
        }
        if (!e.levelMode.equals("sum") && !e.levelMode.equals("max") && !e.levelMode.equals("count")) {
            throw new IllegalArgumentException("levelMode 只能是 sum/max/count（effects.js:" + e.line + "）");
        }
        switch (e.kind) {
            case DAMAGE_TAKEN:
                if (e.phase == null) {
                    throw new IllegalArgumentException("damageTaken 缺少 phase（effects.js:" + e.line + "）");
                }
                break;
            case DAMAGE_DEALT:
                if (e.phase == null || e.phase == Phase.HEALTH) {
                    throw new IllegalArgumentException("damageDealt 的 phase 只能是 raw/hurt/armor/final（effects.js:" + e.line + "）");
                }
                break;
            case TOOL_STAT:
                if (!isStat(e.stat)) {
                    throw new IllegalArgumentException("未知 stat：" + e.stat + "（effects.js:" + e.line + "）");
                }
                if (!e.apply.equals("inject") && !e.apply.equals("nbt")) {
                    throw new IllegalArgumentException("apply 只能是 inject/nbt（effects.js:" + e.line + "）");
                }
                break;
            case ATTRIBUTE:
                if (e.attribute == null || e.attribute.isEmpty()) {
                    throw new IllegalArgumentException("attribute 不能为空（effects.js:" + e.line + "）");
                }
                if (e.operation < 0 || e.operation > 2) {
                    throw new IllegalArgumentException("operation 只能是 0/1/2（effects.js:" + e.line + "）");
                }
                break;
            case POTION_ADD:
                if (!e.target.equals("self") && !e.target.equals("enemy")) {
                    throw new IllegalArgumentException("potionAdd 需要 target=self/enemy（effects.js:" + e.line + "）");
                }
                normalizePotionTrigger(e, "potionAdd");
                warnPotion(e.potion, e.line);
                break;
            case POTION_REMOVE:
                if (!e.target.equals("self") && !e.target.equals("enemy")) {
                    throw new IllegalArgumentException("potionRemove 需要 target=self/enemy（effects.js:" + e.line + "）");
                }
                normalizePotionTrigger(e, "potionRemove");
                warnPotion(e.potion, e.line);
                break;
            case POTION_EDIT:
                if (!e.target.equals("self") && !e.target.equals("enemy")) {
                    throw new IllegalArgumentException("potionEdit 需要 target=self/enemy（effects.js:" + e.line + "）");
                }
                normalizePotionTrigger(e, "potionEdit");
                break;
            case EXTRA_DAMAGE:
                if (!e.trigger.equals("hit") && !e.trigger.equals("taken")) {
                    throw new IllegalArgumentException("extraDamage 的 trigger 只能是 hit/taken（effects.js:" + e.line + "）");
                }
                if (!e.mode.equals("normal") && !e.mode.equals("true") && !e.mode.equals("set")) {
                    throw new IllegalArgumentException("extraDamage 的 mode 只能是 normal/true/set（effects.js:" + e.line + "）");
                }
                if (e.phase != null && e.phase != Phase.HURT && e.phase != Phase.FINAL) {
                    throw new IllegalArgumentException("extraDamage 的 phase 只能是 hurt/final（effects.js:" + e.line + "）");
                }
                break;
            case ATTACK_TYPE:
                break;
            case GIVE_ITEM:
                if (!e.trigger.equals("hit") && !e.trigger.equals("taken") && !e.trigger.equals("kill")
                        && !e.trigger.equals("tick") && !e.trigger.equals("block")) {
                    throw new IllegalArgumentException("giveItem 的 trigger 只能是 hit/taken/kill/tick/block（effects.js:" + e.line + "）");
                }
                if (e.items.isEmpty()) {
                    throw new IllegalArgumentException("giveItem 缺少 items（effects.js:" + e.line + "）");
                }
                break;
            case FORGE_EVENT:
                if (e.forgeEvent == null || e.forgeEvent.isEmpty()) {
                    throw new IllegalArgumentException("onForge 缺少事件名（effects.js:" + e.line + "）");
                }
                if (!e.forgeSide.equals("server") && !e.forgeSide.equals("client")
                        && !e.forgeSide.equals("both")) {
                    throw new IllegalArgumentException("onForge 的 side 只能是 server/client/both（effects.js:" + e.line + "）");
                }
                break;
            default:
                break;
        }
    }

    /**
     * 药水类效果的触发时机：
     * <ul>
     *   <li>{@code tick}：按 interval 周期触发（只有 self 支持；enemy 写 tick 按 hit 处理并告警）；</li>
     *   <li>{@code hit}：自己命中别人时（target=self 给自己，target=enemy 给被打者）；</li>
     *   <li>{@code taken}：自己被打时（target=self 给自己，target=enemy 给攻击者）。</li>
     * </ul>
     * self 默认 tick，enemy 默认 hit。
     */
    private static void normalizePotionTrigger(Effect e, String kind) {
        if (e.trigger.isEmpty()) {
            e.trigger = e.target.equals("self") ? "tick" : "hit";
        }
        if (e.target.equals("enemy") && e.trigger.equals("tick")) {
            LOG.warn("[效果表] effects.js:{} {} 的 enemy 目标不支持 tick，按 hit 处理", e.line, kind);
            e.trigger = "hit";
        }
        if (!e.trigger.equals("tick") && !e.trigger.equals("hit") && !e.trigger.equals("taken")) {
            throw new IllegalArgumentException(kind + " 的 trigger 只能是 tick/hit/taken（effects.js:" + e.line + "）");
        }
    }

    private static void warnPotion(String potion, int line) {
        if (potion == null || potion.isEmpty()) {
            LOG.warn("[效果表] effects.js:{} 药水 id 为空（该条会被跳过）", line);
            return;
        }
        if (EffectContext.potionOf(potion) == null) {
            LOG.warn("[效果表] effects.js:{} 找不到药水 {}（会在运行期重试；若是其它模组药水请确认命名空间）",
                    line, potion);
        }
    }

    private static boolean isStat(String stat) {
        return "attack".equals(stat) || "durability".equals(stat) || "miningSpeed".equals(stat)
                || "harvestLevel".equals(stat) || "attackSpeed".equals(stat)
                || "defense".equals(stat) || "toughness".equals(stat)
                // 弓/弹射物面板
                || "drawSpeed".equals(stat) || "range".equals(stat) || "bonusDamage".equals(stat);
    }

    private static void build(ScriptEngine eng, ScriptEngine clientEng, List<Effect> effects) {
        Map<Phase, EnumMap<EventPriority, List<Effect>>> newTaken = emptyByPhase();
        Map<Phase, EnumMap<EventPriority, List<Effect>>> newDealt = emptyByPhase();
        List<Effect> newArmor = new ArrayList<>();
        List<Effect> newHealth = new ArrayList<>();
        List<Effect> newPanel = new ArrayList<>();
        List<Effect> newCutoff = new ArrayList<>();
        Map<String, List<Effect>> newStatInject = new LinkedHashMap<>();
        List<Effect> newStatNbt = new ArrayList<>();
        List<Effect> newAttr = new ArrayList<>();
        Map<EventPriority, List<Effect>> newHitAdd = emptyByPriority();
        Map<EventPriority, List<Effect>> newHitRemove = emptyByPriority();
        List<Effect> newSelfAdd = new ArrayList<>();
        List<Effect> newSelfRemove = new ArrayList<>();
        List<Effect> newSelfEdit = new ArrayList<>();
        Map<EventPriority, List<Effect>> newHitEdit = emptyByPriority();
        Map<EventPriority, List<Effect>> newTakenAdd = emptyByPriority();
        Map<EventPriority, List<Effect>> newTakenRemove = emptyByPriority();
        Map<EventPriority, List<Effect>> newTakenEdit = emptyByPriority();
        List<Effect> newExtraHit = new ArrayList<>();
        List<Effect> newExtraTaken = new ArrayList<>();
        List<Effect> newAttackType = new ArrayList<>();
        List<Effect> newGiveHit = new ArrayList<>();
        List<Effect> newGiveTaken = new ArrayList<>();
        List<Effect> newGiveKill = new ArrayList<>();
        List<Effect> newGiveTick = new ArrayList<>();
        List<Effect> newGiveBlock = new ArrayList<>();
        Map<EventPriority, Map<String, List<Effect>>> newForgeServer = emptyForge();
        Map<EventPriority, Map<String, List<Effect>>> newForgeClient = emptyForge();
        List<Effect> newForgeAll = new ArrayList<>();

        for (Effect e : effects) {
            switch (e.kind) {
                case DAMAGE_TAKEN:
                    if (e.phase == Phase.ARMOR) {
                        newArmor.add(e);
                    } else if (e.phase == Phase.HEALTH) {
                        newHealth.add(e);
                    } else {
                        newTaken.get(e.phase).get(e.priority).add(e);
                    }
                    break;
                case DAMAGE_DEALT:
                    newDealt.get(e.phase).get(e.priority).add(e);
                    break;
                case PANEL_DAMAGE:
                    newPanel.add(e);
                    break;
                case TOOL_STAT:
                    if ("nbt".equals(e.apply)) {
                        newStatNbt.add(e);
                    } else {
                        List<Effect> list = newStatInject.get(e.stat);
                        if (list == null) {
                            list = new ArrayList<>();
                            newStatInject.put(e.stat, list);
                        }
                        list.add(e);
                    }
                    break;
                case DAMAGE_CUTOFF:
                    newCutoff.add(e);
                    break;
                case ATTRIBUTE:
                    newAttr.add(e);
                    break;
                case POTION_ADD:
                    if (e.trigger.equals("taken")) {
                        newTakenAdd.get(e.priority).add(e);
                    } else if (e.target.equals("self") && e.trigger.equals("tick")) {
                        newSelfAdd.add(e);
                    } else {
                        newHitAdd.get(e.priority).add(e);
                    }
                    break;
                case POTION_REMOVE:
                    if (e.trigger.equals("taken")) {
                        newTakenRemove.get(e.priority).add(e);
                    } else if (e.target.equals("self") && e.trigger.equals("tick")) {
                        newSelfRemove.add(e);
                    } else {
                        newHitRemove.get(e.priority).add(e);
                    }
                    break;
                case POTION_EDIT:
                    if (e.trigger.equals("taken")) {
                        newTakenEdit.get(e.priority).add(e);
                    } else if (e.target.equals("self") && e.trigger.equals("tick")) {
                        newSelfEdit.add(e);
                    } else {
                        newHitEdit.get(e.priority).add(e);
                    }
                    break;
                case EXTRA_DAMAGE:
                    if (e.trigger.equals("taken")) {
                        newExtraTaken.add(e);
                    } else {
                        newExtraHit.add(e);
                    }
                    break;
                case ATTACK_TYPE:
                    newAttackType.add(e);
                    break;
                case GIVE_ITEM:
                    switch (e.trigger) {
                        case "taken": newGiveTaken.add(e); break;
                        case "kill": newGiveKill.add(e); break;
                        case "tick": newGiveTick.add(e); break;
                        case "block": newGiveBlock.add(e); break;
                        default: newGiveHit.add(e); break;
                    }
                    break;
                case FORGE_EVENT:
                    newForgeAll.add(e);
                    if (!e.forgeSide.equals("client")) {
                        addForge(newForgeServer, e);
                    }
                    if (!e.forgeSide.equals("server")) {
                        addForge(newForgeClient, e);
                    }
                    break;
                default:
                    break;
            }
        }
        sortByOrder(newArmor);
        sortByOrder(newHealth);
        sortByOrder(newPanel);
        sortByOrder(newCutoff);
        sortByOrder(newExtraHit);
        sortByOrder(newExtraTaken);
        sortByOrder(newAttackType);
        sortByOrder(newGiveHit);
        sortByOrder(newGiveTaken);
        sortByOrder(newGiveKill);
        sortByOrder(newGiveTick);
        sortByOrder(newGiveBlock);
        sortByOrder(newStatNbt);
        sortByOrder(newAttr);
        sortByOrder(newSelfAdd);
        sortByOrder(newSelfRemove);
        sortByOrder(newSelfEdit);
        for (List<Effect> l : newStatInject.values()) {
            sortByOrder(l);
        }
        for (List<Effect> l : newHitAdd.values()) {
            sortByOrder(l);
        }
        for (List<Effect> l : newHitRemove.values()) {
            sortByOrder(l);
        }
        for (List<Effect> l : newHitEdit.values()) {
            sortByOrder(l);
        }
        for (List<Effect> l : newTakenAdd.values()) {
            sortByOrder(l);
        }
        for (List<Effect> l : newTakenRemove.values()) {
            sortByOrder(l);
        }
        for (List<Effect> l : newTakenEdit.values()) {
            sortByOrder(l);
        }
        for (Map<String, List<Effect>> byName : newForgeServer.values()) {
            for (List<Effect> l : byName.values()) {
                sortByOrder(l);
            }
        }
        for (Map<String, List<Effect>> byName : newForgeClient.values()) {
            for (List<Effect> l : byName.values()) {
                sortByOrder(l);
            }
        }
        sortByOrder(newForgeAll);

        clientEngine = clientEng;
        clientInvocable = clientEng == null ? null : (Invocable) clientEng;
        engine = eng;
        invocable = (Invocable) eng;
        taken = newTaken;
        dealt = newDealt;
        armorList = newArmor;
        healthList = newHealth;
        panelList = newPanel;
        cutoffList = newCutoff;
        statInject = newStatInject;
        statNbt = newStatNbt;
        attributeList = newAttr;
        potionHitAdd = newHitAdd;
        potionHitRemove = newHitRemove;
        potionSelfAdd = newSelfAdd;
        potionSelfRemove = newSelfRemove;
        potionSelfEdit = newSelfEdit;
        potionHitEdit = newHitEdit;
        potionTakenAdd = newTakenAdd;
        potionTakenRemove = newTakenRemove;
        potionTakenEdit = newTakenEdit;
        extraHit = newExtraHit;
        extraTaken = newExtraTaken;
        attackTypeList = newAttackType;
        giveHit = newGiveHit;
        giveTaken = newGiveTaken;
        giveKill = newGiveKill;
        giveTick = newGiveTick;
        giveBlock = newGiveBlock;
        forgeServer = newForgeServer;
        forgeClient = newForgeClient;
        forgeAll = newForgeAll;
    }

    private static void addForge(Map<EventPriority, Map<String, List<Effect>>> map, Effect e) {
        Map<String, List<Effect>> byName = map.get(e.priority);
        List<Effect> list = byName.get(e.forgeEvent);
        if (list == null) {
            list = new ArrayList<>();
            byName.put(e.forgeEvent, list);
        }
        list.add(e);
    }

    private static void sortByOrder(List<Effect> list) {
        list.sort((a, b) -> {
            int c = Long.compare(a.order, b.order);
            return c != 0 ? c : Integer.compare(a.index, b.index);
        });
    }

    // ------------------------------------------------------------------
    // 触发：执行脚本
    // ------------------------------------------------------------------

    /**
     * 脚本引擎不是线程安全的：服务端线程会在战斗/周期里跑脚本，客户端线程读面板
     * （toolStat 注入）时也会跑同一份脚本。服务端用 {@link #engine}，客户端用
     * {@link #clientEngine}（两个独立实例、各自一把锁），这样客户端读面板不会卡住服务端战斗。
     */
    private static final Object SERVER_SCRIPT_LOCK = new Object();
    private static final Object CLIENT_SCRIPT_LOCK = new Object();

    private static boolean isClientThread() {
        try {
            return FMLCommonHandler.instance().getEffectiveSide() == Side.CLIENT;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 调试：只把指定词条（"*" = 全部，空 = 关闭）的每次触发打到日志。 */
    public static void setTrace(String trait) {
        traceTrait = trait == null ? "" : trait.trim();
    }

    public static String getTrace() {
        return traceTrait;
    }

    private static String run(Effect e, EffectContext c) {
        boolean client = isClientThread() && clientInvocable != null;
        Invocable inv = client ? clientInvocable : invocable;
        if (inv == null) {
            return null;
        }
        c.roll = RANDOM.nextDouble();
        String trace = traceTrait;
        boolean tracing = !trace.isEmpty() && ("*".equals(trace) || trace.equals(e.trait));
        long startNanos = tracing ? System.nanoTime() : 0L;
        try {
            Object r;
            synchronized (client ? CLIENT_SCRIPT_LOCK : SERVER_SCRIPT_LOCK) {
                r = inv.invokeFunction("__call", e.index, c);
            }
            String out = r == null ? null : r.toString();
            if (tracing) {
                LOG.info("[效果表][trace] {} kind={} source={} phase={} level={} damage={} => {}{}",
                        e.where(), e.kind, e.source, c.phase, c.level, round2(c.damage),
                        out == null ? "(跳过 / 无返回值)" : out,
                        "  [" + (System.nanoTime() - startNanos) / 1000L + " µs]");
            }
            return out;
        } catch (Throwable t) {
            if (tracing) {
                LOG.warn("[效果表][trace] {} 执行异常：{}", e.where(), rootMessage(t));
            }
            LOG.warn("[效果表] {} 执行异常（本次跳过）：{}", e.where(), rootMessage(t));
            return null;
        }
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    // ------------------------------------------------------------------
    // 攻击上下文（health 阶段用）
    // ------------------------------------------------------------------

    /** 在 attackEntityFrom / 直接写血入口压入本次伤害上下文；必须配对 {@link #popDamageContext()}。 */
    public static void pushDamageContext(EntityLivingBase victim, DamageSource source) {
        java.util.ArrayDeque<DamageContext> stack = DAMAGE_CONTEXT.get();
        if (stack.size() > 16) {
            // 异常路径把栈压爆了就丢掉，避免无限增长
            stack.clear();
        }
        stack.push(new DamageContext(victim, source));
    }

    public static void popDamageContext() {
        java.util.ArrayDeque<DamageContext> stack = DAMAGE_CONTEXT.get();
        if (!stack.isEmpty()) {
            stack.pop();
        }
        if (stack.isEmpty()) {
            DAMAGE_CONTEXT.remove();
        }
    }

    private static DamageContext currentDamageContext() {
        java.util.ArrayDeque<DamageContext> stack = DAMAGE_CONTEXT.get();
        return stack.isEmpty() ? null : stack.peek();
    }

    private static double parseDouble(String s) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    // ------------------------------------------------------------------
    // 上下文
    // ------------------------------------------------------------------

    private static EffectContext ctx(String type, String phase) {
        EffectContext c = TL.get();
        c.reset();
        c.type = type;
        c.phase = phase;
        return c;
    }

    private static void fillGlobals(EffectContext c, EntityPlayer player) {
        if (player == null) {
            return;
        }
        c.player = player;
        Vars g = FormulaContext.globals(player);
        c.health = num(g.get("health"));
        c.maxHealth = num(g.get("maxHealth"));
        c.armor = num(g.get("armor"));
        c.foodLevel = (long) num(g.get("foodLevel"));
        c.saturation = num(g.get("saturation"));
        c.speed = num(g.get("speed"));
        c.burning = player.isBurning();
        safeFillState(c.playerState, player);
        c.targetHealth = num(g.get("targetHealth"));
        c.targetMaxHealth = num(g.get("targetMaxHealth"));
        c.targetArmor = num(g.get("targetArmor"));
        c.targetSpeed = num(g.get("targetSpeed"));
        c.relativeSpeed = num(g.get("relativeSpeed"));
        fillMomentum(c, player, null);
    }

    /** 自己的动量 + 对手的动量（水平分量与三轴分量都暴露）。 */
    private static void fillMomentum(EffectContext c, EntityPlayer player, EntityLivingBase other) {
        if (player != null) {
            c.momentumX = player.motionX;
            c.momentumY = player.motionY;
            c.momentumZ = player.motionZ;
            c.momentum = Math.sqrt(player.motionX * player.motionX + player.motionZ * player.motionZ);
        }
        if (other != null) {
            c.targetMomentumX = other.motionX;
            c.targetMomentumY = other.motionY;
            c.targetMomentumZ = other.motionZ;
            c.targetMomentum = Math.sqrt(other.motionX * other.motionX + other.motionZ * other.motionZ);
        }
    }

    private static double num(Object o) {
        return o instanceof Number ? ((Number) o).doubleValue() : 0.0;
    }

    /** 采集实体状态快照（纯数据，避免脚本直接调 SRG 方法）。 */
    private static void safeFillState(com.fox.effect.EntityState st, Entity entity) {
        try {
            fillState(st, entity);
        } catch (Throwable t) {
            st.reset();
        }
    }

    private static void fillState(com.fox.effect.EntityState st, Entity entity) {
        st.reset();
        if (entity == null) {
            return;
        }
        st.id = EffectContext.idOf(entity);
        st.type = EffectContext.typeOf(entity);
        st.uid = EffectContext.uidOf(entity);
        st.customName = entity.hasCustomName() ? entity.getCustomNameTag() : "";
        Team team = entity.getTeam();
        st.team = team == null ? "" : team.getName();
        st.burning = entity.isBurning();
        st.sneaking = entity.isSneaking();
        st.sprinting = entity.isSprinting();
        st.onGround = entity.onGround;
        st.inWater = entity.isInWater();
        st.inLava = entity.isInLava();
        st.riding = entity.isRiding();
        st.invisible = entity.isInvisible();
        st.silent = entity.isSilent();
        st.dead = entity.isDead;
        st.fallDistance = entity.fallDistance;
        st.air = entity.getAir();
        st.hurtResistantTime = entity.hurtResistantTime;
        st.dimension = entity.dimension;
        st.yaw = entity.rotationYaw;
        st.pitch = entity.rotationPitch;
        Entity ridden = entity.getRidingEntity();
        st.ridingId = ridden == null ? "" : EffectContext.uidOf(ridden);
        if (entity instanceof EntityLivingBase) {
            EntityLivingBase living = (EntityLivingBase) entity;
            st.living = true;
            st.onLadder = living.isOnLadder();
            st.elytraFlying = living.isElytraFlying();
            st.handActive = living.isHandActive();
            st.blocking = living.isActiveItemStackBlocking();
            st.child = living.isChild();
            st.health = living.getHealth();
            st.maxHealth = living.getMaxHealth();
            st.deathTime = living.deathTime;
            st.absorption = living.getAbsorptionAmount();
            st.totalArmor = living.getTotalArmorValue();
            st.revengeTargetId = EffectContext.uidOf(living.getRevengeTarget());
            st.mainhandId = itemId(living.getHeldItemMainhand());
            st.offhandId = itemId(living.getHeldItemOffhand());
            if (living.isHandActive()) {
                st.activeHand = living.getActiveHand() == net.minecraft.util.EnumHand.OFF_HAND
                        ? "offhand" : "mainhand";
            }
        }
        if (entity instanceof EntityLiving) {
            EntityLiving living = (EntityLiving) entity;
            st.attackTargetId = EffectContext.uidOf(living.getAttackTarget());
            st.leashed = living.getLeashed();
            Entity holder = living.getLeashHolder();
            st.leashedToId = holder == null ? "" : EffectContext.uidOf(holder);
        }
        if (entity instanceof EntityTameable) {
            UUID owner = ((EntityTameable) entity).getOwnerId();
            st.ownerId = owner == null ? "" : owner.toString();
        }
        if (entity instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) entity;
            st.player = true;
            st.sleeping = player.isPlayerSleeping();
            st.spectator = player.isSpectator();
            st.flying = player.capabilities.isFlying;
            st.creativeMode = player.capabilities.isCreativeMode;
            st.allowFlying = player.capabilities.allowFlying;
            st.experienceLevel = player.experienceLevel;
            st.sleepTimer = player.getSleepTimer();
        }
    }

    private static String itemId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key == null ? "" : key.toString();
    }

    private static void fillDamage(EffectContext c, DamageSource source,
                                   EntityLivingBase attacker, EntityLivingBase victim) {
        if (source != null) {
            c.damageType = source.getDamageType() == null ? "" : source.getDamageType();
            c.damageSourceClass = source.getClass().getName();
            Entity trueSource = source.getTrueSource();
            Entity immediateSource = source.getImmediateSource();
            c.immediateSourceClass = immediateSource == null ? "" : immediateSource.getClass().getName();
            c.immediateSourceId = EffectContext.idOf(immediateSource);
            c.immediateSourceType = EffectContext.typeOf(immediateSource);
            c.isIndirectDamage = immediateSource != null && immediateSource != trueSource;
            c.isDirectDamage = !c.isIndirectDamage;
            c.isSourcelessDamage = trueSource == null && immediateSource == null;
            c.isProjectile = source.isProjectile();
            c.isExplosion = source.isExplosion();
            c.isFire = source.isFireDamage();
            c.isMagic = source.isMagicDamage();
            c.isDirectMagic = c.isMagic && !c.isIndirectDamage;
            c.isIndirectMagic = c.isMagic && c.isIndirectDamage;
            c.isAbsolute = source.isDamageAbsolute();
            c.isUnblockable = source.isUnblockable();
            c.isArmorPierce = source instanceof FoxDamageSource
                    ? ((FoxDamageSource) source).hasArmorPierce() : source.isUnblockable();
            c.isShieldPierce = source instanceof FoxDamageSource
                    ? ((FoxDamageSource) source).hasShieldPierce() : source.isUnblockable();
            c.isEnchantPierce = source instanceof FoxDamageSource
                    ? ((FoxDamageSource) source).hasEnchantPierce()
                    : source.isDamageAbsolute() && !source.isUnblockable();
            c.canHarmCreative = source.canHarmInCreative();
            c.isDifficultyScaled = source.isDifficultyScaled();
            c.isThorns = source instanceof EntityDamageSource
                    && ((EntityDamageSource) source).getIsThornsDamage();
            c.isCreative = source.isCreativePlayer();
        }
        c.attacker = attacker;
        c.victim = victim;
        fillAttacker(c, attacker);
        fillVictim(c, victim);
        fillCrit(c);
        if (source instanceof FoxDamageSource) {
            c.damageTags = ((FoxDamageSource) source).tagsJoined();
        }
        if (victim instanceof EntityPlayer) {
            fillMomentum(c, null, attacker);
        } else if (attacker instanceof EntityPlayer) {
            fillMomentum(c, null, victim);
        }
    }

    private static void fillCrit(EffectContext c) {
        Boolean crit = CRIT.get();
        c.crit = crit != null && crit;
    }

    private static void fillAttacker(EffectContext c, EntityLivingBase e) {
        c.attackerId = EffectContext.idOf(e);
        c.attackerType = EffectContext.typeOf(e);
        c.attackerUid = EffectContext.uidOf(e);
        safeFillState(c.attackerState, e);
        if (e == null) {
            return;
        }
        c.attackerIsUndead = e.isEntityUndead();
        c.attackerIsBoss = !e.isNonBoss();
        c.attackerHealth = e.getHealth();
        c.attackerMaxHealth = e.getMaxHealth();
    }

    private static void fillVictim(EffectContext c, EntityLivingBase e) {
        c.victimId = EffectContext.idOf(e);
        c.victimType = EffectContext.typeOf(e);
        c.victimUid = EffectContext.uidOf(e);
        safeFillState(c.victimState, e);
        if (e != null) {
            safeFillState(c.entityState, e);
        }
        if (e == null) {
            return;
        }
        c.victimIsPlayer = e instanceof EntityPlayer;
        c.victimIsUndead = e.isEntityUndead();
        c.victimIsBoss = !e.isNonBoss();
        c.victimHealth = e.getHealth();
        c.victimMaxHealth = e.getMaxHealth();
    }

    private static void fillStackStats(EffectContext c, ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof ToolCore)) {
            return;
        }
        // 注意：这里只读原始 NBT / ToolCore 自身方法，绝不调 ToolHelper 的取值方法，
        // 否则会与「读时注入」的替换方法互相递归。
        ToolCore tool = (ToolCore) stack.getItem();
        try {
            NBTTagCompound tag = TagUtil.getToolTag(stack);
            c.toolAttackStat = tag.getFloat("Attack");
            c.toolDamagePotential = tool.damagePotential();
            c.toolActualAttack = c.toolAttackStat * c.toolDamagePotential;
            c.toolAttackSpeed = tag.getFloat("AttackSpeedMultiplier") * tool.attackSpeed();
            c.toolMiningSpeed = tag.getFloat("MiningSpeed");
            c.toolHarvestLevel = tag.getInteger("HarvestLevel");
            c.toolDurabilityMax = tag.getInteger("Durability");
            c.toolDurabilityCurrent = ToolHelper.getCurrentDurability(stack);
            c.toolCutoff = tool.damageCutoff();
            c.toolDrawSpeed = tag.getFloat("DrawSpeed");
            c.toolRange = tag.getFloat("Range");
            c.toolBonusDamage = tag.getFloat("ProjectileBonusDamage");
        } catch (Throwable ignored) {
            // 附属自定义 ToolCore 不保证字段齐全
        }
    }

    private static void fillArmorTotals(EffectContext c, EntityPlayer player) {
        if (player == null) {
            return;
        }
        double defense = 0.0;
        double toughness = 0.0;
        for (ItemStack stack : player.getArmorInventoryList()) {
            if (stack == null || stack.isEmpty() || stack.getTagCompound() == null) {
                continue;
            }
            NBTTagCompound tag = TagUtil.getToolTag(stack);
            defense += tag.getFloat("Defense");
            toughness += tag.getFloat("Toughness");
        }
        c.armorDefenseTotal = defense;
        c.armorToughnessTotal = toughness;
    }

    private static void applyInfo(EffectContext c, TraitIndex.Info info,
                                  Map<String, TraitIndex.Info> index, Effect e) {
        c.levelMax = info == null ? 0 : info.maxLevel;
        c.pieces = info == null ? 0 : info.pieces;
        c.current = info == null ? 0 : info.current;
        c.count = info == null ? 0 : info.applications;
        c.traitTag = info == null ? null : info.tag;
        c.index = index;
        long base = info == null ? 0 : info.level;
        if ("max".equals(e.levelMode)) {
            c.level = info == null ? 0 : info.maxLevel;
        } else if ("count".equals(e.levelMode)) {
            // 锋利/急速那类“次数”而不是件数；每件材料词条按 1 次算
            c.level = info == null ? 0 : info.applications;
        } else {
            c.level = base;
        }
    }

    private static TraitIndex.Info infoOf(Map<String, TraitIndex.Info> index, String trait) {
        TraitIndex.Info info = index.get(trait);
        return info == null ? null : info;
    }

    // ------------------------------------------------------------------
    // 受伤/伤害分派
    // ------------------------------------------------------------------

    /** raw 阶段：在 attackEntityFrom 头部（LivingAttackEvent 之前）改数值。 */
    public static float damageRaw(EntityLivingBase victim, DamageSource source, float amount) {
        if (victim == null || victim.world == null || victim.world.isRemote) {
            return amount;
        }
        // silent：原版照常，但本模组 raw 乘区不参与
        if (silentSource(source)) {
            return amount;
        }
        float afterTaken = amount;
        // 受击侧只有玩家有词条
        if (victim instanceof EntityPlayer) {
            afterTaken = dispatchTaken(Phase.RAW, null, victim, source, amount);
        }
        // 攻击侧：无论被打的是玩家还是怪，只要攻击者是玩家就走 damageDealt
        return dispatchDealt(Phase.RAW, null, victim, source, afterTaken);
    }

    /** 攻击结束时清掉本次攻击的临时状态（暴击/待替换伤害类型）。 */
    public static void clearAttackState() {
        // 附加伤害内部会嵌套一次 attackEntityFrom，不能把外层的暴击状态清掉
        if (EXTRA_DEPTH.get() > 0) {
            return;
        }
        CRIT.remove();
        PENDING_TYPE.remove();
    }

    public static float dispatchTaken(Phase phase, EventPriority priority, EntityLivingBase victim,
                                      DamageSource source, float amount) {
        if (!(victim instanceof EntityPlayer) || victim.world == null || victim.world.isRemote) {
            return amount;
        }
        if (bypassSource(source)) {
            return amount;
        }
        EntityPlayer player = (EntityPlayer) victim;
        List<Effect> list;
        if (phase == Phase.ARMOR) {
            list = armorList;
        } else if (phase == Phase.HEALTH) {
            list = healthList;
        } else if (priority == null) {
            // raw 阶段没有 Forge 优先级（在 attackEntityFrom 头部），按优先级从高到低合并
            List<Effect> all = new ArrayList<>();
            for (EventPriority p : EventPriority.values()) {
                all.addAll(taken.get(phase).get(p));
            }
            list = all;
        } else {
            list = taken.get(phase).get(priority);
        }
        if (list == null || list.isEmpty()) {
            return amount;
        }
        EntityLivingBase attacker = living(source == null ? null : source.getTrueSource());
        EffectContext c = ctx("damageTaken", phase.name().toLowerCase(Locale.ROOT));
        fillGlobals(c, player);
        fillDamage(c, source, attacker, victim);
        fillArmorTotals(c, player);
        c.damage = amount;
        c.original = amount;
        double position = amount;
        Map<String, Map<String, TraitIndex.Info>> cache = new HashMap<>();
        for (Effect e : list) {
            Map<String, TraitIndex.Info> index = cache.computeIfAbsent(e.source,
                    s -> TraitIndex.forSource(player, s));
            TraitIndex.Info info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            c.trait = e.trait;
            c.damage = position;
            c.original = amount;
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            double v = parseDouble(r);
            if (Double.isNaN(v)) {
                continue;
            }
            position = v;
        }
        return (float) position;
    }

    /** final 阶段同理，但由 LivingDamageEvent 调用一次（按优先级分桶）。 */
    public static float dispatchDealt(Phase phase, EventPriority priority, EntityLivingBase victim,
                                      DamageSource source, float amount) {
        if (victim.world == null || victim.world.isRemote || source == null) {
            return amount;
        }
        if (bypassSource(source)) {
            return amount;
        }
        EntityLivingBase attacker = living(source.getTrueSource());
        if (!(attacker instanceof EntityPlayer)) {
            return amount;
        }
        EntityPlayer player = (EntityPlayer) attacker;
        List<Effect> list;
        if (priority == null) {
            List<Effect> all = new ArrayList<>();
            for (EventPriority p : EventPriority.values()) {
                all.addAll(dealt.get(phase).get(p));
            }
            list = all;
        } else {
            list = dealt.get(phase).get(priority);
        }
        if (list == null || list.isEmpty()) {
            return amount;
        }
        EffectContext c = ctx("damageDealt", phase.name().toLowerCase(Locale.ROOT));
        fillGlobals(c, player);
        fillDamage(c, source, attacker, victim);
        c.damage = amount;
        c.original = amount;
        double position = amount;
        Map<String, Map<String, TraitIndex.Info>> cache = new HashMap<>();
        for (Effect e : list) {
            Map<String, TraitIndex.Info> index = cache.computeIfAbsent(e.source,
                    s -> TraitIndex.forSource(player, s));
            TraitIndex.Info info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            c.trait = e.trait;
            c.damage = position;
            c.original = amount;
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            double v = parseDouble(r);
            if (Double.isNaN(v) || v < 0.0) {
                v = Math.max(0.0, v);
            }
            position = v;
        }
        return (float) position;
    }

    /** 生命值写入阶段：返回调整后的净扣血量（可为负 = 治疗）。 */
    public static double dispatchHealth(EntityPlayer player, double damage) {
        if (player == null || player.world == null || player.world.isRemote) {
            return damage;
        }
        if (healthList.isEmpty()) {
            return damage;
        }
        // 脚本在 phase:"health" 里调 e.setHealth / e.heal 会再次写血并再次进到这里：
        // 只允许最外层的这次结算，嵌套的直接放行，避免无限递归与数值互相覆盖。
        if (HEALTH_DEPTH.get() > 0) {
            return damage;
        }
        HEALTH_DEPTH.set(HEALTH_DEPTH.get() + 1);
        try {
            return dispatchHealthInner(player, damage);
        } finally {
            HEALTH_DEPTH.set(HEALTH_DEPTH.get() - 1);
        }
    }

    private static double dispatchHealthInner(EntityPlayer player, double damage) {
        EffectContext c = ctx("damageTaken", "health");
        fillGlobals(c, player);
        fillArmorTotals(c, player);
        // 生命值写入发生在 attackEntityFrom/damageEntity 同一条调用链里：如果栈顶就是这次伤害，
        // 把伤害源/攻击者补齐（e.attacker* / e.damageType / e.is* 可用）。
        // 治疗、命令、其它模组直接 setHealth 时没有上下文，仍然只有 victim 信息。
        DamageContext dc = currentDamageContext();
        if (dc != null && dc.source != null && dc.victim == player) {
            fillDamage(c, dc.source, living(dc.source.getTrueSource()), player);
        } else {
            c.victim = player;
            fillVictim(c, player);
        }
        c.damage = damage;
        c.original = damage;
        double position = damage;
        Map<String, Map<String, TraitIndex.Info>> cache = new HashMap<>();
        for (Effect e : healthList) {
            Map<String, TraitIndex.Info> index = cache.computeIfAbsent(e.source,
                    s -> TraitIndex.forSource(player, s));
            TraitIndex.Info info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            c.trait = e.trait;
            c.damage = position;
            c.original = damage;
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            double v = parseDouble(r);
            if (!Double.isNaN(v)) {
                position = v;
            }
        }
        return position;
    }

    // ------------------------------------------------------------------
    // 通用 Forge 事件（onForge）
    // ------------------------------------------------------------------

    /** 由 {@link ForgeEventBridge} 调用；priority 是监听器所在的 Forge 优先级。 */
    public static void dispatchForge(Event evt, EventPriority priority) {
        if (evt == null || forgeAll.isEmpty()) {
            return;
        }
        Side side = FMLCommonHandler.instance().getEffectiveSide();
        Map<EventPriority, Map<String, List<Effect>>> map = side == Side.SERVER ? forgeServer : forgeClient;
        Map<String, List<Effect>> byName = map.get(priority);
        if (byName == null || byName.isEmpty()) {
            return;
        }
        List<Effect> list = byName.get(evt.getClass().getName());
        if (list == null) {
            list = byName.get(evt.getClass().getSimpleName());
        }
        if (list == null) {
            list = byName.get(evt.getClass().getCanonicalName());
        }
        if (list == null) {
            String full = evt.getClass().getName();
            String shortName = full.substring(full.lastIndexOf('.') + 1);
            list = byName.get(shortName);
            if (list == null) {
                list = byName.get(shortName.replace('$', '.'));
            }
        }
        if (list == null || list.isEmpty()) {
            return;
        }
        for (Effect e : list) {
            try {
                runForge(e, evt, side);
            } catch (Throwable t) {
                LOG.warn("[效果表] {} Forge 事件处理失败：{}", e.where(), rootMessage(t));
            }
        }
    }

    private static void runForge(Effect e, Event evt, Side side) {
        EffectContext c = ctx("forgeEvent", e.forgeEvent);
        fillForge(c, evt, side);
        EntityPlayer player = c.player;
        Map<String, TraitIndex.Info> index = null;
        TraitIndex.Info info = null;
        if (e.trait != null && !e.trait.isEmpty()) {
            if (player == null) {
                return;
            }
            index = TraitIndex.forSource(player, e.source);
            info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                return;
            }
        }
        c.trait = e.trait;
        double before = c.damage;
        if (info != null) {
            applyInfo(c, info, index, e);
        }
        run(e, c);
        // onForge 的函数通常不返回值，只改 e.damage / 调 e.cancel()；
        // 所以即使返回 null 也要把 e.damage 的变化写回事件（when/chance 未通过时值没变，自然无操作）。
        applyForgeAmount(evt, c, before);
    }

    private static void fillForge(EffectContext c, Event evt, Side side) {
        c.event = evt;
        c.eventName = evt.getClass().getSimpleName();
        c.eventClass = evt.getClass().getName();
        c.eventSide = side == Side.SERVER ? "server" : "client";
        c.eventCancelable = evt.isCancelable();
        c.eventCanceled = evt.isCanceled();
        c.eventHasResult = evt.hasResult();
        EntityPlayer player = forgePlayer(evt);
        if (player != null && player.world != null) {
            fillGlobals(c, player);
        }
        if (evt instanceof EntityEvent) {
            c.entity = ((EntityEvent) evt).getEntity();
        }
        if (evt instanceof LivingEvent) {
            c.living = ((LivingEvent) evt).getEntityLiving();
        }
        if (c.entity == null) {
            c.entity = c.living;
        }
        safeFillState(c.entityState, c.entity);
        if (evt instanceof WorldEvent) {
            c.world = ((WorldEvent) evt).getWorld();
        }
        if (evt instanceof TickEvent) {
            c.tickPhase = ((TickEvent) evt).phase.name();
        }
        if (evt instanceof BlockEvent) {
            c.pos = ((BlockEvent) evt).getPos();
        } else if (evt instanceof PlayerInteractEvent) {
            c.pos = ((PlayerInteractEvent) evt).getPos();
        }
        if (c.pos != null) {
            c.x = c.pos.getX();
            c.y = c.pos.getY();
            c.z = c.pos.getZ();
        }
        if (c.entity != null) {
            c.entityId = EffectContext.idOf(c.entity);
            c.entityType = EffectContext.typeOf(c.entity);
            if (c.entity instanceof EntityLivingBase) {
                c.entityHealth = ((EntityLivingBase) c.entity).getHealth();
                c.entityMaxHealth = ((EntityLivingBase) c.entity).getMaxHealth();
            }
        }

        DamageSource src = null;
        EntityLivingBase victim = null;
        boolean amountEvent = false;
        if (evt instanceof LivingHurtEvent) {
            LivingHurtEvent e = (LivingHurtEvent) evt;
            src = e.getSource();
            victim = e.getEntityLiving();
            c.damage = e.getAmount();
            amountEvent = true;
        } else if (evt instanceof LivingDamageEvent) {
            LivingDamageEvent e = (LivingDamageEvent) evt;
            src = e.getSource();
            victim = e.getEntityLiving();
            c.damage = e.getAmount();
            amountEvent = true;
        } else if (evt instanceof LivingAttackEvent) {
            LivingAttackEvent e = (LivingAttackEvent) evt;
            src = e.getSource();
            victim = e.getEntityLiving();
            c.damage = e.getAmount();
            amountEvent = true;
        } else if (evt instanceof LivingDeathEvent) {
            LivingDeathEvent e = (LivingDeathEvent) evt;
            src = e.getSource();
            victim = e.getEntityLiving();
        } else if (evt instanceof LivingHealEvent) {
            LivingHealEvent e = (LivingHealEvent) evt;
            victim = e.getEntityLiving();
            c.damage = e.getAmount();
            amountEvent = true;
        }
        if (src != null) {
            c.source = src;
            fillDamage(c, src, living(src.getTrueSource()), victim);
        } else if (victim != null) {
            c.victim = victim;
            fillVictim(c, victim);
        }
        if (amountEvent) {
            c.original = c.damage;
        }
    }

    /** 从事件里尽量找出「这次事件属于哪个玩家」；找不到返回 null。 */
    private static EntityPlayer forgePlayer(Event evt) {
        if (evt instanceof LivingHurtEvent) {
            LivingHurtEvent e = (LivingHurtEvent) evt;
            return damagePlayer(e.getEntityLiving(), e.getSource());
        }
        if (evt instanceof LivingDamageEvent) {
            LivingDamageEvent e = (LivingDamageEvent) evt;
            return damagePlayer(e.getEntityLiving(), e.getSource());
        }
        if (evt instanceof LivingDeathEvent) {
            LivingDeathEvent e = (LivingDeathEvent) evt;
            return damagePlayer(e.getEntityLiving(), e.getSource());
        }
        if (evt instanceof LivingAttackEvent) {
            LivingAttackEvent e = (LivingAttackEvent) evt;
            return damagePlayer(e.getEntityLiving(), e.getSource());
        }
        if (evt instanceof PlayerEvent) {
            return ((PlayerEvent) evt).getEntityPlayer();
        }
        if (evt instanceof TickEvent.PlayerTickEvent) {
            return ((TickEvent.PlayerTickEvent) evt).player;
        }
        if (evt instanceof BlockEvent.BreakEvent) {
            return ((BlockEvent.BreakEvent) evt).getPlayer();
        }
        if (evt instanceof BlockEvent.EntityPlaceEvent) {
            Entity entity = ((BlockEvent.EntityPlaceEvent) evt).getEntity();
            if (entity instanceof EntityPlayer) {
                return (EntityPlayer) entity;
            }
        }
        if (evt instanceof EntityEvent) {
            Entity entity = ((EntityEvent) evt).getEntity();
            if (entity instanceof EntityPlayer) {
                return (EntityPlayer) entity;
            }
        }
        if (evt instanceof LivingEvent) {
            EntityLivingBase living = ((LivingEvent) evt).getEntityLiving();
            if (living instanceof EntityPlayer) {
                return (EntityPlayer) living;
            }
        }
        return null;
    }

    private static EntityPlayer damagePlayer(EntityLivingBase victim, DamageSource source) {
        if (victim instanceof EntityPlayer) {
            return (EntityPlayer) victim;
        }
        Entity trueSource = source == null ? null : source.getTrueSource();
        return trueSource instanceof EntityPlayer ? (EntityPlayer) trueSource : null;
    }

    private static void applyForgeAmount(Event evt, EffectContext c, double before) {
        if (c.damage == before || Double.isNaN(c.damage) || Double.isInfinite(c.damage)) {
            return;
        }
        float value = (float) c.damage;
        if (evt instanceof LivingHurtEvent) {
            ((LivingHurtEvent) evt).setAmount(value);
        } else if (evt instanceof LivingDamageEvent) {
            ((LivingDamageEvent) evt).setAmount(value);
        } else if (evt instanceof LivingHealEvent) {
            ((LivingHealEvent) evt).setAmount(value);
        }
    }

    public static boolean hasArmorPhase() {
        return !armorList.isEmpty();
    }

    /** 护甲后、保护前（由 ASM 钩子调用）。 */
    public static float dispatchArmor(EntityLivingBase victim, DamageSource source, float amount) {
        if (victim == null || victim.world == null || victim.world.isRemote) {
            return amount;
        }
        // silent：原版照常走护甲/保护，但本模组 armor 乘区不参与
        if (silentSource(source)) {
            return amount;
        }
        float afterTaken = amount;
        if (victim instanceof EntityPlayer) {
            afterTaken = dispatchTaken(Phase.ARMOR, null, victim, source, amount);
        }
        // 攻击侧也能在「护甲后、保护前」这个乘区改自己打出的伤害
        return dispatchDealt(Phase.ARMOR, null, victim, source, afterTaken);
    }

    // ------------------------------------------------------------------
    // 攻击 / 面板 / 属性
    // ------------------------------------------------------------------

    public static boolean hasPanel() {
        return !panelList.isEmpty();
    }

    /** 面板伤害之后、暴击之前（由匠魂 trait 钩子调用）。 */
    public static float panelDamage(ItemStack stack, EntityLivingBase attacker,
                                    EntityLivingBase target, float baseDamage, float damage, boolean crit) {
        // 暴击状态整次攻击有效（raw/hurt/final 都能读 e.crit）
        CRIT.set(crit);
        PENDING_TYPE.remove();
        if ((panelList.isEmpty() && attackTypeList.isEmpty())
                || attacker == null || attacker.world == null || attacker.world.isRemote) {
            return damage;
        }
        EffectContext c = ctx("panelDamage", "");
        EntityPlayer player = attacker instanceof EntityPlayer ? (EntityPlayer) attacker : null;
        fillGlobals(c, player);
        fillDamage(c, null, attacker, target);
        fillStackStats(c, stack);
        c.damage = damage;
        c.original = damage;
        double position = damage;
        Map<String, Map<String, TraitIndex.Info>> cache = new HashMap<>();
        for (Effect e : panelList) {
            TraitIndex.Info info;
            Map<String, TraitIndex.Info> index;
            if ("armor".equals(e.source) && player != null) {
                index = cache.computeIfAbsent(e.source, s -> TraitIndex.forSource(player, s));
                info = infoOf(index, e.trait);
            } else {
                info = TraitIndex.forStack(stack, e.trait);
                index = new HashMap<>();
                index.put(e.trait, info);
            }
            if (info == null || info.level <= 0) {
                continue;
            }
            c.trait = e.trait;
            c.damage = position;
            c.original = damage;
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            double v = parseDouble(r);
            if (!Double.isNaN(v)) {
                position = v;
            }
        }
        // 攻击类型：本次攻击实际使用的伤害源（在 ToolCore.dealDamage 里生效）
        if (!attackTypeList.isEmpty()) {
            PendingType pending = dispatchAttackType(c, player, stack, cache);
            if (pending != null) {
                PENDING_TYPE.set(pending);
            }
        }
        return (float) position;
    }

    /** 执行 attackType 效果，合并成一份待应用的伤害类型。 */
    private static PendingType dispatchAttackType(EffectContext c, EntityPlayer player, ItemStack stack,
                                                  Map<String, Map<String, TraitIndex.Info>> cache) {
        PendingType out = null;
        List<String> flags = new ArrayList<>();
        List<String> tags = new ArrayList<>();
        String name = "";
        boolean inherit = false;
        for (Effect e : attackTypeList) {
            TraitIndex.Info info;
            Map<String, TraitIndex.Info> index;
            if ("armor".equals(e.source) && player != null) {
                index = cache.computeIfAbsent(e.source, s -> TraitIndex.forSource(player, s));
                info = infoOf(index, e.trait);
            } else {
                info = TraitIndex.forStack(stack, e.trait);
                index = new HashMap<>();
                index.put(e.trait, info);
            }
            if (info == null || info.level <= 0) {
                continue;
            }
            c.trait = e.trait;
            applyInfo(c, info, index, e);
            if (e.overwrite) {
                // 覆盖写法：丢掉前面所有 attackType 累积的标记/标签，只保留这一条
                flags.clear();
                tags.clear();
                name = "";
                inherit = false;
            }
            if (e.inheritSource) {
                inherit = true;
            }
            String r = run(e, c);
            if (r == null) {
                continue;
            }
            if (!r.isEmpty()) {
                for (String s : r.split("[,;|]")) {
                    if (!s.trim().isEmpty()) {
                        flags.add(s.trim());
                    }
                }
            }
            for (String s : e.types) {
                if (!s.trim().isEmpty()) {
                    flags.add(s.trim());
                }
            }
            for (String s : e.damageTags) {
                if (!s.trim().isEmpty()) {
                    tags.add(s.trim());
                }
            }
            if (!e.damageTypeName.isEmpty()) {
                name = e.damageTypeName;
            }
            out = new PendingType();
        }
        if (out == null) {
            return null;
        }
        if (flags.isEmpty() && tags.isEmpty() && name.isEmpty() && !inherit) {
            return null;
        }
        out.flags = flags.toArray(new String[0]);
        out.tags = tags.toArray(new String[0]);
        out.name = name;
        out.inherit = inherit;
        return out;
    }

    // ------------------------------------------------------------------
    // 攻击类型 / 附加伤害 / 给物品
    // ------------------------------------------------------------------

    /** 由 {@code EffectHooks.dealDamage} 调用：返回本次攻击实际使用的伤害源。 */
    public static DamageSource takeAttackSource(EntityLivingBase attacker, ItemStack stack) {
        PendingType p = PENDING_TYPE.get();
        PENDING_TYPE.remove();
        DamageSource base = baseSource(attacker);
        if (p == null) {
            return base;
        }
        return buildSource(attacker, p.name, p.flags, p.tags, p.inherit, base);
    }

    /**
     * 由远程/自定义工具钩子调用：把面板阶段缓存的 attackType 应用到武器原本的伤害源上。
     *
     * <p>近战走 {@link #takeAttackSource}（基础源固定为 player/mob）；
     * 远程必须保留原本的间接伤害源（弓/手里剑/法杖弹射物），所以这里以传入的
     * {@code base} 为准，并在它是间接源时继续生成 {@link FoxDamageSourceIndirect}。
     */
    public static DamageSource takePendingAttackSource(EntityLivingBase attacker, DamageSource base) {
        PendingType p = PENDING_TYPE.get();
        PENDING_TYPE.remove();
        if (p == null || attacker == null || base == null) {
            return base;
        }
        Entity immediate = base.getImmediateSource();
        boolean preserveIndirect = immediate != null && immediate != base.getTrueSource();
        return buildSource(attacker, p.name, p.flags, p.tags, p.inherit, base, preserveIndirect);
    }

    private static DamageSource baseSource(EntityLivingBase attacker) {
        if (attacker instanceof EntityPlayer) {
            return DamageSource.causePlayerDamage((EntityPlayer) attacker);
        }
        return DamageSource.causeMobDamage(attacker);
    }

    private static boolean hasFlag(String[] flags, String want) {
        if (flags == null) {
            return false;
        }
        for (String f : flags) {
            if (want.equalsIgnoreCase(f.trim())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按 type/tags 构造伤害源。
     *
     * <ul>
     *   <li>{@code inherit=true}：先复制原伤害源的类型/标记/自定义标签，再在上面改；</li>
     *   <li>标记写法：{@code "fire"} 添加，{@code "-fire"} 去掉，{@code "+fire"} 也是添加；</li>
     *   <li>不认识的词当自定义标签，{@code "-tag"} 只删这个标签。</li>
     * </ul>
     */
    static DamageSource buildSource(Entity attacker, String name, String[] flags, String[] tags,
                                    boolean inherit, DamageSource base) {
        return buildSource(attacker, name, flags, tags, inherit, base, false);
    }

    static DamageSource buildSource(Entity attacker, String name, String[] flags, String[] tags,
                                    boolean inherit, DamageSource base, boolean preserveIndirect) {
        boolean fire = false;
        boolean magic = false;
        boolean projectile = false;
        boolean explosion = false;
        boolean absolute = false;
        boolean armorPierce = false;
        boolean shieldPierce = false;
        boolean enchantPierce = false;
        boolean canHarmCreative = false;
        boolean difficultyScaled = false;
        boolean thorns = false;
        List<String> allTags = new ArrayList<>();
        String typeName = name == null ? "" : name;

        if (inherit && base != null) {
            fire = base.isFireDamage();
            magic = base.isMagicDamage();
            projectile = base.isProjectile();
            explosion = base.isExplosion();
            if (base instanceof FoxDamageSource) {
                FoxDamageSource fox = (FoxDamageSource) base;
                // 用原始 token 状态继承，避免 absolute 折叠成三项后无法再单独去掉
                absolute = fox.isAbsoluteFlag();
                armorPierce = fox.isArmorPierceFlag();
                shieldPierce = fox.isShieldPierceFlag();
                enchantPierce = fox.isEnchantPierceFlag();
                canHarmCreative = fox.hasCanHarmCreative();
                difficultyScaled = fox.isDifficultyScaled();
                thorns = fox.hasThorns();
                allTags.addAll(fox.tags());
            } else {
                // 非本模组的伤害源：原版 unblockable 同时穿甲+穿盾，absolute 只跳抗性/附魔
                armorPierce = base.isUnblockable();
                shieldPierce = base.isUnblockable();
                enchantPierce = base.isDamageAbsolute();
                canHarmCreative = base.canHarmInCreative();
                difficultyScaled = base.isDifficultyScaled();
                thorns = base instanceof EntityDamageSource
                        && ((EntityDamageSource) base).getIsThornsDamage();
            }
            if (typeName.isEmpty() && base.getDamageType() != null) {
                typeName = base.getDamageType();
            }
        }

        boolean bypass = isBypass(flags) || isBypass(tags);
        boolean silent = isSilent(flags) || isSilent(tags);
        if (bypass) {
            silent = false; // 同时写时以 bypass（彻底无事件无护甲）为准
        }
        boolean onlyUp = (isOnlyUp(flags) || isOnlyUp(tags)) && !bypass && !silent;
        boolean noDeathCancel = isNoDeathCancel(flags) || isNoDeathCancel(tags);

        fire = flagState(fire, flags, "fire");
        magic = flagState(magic, flags, "magic");
        projectile = flagState(projectile, flags, "projectile");
        explosion = flagState(explosion, flags, "explosion");
        absolute = flagState(absolute, flags, "absolute");
        canHarmCreative = flagState(canHarmCreative, flags, "creative");
        difficultyScaled = flagState(difficultyScaled, flags, "difficulty");
        difficultyScaled = flagState(difficultyScaled, flags, "scaled");
        thorns = flagState(thorns, flags, "thorns");
        boolean indirect = false;

        // 穿甲/穿盾/只跳附魔/直接-间接会互相覆盖，按 token 顺序依次处理
        if (flags != null) {
            for (String token : flags) {
                String body = tokenBody(token);
                if (body == null) {
                    continue;
                }
                String lower = body.toLowerCase(Locale.ROOT);
                boolean on = !isRemoveToken(token);
                if ("unblockable".equals(lower)) {
                    armorPierce = on;
                    shieldPierce = on;
                } else if ("armor_pierce".equals(lower) || "bypass_armor".equals(lower)) {
                    armorPierce = on;
                } else if ("shield_pierce".equals(lower) || "bypass_shield".equals(lower)) {
                    shieldPierce = on;
                } else if ("enchant_bypass".equals(lower) || "absolute_only".equals(lower)) {
                    enchantPierce = on;
                } else if ("indirect".equals(lower)) {
                    indirect = on;
                } else if ("direct".equals(lower)) {
                    indirect = !on;
                }
            }
        }

        applyTagOps(allTags, flags);
        applyTagOps(allTags, tags);

        if (typeName.isEmpty()) {
            typeName = attacker instanceof EntityPlayer ? "player" : "mob";
        }
        // 只有真正的间接伤害（immediateSource != trueSource）时才能复刻间接性；
        // 远程替换源时由调用方强制保留；没有 immediate 实体可用时退回直接伤害。
        if ((indirect || preserveIndirect) && base != null) {
            Entity immediate = base.getImmediateSource();
            Entity trueSource = base.getTrueSource();
            if (immediate != null && immediate != trueSource) {
                return new FoxDamageSourceIndirect(typeName, attacker, fire, magic, projectile, explosion,
                        absolute, armorPierce, shieldPierce, enchantPierce,
                        canHarmCreative, difficultyScaled, thorns,
                        bypass, silent, onlyUp, noDeathCancel, allTags,
                        immediate, trueSource == null ? attacker : trueSource);
            }
        }
        return new FoxDamageSource(typeName, attacker, fire, magic, projectile, explosion,
                absolute, armorPierce, shieldPierce, enchantPierce,
                canHarmCreative, difficultyScaled, thorns,
                bypass, silent, onlyUp, noDeathCancel, allTags);
    }

    /** 处理 {@code fire} / {@code -fire} / {@code +fire} 形式的标记增删。 */
    private static boolean flagState(boolean current, String[] tokens, String want) {
        if (tokens == null) {
            return current;
        }
        for (String token : tokens) {
            String body = tokenBody(token);
            if (body == null || !body.equalsIgnoreCase(want)) {
                continue;
            }
            current = !isRemoveToken(token);
        }
        return current;
    }

    private static boolean isRemoveToken(String token) {
        return token != null && token.trim().startsWith("-");
    }

    private static String tokenBody(String token) {
        if (token == null) {
            return null;
        }
        String s = token.trim();
        if (s.startsWith("-") || s.startsWith("+")) {
            s = s.substring(1).trim();
        }
        return s.isEmpty() ? null : s;
    }

    private static void applyTagOps(List<String> list, String[] tokens) {
        if (tokens == null) {
            return;
        }
        for (String token : tokens) {
            String body = tokenBody(token);
            if (body == null) {
                continue;
            }
            String lower = body.toLowerCase(Locale.ROOT);
            if (isKnownFlag(lower) || isBypassToken(lower) || isSilentToken(lower)
                    || isOnlyUpToken(lower) || isNoDeathCancelToken(lower)) {
                continue;
            }
            if (isRemoveToken(token)) {
                list.removeIf(existing -> existing.equalsIgnoreCase(body));
            } else {
                list.add(body);
            }
        }
    }

    private static boolean isKnownFlag(String t) {
        return "fire".equals(t) || "magic".equals(t) || "projectile".equals(t)
                || "explosion".equals(t) || "absolute".equals(t) || "unblockable".equals(t)
                || "armor_pierce".equals(t) || "bypass_armor".equals(t)
                || "shield_pierce".equals(t) || "bypass_shield".equals(t)
                || "enchant_bypass".equals(t) || "absolute_only".equals(t)
                || "indirect".equals(t) || "direct".equals(t)
                || "creative".equals(t) || "difficulty".equals(t) || "scaled".equals(t)
                || "thorns".equals(t);
    }

    private static boolean isBypassToken(String s) {
        if (s == null) {
            return false;
        }
        String t = s.trim().toLowerCase(Locale.ROOT);
        return "bypass".equals(t) || "no_events".equals(t) || "noevents".equals(t)
                || "ignore_events".equals(t) || "ignoreevents".equals(t);
    }

    private static boolean isBypass(String[] flags) {
        if (flags == null) {
            return false;
        }
        for (String f : flags) {
            if (isBypassToken(f)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSilentToken(String s) {
        if (s == null) {
            return false;
        }
        String t = s.trim().toLowerCase(Locale.ROOT);
        return "silent".equals(t) || "quiet".equals(t);
    }

    private static boolean isSilent(String[] flags) {
        if (flags == null) {
            return false;
        }
        for (String f : flags) {
            if (isSilentToken(f)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSilent(Effect e) {
        return isSilent(e.types) || isSilent(e.damageTags);
    }

    private static boolean isOnlyUpToken(String s) {
        if (s == null) {
            return false;
        }
        String t = s.trim().toLowerCase(Locale.ROOT);
        return "only_up".equals(t) || "onlyup".equals(t) || "only_up_events".equals(t);
    }

    private static boolean isOnlyUp(String[] flags) {
        if (flags == null) {
            return false;
        }
        for (String f : flags) {
            if (isOnlyUpToken(f)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNoDeathCancelToken(String s) {
        if (s == null) {
            return false;
        }
        String t = s.trim().toLowerCase(Locale.ROOT);
        return "no_death_cancel".equals(t) || "nodeathcancel".equals(t)
                || "death_nocancel".equals(t) || "no_death".equals(t);
    }

    private static boolean isNoDeathCancel(String[] flags) {
        if (flags == null) {
            return false;
        }
        for (String f : flags) {
            if (isNoDeathCancelToken(f)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBypass(Effect e) {
        return isBypass(e.types) || isBypass(e.damageTags);
    }

    private static boolean bypassSource(DamageSource source) {
        return source instanceof FoxDamageSource && ((FoxDamageSource) source).isBypassEvents();
    }

    /** silent：原版 attackEntityFrom 照常，但伤害事件与本模组乘区全部跳过。 */
    private static boolean silentSource(DamageSource source) {
        return source instanceof FoxDamageSource && ((FoxDamageSource) source).isSilentEvents();
    }

    // ------------------------------------------------------------------
    // 直接写血（bypass / true / set）用到的反射：图腾、死亡音效、击杀记账字段
    // ------------------------------------------------------------------

    private static volatile java.lang.reflect.Method TOTEM_CHECK;
    private static volatile java.lang.reflect.Method DEATH_SOUND;
    private static volatile java.lang.reflect.Method SOUND_VOLUME;
    private static volatile java.lang.reflect.Method SOUND_PITCH;
    private static volatile java.lang.reflect.Field RECENTLY_HIT;
    private static volatile java.lang.reflect.Field ATTACKING_PLAYER;
    private static volatile boolean totemWarned;
    private static volatile boolean deathWarned;

    private static void setRecentlyHit(EntityLivingBase target, int value) {
        try {
            if (RECENTLY_HIT == null) {
                RECENTLY_HIT = net.minecraftforge.fml.common.ObfuscationReflectionHelper
                        .findField(EntityLivingBase.class, "recentlyHit");
                RECENTLY_HIT.setAccessible(true);
            }
            RECENTLY_HIT.setInt(target, value);
        } catch (Throwable ignored) {
        }
    }

    private static void setAttackingPlayer(EntityLivingBase target, EntityPlayer player) {
        try {
            if (ATTACKING_PLAYER == null) {
                ATTACKING_PLAYER = net.minecraftforge.fml.common.ObfuscationReflectionHelper
                        .findField(EntityLivingBase.class, "attackingPlayer");
                ATTACKING_PLAYER.setAccessible(true);
            }
            ATTACKING_PLAYER.set(target, player);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 复刻原版 {@code attackEntityFrom} 的击杀记账：经验、战利品 {@code wasRecentlyHit}、
     * 击杀统计/成就、仇恨都靠这组字段，直接写血时必须自己补，否则经验为 0、掉落按未击杀处理。
     */
    private static void attributeHit(EntityLivingBase target, DamageSource src) {
        Entity trueSource = src == null ? null : src.getTrueSource();
        if (trueSource == null) {
            return;
        }
        if (trueSource instanceof EntityLivingBase) {
            target.setRevengeTarget((EntityLivingBase) trueSource);
        }
        target.setLastAttackedEntity(trueSource);
        if (trueSource instanceof EntityPlayer) {
            setRecentlyHit(target, 100);
            setAttackingPlayer(target, (EntityPlayer) trueSource);
        } else if (trueSource instanceof net.minecraft.entity.passive.EntityTameable
                && ((net.minecraft.entity.passive.EntityTameable) trueSource).isTamed()) {
            // 原版：被驯服的宠物击杀也算玩家击杀（attackingPlayer 为 null）
            setRecentlyHit(target, 100);
            setAttackingPlayer(target, null);
        }
    }

    /**
     * 原版死亡收尾：先判不死图腾，没救回来才走 {@code onDeath}。
     * 直接写血的伤害跳过了 {@code attackEntityFrom}，这一段必须手工补。
     */
    private static void dieIfNeeded(EntityLivingBase target, DamageSource src) {
        if (target.getHealth() > 0.0F || target.isDead) {
            return;
        }
        if (checkTotem(target, src)) {
            return;
        }
        playDeathSound(target);
        target.onDeath(src);
    }

    private static void playDeathSound(EntityLivingBase target) {
        try {
            if (DEATH_SOUND == null) {
                // findMethod 第 3 个参数是返回类型，这里没有参数
                DEATH_SOUND = net.minecraftforge.fml.common.ObfuscationReflectionHelper.findMethod(
                        EntityLivingBase.class, "getDeathSound", SoundEvent.class);
                DEATH_SOUND.setAccessible(true);
            }
            Object sound = DEATH_SOUND.invoke(target);
            if (sound instanceof SoundEvent) {
                target.playSound((SoundEvent) sound, soundValue(SOUND_VOLUME, target, "getSoundVolume"),
                        soundValue(SOUND_PITCH, target, "getSoundPitch"));
            }
        } catch (Throwable t) {
            if (!deathWarned) {
                deathWarned = true;
                LOG.warn("[效果表] 反射读取死亡音效失败，直接写血的击杀将没有死亡音效：{}", rootMessage(t));
            }
        }
    }

    private static float soundValue(java.lang.reflect.Method cached, EntityLivingBase target, String name) {
        try {
            java.lang.reflect.Method method = cached;
            if (method == null) {
                method = net.minecraftforge.fml.common.ObfuscationReflectionHelper.findMethod(
                        EntityLivingBase.class, name, float.class);
                method.setAccessible(true);
                if ("getSoundVolume".equals(name)) {
                    SOUND_VOLUME = method;
                } else {
                    SOUND_PITCH = method;
                }
            }
            Object value = method.invoke(target);
            return value instanceof Number ? ((Number) value).floatValue() : 1.0F;
        } catch (Throwable t) {
            return 1.0F;
        }
    }

    private static boolean checkTotem(EntityLivingBase target, DamageSource src) {
        try {
            if (TOTEM_CHECK == null) {
                // 注意：1.12.2 的 findMethod 第 3 个参数是「返回类型」，不是第一个参数类型
                TOTEM_CHECK = net.minecraftforge.fml.common.ObfuscationReflectionHelper.findMethod(
                        EntityLivingBase.class, "checkTotemDeathProtection",
                        boolean.class, DamageSource.class);
                TOTEM_CHECK.setAccessible(true);
            }
            Object result = TOTEM_CHECK.invoke(target, src);
            return result instanceof Boolean && (Boolean) result;
        } catch (Throwable t) {
            if (!totemWarned) {
                totemWarned = true;
                LOG.warn("[效果表] 反射调用不死图腾判定失败，直接写血将无法被图腾救回：{}", rootMessage(t));
            }
            return false;
        }
    }

    /**
     * 无视事件监听的伤害：直接写生命值，不调用 {@code attackEntityFrom}。
     * 只用于主攻击的 {@code attackType} 标记了 bypass 时。
     */
    public static boolean applyBypassHit(EntityLivingBase attacker, Entity target,
                                         float damage, DamageSource source) {
        if (!(target instanceof EntityLivingBase)) {
            return target.attackEntityFrom(source, damage);
        }
        EntityLivingBase livingTarget = (EntityLivingBase) target;
        if (livingTarget.isDead || livingTarget.getHealth() <= 0.0F) {
            return false;
        }
        if (livingTarget instanceof EntityPlayer
                && ((EntityPlayer) livingTarget).capabilities.isCreativeMode
                && !source.canHarmInCreative()) {
            return false;
        }
        if (damage <= 0.0F) {
            return false;
        }
        directHealth(livingTarget, source, damage, false);
        if (attacker != null) {
            attacker.setLastAttackedEntity(livingTarget);
        }
        // 事件被跳过了，但“命中后”的东西（附加伤害/给物品/命中药水）手工补一次
        afterFinalDamage(livingTarget, source, damage);
        for (EventPriority priority : EventPriority.values()) {
            dispatchPotionHit(priority, livingTarget, source);
            dispatchPotionTaken(priority, livingTarget, source);
        }
        return true;
    }

    /**
     * 最终伤害结算后（LivingDamageEvent 一次）：追加独立附加伤害、给物品。
     */
    public static void afterFinalDamage(EntityLivingBase victim, DamageSource source, float amount) {
        if (victim == null || victim.world == null || victim.world.isRemote) {
            return;
        }
        if (EXTRA_DEPTH.get() > 0) {
            return;
        }
        Entity trueSourceEntity = source == null ? null : source.getTrueSource();
        EntityPlayer attacker = trueSourceEntity instanceof EntityPlayer ? (EntityPlayer) trueSourceEntity : null;
        EntityLivingBase trueSource = living(trueSourceEntity);
        if (attacker != null && !extraHit.isEmpty()) {
            dispatchExtra(extraHit, attacker, victim, source, amount, false, Phase.FINAL);
        }
        if (victim instanceof EntityPlayer && trueSource != null && trueSource != victim
                && !extraTaken.isEmpty()) {
            dispatchExtra(extraTaken, (EntityPlayer) victim, trueSource, source, amount, true, Phase.FINAL);
        }
        if (attacker != null) {
            dispatchGive("hit", attacker, victim);
        }
        if (victim instanceof EntityPlayer) {
            dispatchGive("taken", (EntityPlayer) victim, trueSource);
        }
    }

    /**
     * LivingHurtEvent 阶段（护甲/保护之前）追加的附加伤害：
     * 给「先手反击/抢先伤害」这种需要更早结算的写法用。
     */
    public static void extraAtHurt(EntityLivingBase victim, DamageSource source, float amount) {
        if (victim == null || victim.world == null || victim.world.isRemote) {
            return;
        }
        if (EXTRA_DEPTH.get() > 0) {
            return;
        }
        if (extraHit.isEmpty() && extraTaken.isEmpty()) {
            return;
        }
        Entity trueSourceEntity = source == null ? null : source.getTrueSource();
        EntityPlayer attacker = trueSourceEntity instanceof EntityPlayer ? (EntityPlayer) trueSourceEntity : null;
        EntityLivingBase trueSource = living(trueSourceEntity);
        if (attacker != null && !extraHit.isEmpty()) {
            dispatchExtra(extraHit, attacker, victim, source, amount, false, Phase.HURT);
        }
        if (victim instanceof EntityPlayer && trueSource != null && trueSource != victim
                && !extraTaken.isEmpty()) {
            dispatchExtra(extraTaken, (EntityPlayer) victim, trueSource, source, amount, true, Phase.HURT);
        }
    }

    /**
     * silent 伤害源跳过了 LivingHurt 事件（因此也跳过了本模组的 hurt 乘区与命中时药水触发）：
     * 这里把「命中时」的效果补一次。护甲/保护由原版 {@code damageEntity} 照常计算。
     */
    public static void silentHurt(EntityLivingBase victim, DamageSource source, float amount) {
        if (victim == null || victim.world == null || victim.world.isRemote) {
            return;
        }
        for (EventPriority priority : EventPriority.values()) {
            dispatchPotionHit(priority, victim, source);
            dispatchPotionTaken(priority, victim, source);
        }
        extraAtHurt(victim, source, amount);
    }

    /**
     * silent 伤害源跳过了 LivingDamage 事件：把「最终伤害后」的独立附加伤害/给物品补一次。
     */
    public static void silentFinal(EntityLivingBase victim, DamageSource source, float amount) {
        if (victim == null || victim.world == null || victim.world.isRemote) {
            return;
        }
        afterFinalDamage(victim, source, amount);
    }

    private static void dispatchExtra(List<Effect> list, EntityPlayer player, EntityLivingBase target,
                                      DamageSource source, float baseAmount, boolean taken, Phase wanted) {
        Map<String, Map<String, TraitIndex.Info>> cache = new HashMap<>();
        for (Effect e : list) {
            Phase effectPhase = e.phase == null ? Phase.FINAL : e.phase;
            if (effectPhase != wanted) {
                continue;
            }
            Map<String, TraitIndex.Info> index = cache.computeIfAbsent(e.source,
                    s -> TraitIndex.forSource(player, s));
            TraitIndex.Info info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            // 每个效果重新建上下文：附加伤害会嵌套 attackEntityFrom 并复用 ThreadLocal 上下文，
            // 若共用同一个 c，后面几条效果的伤害信息会被嵌套调用清空。
            EffectContext c = ctx(taken ? "damageTaken" : "damageDealt", "extra");
            fillGlobals(c, player);
            fillDamage(c, source, player, target);
            c.damage = baseAmount;
            c.original = baseAmount;
            c.trait = e.trait;
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            double amount = parseDouble(r);
            if (Double.isNaN(amount)) {
                continue;
            }
            applyExtraDamage(player, target, amount, e, source);
        }
    }

    private static void applyExtraDamage(EntityPlayer player, EntityLivingBase target,
                                         double amount, Effect e, DamageSource source) {
        if (target == null || target.isDead || target.getHealth() <= 0) {
            return;
        }
        EXTRA_DEPTH.set(EXTRA_DEPTH.get() + 1);
        try {
            DamageSource src = buildSource(player, e.damageTypeName, e.types, e.damageTags,
                    e.inheritSource, source);
            if ("true".equals(e.mode) || "set".equals(e.mode)) {
                if (target instanceof EntityPlayer
                        && ((EntityPlayer) target).capabilities.isCreativeMode
                        && !src.canHarmInCreative()) {
                    return;
                }
                if (target.isEntityInvulnerable(src)) {
                    return;
                }
                directHealth(target, src, amount, "set".equals(e.mode));
                if (e.invuln) {
                    target.hurtResistantTime = 0;
                }
            } else if (isBypass(e)) {
                // type/tags 里写了 bypass：直接写血，不触发任何事件/护甲
                if (target instanceof EntityPlayer
                        && ((EntityPlayer) target).capabilities.isCreativeMode
                        && !src.canHarmInCreative()) {
                    return;
                }
                directHealth(target, src, amount, false);
                if (e.invuln) {
                    target.hurtResistantTime = 0;
                }
            } else if (isSilent(e)) {
                // type/tags 里写了 silent：照常走 attackEntityFrom（动画/无敌帧/击退都正常），
                // 但事件和本模组乘区在钩子里被跳过
                target.hurtResistantTime = 0;
                target.attackEntityFrom(src, (float) Math.max(0.0, amount));
                if (e.invuln) {
                    target.hurtResistantTime = 0;
                }
            } else {
                // 先清无敌帧，保证这次附加伤害能打进去
                target.hurtResistantTime = 0;
                target.attackEntityFrom(src, (float) Math.max(0.0, amount));
                if (e.invuln) {
                    target.hurtResistantTime = 0;
                }
            }
        } catch (Throwable t) {
            LOG.warn("[效果表] {} 附加伤害执行失败：{}", e.where(), rootMessage(t));
        } finally {
            EXTRA_DEPTH.set(EXTRA_DEPTH.get() - 1);
        }
    }

    /**
     * 直接改生命值的伤害：绕过护甲/附魔/无敌帧，但补齐原版 {@code attackEntityFrom} 的收尾——
     * 仇恨/击杀记账（经验、掉落、统计）按正常玩家击杀算，不死图腾照常判定，
     * 死亡音效与 {@code onDeath} 流程不变（参考 Moar-TCon 粉碎强化的 trueDamage）。
     */
    private static void directHealth(EntityLivingBase target, DamageSource src,
                                     double amount, boolean setMode) {
        // 这是一条绕过 attackEntityFrom 的直接写血路径，手动压入伤害上下文，
        // 让被写血玩家（若 target 是玩家）的 health 阶段也能拿到攻击者/伤害标记。
        pushDamageContext(target, src);
        try {
            float old = target.getHealth();
            float after = setMode ? (float) amount : old - (float) amount;
            after = Math.max(0.0F, Math.min(after, target.getMaxHealth()));
            if (after == old) {
                return;
            }
            if (after < old) {
                attributeHit(target, src);
                target.getCombatTracker().trackDamage(src, old, old - after);
                target.setHealth(after);
                dieIfNeeded(target, src);
            } else {
                target.setHealth(after);
            }
        } finally {
            popDamageContext();
        }
    }

    /** 给物品：按 trigger 选一组效果。 */
    public static void dispatchGive(String trigger, EntityPlayer player, EntityLivingBase target) {
        List<Effect> list;
        switch (trigger) {
            case "taken": list = giveTaken; break;
            case "kill": list = giveKill; break;
            case "tick": list = giveTick; break;
            case "block": list = giveBlock; break;
            default: list = giveHit; break;
        }
        if (list.isEmpty() || player == null || player.world == null || player.world.isRemote) {
            return;
        }
        for (Effect e : list) {
            giveOne(e, player, target);
        }
    }

    private static void giveOne(Effect e, EntityPlayer player, EntityLivingBase target) {
        Map<String, TraitIndex.Info> index = TraitIndex.forSource(player, e.source);
        TraitIndex.Info info = infoOf(index, e.trait);
        if (info == null || info.level <= 0) {
            return;
        }
        EffectContext c = ctx("giveItem", e.trigger);
        fillGlobals(c, player);
        c.attacker = player;
        c.victim = target;
        fillVictim(c, target);
        fillCrit(c);
        c.trait = e.trait;
        applyInfo(c, info, index, e);
        String r = run(e, c);
        if (r == null) {
            return;
        }
        int countOverride = 0;
        if (!r.isEmpty()) {
            double v = parseDouble(r);
            if (!Double.isNaN(v) && v > 0) {
                countOverride = (int) v;
            }
        }
        ItemSpec.Entry chosen = ItemSpec.pick(e.items, RANDOM);
        ItemStack stack = chosen == null ? ItemStack.EMPTY : ItemSpec.parse(chosen.value, countOverride);
        if (stack.isEmpty()) {
            for (ItemSpec.Entry alt : e.items) {
                stack = ItemSpec.parse(alt.value, countOverride);
                if (!stack.isEmpty()) {
                    break;
                }
            }
        }
        if (stack.isEmpty()) {
            LOG.warn("[效果表] {} 物品解析失败（检查 id/meta/数量/SNBT）", e.where());
            return;
        }
        if (!player.inventory.addItemStackToInventory(stack)) {
            player.dropItem(stack, false);
        }
    }

    // ------------------------------------------------------------------
    // 面板属性注入 / 衰减阈值
    // ------------------------------------------------------------------

    public static boolean hasStatInject() {
        return !statInject.isEmpty();
    }

    /** 面板属性读时注入：返回注入后的值。 */
    public static double statInject(ItemStack stack, String stat, double base) {
        List<Effect> list = statInject.get(stat);
        if (list == null || list.isEmpty() || stack == null || stack.isEmpty()) {
            return base;
        }
        double position = base;
        for (Effect e : list) {
            TraitIndex.Info info = TraitIndex.forStack(stack, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            EffectContext c = ctx("toolStat", "");
            c.value = position;
            c.original = base;
            c.player = null;
            c.victim = null;
            fillStackStats(c, stack);
            c.trait = e.trait;
            Map<String, TraitIndex.Info> index = new HashMap<>();
            index.put(e.trait, info);
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            double v = parseDouble(r);
            if (!Double.isNaN(v)) {
                position = v;
            }
        }
        return position;
    }

    public static boolean hasCutoffEffects() {
        return !cutoffList.isEmpty();
    }

    public static float cutoff(ItemStack stack, float base) {
        if (cutoffList.isEmpty() || stack == null || stack.isEmpty()) {
            return base;
        }
        double position = base;
        for (Effect e : cutoffList) {
            TraitIndex.Info info = TraitIndex.forStack(stack, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            EffectContext c = ctx("damageCutoff", "");
            c.value = position;
            c.original = base;
            fillStackStats(c, stack);
            c.trait = e.trait;
            Map<String, TraitIndex.Info> index = new HashMap<>();
            index.put(e.trait, info);
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            double v = parseDouble(r);
            if (!Double.isNaN(v)) {
                position = v;
            }
        }
        return (float) position;
    }

    // ------------------------------------------------------------------
    // 属性修饰符
    // ------------------------------------------------------------------

    static final class AppliedAttr {
        IAttribute attribute;
        UUID uuid;
    }

    private static final Map<UUID, List<AppliedAttr>> APPLIED = new ConcurrentHashMap<>();

    /**
     * 按名字取玩家身上的属性实例（1.12.2 没有属性注册表，只能从玩家属性表里找）。
     * 名字用原版名（{@code generic.maxHealth}），大小写不敏感；其他模组加到玩家身上的属性也能找到。
     */
    static IAttributeInstance attributeInstance(EntityPlayer player, String name) {
        if (player == null || name == null || name.isEmpty()) {
            return null;
        }
        try {
            net.minecraft.entity.ai.attributes.AbstractAttributeMap map = player.getAttributeMap();
            if (map == null) {
                return null;
            }
            IAttributeInstance inst = map.getAttributeInstanceByName(name);
            if (inst == null && name.indexOf(':') >= 0) {
                inst = map.getAttributeInstanceByName(name.substring(name.indexOf(':') + 1));
            }
            return inst;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static final java.util.Set<String> WARNED_ATTRIBUTES = java.util.Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    public static synchronized void applyAttributes(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        List<AppliedAttr> old = APPLIED.remove(player.getUniqueID());
        if (old != null) {
            for (AppliedAttr a : old) {
                IAttributeInstance inst = player.getEntityAttribute(a.attribute);
                if (inst != null) {
                    inst.removeModifier(a.uuid);
                }
            }
        }
        if (attributeList.isEmpty()) {
            return;
        }
        List<AppliedAttr> added = new ArrayList<>();
        Map<String, Map<String, TraitIndex.Info>> cache = new HashMap<>();
        for (Effect e : attributeList) {
            IAttributeInstance probe = attributeInstance(player, e.attribute);
            if (probe == null) {
                if (WARNED_ATTRIBUTES.add(e.attribute)) {
                    LOG.warn("[效果表] {} 找不到属性 {}（该条效果跳过）", e.where(), e.attribute);
                }
                continue;
            }
            IAttribute attr = probe.getAttribute();
            if (e.perPiece) {
                List<ItemStack> stacks = sourceStacks(player, e.source);
                for (int slot = 0; slot < stacks.size(); slot++) {
                    ItemStack stack = stacks.get(slot);
                    TraitIndex.Info info = TraitIndex.forStack(stack, e.trait);
                    if (info == null || info.level <= 0) {
                        continue;
                    }
                    Double amount = attributeAmount(e, player, info, attr);
                    if (amount == null) {
                        continue;
                    }
                    UUID uuid = uuidFor(e.index, slot);
                    applyOne(player, attr, uuid, amount, e.operation, added);
                }
            } else {
                Map<String, TraitIndex.Info> index = cache.computeIfAbsent(e.source,
                        s -> TraitIndex.forSource(player, s));
                TraitIndex.Info info = infoOf(index, e.trait);
                if (info == null || info.level <= 0) {
                    continue;
                }
                Double amount = attributeAmount(e, player, info, attr);
                if (amount == null) {
                    continue;
                }
                applyOne(player, attr, uuidFor(e.index, 0), amount, e.operation, added);
            }
        }
        APPLIED.put(player.getUniqueID(), added);
    }

    private static void applyOne(EntityPlayer player, IAttribute attr, UUID uuid, double amount,
                                 int operation, List<AppliedAttr> added) {
        IAttributeInstance inst = player.getEntityAttribute(attr);
        if (inst == null) {
            return;
        }
        inst.removeModifier(uuid);
        inst.applyModifier(new AttributeModifier(uuid, "fox effect", amount, operation));
        AppliedAttr a = new AppliedAttr();
        a.attribute = attr;
        a.uuid = uuid;
        added.add(a);
    }

    private static Double attributeAmount(Effect e, EntityPlayer player, TraitIndex.Info info, IAttribute attr) {
        EffectContext c = ctx("attribute", "");
        fillGlobals(c, player);
        IAttributeInstance inst = player.getEntityAttribute(attr);
        c.value = inst == null ? 0.0 : inst.getAttributeValue();
        c.original = c.value;
        c.trait = e.trait;
        Map<String, TraitIndex.Info> index = new HashMap<>();
        index.put(e.trait, info);
        applyInfo(c, info, index, e);
        String r = run(e, c);
        if (r == null || r.isEmpty()) {
            return null;
        }
        double v = parseDouble(r);
        return Double.isNaN(v) ? null : v;
    }

    private static UUID uuidFor(int index, int slot) {
        return UUID.nameUUIDFromBytes(("foxeffect:" + index + ":" + slot).getBytes(StandardCharsets.UTF_8));
    }

    static List<ItemStack> sourceStacks(EntityPlayer player, String source) {
        List<ItemStack> list = new ArrayList<>();
        if (player == null) {
            return list;
        }
        if ("armor".equals(source) || "any".equals(source) || "all".equals(source)) {
            for (ItemStack stack : player.getArmorInventoryList()) {
                list.add(stack);
            }
        }
        if ("mainhand".equals(source) || "hand".equals(source) || "hands".equals(source)
                || "any".equals(source) || "all".equals(source)) {
            list.add(player.getHeldItemMainhand());
        }
        if ("offhand".equals(source) || "hand".equals(source) || "hands".equals(source)
                || "any".equals(source) || "all".equals(source)) {
            list.add(player.getHeldItemOffhand());
        }
        return list;
    }

    // ------------------------------------------------------------------
    // 跨 tick 计数器（脚本 e.counter / e.counterSet / e.counterReset）
    // ------------------------------------------------------------------

    /** 玩家 UUID → (词条 id + key → 计数器)。只在服务端内存里，退出登录时清掉。 */
    private static final Map<UUID, Map<String, long[]>> COUNTERS = new ConcurrentHashMap<>();

    /** 作用域 = 词条 id + \u0001 + key，不同词条的同名 key 互不影响。 */
    private static String counterScope(String trait, String key) {
        return (trait == null ? "" : trait) + '\u0001' + key;
    }

    private static long[] counterBox(EntityPlayer player, String trait, String key, boolean create) {
        if (player == null || key == null || key.isEmpty()) {
            return null;
        }
        UUID id = player.getUniqueID();
        if (id == null) {
            return null;
        }
        Map<String, long[]> map = COUNTERS.get(id);
        if (map == null && create) {
            map = new ConcurrentHashMap<>();
            Map<String, long[]> old = COUNTERS.putIfAbsent(id, map);
            if (old != null) {
                map = old;
            }
        }
        if (map == null) {
            return null;
        }
        String scope = counterScope(trait, key);
        long[] box = map.get(scope);
        if (box == null && create) {
            long[] fresh = new long[1];
            long[] old = map.putIfAbsent(scope, fresh);
            box = old != null ? old : fresh;
        }
        return box;
    }

    static long counterGet(EntityPlayer player, String trait, String key) {
        long[] box = counterBox(player, trait, key, false);
        return box == null ? 0L : box[0];
    }

    static long counterAdd(EntityPlayer player, String trait, String key, long delta) {
        long[] box = counterBox(player, trait, key, true);
        if (box == null) {
            return 0L;
        }
        synchronized (box) {
            box[0] += delta;
            return box[0];
        }
    }

    static long counterSet(EntityPlayer player, String trait, String key, long value) {
        long[] box = counterBox(player, trait, key, true);
        if (box == null) {
            return 0L;
        }
        synchronized (box) {
            box[0] = value;
            return box[0];
        }
    }

    static void counterReset(EntityPlayer player, String trait, String key) {
        if (player == null || key == null || key.isEmpty()) {
            return;
        }
        UUID id = player.getUniqueID();
        if (id == null) {
            return;
        }
        Map<String, long[]> map = COUNTERS.get(id);
        if (map != null) {
            map.remove(counterScope(trait, key));
        }
    }

    // ---------------- 按敌人隔离的计数器（自动清理） ----------------

    /** 某只敌人多久没被访问就回收（tick，12000 = 10 分钟）。 */
    private static final long VICTIM_COUNTER_TTL = 12000L;

    /** player UUID → (victim UUID → (trait + key → [值, 最后写入 tick]))。 */
    private static final Map<UUID, Map<String, Map<String, long[]>>> VICTIM_COUNTERS = new ConcurrentHashMap<>();

    private static long nowTick(EntityPlayer player) {
        if (player == null) {
            return 0L;
        }
        return player.world == null ? player.ticksExisted : player.world.getTotalWorldTime();
    }

    private static Map<String, long[]> victimBucket(EntityPlayer player, String victimUid, boolean create) {
        if (player == null || victimUid == null || victimUid.isEmpty()) {
            return null;
        }
        UUID id = player.getUniqueID();
        if (id == null) {
            return null;
        }
        Map<String, Map<String, long[]>> victims = VICTIM_COUNTERS.get(id);
        if (victims == null) {
            if (!create) {
                return null;
            }
            victims = new ConcurrentHashMap<>();
            Map<String, Map<String, long[]>> old = VICTIM_COUNTERS.putIfAbsent(id, victims);
            if (old != null) {
                victims = old;
            }
        }
        Map<String, long[]> bucket = victims.get(victimUid);
        if (bucket == null) {
            if (!create) {
                return null;
            }
            bucket = new ConcurrentHashMap<>();
            Map<String, long[]> old = victims.putIfAbsent(victimUid, bucket);
            if (old != null) {
                bucket = old;
            }
        }
        return bucket;
    }

    private static long[] victimBox(EntityPlayer player, String victimUid, String trait, String key,
                                    boolean create) {
        if (key == null || key.isEmpty()) {
            return null;
        }
        Map<String, long[]> bucket = victimBucket(player, victimUid, create);
        if (bucket == null) {
            return null;
        }
        String scope = counterScope(trait, key);
        long[] box = bucket.get(scope);
        if (box == null && create) {
            long[] fresh = new long[]{0L, nowTick(player)};
            long[] old = bucket.putIfAbsent(scope, fresh);
            box = old != null ? old : fresh;
        }
        return box;
    }

    static long victimCounterGet(EntityPlayer player, String trait, String victimUid, String key) {
        long[] box = victimBox(player, victimUid, trait, key, false);
        if (box == null) {
            return 0L;
        }
        synchronized (box) {
            return box[0];
        }
    }

    static long victimCounterAdd(EntityPlayer player, String trait, String victimUid, String key, long delta) {
        long[] box = victimBox(player, victimUid, trait, key, true);
        if (box == null) {
            return 0L;
        }
        synchronized (box) {
            box[0] += delta;
            box[1] = nowTick(player);
            return box[0];
        }
    }

    static long victimCounterSet(EntityPlayer player, String trait, String victimUid, String key, long value) {
        long[] box = victimBox(player, victimUid, trait, key, true);
        if (box == null) {
            return 0L;
        }
        synchronized (box) {
            box[0] = value;
            box[1] = nowTick(player);
            return box[0];
        }
    }

    static void victimCounterReset(EntityPlayer player, String trait, String victimUid, String key) {
        if (player == null || victimUid == null || victimUid.isEmpty() || key == null || key.isEmpty()) {
            return;
        }
        UUID id = player.getUniqueID();
        if (id == null) {
            return;
        }
        Map<String, Map<String, long[]>> victims = VICTIM_COUNTERS.get(id);
        if (victims == null) {
            return;
        }
        Map<String, long[]> bucket = victims.get(victimUid);
        if (bucket != null) {
            bucket.remove(counterScope(trait, key));
        }
    }

    /** 定期回收长时间没写入的敌人计数（玩家 tick 里每 100 tick 调一次）。 */
    private static void purgeVictimCounters(EntityPlayer player, long now) {
        UUID id = player.getUniqueID();
        if (id == null) {
            return;
        }
        Map<String, Map<String, long[]>> victims = VICTIM_COUNTERS.get(id);
        if (victims == null) {
            return;
        }
        for (Iterator<Map.Entry<String, Map<String, long[]>>> it = victims.entrySet().iterator(); it.hasNext(); ) {
            Map<String, long[]> bucket = it.next().getValue();
            bucket.entrySet().removeIf(en -> {
                long[] b = en.getValue();
                synchronized (b) {
                    return now - b[1] > VICTIM_COUNTER_TTL;
                }
            });
            if (bucket.isEmpty()) {
                it.remove();
            }
        }
    }

    /** 敌人死亡时清掉他与所有玩家的计数（由 LivingDeathEvent 调用）。 */
    public static void clearVictimCounters(EntityLivingBase victim) {
        if (victim == null) {
            return;
        }
        UUID id = victim.getUniqueID();
        if (id == null) {
            return;
        }
        String uid = id.toString();
        for (Map<String, Map<String, long[]>> victims : VICTIM_COUNTERS.values()) {
            victims.remove(uid);
        }
    }

    // ---------------- 按攻击者隔离的计数器（自动清理） ----------------

    /** 某个攻击者多久没被访问就回收（tick，12000 = 10 分钟）。 */
    private static final long ATTACKER_COUNTER_TTL = 12000L;

    /** player UUID → (attacker UUID → (trait + key → [值, 最后写入 tick]))。 */
    private static final Map<UUID, Map<String, Map<String, long[]>>> ATTACKER_COUNTERS = new ConcurrentHashMap<>();

    private static Map<String, long[]> attackerBucket(EntityPlayer player, String attackerUid, boolean create) {
        if (player == null || attackerUid == null || attackerUid.isEmpty()) {
            return null;
        }
        UUID id = player.getUniqueID();
        if (id == null) {
            return null;
        }
        Map<String, Map<String, long[]>> attackers = ATTACKER_COUNTERS.get(id);
        if (attackers == null) {
            if (!create) {
                return null;
            }
            attackers = new ConcurrentHashMap<>();
            Map<String, Map<String, long[]>> old = ATTACKER_COUNTERS.putIfAbsent(id, attackers);
            if (old != null) {
                attackers = old;
            }
        }
        Map<String, long[]> bucket = attackers.get(attackerUid);
        if (bucket == null) {
            if (!create) {
                return null;
            }
            bucket = new ConcurrentHashMap<>();
            Map<String, long[]> old = attackers.putIfAbsent(attackerUid, bucket);
            if (old != null) {
                bucket = old;
            }
        }
        return bucket;
    }

    private static long[] attackerBox(EntityPlayer player, String attackerUid, String trait, String key,
                                      boolean create) {
        if (key == null || key.isEmpty()) {
            return null;
        }
        Map<String, long[]> bucket = attackerBucket(player, attackerUid, create);
        if (bucket == null) {
            return null;
        }
        String scope = counterScope(trait, key);
        long[] box = bucket.get(scope);
        if (box == null && create) {
            long[] fresh = new long[]{0L, nowTick(player)};
            long[] old = bucket.putIfAbsent(scope, fresh);
            box = old != null ? old : fresh;
        }
        return box;
    }

    static long attackerCounterGet(EntityPlayer player, String trait, String attackerUid, String key) {
        long[] box = attackerBox(player, attackerUid, trait, key, false);
        if (box == null) {
            return 0L;
        }
        synchronized (box) {
            return box[0];
        }
    }

    static long attackerCounterAdd(EntityPlayer player, String trait, String attackerUid, String key, long delta) {
        long[] box = attackerBox(player, attackerUid, trait, key, true);
        if (box == null) {
            return 0L;
        }
        synchronized (box) {
            box[0] += delta;
            box[1] = nowTick(player);
            return box[0];
        }
    }

    static long attackerCounterSet(EntityPlayer player, String trait, String attackerUid, String key, long value) {
        long[] box = attackerBox(player, attackerUid, trait, key, true);
        if (box == null) {
            return 0L;
        }
        synchronized (box) {
            box[0] = value;
            box[1] = nowTick(player);
            return box[0];
        }
    }

    static void attackerCounterReset(EntityPlayer player, String trait, String attackerUid, String key) {
        if (player == null || attackerUid == null || attackerUid.isEmpty() || key == null || key.isEmpty()) {
            return;
        }
        UUID id = player.getUniqueID();
        if (id == null) {
            return;
        }
        Map<String, Map<String, long[]>> attackers = ATTACKER_COUNTERS.get(id);
        if (attackers == null) {
            return;
        }
        Map<String, long[]> bucket = attackers.get(attackerUid);
        if (bucket != null) {
            bucket.remove(counterScope(trait, key));
        }
    }

    /** 定期回收长时间没写入的攻击者计数（玩家 tick 里每 100 tick 调一次）。 */
    private static void purgeAttackerCounters(EntityPlayer player, long now) {
        UUID id = player.getUniqueID();
        if (id == null) {
            return;
        }
        Map<String, Map<String, long[]>> attackers = ATTACKER_COUNTERS.get(id);
        if (attackers == null) {
            return;
        }
        for (Iterator<Map.Entry<String, Map<String, long[]>>> it = attackers.entrySet().iterator(); it.hasNext(); ) {
            Map<String, long[]> bucket = it.next().getValue();
            bucket.entrySet().removeIf(en -> {
                long[] b = en.getValue();
                synchronized (b) {
                    return now - b[1] > ATTACKER_COUNTER_TTL;
                }
            });
            if (bucket.isEmpty()) {
                it.remove();
            }
        }
    }

    /** 攻击者死亡时清掉它与所有玩家的计数（由 LivingDeathEvent 调用）。 */
    public static void clearAttackerCounters(EntityLivingBase attacker) {
        if (attacker == null) {
            return;
        }
        UUID id = attacker.getUniqueID();
        if (id == null) {
            return;
        }
        String uid = id.toString();
        for (Map<String, Map<String, long[]>> attackers : ATTACKER_COUNTERS.values()) {
            attackers.remove(uid);
        }
    }

    /** 玩家退出登录时清掉计数器/自己施加的药水/属性修饰符记录，避免内存残留。 */
    public static void clearPlayerState(EntityPlayer player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueID();
        if (id == null) {
            return;
        }
        COUNTERS.remove(id);
        SELF_POTIONS.remove(id);
        APPLIED.remove(id);
        VICTIM_COUNTERS.remove(id);
        ATTACKER_COUNTERS.remove(id);
    }

    // ------------------------------------------------------------------
    // 药水
    // ------------------------------------------------------------------

    static final class AppliedPotion {
        Potion potion;
        int amplifier;
    }

    private static final Map<UUID, Map<Integer, AppliedPotion>> SELF_POTIONS = new ConcurrentHashMap<>();

    public static void tickPlayer(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        if (!VICTIM_COUNTERS.isEmpty() && player.ticksExisted % 100 == 0) {
            purgeVictimCounters(player, player.world.getTotalWorldTime());
        }
        if (!ATTACKER_COUNTERS.isEmpty() && player.ticksExisted % 100 == 0) {
            purgeAttackerCounters(player, player.world.getTotalWorldTime());
        }
        if (potionSelfAdd.isEmpty() && potionSelfRemove.isEmpty()
                && potionSelfEdit.isEmpty() && giveTick.isEmpty()) {
            return;
        }
        for (Effect e : potionSelfAdd) {
            long interval = Math.max(1L, e.interval);
            if (player.ticksExisted % interval != 0) {
                continue;
            }
            Map<String, TraitIndex.Info> index = TraitIndex.forSource(player, e.source);
            TraitIndex.Info info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                cleanupSelfPotion(player, e.index);
                continue;
            }
            EffectContext c = ctx("potionAdd", "tick");
            fillGlobals(c, player);
            c.trait = e.trait;
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            String[] parts = r.split(";");
            if (parts.length < 2) {
                continue;
            }
            double duration = parseDouble(parts[0]) + e.durationPerLevel * info.level;
            double amplifier = parseDouble(parts[1]) + e.amplifierPerLevel * info.level;
            if (Double.isNaN(duration) || Double.isNaN(amplifier) || duration <= 0) {
                continue;
            }
            Potion potion = EffectContext.potionOf(e.potion);
            if (potion == null) {
                continue;
            }
            int dur = (int) Math.min(Integer.MAX_VALUE, duration);
            int amp = (int) amplifier;
            if (e.overwrite) {
                // 覆盖写法：先移除再挂，保证时长/等级按本次返回值刷新
                player.removePotionEffect(potion);
            }
            player.addPotionEffect(new PotionEffect(potion, dur, amp));
            AppliedPotion applied = new AppliedPotion();
            applied.potion = potion;
            applied.amplifier = amp;
            SELF_POTIONS.computeIfAbsent(player.getUniqueID(), k -> new ConcurrentHashMap<>())
                    .put(e.index, applied);
        }
        for (Effect e : potionSelfRemove) {
            long interval = Math.max(1L, e.interval);
            if (player.ticksExisted % interval != 0) {
                continue;
            }
            Map<String, TraitIndex.Info> index = TraitIndex.forSource(player, e.source);
            TraitIndex.Info info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            Potion potion = EffectContext.potionOf(e.potion);
            if (potion == null) {
                continue;
            }
            EffectContext c = ctx("potionRemove", "tick");
            fillGlobals(c, player);
            c.trait = e.trait;
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            double flag = parseDouble(r.split(";")[0]);
            if (!Double.isNaN(flag) && flag > 0) {
                player.removePotionEffect(potion);
            }
        }
        for (Effect e : potionSelfEdit) {
            long interval = Math.max(1L, e.interval);
            if (player.ticksExisted % interval != 0) {
                continue;
            }
            Map<String, TraitIndex.Info> index = TraitIndex.forSource(player, e.source);
            TraitIndex.Info info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            applyPotionEdit(e, player, player, null, index, info);
        }
        for (Effect e : giveTick) {
            long interval = Math.max(1L, e.interval);
            if (player.ticksExisted % interval == 0) {
                giveOne(e, player, null);
            }
        }
    }

    private static void cleanupSelfPotion(EntityPlayer player, int index) {
        Map<Integer, AppliedPotion> map = SELF_POTIONS.get(player.getUniqueID());
        if (map == null) {
            return;
        }
        AppliedPotion applied = map.remove(index);
        if (applied == null) {
            return;
        }
        PotionEffect active = player.getActivePotionEffect(applied.potion);
        if (active != null && active.getAmplifier() == applied.amplifier) {
            player.removePotionEffect(applied.potion);
        }
    }

    /** 命中时施加/驱散药水：target=enemy 作用在被打者，target=self 作用在玩家（每个优先级桶调用一次）。 */
    public static void dispatchPotionHit(EventPriority priority, EntityLivingBase victim, DamageSource source) {
        if (victim == null || victim.world == null || victim.world.isRemote || source == null) {
            return;
        }
        EntityLivingBase attacker = living(source.getTrueSource());
        if (!(attacker instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) attacker;
        List<Effect> adds = potionHitAdd.get(priority);
        if (adds != null && !adds.isEmpty()) {
            for (Effect e : adds) {
                if (e.priority != priority) {
                    continue;
                }
                Map<String, TraitIndex.Info> index = TraitIndex.forSource(player, e.source);
                TraitIndex.Info info = infoOf(index, e.trait);
                if (info == null || info.level <= 0) {
                    continue;
                }
                EffectContext c = ctx("potionAdd", "hit");
                fillGlobals(c, player);
                fillDamage(c, source, attacker, victim);
                c.trait = e.trait;
                applyInfo(c, info, index, e);
                String r = run(e, c);
                if (r == null || r.isEmpty()) {
                    continue;
                }
                String[] parts = r.split(";");
                if (parts.length < 2) {
                    continue;
                }
                double duration = parseDouble(parts[0]) + e.durationPerLevel * info.level;
                double amplifier = parseDouble(parts[1]) + e.amplifierPerLevel * info.level;
                if (Double.isNaN(duration) || Double.isNaN(amplifier) || duration <= 0) {
                    continue;
                }
                Potion potion = EffectContext.potionOf(e.potion);
                if (potion == null) {
                    continue;
                }
                EntityLivingBase target = e.target.equals("self") ? player : victim;
                if (target == null || target.world == null || target.world.isRemote) {
                    continue;
                }
                PotionEffect old = target.getActivePotionEffect(potion);
                if (e.overwrite) {
                    target.removePotionEffect(potion);
                    old = null;
                }
                if (old == null || old.getAmplifier() < (int) amplifier) {
                    target.addPotionEffect(new PotionEffect(potion,
                            (int) Math.min(Integer.MAX_VALUE, duration), (int) amplifier));
                }
            }
        }
        List<Effect> removes = potionHitRemove.get(priority);
        if (removes != null && !removes.isEmpty()) {
            for (Effect e : removes) {
                if (e.priority != priority) {
                    continue;
                }
                Map<String, TraitIndex.Info> index = TraitIndex.forSource(player, e.source);
                TraitIndex.Info info = infoOf(index, e.trait);
                if (info == null || info.level <= 0) {
                    continue;
                }
                EffectContext c = ctx("potionRemove", "hit");
                fillGlobals(c, player);
                fillDamage(c, source, attacker, victim);
                c.trait = e.trait;
                applyInfo(c, info, index, e);
                String r = run(e, c);
                if (r == null || r.isEmpty()) {
                    continue;
                }
                double flag = parseDouble(r.split(";")[0]);
                Potion potion = EffectContext.potionOf(e.potion);
                EntityLivingBase target = e.target.equals("self") ? player : victim;
                if (potion != null && target != null && !Double.isNaN(flag) && flag > 0) {
                    target.removePotionEffect(potion);
                }
            }
        }
        List<Effect> edits = potionHitEdit.get(priority);
        if (edits != null && !edits.isEmpty()) {
            for (Effect e : edits) {
                if (e.priority != priority) {
                    continue;
                }
                Map<String, TraitIndex.Info> index = TraitIndex.forSource(player, e.source);
                TraitIndex.Info info = infoOf(index, e.trait);
                if (info == null || info.level <= 0) {
                    continue;
                }
                EntityLivingBase target = e.target.equals("self") ? player : victim;
                applyPotionEdit(e, player, target, source, index, info);
            }
        }
    }

    /**
     * 受击时施加/驱散药水：受害者是玩家时按被打侧词条（护甲 / 手持）生效。
     *
     * <p>{@code target:"self"} 作用在玩家自己身上，{@code target:"enemy"} 作用在攻击者身上——
     * 攻击者可以是怪物，**不要求**是玩家（这与命中侧的 {@link #dispatchPotionHit} 不同，
     * 那条路径要求 {@code source.getTrueSource()} 是玩家）。
     *
     * <p>每个优先级桶调用一次；没有攻击者（摔落 / 毒 / 爆炸等无来源伤害）时 enemy 目标直接跳过。
     */
    public static void dispatchPotionTaken(EventPriority priority, EntityLivingBase victim, DamageSource source) {
        if (!(victim instanceof EntityPlayer) || victim.world == null || victim.world.isRemote || source == null) {
            return;
        }
        if (potionTakenAdd.get(priority).isEmpty() && potionTakenRemove.get(priority).isEmpty()
                && potionTakenEdit.get(priority).isEmpty()) {
            return;
        }
        EntityPlayer player = (EntityPlayer) victim;
        EntityLivingBase attacker = living(source.getTrueSource());
        if (attacker == victim) {
            attacker = null;
        }
        for (Effect e : potionTakenAdd.get(priority)) {
            if (e.priority != priority) {
                continue;
            }
            Map<String, TraitIndex.Info> index = TraitIndex.forSource(player, e.source);
            TraitIndex.Info info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            EntityLivingBase target = e.target.equals("self") ? player : attacker;
            if (target == null || target.world == null || target.world.isRemote) {
                continue;
            }
            EffectContext c = ctx("potionAdd", "taken");
            fillGlobals(c, player);
            fillDamage(c, source, attacker, victim);
            c.trait = e.trait;
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            String[] parts = r.split(";");
            if (parts.length < 2) {
                continue;
            }
            double duration = parseDouble(parts[0]) + e.durationPerLevel * info.level;
            double amplifier = parseDouble(parts[1]) + e.amplifierPerLevel * info.level;
            if (Double.isNaN(duration) || Double.isNaN(amplifier) || duration <= 0) {
                continue;
            }
            Potion potion = EffectContext.potionOf(e.potion);
            if (potion == null) {
                continue;
            }
            PotionEffect old = target.getActivePotionEffect(potion);
            if (e.overwrite) {
                target.removePotionEffect(potion);
                old = null;
            }
            if (old == null || old.getAmplifier() < (int) amplifier) {
                target.addPotionEffect(new PotionEffect(potion,
                        (int) Math.min(Integer.MAX_VALUE, duration), (int) amplifier));
            }
        }
        for (Effect e : potionTakenRemove.get(priority)) {
            if (e.priority != priority) {
                continue;
            }
            Map<String, TraitIndex.Info> index = TraitIndex.forSource(player, e.source);
            TraitIndex.Info info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            EntityLivingBase target = e.target.equals("self") ? player : attacker;
            if (target == null || target.world == null || target.world.isRemote) {
                continue;
            }
            EffectContext c = ctx("potionRemove", "taken");
            fillGlobals(c, player);
            fillDamage(c, source, attacker, victim);
            c.trait = e.trait;
            applyInfo(c, info, index, e);
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            double flag = parseDouble(r.split(";")[0]);
            Potion potion = EffectContext.potionOf(e.potion);
            if (potion != null && !Double.isNaN(flag) && flag > 0) {
                target.removePotionEffect(potion);
            }
        }
        for (Effect e : potionTakenEdit.get(priority)) {
            if (e.priority != priority) {
                continue;
            }
            Map<String, TraitIndex.Info> index = TraitIndex.forSource(player, e.source);
            TraitIndex.Info info = infoOf(index, e.trait);
            if (info == null || info.level <= 0) {
                continue;
            }
            EntityLivingBase target = e.target.equals("self") ? player : attacker;
            if (target == null || target.world == null || target.world.isRemote) {
                continue;
            }
            applyPotionEdit(e, player, target, source, index, info);
        }
    }

    /**
     * 直接改写目标身上已有的药水：按 filter 选中，脚本对每个药水返回
     * {@code [新时长, 新等级]}；时长 ≤ 0 表示移除。
     */
    private static void applyPotionEdit(Effect e, EntityPlayer player, EntityLivingBase target,
                                        DamageSource source,
                                        Map<String, TraitIndex.Info> index, TraitIndex.Info info) {
        if (target == null || target.world == null || target.world.isRemote) {
            return;
        }
        List<PotionEffect> active = new ArrayList<>(target.getActivePotionEffects());
        if (active.isEmpty()) {
            return;
        }
        for (PotionEffect pe : active) {
            if (pe == null || pe.getPotion() == null || !potionMatches(e.potionFilter, pe.getPotion())) {
                continue;
            }
            EffectContext c = ctx("potionEdit", e.trigger);
            fillGlobals(c, player);
            if (source != null) {
                fillDamage(c, source, player, target);
            } else {
                c.attacker = player;
                c.victim = target;
                fillVictim(c, target);
                fillCrit(c);
            }
            c.trait = e.trait;
            applyInfo(c, info, index, e);
            c.potionId = idOfPotion(pe.getPotion());
            c.potionDuration = pe.getDuration();
            c.potionAmplifier = pe.getAmplifier();
            c.potionHarmful = pe.getPotion().isBadEffect();
            c.potionBeneficial = pe.getPotion().isBeneficial();
            String r = run(e, c);
            if (r == null || r.isEmpty()) {
                continue;
            }
            String[] parts = r.split(";");
            if (parts.length < 2) {
                continue;
            }
            double duration = parseDouble(parts[0]);
            double amplifier = parseDouble(parts[1]);
            if (Double.isNaN(duration) || Double.isNaN(amplifier)) {
                continue;
            }
            int newDuration = (int) duration;
            int newAmplifier = (int) amplifier;
            if (newDuration <= 0) {
                target.removePotionEffect(pe.getPotion());
                continue;
            }
            if (newDuration == pe.getDuration() && newAmplifier == pe.getAmplifier()) {
                continue;
            }
            // 原版 addPotionEffect 只在更强时覆盖，改时长/降等级必须先移除
            target.removePotionEffect(pe.getPotion());
            target.addPotionEffect(new PotionEffect(pe.getPotion(), newDuration, newAmplifier,
                    pe.getIsAmbient(), pe.doesShowParticles()));
        }
    }

    private static boolean potionMatches(String filter, Potion potion) {
        if (filter == null || filter.isEmpty() || "all".equalsIgnoreCase(filter)) {
            return true;
        }
        String id = idOfPotion(potion);
        ResourceLocation key = potion.getRegistryName();
        String path = key == null ? "" : key.getPath();
        for (String f : filter.split("[,;|]")) {
            String t = f.trim().toLowerCase(Locale.ROOT);
            if (t.isEmpty() || "all".equals(t)) {
                return true;
            }
            if ("harmful".equals(t) || "bad".equals(t) || "debuff".equals(t)) {
                if (potion.isBadEffect()) {
                    return true;
                }
                continue;
            }
            if ("beneficial".equals(t) || "good".equals(t) || "buff".equals(t)) {
                if (potion.isBeneficial()) {
                    return true;
                }
                continue;
            }
            if ("neutral".equals(t)) {
                if (!potion.isBadEffect() && !potion.isBeneficial()) {
                    return true;
                }
                continue;
            }
            if (t.equalsIgnoreCase(id) || t.equalsIgnoreCase(path)
                    || ("minecraft:" + t).equalsIgnoreCase(id)) {
                return true;
            }
        }
        return false;
    }

    private static String idOfPotion(Potion potion) {
        ResourceLocation key = potion.getRegistryName();
        return key == null ? potion.getName() : key.toString();
    }

    // ------------------------------------------------------------------
    // 面板属性「真改 NBT」模式
    // ------------------------------------------------------------------

    /** 设备变化/登录/重载时重算 nbt 模式的面板属性（幂等，带原始值记录）。 */
    public static void applyNbtStats(EntityPlayer player) {
        if (player == null || player.world == null || player.world.isRemote || statNbt.isEmpty()) {
            return;
        }
        for (Effect e : statNbt) {
            List<ItemStack> stacks = sourceStacks(player, e.source);
            for (ItemStack stack : stacks) {
                if (stack == null || stack.isEmpty() || stack.getTagCompound() == null) {
                    continue;
                }
                applyNbtStat(player, stack, e);
            }
        }
    }

    private static void applyNbtStat(EntityPlayer player, ItemStack stack, Effect e) {
        TraitIndex.Info info = TraitIndex.forStack(stack, e.trait);
        String key = e.trait + "|" + e.stat;
        NBTTagCompound root = stack.getTagCompound();
        if (root == null) {
            return;
        }
        NBTTagCompound store = root.getCompoundTag("FoxEffects");
        NBTTagCompound state = store.getCompoundTag(key);
        double current = readStat(stack, e.stat);

        if (info == null || info.level <= 0) {
            // 词条没了：把基值写回去
            if (state.hasKey("base")) {
                writeStat(stack, e.stat, state.getDouble("base"));
                store.removeTag(key);
                root.setTag("FoxEffects", store);
            }
            return;
        }

        double base;
        if (state.hasKey("written") && Math.abs(current - state.getDouble("written")) < 1e-4) {
            base = state.getDouble("base");
        } else {
            // 首次或外部改过面板：以当前值为新基
            base = current;
        }

        EffectContext c = ctx("toolStat", "");
        c.value = base;
        c.original = base;
        fillStackStats(c, stack);
        c.trait = e.trait;
        Map<String, TraitIndex.Info> index = new HashMap<>();
        index.put(e.trait, info);
        applyInfo(c, info, index, e);
        String r = run(e, c);
        if (r == null || r.isEmpty()) {
            return;
        }
        double out = parseDouble(r);
        if (Double.isNaN(out)) {
            return;
        }

        // 写之前先快照旧属性修饰符，写完再重挂（手持/护甲属性不会自动刷新）
        EntityEquipmentSlot slot = slotOf(player, stack);
        com.google.common.collect.Multimap<String, AttributeModifier> oldMods = null;
        if (slot != null) {
            oldMods = stack.getAttributeModifiers(slot);
        }

        writeStat(stack, e.stat, out);

        if (oldMods != null) {
            player.getAttributeMap().removeAttributeModifiers(oldMods);
            player.getAttributeMap().applyAttributeModifiers(stack.getAttributeModifiers(slot));
        }

        state = new NBTTagCompound();
        state.setDouble("base", base);
        state.setLong("level", info.level);
        state.setDouble("written", out);
        store.setTag(key, state);
        root.setTag("FoxEffects", store);
    }

    private static EntityEquipmentSlot slotOf(EntityPlayer player, ItemStack stack) {
        if (stack == player.getHeldItemMainhand()) {
            return EntityEquipmentSlot.MAINHAND;
        }
        if (stack == player.getHeldItemOffhand()) {
            return EntityEquipmentSlot.OFFHAND;
        }
        for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
            if (slot.getSlotType() == EntityEquipmentSlot.Type.ARMOR
                    && player.getItemStackFromSlot(slot) == stack) {
                return slot;
            }
        }
        return null;
    }

    private static double readStat(ItemStack stack, String stat) {
        NBTTagCompound tag = TagUtil.getToolTag(stack);
        switch (stat) {
            case "durability":
                return tag.getInteger("Durability");
            case "harvestLevel":
                return tag.getInteger("HarvestLevel");
            case "attack":
                return tag.getFloat("Attack");
            case "miningSpeed":
                return tag.getFloat("MiningSpeed");
            case "attackSpeed":
                return tag.getFloat("AttackSpeedMultiplier");
            case "defense":
                return tag.getFloat("Defense");
            case "toughness":
                return tag.getFloat("Toughness");
            case "drawSpeed":
                return tag.getFloat("DrawSpeed");
            case "range":
                return tag.getFloat("Range");
            case "bonusDamage":
                return tag.getFloat("ProjectileBonusDamage");
            default:
                return 0.0;
        }
    }

    private static void writeStat(ItemStack stack, String stat, double value) {
        NBTTagCompound tag = TagUtil.getToolTag(stack);
        switch (stat) {
            case "durability": {
                int max = (int) Math.max(1.0, Math.round(value));
                tag.setInteger("Durability", max);
                // 当前耐久夹到新上限
                NBTTagCompound root = stack.getTagCompound();
                if (root != null && root.hasKey("Durability")) {
                    int cur = root.getInteger("Durability");
                    if (cur > max) {
                        root.setInteger("Durability", max);
                    }
                }
                break;
            }
            case "harvestLevel":
                tag.setInteger("HarvestLevel", (int) Math.round(value));
                break;
            case "attack":
                tag.setFloat("Attack", (float) value);
                break;
            case "miningSpeed":
                tag.setFloat("MiningSpeed", (float) value);
                break;
            case "attackSpeed":
                tag.setFloat("AttackSpeedMultiplier", (float) value);
                break;
            case "defense":
                tag.setFloat("Defense", (float) value);
                break;
            case "toughness":
                tag.setFloat("Toughness", (float) value);
                break;
            case "drawSpeed":
                tag.setFloat("DrawSpeed", (float) Math.max(0.001, value));
                break;
            case "range":
                tag.setFloat("Range", (float) Math.max(0.001, value));
                break;
            case "bonusDamage":
                tag.setFloat("ProjectileBonusDamage", (float) value);
                break;
            default:
                break;
        }
    }

    // ------------------------------------------------------------------
    // 玩家侧刷新
    // ------------------------------------------------------------------

    private static void reloadOnlinePlayers() {
        try {
            net.minecraft.server.MinecraftServer server =
                    net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
            if (server == null) {
                return;
            }
            for (EntityPlayer player : server.getPlayerList().getPlayers()) {
                applyAttributes(player);
                applyNbtStats(player);
            }
        } catch (Throwable t) {
            LOG.warn("[效果表] 重载后刷新玩家失败：{}", rootMessage(t));
        }
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static EntityLivingBase living(Object o) {
        return o instanceof EntityLivingBase ? (EntityLivingBase) o : null;
    }

    private static String joinFilter(com.google.gson.JsonElement el) {
        if (el == null || el.isJsonNull()) {
            return "all";
        }
        StringBuilder sb = new StringBuilder();
        if (el.isJsonArray()) {
            for (com.google.gson.JsonElement e : el.getAsJsonArray()) {
                if (e != null && !e.isJsonNull()) {
                    if (sb.length() > 0) {
                        sb.append(',');
                    }
                    sb.append(e.getAsString().trim());
                }
            }
        } else {
            sb.append(el.getAsString().trim());
        }
        return sb.length() == 0 ? "all" : sb.toString();
    }

    private static String str(JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : "";
    }

    private static com.google.gson.JsonArray array(JsonObject obj, String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        return obj.get(key).isJsonArray() ? obj.getAsJsonArray(key) : null;
    }

    /** 把数组里每项再按 , ; | 切开（兼容 ["fire,magic"] 这种写法）。 */
    private static String[] splitTokens(String[] in) {
        List<String> out = new ArrayList<>();
        if (in != null) {
            for (String s : in) {
                if (s == null) {
                    continue;
                }
                for (String part : s.split("[,;|]")) {
                    String t = part.trim();
                    if (!t.isEmpty()) {
                        out.add(t);
                    }
                }
            }
        }
        return out.toArray(new String[0]);
    }

    private static String[] strArray(JsonObject obj, String key) {        com.google.gson.JsonArray arr = array(obj, key);
        if (arr == null) {
            if (obj.has(key) && obj.get(key).isJsonPrimitive()) {
                String s = obj.get(key).getAsString();
                return s.isEmpty() ? new String[0] : s.split("[,;|]");
            }
            return new String[0];
        }
        List<String> list = new ArrayList<>();
        for (com.google.gson.JsonElement el : arr) {
            if (el != null && !el.isJsonNull()) {
                String s = el.getAsString().trim();
                if (!s.isEmpty()) {
                    list.add(s);
                }
            }
        }
        return list.toArray(new String[0]);
    }

    private static int countLines(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\n') {
                n++;
            }
        }
        return n;
    }

    private static String readText(byte[] bytes) {
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    private static byte[] readFile(File file) {
        try {
            return Files.readAllBytes(file.toPath());
        } catch (Throwable t) {
            LOG.warn("[效果表] 读取 {} 失败：{}", file, rootMessage(t));
            return null;
        }
    }

    private static byte[] readResource(String path) {
        try (InputStream in = EffectTable.class.getResourceAsStream(path)) {
            if (in == null) {
                LOG.warn("[效果表] 缺少内置资源 {}", path);
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } catch (Throwable t) {
            LOG.warn("[效果表] 读取资源 {} 失败：{}", path, rootMessage(t));
            return null;
        }
    }

    private static ScriptEngine createEngine() {
        try {
            Class<?> factoryClass = Class.forName("jdk.nashorn.api.scripting.NashornScriptEngineFactory");
            Object factory = factoryClass.newInstance();
            return (ScriptEngine) factoryClass.getMethod("getScriptEngine").invoke(factory);
        } catch (Throwable t) {
            try {
                return new javax.script.ScriptEngineManager().getEngineByName("nashorn");
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    private static String rootMessage(Throwable t) {
        Throwable cur = t;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        String message = cur.getMessage();
        return cur.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }
}
