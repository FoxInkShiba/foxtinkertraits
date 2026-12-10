package com.fox.traits;

import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.tools.modifiers.ToolModifier;

/**
 * 虚式「茈」——工具强化。
 *
 * <p>攻击（默认挥空也算）时有概率在玩家正前方生成一颗茈，它朝视线末端飞出去；
 * 与它重合的实体会被卷入、跟着它走（可穿墙），每 tick 承受一次绝对伤害。
 *
 * <p>实际逻辑见 {@link com.fox.handler.PurpleHandler} 与 {@link com.fox.entity.EntityPurple}。
 */
public class TraitPurple extends ToolModifier {

    public TraitPurple(int maxLevel, int freeModifiers) {
        super("purple", 0x9B4DFF); // 茈紫

        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, maxLevel),
                new ModifierAspect.FreeModifierAspect(freeModifiers),
                new ModifierAspect.DataAspect(this)
        );
    }

    @Override
    public void applyEffect(NBTTagCompound rootCompound, NBTTagCompound modifierTag) {
        // 效果完全由事件与茈球实体驱动，不修改工具 NBT。
    }
}
