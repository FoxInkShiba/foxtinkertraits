package com.fox.traits;

import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.tools.modifiers.ToolModifier;

/**
 * 本质——工具强化。
 *
 * <p>用该工具攻击时，有概率无视「取消受击」类拦截（如冠军强敌的保护词条）、
 * 创造模式免伤与 invulnerable 无敌标志。运行期逻辑见
 * {@link com.fox.handler.EssenceHandler}。
 */
public class TraitEssence extends ToolModifier {

    public TraitEssence(int maxLevel, int freeModifiers) {
        super("essence", 0xFFE066);
        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, maxLevel),
                new ModifierAspect.FreeModifierAspect(freeModifiers),
                new ModifierAspect.DataAspect(this)
        );
    }

    @Override
    public void applyEffect(NBTTagCompound rootCompound, NBTTagCompound modifierTag) {
        // 本质效果在命中时通过 EssenceHandler 处理，无需修改工具 NBT。
    }
}
