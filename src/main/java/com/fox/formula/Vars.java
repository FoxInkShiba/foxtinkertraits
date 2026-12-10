package com.fox.formula;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 公式变量容器。
 *
 * <p>只装数值：所有词条公式的输入都是 double，布尔值用 {@code 1.0 / 0.0} 传入
 * （Nashorn 里可以直接当数字用，也可以写成 {@code halveHealing > 0}）。
 *
 * <p>真正的 {@code Bindings} 由 {@link FormulaEngine} 用引擎自己的
 * {@code createBindings()} 创建——Nashorn 对「引擎自产的 Bindings」兼容性最好。
 */
public final class Vars {

    private final Map<String, Object> values = new LinkedHashMap<>();

    private Vars() {
    }

    public static Vars of() {
        return new Vars();
    }

    public Vars put(String name, double value) {
        values.put(name, value);
        return this;
    }

    public Vars put(String name, boolean value) {
        values.put(name, value ? 1.0 : 0.0);
        return this;
    }

    /**
     * 只补充本容器里没有的键。
     *
     * <p>用于注入通用变量：词条自己传进来的同名变量必须优先
     * （例如 sans 的 {@code maxHealth} 是剔除锁定修饰符后的真实上限）。
     */
    Vars mergeMissing(Vars other) {
        if (other != null) {
            for (Map.Entry<String, Object> entry : other.values.entrySet()) {
                if (!values.containsKey(entry.getKey())) {
                    values.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return this;
    }

    /** 只读取值（效果表用，读 {@link FormulaContext#globals} 的结果）。 */
    public Object get(String name) {
        return values.get(name);
    }

    Map<String, Object> asMap() {
        return values;
    }
}
