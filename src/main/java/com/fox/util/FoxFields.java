package com.fox.util;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.potion.Potion;

import java.lang.reflect.Field;

/**
 * 原版私有字段的反射访问。
 *
 * <p>本类取代原先的 Mixin {@code @Accessor}：Mixin 已整体移除，改由 ASM 直接改写原版字节码，
 * 但仍有几处需要读原版私有字段。这里用反射一次性缓存 {@link Field}，之后每次访问只有
 * {@code Field.get/set} 的开销。
 *
 * <p><b>字段名为什么要写两套</b>：发布环境（reobf jar）里原版成员是 SRG 名
 * （{@code field_xxxxx}），ForgeGradle 开发环境里是 MCP 名（{@code entity} 等）。
 * 这里按 SRG 优先、MCP 兜底的顺序查找。项目实际只在发布包上验证，MCP 名只是兜底，
 * 避免开发环境一访问就 {@link NoSuchFieldException}。
 *
 * <p>字段名取自 Forge 1.12.2 的 SRG 映射。
 */
public final class FoxFields {

    private static final Field DATA_MANAGER_ENTITY =
            find(EntityDataManager.class, "field_187233_b", "entity");
    private static final Field LIVING_HEALTH_KEY =
            find(EntityLivingBase.class, "field_184632_c", "HEALTH");
    private static final Field LIVING_SWING_TICKS =
            find(EntityLivingBase.class, "field_184617_aD", "ticksSinceLastSwing");
    private static final Field POTION_BAD_EFFECT =
            find(Potion.class, "field_76418_K", "isBadEffect");
    private static final Field POTION_BENEFICIAL =
            find(Potion.class, "field_188415_h", "beneficial");

    /** {@code EntityLivingBase.HEALTH} 的值缓存：dataManager.set 是高频路径，避免每次反射。 */
    private static DataParameter<Float> healthKey;

    private FoxFields() {
    }

    private static Field find(Class<?> owner, String srgName, String mcpName) {
        for (String name : new String[] { srgName, mcpName }) {
            try {
                Field field = owner.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // 尝试下一个名字
            }
        }
        throw new ExceptionInInitializerError(
                "Cannot find field " + srgName + " in " + owner.getName());
    }

    /** {@code EntityDataManager#entity}（SRG：{@code field_187233_b}）。 */
    public static Entity getEntity(EntityDataManager manager) {
        try {
            return (Entity) DATA_MANAGER_ENTITY.get(manager);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read EntityDataManager.entity", e);
        }
    }

    /** {@code EntityLivingBase#HEALTH}（SRG：{@code field_184632_c}）静态字段。 */
    @SuppressWarnings("unchecked")
    public static DataParameter<Float> getHealthKey() {
        DataParameter<Float> key = healthKey;
        if (key == null) {
            try {
                key = (DataParameter<Float>) LIVING_HEALTH_KEY.get(null);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Cannot read EntityLivingBase.HEALTH", e);
            }
            healthKey = key;
        }
        return key;
    }

    /** {@code EntityLivingBase#ticksSinceLastSwing}（SRG：{@code field_184617_aD}）。 */
    public static int getTicksSinceLastSwing(EntityLivingBase entity) {
        try {
            return LIVING_SWING_TICKS.getInt(entity);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read ticksSinceLastSwing", e);
        }
    }

    /** 写 {@code EntityLivingBase#ticksSinceLastSwing}。 */
    public static void setTicksSinceLastSwing(EntityLivingBase entity, int ticks) {
        try {
            LIVING_SWING_TICKS.setInt(entity, ticks);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot write ticksSinceLastSwing", e);
        }
    }

    /** {@code Potion#isBadEffect}（SRG：{@code field_76418_K}）。 */
    public static boolean isBadEffect(Potion potion) {
        try {
            return POTION_BAD_EFFECT.getBoolean(potion);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read Potion.isBadEffect", e);
        }
    }

    /** {@code Potion#beneficial}（SRG：{@code field_188415_h}）。 */
    public static boolean isBeneficial(Potion potion) {
        try {
            return POTION_BENEFICIAL.getBoolean(potion);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read Potion.beneficial", e);
        }
    }
}
