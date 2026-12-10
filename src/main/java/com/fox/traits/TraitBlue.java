package com.fox.traits;

import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.tools.modifiers.ToolModifier;

/**
 * 苍（Blue）——工具强化。
 *
 * <p>攻击（默认挥空也算）时有概率在视线末端生成一颗苍球，它飞向视线末端前 1 格后停住，
 * 期间把周围实体吸向球心，并让与球重合的实体周期性受伤。
 *
 * <p>实际逻辑见 {@link com.fox.handler.BlueHandler} 与 {@link com.fox.entity.EntityBlue}；
 * 本类只负责词条定义与等级读取。
 */
public class TraitBlue extends ToolModifier {

    public TraitBlue(int maxLevel, int freeModifiers) {
        super("blue", 0x4FA8FF); // 苍蓝

        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, maxLevel),
                new ModifierAspect.FreeModifierAspect(freeModifiers),
                new ModifierAspect.DataAspect(this)
        );
    }

    @Override
    public void applyEffect(NBTTagCompound rootCompound, NBTTagCompound modifierTag) {
        // 效果完全由事件与苍球实体驱动，不修改工具 NBT。
    }
}
