package com.fox.traits;

import c4.conarm.lib.modifiers.ArmorModifierTrait;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;

/**
 * sans —— 盔甲强化。
 *
 * <p>前置：<b>同一件盔甲</b>上的「残命之契」等级已达到其满级（{@code lifeContractMaxLevel}）。
 * 与 {@code TraitTurtle} 的前置写法一致，在 {@link #canApplyCustom(ItemStack)} 中判定。
 *
 * <p>效果：把生命上限锁定为 1，并按最大生命值换取闪避概率。运行时逻辑见
 * {@link com.fox.handler.SansHandler}。
 */
public class TraitSans extends ArmorModifierTrait {

    private static final String LIFE_CONTRACT_ID = "lifecontract_armor";

    public TraitSans(int maxLevel, int freeModifiers) {
        super("sans", 0xFFFFFF, maxLevel, 0);
        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, maxLevel),
                new ModifierAspect.FreeModifierAspect(freeModifiers),
                new ModifierAspect.DataAspect(this)
        );
    }

    @Override
    public boolean canApplyCustom(ItemStack stack) {
        if (!super.canApplyCustom(stack)) {
            return false;
        }
        // 前置：同一件盔甲上的残命之契必须已达到满级。
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, LIFE_CONTRACT_ID);
        if (tag == null) {
            return false;
        }
        int level = ModifierNBT.readTag(tag).level;
        return level >= com.fox.config.FoxConfig.lifeContractMaxLevel;
    }
}
