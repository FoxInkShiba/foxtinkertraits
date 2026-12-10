package com.fox.effect;

import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 通用 Forge 事件入口：在 Event 基类上注册 5 个优先级监听器。
 *
 * <p>Forge 的事件类各自有一条以父类为父级的 ListenerList，所以注册在 {@link Event}
 * 上的监听器能收到全部子类事件；每个监听器只负责把对应优先级里脚本注册的
 * {@code onForge(...)} 效果拿出来执行。
 */
public final class ForgeEventBridge {

    private ForgeEventBridge() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHighest(Event event) {
        EffectTable.dispatchForge(event, EventPriority.HIGHEST);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHigh(Event event) {
        EffectTable.dispatchForge(event, EventPriority.HIGH);
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onNormal(Event event) {
        EffectTable.dispatchForge(event, EventPriority.NORMAL);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLow(Event event) {
        EffectTable.dispatchForge(event, EventPriority.LOW);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLowest(Event event) {
        EffectTable.dispatchForge(event, EventPriority.LOWEST);
    }
}
