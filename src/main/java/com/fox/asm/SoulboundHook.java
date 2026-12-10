package com.fox.asm;

import com.fox.handler.SoulboundHandler;
import net.minecraft.item.ItemStack;

import java.util.List;

/**
 * 灵魂绑定署名的显示钩子（供 ASM 注入 TooltipBuilder 调用）。
 *
 * <p>为什么不走 {@code Modifier#getExtraInfo} 或 {@code extraInfo} 字段：
 * 工具与盔甲的 tooltip 组装路径不同，且原版对 {@code extraInfo} 的处理在非详细模式下会丢弃。
 * 这里统一在两个入口（静态的 {@code addModifierTooltips}、实例的 {@code addModifierInfo}）
 * 追加一行署名，覆盖工具与盔甲。
 */
public final class SoulboundHook {

    private SoulboundHook() {
    }

    /** 工具路径：{@code TooltipBuilder.addModifierTooltips(stack, tooltips)}。 */
    public static void appendSignatureLine(ItemStack stack, List<String> tooltips) {
        try {
            String suffix = SoulboundHandler.getSignatureSuffixAny(stack);
            if (!suffix.isEmpty()) {
                tooltips.add("\u00a77\u7b7e\u540d\uff1a\u00a7f" + suffix);
            }
        } catch (Throwable ignored) {
            // 显示层不因任何异常影响游戏
        }
    }

    /** 盔甲路径：{@code TooltipBuilder.addModifierInfo()}（实例方法）。 */
    public static void appendSignatureLineInstance(ItemStack stack, List<String> tips) {
        appendSignatureLine(stack, tips);
    }
}
