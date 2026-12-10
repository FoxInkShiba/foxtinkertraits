package com.fox.client;

import net.minecraftforge.fml.common.Loader;

import java.lang.reflect.Array;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Classic Bar（classicbar）兼容层。
 *
 * <p>Classic Bar 会把原版血条/饥饿条等重绘成横条，并通过它自己的
 * {@code EventHandler} + {@code IBarOverlay} 注册表按配置顺序绘制。
 * 为了与它外观一致，多层护甲的护盾在检测到 Classic Bar 时，
 * 不再绘制原版心形，而是作为一个 {@code IBarOverlay} 注册进去，
 * 使用它的横条风格与 {@code GuiIngameForge.left_height} 动态堆叠。
 *
 * <p>由于不强制前置，本类全部通过反射与 Classic Bar 交互；
 * 未安装 Classic Bar 时不加载任何相关类。
 */
public final class ClassicBarCompat {

    private static final String MODID = "classicbar";
    private static final String EVENT_HANDLER = "tfar.classicbar.EventHandler";
    private static final String I_BAR_OVERLAY = "tfar.classicbar.overlays.IBarOverlay";
    private static final String MOD_UTILS = "tfar.classicbar.ModUtils";
    private static final String MOD_CONFIG = "tfar.classicbar.config.ModConfig";
    private static final String OVERLAY_NAME = "multilayershield";

    private static boolean initialized = false;
    private static boolean available = false;

    private ClassicBarCompat() {
    }

    public static boolean isAvailable() {
        return Loader.isModLoaded(MODID);
    }

    /** 护盾条是否已成功交给 Classic Bar 绘制。 */
    public static boolean isRegistered() {
        return available;
    }

