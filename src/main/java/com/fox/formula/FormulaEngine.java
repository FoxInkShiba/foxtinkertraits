package com.fox.formula;

import com.fox.config.FoxConfig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.script.Compilable;
import javax.script.CompiledScript;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 词条「等级 → 效果数值」公式引擎（Nashorn / JS）。
 *
 * <p>配置里每个词条的每个数值输出都有一个独立的公式槽（例如
 * {@code multilayerarmor.gainFormula}、{@code multistrike.hitsFormula}）。
 * 留空 = 使用各 handler 里的内置默认实现，行为与旧版本逐位一致；非空则编译一次、运行期只 eval。
 *
 * <p>槽位键统一写成 {@code "<配置分类>.<配置键>"}，具体字符串见本类的 {@code public static final String}
 * 常量（调用方一律用常量，避免拼错）。
 *
 * <h3>返回值约定</h3>
 * <ul>
 *   <li>返回单个数（double），不做数值夹取；</li>
 *   <li>整数型槽位（次数 / 穿透数等）由调用方用 {@link #toCount(double)} 向下取整；</li>
 *   <li>结果为 {@code NaN} / {@code ±Infinity}、非数字、执行异常或编译失败 → 该次回落到内置默认值，
 *       并且每个槽位只打一条 WARN。</li>
 * </ul>
 *
 * <h3>为什么直接反射 Nashorn 工厂</h3>
 * Forge 的 {@code LaunchClassLoader} 作为线程上下文类加载器时，
 * {@link ScriptEngineManager} 的 ServiceLoader 扫描不到 {@code jre/lib/ext/nashorn.jar}
 * 里的 {@code META-INF/services}，会返回 null。因此依次尝试 system / ext / mod 三个类加载器
 * 直接实例化工厂，最后才退回 ServiceLoader。
 */
public final class FormulaEngine {

    // ------------------------------------------------------------------
    // 槽位键
    // ------------------------------------------------------------------

    public static final String DEMIGOD = "demigod.formula";
    public static final String TURTLE = "turtle.formula";
    public static final String BLOSSOM = "blossom.formula";
    public static final String LIFECONTRACT = "lifecontract.formula";
    public static final String PIERCING = "piercingprotection.formula";
    public static final String SANS = "sans.formula";

    public static final String GASMASK = "gasmask.formula";
    public static final String SUPER_GASMASK = "supergasmask.formula";
    public static final String ESSENCE = "essence.formula";
    public static final String WEAPONMASTER = "weaponmaster.formula";
    public static final String COUNTER = "counter.formula";

    public static final String MULTISTRIKE_HITS = "multistrike.hitsFormula";
    public static final String MULTISTRIKE_DAMAGE = "multistrike.damageFormula";
    public static final String MULTISTRIKE_PIERCE = "multistrike.pierceFormula";

    public static final String STARABSORB_GAIN = "starabsorb.gainFormula";
    public static final String STARABSORB_HEAL = "starabsorb.healFormula";

    public static final String MULTILAYER_GAIN = "multilayerarmor.gainFormula";
    public static final String MULTILAYER_CAP = "multilayerarmor.capFormula";
    public static final String MULTILAYER_ABSORB = "multilayerarmor.absorbFormula";

    public static final String BLUE_CHANCE = "blue.chanceFormula";
    public static final String BLUE_DISTANCE = "blue.spawnDistanceFormula";
    public static final String BLUE_STOP = "blue.stopDistanceFormula";
    public static final String BLUE_SPEED = "blue.flySpeedFormula";
    public static final String BLUE_RADIUS = "blue.radiusFormula";
    public static final String BLUE_PULL = "blue.pullSpeedFormula";
    public static final String BLUE_SIZE = "blue.sizeFormula";
    public static final String BLUE_DAMAGE = "blue.damageRatioFormula";
    public static final String BLUE_INTERVAL = "blue.hitIntervalFormula";
    public static final String BLUE_DURATION = "blue.durationFormula";
    public static final String BLUE_TEAR = "blue.tearDamageFormula";

    public static final String RED_CHANCE = "red.chanceFormula";
    public static final String RED_DISTANCE = "red.spawnDistanceFormula";
    public static final String RED_START = "red.startDistanceFormula";
    public static final String RED_SPEED = "red.flySpeedFormula";
    public static final String RED_RADIUS = "red.radiusFormula";
    public static final String RED_PUSH = "red.pushSpeedFormula";
    public static final String RED_SIZE = "red.sizeFormula";
    public static final String RED_DAMAGE = "red.damageRatioFormula";
    public static final String RED_INTERVAL = "red.hitIntervalFormula";
    public static final String RED_DURATION = "red.durationFormula";
    public static final String RED_TEAR = "red.tearDamageFormula";

    public static final String PURPLE_CHANCE = "purple.chanceFormula";
    public static final String PURPLE_DISTANCE = "purple.spawnDistanceFormula";
    public static final String PURPLE_START = "purple.startDistanceFormula";
    public static final String PURPLE_SPEED = "purple.flySpeedFormula";
    public static final String PURPLE_SIZE = "purple.sizeFormula";
    public static final String PURPLE_DAMAGE = "purple.damageRatioFormula";
    public static final String PURPLE_INTERVAL = "purple.hitIntervalFormula";
    public static final String PURPLE_DURATION = "purple.durationFormula";
    public static final String ELYTRA_DRAG = "elytraflight.dragFormula";

    public static final String THRUSTER_ACCEL = "thruster.accelFormula";
    public static final String THRUSTER_IMPULSE = "thruster.impulseFormula";
    public static final String THRUSTER_MAX_SPEED = "thruster.maxSpeedFormula";
    public static final String THRUSTER_GLIDE_SPEED = "thruster.glideSpeedFormula";
    public static final String THRUSTER_HOVER_FUEL = "thruster.hoverFuelFormula";
    public static final String THRUSTER_GLIDE_FUEL = "thruster.glideFuelFormula";

    public static final String SLAM_MULTIPLIER = "slam.multiplierFormula";
    public static final String SLAM_ACCEL = "slam.fallAccelFormula";
    public static final String SLAM_DAMAGE = "slam.damageFormula";
    public static final String SLAM_RADIUS = "slam.radiusFormula";

    private static final Logger LOG = LogManager.getLogger("FoxTinkerTraits/Formula");

    /** 编译结果与执行都在这把锁下进行：Nashorn 的 ScriptEngine 不是线程安全的。 */
    private static final Object LOCK = new Object();

    private static final Map<String, CompiledScript> COMPILED = new HashMap<>();
    private static final Set<String> WARNED = new HashSet<>();

    /**
     * 编译前拼接的辅助函数前缀。
     *
     * <p>Nashorn 里 {@code pow} / {@code min} 这些**不是**全局函数（只认 {@code Math.pow}），
     * 配置里直接写 {@code pow(x, y)} 会抛 ReferenceError。这里统一挂到全局，
     * 让配置里可以写短形式。
     */
    private static final String PROLOGUE =
            "var min = Math.min, max = Math.max, pow = Math.pow, abs = Math.abs,"
                    + " sqrt = Math.sqrt, floor = Math.floor, ceil = Math.ceil, round = Math.round,"
                    + " log = Math.log, exp = Math.exp;"
                    + "function clamp(v, lo, hi) { return Math.min(hi, Math.max(lo, v)); }";

    private static ScriptEngine engine;
    private static boolean engineResolved;

    private FormulaEngine() {
    }

    // ------------------------------------------------------------------
    // 编译 / 重新加载
    // ------------------------------------------------------------------

    /**
     * 用给定的「槽位键 → 公式文本」重建全部公式。
     *
     * <p>由 {@code FoxConfig} 在配置加载完成、以及玩家登录进世界时调用。
     * 文本为空的槽位直接跳过（走内置默认）。
     */
    public static void reloadAll(Map<String, String> texts) {
        Map<String, String> source = texts == null ? Collections.<String, String>emptyMap() : texts;
        synchronized (LOCK) {
            COMPILED.clear();
            WARNED.clear();

            boolean engineFailed = false;
            for (Map.Entry<String, String> entry : source.entrySet()) {
                String text = entry.getValue();
                if (text == null || text.trim().isEmpty()) {
                    continue;
                }
                ScriptEngine eng = engine();
                if (eng == null) {
                    // 同一个原因对每个槽位各打一条没有意义，这里只打一条就停。
                    if (!engineFailed) {
                        engineFailed = true;
                        LOG.warn("[FoxTinkerTraits][公式] 当前 Java 环境没有 Nashorn，所有自定义公式已忽略，"
                                + "使用内置默认实现。如需自定义公式请使用 Java 8 运行游戏。");
                    }
                    return;
                }
                try {
                    COMPILED.put(entry.getKey(), ((Compilable) eng).compile(PROLOGUE + "\n" + text));
                } catch (Throwable t) {
                    LOG.warn("[FoxTinkerTraits][公式] {} 编译失败，使用内置默认实现：{}（公式：{}）",
                            entry.getKey(), rootMessage(t), text);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 执行
    // ------------------------------------------------------------------

    /**
     * 执行公式（不带通用变量）。
     *
     * @return 公式结果；未配置、编译失败、执行异常或结果为 NaN / ±Infinity 时返回 {@code null}，
     *         调用方据此回落到内置默认实现。
     */
    public static Double eval(String key, Vars vars) {
        return eval(key, null, vars);
    }

    /**
     * 执行公式，并注入 {@link FormulaContext} 提供的那套通用变量。
     *
     * <p>通用变量（{@code health / maxHealth / armor / foodLevel / saturation / speed /
     * targetHealth / targetMaxHealth / targetArmor / targetSpeed / relativeSpeed}）
     * 只在调用方没有自己填同名变量时才补上——
     * 例如 sans 的 {@code maxHealth} 是「剔除锁定修饰符后的真实上限」，必须优先于通用值。
     *
     * @param player 公式所属玩家；为 null 时只使用调用方传入的变量。
     * @return 公式结果；未配置、编译失败、执行异常或结果为 NaN / ±Infinity 时返回 {@code null}，
     *         调用方据此回落到内置默认实现。
     */
    public static Double eval(String key, EntityPlayer player, Vars vars) {
        CompiledScript script;
        ScriptEngine eng;
        synchronized (LOCK) {
            script = COMPILED.get(key);
            eng = engine;
        }
        if (script == null || eng == null) {
            return null;
        }

        Object result;
        try {
            Vars effective = vars == null ? Vars.of() : vars;
            if (player != null) {
                effective.mergeMissing(FormulaContext.globals(player));
            }
            synchronized (LOCK) {
                javax.script.Bindings bindings = eng.createBindings();
                bindings.putAll(effective.asMap());
                result = script.eval(bindings);
            }
        } catch (Throwable t) {
            warnOnce(key, "执行失败：" + rootMessage(t));
            return null;
        }

        if (!(result instanceof Number)) {
            warnOnce(key, "返回值不是数字（" + result + "）");
            return null;
        }
        double value = ((Number) result).doubleValue();
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            warnOnce(key, "结果为 " + value);
            return null;
        }
        return value;
    }

    /** 这个槽位当前是否有可执行的公式（配置非空且编译成功）。 */
    public static boolean hasFormula(String key) {
        synchronized (LOCK) {
            return COMPILED.containsKey(key);
        }
    }

    /**
     * 整数型槽位的取整规则：向下取整，并夹到 {@code [0, Integer.MAX_VALUE]}。
     *
     * <p>这一步不是「数值夹取」而是类型转换的必要边界：次数不能是小数，
     * 也不能超出 int 范围导致 NBT 写入异常。
     */
    public static int toCount(double value) {
        if (Double.isNaN(value) || value <= 0.0) {
            return 0;
        }
        if (value >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) Math.floor(value);
    }

    private static void warnOnce(String key, String reason) {
        synchronized (LOCK) {
            if (!WARNED.add(key)) {
                return;
            }
        }
        LOG.warn("[FoxTinkerTraits][公式] {} 运行异常，本次及之后均回落到内置默认实现：{}", key, reason);
    }

    // ------------------------------------------------------------------
    // 引擎
    // ------------------------------------------------------------------

    private static ScriptEngine engine() {
        synchronized (LOCK) {
            if (!engineResolved) {
                engineResolved = true;
                engine = createEngine();
                if (engine == null) {
                    LOG.warn("[FoxTinkerTraits][公式] 无法创建 Nashorn 引擎（java.home={}），"
                            + "所有自定义公式将被忽略。", System.getProperty("java.home"));
                }
            }
            return engine;
        }
    }

    private static ScriptEngine createEngine() {
        // 1) 显式使用 system 类加载器：它能委托到 ExtClassLoader，
        //    从而看到 jre/lib/ext/nashorn.jar。
        try {
            ScriptEngine e = newNashorn(ClassLoader.getSystemClassLoader());
            if (e != null) return e;
        } catch (Throwable ignored) {
            // 继续尝试下一档
        }

        // 2) ExtClassLoader（Java 8 里 nashorn.jar 就挂在它下面）。
        try {
            ClassLoader sys = ClassLoader.getSystemClassLoader();
            ScriptEngine e = newNashorn(sys == null ? null : sys.getParent());
            if (e != null) return e;
        } catch (Throwable ignored) {
            // 继续尝试下一档
        }

        // 3) 调用方自己的类加载器（Forge 的 ModClassLoader / LaunchClassLoader）。
        try {
            ScriptEngine e = newNashorn(FormulaEngine.class.getClassLoader());
            if (e != null) return e;
        } catch (Throwable ignored) {
            // 继续尝试下一档
        }

        // 4) 最后的 ServiceLoader 查找。
        try {
            ScriptEngine e = new ScriptEngineManager(ClassLoader.getSystemClassLoader())
                    .getEngineByName("nashorn");
            if (e != null) return e;
            return new ScriptEngineManager().getEngineByName("nashorn");
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 用指定类加载器实例化 Nashorn；loader 为 null 时用默认加载器。 */
    private static ScriptEngine newNashorn(ClassLoader loader) throws Exception {
        Class<?> factoryClass = loader == null
                ? Class.forName("jdk.nashorn.api.scripting.NashornScriptEngineFactory")
                : Class.forName("jdk.nashorn.api.scripting.NashornScriptEngineFactory", true, loader);
        Object factory = factoryClass.newInstance();
        return (ScriptEngine) factoryClass.getMethod("getScriptEngine").invoke(factory);
    }

    private static String rootMessage(Throwable t) {
        Throwable cur = t;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        String message = cur.getMessage();
        return cur.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }

    // ------------------------------------------------------------------
    // 进世界重新加载
    // ------------------------------------------------------------------

    /**
     * 玩家进入世界时重新读取配置文件里的全部公式槽位并重新编译。
     *
     * <p>只重读公式键，其它配置项保持内存里的值——
     * 半路改「词条等级上限」之类不该在本局生效。
     */
    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player == null || event.player.world == null || event.player.world.isRemote) {
            return;
        }
        FoxConfig.reloadFormulas();
    }
}
