package com.fox.traits;

import c4.conarm.lib.modifiers.ArmorModifierTrait;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;

/**
 * 吸星大法（Star Absorb）——盔甲强化。
 *
 * 受到伤害时，会按比例把"原始伤害"记入一个恢复池，之后每 tick 缓慢将池子里的量
 * 治疗回玩家身上。池子按玩家累加（多件盔甲共享同一池子，不按件区分），
 * 恢复速率与当前生命值相关：越残血恢复越快。
 *
 * 实际逻辑由 {@link com.fox.handler.StarAbsorbHandler} 驱动，本类只负责词条定义与等级读取。
 */
public class TraitStarAbsorb extends ArmorModifierTrait {

    public TraitStarAbsorb(int maxLevel, int freeModifiers) {
        super("starabsorb", 0x9B30FF);

        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, maxLevel),
                new ModifierAspect.FreeModifierAspect(freeModifiers),
                new ModifierAspect.DataAspect(this)
        );
    }
}
