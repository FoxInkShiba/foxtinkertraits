package com.fox.undying;

import c4.conarm.lib.modifiers.ArmorModifierTrait;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;

public class TraitUndying extends ArmorModifierTrait {

    public TraitUndying(int maxLevel, int freeModifiers) {
        super("undying", 0xFFFF00, maxLevel, 0); // 亮黄
        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, maxLevel),
                new ModifierAspect.FreeModifierAspect(freeModifiers),
                new ModifierAspect.DataAspect(this)
        );
    }
}