    /**
     * 注册护盾条到 Classic Bar。仅在客户端、且 Classic Bar 已加载时生效。
     *
     * @return 注册成功返回 true
     */
    @SuppressWarnings("unchecked")
    public static boolean register() {
        if (initialized) {
            return available;
        }
        initialized = true;

        if (!isAvailable()) {
            return false;
        }

        try {
            Class<?> overlayInterface = Class.forName(I_BAR_OVERLAY);
            Object overlay = createOverlayProxy(overlayInterface);
            if (overlay == null) {
                return false;
            }

            // EventHandler.register(IBarOverlay)
            Class<?> handlerClass = Class.forName(EVENT_HANDLER);
            Method register = handlerClass.getMethod("register", overlayInterface);
            register.invoke(null, overlay);

            // 把名字插进配置顺序，否则 setup() 重建 combined 时不会包含它。
            addToOrder();
            // 重建 combined 列表。
            Method setup = handlerClass.getMethod("setup");
            setup.invoke(null);

            available = true;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 用动态代理实现 {@code IBarOverlay} 接口，避免编译期硬依赖。 */
    private static Object createOverlayProxy(Class<?> overlayInterface) {
        InvocationHandler handler = (proxy, method, args) -> {
            switch (method.getName()) {
                case "name":
                    return OVERLAY_NAME;
                case "rightHandSide":
                    return Boolean.FALSE;
                case "setSide":
                    return proxy;
                case "shouldRender":
                    return MultiLayerClientCache.getShield() > 0.0F;
                case "shouldRenderText":
                    return Boolean.TRUE;
                case "renderBar":
                    if (args != null && args.length >= 3) {
                        renderBar((net.minecraft.entity.player.EntityPlayer) args[0],
                                (Integer) args[1], (Integer) args[2]);
                    }
                    return null;
                case "renderText":
                    if (args != null && args.length >= 3) {
                        renderText((net.minecraft.entity.player.EntityPlayer) args[0],
                                (Integer) args[1], (Integer) args[2]);
                    }
                    return null;
                case "renderIcon":
                    if (args != null && args.length >= 3) {
                        renderIcon((net.minecraft.entity.player.EntityPlayer) args[0],
                                (Integer) args[1], (Integer) args[2]);
                    }
                    return null;
                case "getSidedOffset":
                    // 左列：位于左侧条堆叠的当前高度。
                    return net.minecraftforge.client.GuiIngameForge.left_height;
                case "toString":
                    return "MultiLayerShieldOverlay";
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    return null;
            }
        };
        return Proxy.newProxyInstance(
                ClassicBarCompat.class.getClassLoader(),
                new Class<?>[] { overlayInterface },
                handler
        );
    }

    /**
     * 照 Classic Bar 的 {@code AbsorptionRenderer.renderBar} 复刻护盾条：
     * 背景槽 + 按比例的彩色填充。
     *
     * <p>注意护盾可以超过一条血条的量（多层护甲上限最高 200 点）。如果直接把
     * {@code 78 * shield / maxHealth} 当宽度，超过一条血条时填充会画到框外；所以像原版吸收条
     * 一样拆成「一整条 + 剩余部分」两段来画。
     */
    private static void renderBar(net.minecraft.entity.player.EntityPlayer player, int width, int height) {
        try {
            double shield = MultiLayerClientCache.getShield();   // 改：float -> double
            if (shield <= 0.0) {
                return;
            }
            double maxHealth = player.getMaxHealth();
            if (maxHealth <= 0.0) {
                return;
            }
            int xStart = width / 2 - 91;
            int yStart = height - net.minecraftforge.client.GuiIngameForge.left_height;

            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            drawTex(mc, xStart, yStart, 0, 0, 81, 9);
            int color = absorptionColor(colorIndex(shield, maxHealth));
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
            net.minecraft.client.renderer.GlStateManager.enableBlend();
            setColor(color);
            if (shield <= maxHealth) {
                // 一条以内：正常按比例填充（78 是框内最大宽度）。
                drawTex(mc, xStart + 1, yStart + 1, 1, 10,
                        Math.min(78, getWidth(shield, maxHealth)), 7);
            } else {
                // 超过一条血条：先画满一整条，再画剩余部分，避免宽度超过 81 的框。
                drawTex(mc, xStart + 1, yStart + 1, 1, 10, 79, 7);
                double rest = shield % maxHealth;
                if (rest > 0.0) {
                    drawTex(mc, xStart + 1, yStart + 1, 1, 10,
                            Math.min(78, getWidth(rest, maxHealth)), 7);
                }
            }
            net.minecraft.client.renderer.GlStateManager.disableBlend();
            net.minecraft.client.renderer.GlStateManager.popMatrix();
            net.minecraft.client.renderer.GlStateManager.color(1.0F, 1.0F, 1.0F);
        } catch (Throwable t) {
        }
    }

    /** 与 Classic Bar 吸收条一致：护盾跨过几条血条就取第几档颜色。 */
    private static int colorIndex(double shield, double maxHealth) {
        int index = (int) Math.ceil(shield / maxHealth) - 1;
        int[] colors = absorptionColors();
        if (index < 0) {
            index = 0;
        }
        if (index >= colors.length) {
            index = colors.length - 1;
        }
        return index;
    }

    private static void setColor(int color) {
        float r = ((color >> 16) & 0xFF) / 255f;
        float g = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        net.minecraft.client.renderer.GlStateManager.color(r, g, b);
    }

    /** 数字：画在条左侧，位置与 Classic Bar 的血量/吸收数字一致。 */
    private static void renderText(net.minecraft.entity.player.EntityPlayer player, int width, int height) {
        try {
            double shield = MultiLayerClientCache.getShield();   // 改：float -> double
            if (shield <= 0.0) {
                return;
            }
            double maxHealth = player.getMaxHealth();
            int xStart = width / 2 - 91;
            int yStart = height - net.minecraftforge.client.GuiIngameForge.left_height;

            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            String text = Integer.toString((int) Math.round(shield));
            int textWidth = mc.fontRenderer.getStringWidth(text);
            int i2 = 1;
            int leftTextOffset = -5;
            int x = xStart - 9 * i2 - textWidth + leftTextOffset;
            int y = yStart - 1;
            int color = absorptionColor(maxHealth > 0.0 ? colorIndex(shield, maxHealth) : 0);
            mc.fontRenderer.drawString(text, x + 2, y + 2, color, true);
        } catch (Throwable t) {
        }
    }
    /** 图标：与 Classic Bar 吸收条相同的黄心图标。 */
    private static void renderIcon(net.minecraft.entity.player.EntityPlayer player, int width, int height) {
        try {
            double shield = MultiLayerClientCache.getShield();   // 改：float -> double
            if (shield <= 0.0) {
                return;
            }
            int xStart = width / 2 - 91;
            int yStart = height - net.minecraftforge.client.GuiIngameForge.left_height;
            int i5 = (player.world.getWorldInfo().isHardcoreModeEnabled()) ? 5 : 0;

            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            mc.getTextureManager().bindTexture(net.minecraft.client.gui.Gui.ICONS);
            drawTex(mc, xStart - 10, yStart, 16, 9 * i5, 9, 9);
            drawTex(mc, xStart - 10, yStart, 160, 0, 9, 9);
            bindClassicBarTexture(mc);
        } catch (Throwable t) {
        }
    }

    /** 取 Classic Bar 配置里吸收条的配色表；失败时退回金黄色。 */
    private static int[] absorptionColors() {
        try {
            Class<?> configClass = Class.forName(MOD_CONFIG);
            Object general = getStaticField(configClass, "general");
            Object colors = getFieldValue(general, "colors");
            Object advanced = getFieldValue(colors, "advancedColors");
            Object values = getFieldValue(advanced, "absorptionColorValues");
            if (values instanceof String[]) {
                String[] raw = (String[]) values;
                int[] parsed = new int[raw.length];
                int count = 0;
                for (String value : raw) {
                    try {
                        parsed[count++] = Integer.decode(value);
                    } catch (Throwable ignored) {
                        // 单个颜色解析失败就跳过
                    }
                }
                if (count > 0) {
                    int[] out = new int[count];
                    System.arraycopy(parsed, 0, out, 0, count);
                    return out;
                }
            }
        } catch (Throwable ignored) {
        }
        return new int[] { 0xFFD700 };
    }

    /** 取吸收条第 {@code index} 档的颜色（越界时取最后一档）。 */
    private static int absorptionColor(int index) {
        int[] colors = absorptionColors();
        if (colors.length == 0) {
            return 0xFFD700;
        }
        if (index < 0) {
            index = 0;
        }
        if (index >= colors.length) {
            index = colors.length - 1;
        }
        return colors[index];
    }

    /** 调 {@code Minecraft.ingameGUI.drawTexturedModalRect}。 */
    private static void drawTex(net.minecraft.client.Minecraft mc,
                                int x, int y, int u, int v, int w, int h) {
        mc.ingameGUI.drawTexturedModalRect(x, y, u, v, w, h);
    }

    /** 重新绑定 Classic Bar 的条纹理（{@code ModUtils.ICON_BAR}），避免影响后续 overlay。 */
    private static void bindClassicBarTexture(net.minecraft.client.Minecraft mc) {
        try {
            Class<?> modUtils = Class.forName(MOD_UTILS);
            Object iconBar = modUtils.getField("ICON_BAR").get(null);
            if (iconBar instanceof net.minecraft.util.ResourceLocation) {
                mc.getTextureManager().bindTexture((net.minecraft.util.ResourceLocation) iconBar);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 与 Classic Bar 的 {@code ModUtils.getWidth} 相同的宽度换算。 */
    private static int getWidth(double d1, double d2) {
        int w = 78;
        double d3 = Math.max(w * d1 / d2, 0);
        return (int) Math.ceil(d3);
    }

    /**
     * 把 {@value #OVERLAY_NAME} 追加进 {@code ModConfig.general.overlays.leftorder}。
     *
     * <p>该字段是 {@code String[]}。反射取得后若不含我们的名字，则创建一个更长的数组替换。
     * Classic Bar 用 {@code Config} 管理该字段，重启后由配置文件复原；
     * 我们只在本次运行的内存中追加，不落盘，避免污染用户配置。
     */
    private static void addToOrder() throws Exception {
        Class<?> configClass = Class.forName(MOD_CONFIG);
        Object general = getStaticField(configClass, "general");
        if (general == null) {
            return;
        }
        Object overlays = getFieldValue(general, "overlays");
        if (overlays == null) {
            return;
        }
        Object leftOrderObj = getFieldValue(overlays, "leftorder");
        if (!(leftOrderObj instanceof String[])) {
            return;
        }
        String[] leftOrder = (String[]) leftOrderObj;
        for (String s : leftOrder) {
            if (OVERLAY_NAME.equals(s)) {
                return; // 已存在
            }
        }
        String[] extended = (String[]) Array.newInstance(String.class, leftOrder.length + 1);
        System.arraycopy(leftOrder, 0, extended, 0, leftOrder.length);
        extended[leftOrder.length] = OVERLAY_NAME;
        setFieldValue(overlays, "leftorder", extended);
    }

    private static Object getStaticField(Class<?> clazz, String name) throws Exception {
        java.lang.reflect.Field f = clazz.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    private static Object getFieldValue(Object instance, String name) throws Exception {
        java.lang.reflect.Field f = findField(instance.getClass(), name);
        if (f == null) {
            return null;
        }
        f.setAccessible(true);
        return f.get(instance);
    }

    private static void setFieldValue(Object instance, String name, Object value) throws Exception {
        java.lang.reflect.Field f = findField(instance.getClass(), name);
        if (f == null) {
            return;
        }
        f.setAccessible(true);
        f.set(instance, value);
    }

    private static java.lang.reflect.Field findField(Class<?> clazz, String name) {
        Class<?> c = clazz;
        while (c != null) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }
}
