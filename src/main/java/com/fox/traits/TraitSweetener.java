package com.fox.traits;

import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.Tags;
import slimeknights.tconstruct.tools.modifiers.ToolModifier;

/**
 * 甜头（Sweetener）——工具强化。
 *
 * <p>默认强化物是信标，每级给 1 个强化槽位，默认上限 10 级。
 * 强化本身<b>不消耗</b>强化槽（没有 {@code FreeModifierAspect}），所以它是「拿材料换槽位」。
 *
 * <p>槽位数直接写进工具的 {@code Stats.FreeModifiers}，与匠魂纸部件「可写」词条给槽位的方式一致。
 *
 * <p>注意必须按<b>等级绝对值</b>加槽位，而不是每次调用 +1：玩家随后在强化台强化其它词条时，
 * {@code ToolBuilder.rebuildTool} 会重算基础属性并逐个重放所有词条的 {@code applyEffect}，
 * 每次重放都再加一遍绝对值才能得到正确总数；若写成 +1，重放后槽位会丢失。
 */
public class TraitSweetener extends ToolModifier {

    /** 每级增加的槽位数。 */
    private final int slotsPerLevel;

    public TraitSweetener(int maxLevel, int slotsPerLevel) {
        super("sweetener", 0xE8C45A); // 信标金
        this.slotsPerLevel = slotsPerLevel;

        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, maxLevel),
                new ModifierAspect.DataAspect(this)
        );
    }

    @Override
    public void applyEffect(NBTTagCompound rootCompound, NBTTagCompound modifierTag) {
        int level = ModifierNBT.readTag(modifierTag).level;
        int slots = Math.max(0, level) * slotsPerLevel;

        NBTTagCompound toolTag = TagUtil.getToolTag(rootCompound);
        toolTag.setInteger(Tags.FREE_MODIFIERS, Math.max(0, toolTag.getInteger(Tags.FREE_MODIFIERS) + slots));
        TagUtil.setToolTag(rootCompound, toolTag);
    }
}
