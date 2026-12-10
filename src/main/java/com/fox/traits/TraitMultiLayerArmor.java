package com.fox.traits;

import c4.conarm.lib.modifiers.ArmorModifierTrait;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;

/**
 * 多层护甲（Multi-Layer Armor）——盔甲强化。
 *
 * 把"溢出的治疗"按比例转化为一层独立的护盾池，在指定时机抵挡伤害。
 * 护盾池自行维护，并通过客户端 HUD 以"黄心"形式显示（完全照抄原版伤害吸收的绘制，
 * 因此兼容替换 icons.png 的材质包），但<b>不</b>参与原版 Absorption 机制。
 *
 * 逻辑由 {@link com.fox.handler.MultiLayerArmorHandler} 驱动，本类只负责词条定义与等级读取。
 */
public class TraitMultiLayerArmor extends ArmorModifierTrait {

    public TraitMultiLayerArmor(int maxLevel, int freeModifiers) {
        // 必须用 4 参构造把 maxLevel 交给 ArmorModifierTrait，
        // 否则其内部 maxLevel 为 0，canApplyCustom() 会禁止升级。
        super("multilayerarmor", 0xFFD700, maxLevel, 0);

        // 把默认的 freeModifier 换成 FreeFirstModifierAspect：仅第一次消耗强化槽。
        aspects.replaceAll(aspect -> aspect == ModifierAspect.freeModifier
                ? new ModifierAspect.FreeFirstModifierAspect(this, freeModifiers)
                : aspect);
    }
}
