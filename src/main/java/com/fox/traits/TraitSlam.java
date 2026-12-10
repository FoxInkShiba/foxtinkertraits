package com.fox.traits;

import c4.conarm.lib.modifiers.ArmorModifierTrait;
import c4.conarm.lib.tinkering.TinkersArmor;
import net.minecraft.entity.EntityLiving;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;

/**
 * 下砸——护腿强化。
 *
 * <p>倍率 = 1 + 等级 × {@code slamMultiplierPerLevel}（默认 1 级 2 倍、2 级 3 倍、3 级 4 倍）：
 * <ul>
 *   <li>蹲下且正在下落时，把向下加速度乘以该倍率（只有下落加速，向上跳完全不受影响）；</li>
 *   <li>落地时若摔落距离已超过原版摔落伤害阈值、且落点下方半径内有活体，则把摔落距离乘以倍率后
 *       套原版公式得到的伤害平分给它们（伤害来源记为玩家），玩家自己不吃这次摔落伤害。</li>
 * </ul>
 *
 * <p>伤害转移不要求蹲下（蹲下只提供下落加速）；空中松开蹲后额外加速立即停止。
 * 具体行为见 {@link com.fox.slam.SlamLogic}。
 */
public class TraitSlam extends ArmorModifierTrait {

    public TraitSlam(int maxLevel, int freeModifiers) {
        // 配色：铁砧灰
        super("slam", 0x9A9A9A, Math.max(1, maxLevel), Math.max(0, freeModifiers));
        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, Math.max(1, maxLevel)),
                new ModifierAspect.FreeModifierAspect(Math.max(0, freeModifiers)),
                new ModifierAspect.DataAspect(this)
        );
    }

    /** 只允许强化到护腿上。 */
    @Override
    public boolean canApplyCustom(ItemStack stack) {
        if (!(stack.getItem() instanceof TinkersArmor)) {
            return false;
        }
        if (EntityLiving.getSlotForItemStack(stack) != EntityEquipmentSlot.LEGS) {
            return false;
        }
        return super.canApplyCustom(stack);
    }
}
