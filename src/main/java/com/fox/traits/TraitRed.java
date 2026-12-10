package com.fox.traits;

import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.tools.modifiers.ToolModifier;

/**
 * 赫（Red）——工具强化，苍的反面。
 *
 * <p>攻击（默认挥空也算）时有概率在玩家正前方生成一颗赫球，它朝视线末端飞出去，
 * 期间把周围实体<b>推离</b>球心，并让范围内所有活体持续承受高倍撕扯伤害。
 *
 * <p>实际逻辑见 {@link com.fox.handler.BlueHandler} 与 {@link com.fox.entity.EntityRed}；
 * 本类只负责词条定义与等级读取。
 */
public class TraitRed extends ToolModifier {

    public TraitRed(int maxLevel, int freeModifiers) {
        super("red", 0xFF3B3B); // 赫红

        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, maxLevel),
                new ModifierAspect.FreeModifierAspect(freeModifiers),
                new ModifierAspect.DataAspect(this)
        );
    }

    @Override
    public void applyEffect(NBTTagCompound rootCompound, NBTTagCompound modifierTag) {
        // 效果完全由事件与赫球实体驱动，不修改工具 NBT。
    }
}
