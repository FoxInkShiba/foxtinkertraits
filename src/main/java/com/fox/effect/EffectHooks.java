package com.fox.effect;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import slimeknights.tconstruct.library.tools.ProjectileLauncherNBT;
import slimeknights.tconstruct.library.tools.ToolCore;
import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.traits.ITrait;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 字节码钩子实现：由 {@link com.fox.asm.EffectTransformer} 注入或替换。
 *
 * <p>这里只做“把参数转交给 {@link EffectTable}”和“在原逻辑值上叠加注入”，
 * 不改变匠魂/原版原有流程。
 */
public final class EffectHooks {

    private EffectHooks() {
    }

    // ------------------------------------------------------------------
    // 攻击：面板伤害之后、暴击之前
    // ------------------------------------------------------------------

    private static ITrait panelTrait;

    /** 替换 ToolHelper.attackEntity 里的 getTraitsOrdered(...) 调用。 */
    public static List<ITrait> traitsWithEffects(ItemStack stack) {
        List<ITrait> traits = TinkerUtil.getTraitsOrdered(stack);
        if (!(stack.getItem() instanceof ToolCore)) {
            return traits;
        }
        // 始终追加合成词条：它负责「面板伤害之后、暴击之前」乘区，
        // 同时把匠魂暴击状态记进效果表（e.crit），并生成 attackType 的待替换伤害源。
        List<ITrait> out = new ArrayList<>(traits.size() + 1);
        out.addAll(traits);
        out.add(panelTrait());
        return out;
    }

    private static synchronized ITrait panelTrait() {
        if (panelTrait == null) {
            panelTrait = new PanelTrait();
        }
        return panelTrait;
    }

    /** 合成词条：只参与 damage(...) 一个环节。 */
    private static final class PanelTrait extends AbstractTrait {
        PanelTrait() {
            super("fox_effect_panel", 0xFFFFFF);
        }

        @Override
        public float damage(ItemStack tool, EntityLivingBase player, EntityLivingBase target,
                            float baseDamage, float damage, boolean isCritical) {
            return EffectTable.panelDamage(tool, player, target, baseDamage, damage, isCritical);
        }
    }

    // ------------------------------------------------------------------
    // 事件「只增不减」：only_up 伤害源
    // ------------------------------------------------------------------

    private static boolean onlyUp(DamageSource source) {
        return source instanceof FoxDamageSource && ((FoxDamageSource) source).isOnlyUpEvents();
    }

    /**
     * 替换 LivingHurtEvent / LivingDamageEvent 的 {@code setAmount} 方法体。
     * only_up 时取 max(旧值, 新值)：事件监听只能把伤害改高，不能改低。
     */
    public static float eventAmount(float current, DamageSource source, float next) {
        return onlyUp(source) ? Math.max(current, next) : next;
    }

    /**
     * 替换 damageEntity 里的 {@code ForgeHooks.onLivingHurt} 调用。
     * only_up 时即使事件被 cancel（返回 0）也还原成进入事件前的数值；
     * silent 时完全不触发事件（也不进本模组的 hurt 乘区），只补「命中后」效果。
     */
    public static float onLivingHurt(EntityLivingBase entity, DamageSource source, float amount) {
        if (silent(source)) {
            EffectTable.silentHurt(entity, source, amount);
            return amount;
        }
        float result = net.minecraftforge.common.ForgeHooks.onLivingHurt(entity, source, amount);
        return onlyUp(source) ? Math.max(amount, result) : result;
    }

    /** 替换 damageEntity 里的 {@code ForgeHooks.onLivingDamage} 调用，语义同上。 */
    public static float onLivingDamage(EntityLivingBase entity, DamageSource source, float amount) {
        if (silent(source)) {
            EffectTable.silentFinal(entity, source, amount);
            return amount;
        }
        float result = net.minecraftforge.common.ForgeHooks.onLivingDamage(entity, source, amount);
        return onlyUp(source) ? Math.max(amount, result) : result;
    }

    private static boolean silent(DamageSource source) {
        return source instanceof FoxDamageSource && ((FoxDamageSource) source).isSilentEvents();
    }

    // ------------------------------------------------------------------
    // 攻击实际伤害源（替换 ToolCore.dealDamage 方法体）
    // ------------------------------------------------------------------

