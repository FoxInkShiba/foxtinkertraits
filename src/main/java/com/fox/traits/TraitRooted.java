package com.fox.traits;

import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.tools.modifiers.ToolModifier;

/**
 * 扎根——工具强化。
 *
 * <p>用该工具命中的目标会被「扎根」一段时间：1 级获得击退抗性（免疫击退），
 * 2 级额外被清空动量而无法移动。运行期逻辑见 {@link com.fox.handler.RootedHandler}。
 */
public class TraitRooted extends ToolModifier {

    public TraitRooted(int maxLevel, int freeModifiers) {
        super("rooted", 0x6AA84F);
        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, maxLevel),
                new ModifierAspect.FreeModifierAspect(freeModifiers),
                new ModifierAspect.DataAspect(this)
        );
    }

    @Override
    public void applyEffect(NBTTagCompound rootCompound, NBTTagCompound modifierTag) {
        // 扎根效果在命中时通过 RootedHandler 施加，无需修改工具 NBT。
    }
}