    /** 让 attackType 效果能替换本次攻击的伤害类型/标签。 */
    public static boolean dealDamage(ToolCore tool, ItemStack stack, EntityLivingBase player,
                                     Entity entity, float damage) {
        DamageSource source = EffectTable.takeAttackSource(player, stack);
        if (source instanceof FoxDamageSource && ((FoxDamageSource) source).isBypassEvents()) {
            // type:"bypass"：直接写血，另外三个事件也一并跳过
            return EffectTable.applyBypassHit(player, entity, damage, source);
        }
        // silent 也走原版 attackEntityFrom：动画/无敌帧/击退/格挡/经验全部照常，
        // 事件与乘区由 onLivingAttack/onLivingHurt/onLivingDamage/raw/armor 的 silent 分支跳过
        return entity.attackEntityFrom(source, damage);
    }

    // ------------------------------------------------------------------
    // 弓/弹射物面板（替换 ProjectileLauncherNBT.from(ItemStack) 方法体）
    // ------------------------------------------------------------------

    public static ProjectileLauncherNBT launcher(ItemStack stack) {
        ProjectileLauncherNBT data = new ProjectileLauncherNBT(TagUtil.getToolTag(stack));
        data.drawSpeed = (float) EffectTable.statInject(stack, "drawSpeed", data.drawSpeed);
        data.range = (float) EffectTable.statInject(stack, "range", data.range);
        data.bonusDamage = (float) EffectTable.statInject(stack, "bonusDamage", data.bonusDamage);
        return data;
    }

    // ------------------------------------------------------------------
    // 伤害衰减阈值
    // ------------------------------------------------------------------

    /** 替换 ToolHelper 里对 ToolCore.damageCutoff() 的调用。 */
    public static float cutoff(ToolCore tool, ItemStack stack) {
        float base = tool.damageCutoff();
        return EffectTable.hasCutoffEffects() ? EffectTable.cutoff(stack, base) : base;
    }

    // ------------------------------------------------------------------
    // 护甲后、保护前（替换两处 applyPotionDamageCalculations 的入参）
    // ------------------------------------------------------------------

    public static float armorPhase(EntityLivingBase entity, DamageSource source, float amount) {
        if (entity == null || entity.world == null || entity.world.isRemote) {
            return amount;
        }
        return EffectTable.hasArmorPhase() ? EffectTable.dispatchArmor(entity, source, amount) : amount;
    }

    // ------------------------------------------------------------------
    // 面板属性读时注入（替换 ToolHelper / ArmorHelper 的取值方法体）
    // ------------------------------------------------------------------

    public static float attackStat(ItemStack stack) {
        float base = getFloat(stack, "Attack");
        return (float) EffectTable.statInject(stack, "attack", base);
    }

    public static int durabilityStat(ItemStack stack) {
        int base = getInt(stack, "Durability");
        return (int) Math.round(EffectTable.statInject(stack, "durability", base));
    }

    public static float miningSpeedStat(ItemStack stack) {
        float base = getFloat(stack, "MiningSpeed");
        return (float) EffectTable.statInject(stack, "miningSpeed", base);
    }

    public static int harvestLevelStat(ItemStack stack) {
        int base = getInt(stack, "HarvestLevel");
        return (int) Math.round(EffectTable.statInject(stack, "harvestLevel", base));
    }

    public static float attackSpeedStat(ItemStack stack) {
        float base = getFloat(stack, "AttackSpeedMultiplier");
        return (float) EffectTable.statInject(stack, "attackSpeed", base);
    }

    public static float defenseStat(ItemStack stack) {
        float base = getFloat(stack, "Defense");
        return (float) EffectTable.statInject(stack, "defense", base);
    }

    public static float toughnessStat(ItemStack stack) {
        float base = getFloat(stack, "Toughness");
        return (float) EffectTable.statInject(stack, "toughness", base);
    }

    private static float getFloat(ItemStack stack, String key) {
        if (stack == null || stack.isEmpty() || stack.getTagCompound() == null) {
            return 0.0F;
        }
        return TagUtil.getToolTag(stack).getFloat(key);
    }

    private static int getInt(ItemStack stack, String key) {
        if (stack == null || stack.isEmpty() || stack.getTagCompound() == null) {
            return 0;
        }
        return TagUtil.getToolTag(stack).getInteger(key);
    }
}
