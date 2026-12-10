package com.fox.traits;

import c4.conarm.lib.modifiers.ArmorModifierTrait;
import net.minecraft.nbt.NBTTagCompound;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.Tags;

/**
 * 甜头（Sweetener）——盔甲版。
 *
 * <p>和工具版 {@link TraitSweetener} 同样的思路：每级给 1 个强化槽位（默认 10 级），
 * 强化本身<b>不消耗</b>强化槽位，属于「拿材料换槽位」。
 *
 * <p>匠魂盔甲（ConArm）的强化槽同样存在 {@code Stats.FreeModifiers} 里，所以直接读写
 * {@link Tags#FREE_MODIFIERS}。注意 {@code ArmorBuilder.rebuildArmor} 会先按材料重建 Stats、
 * 再逐个重放词条的 {@code applyEffect}，因此这里按等级增量累加，重放后得到的总数才正确。
 */
public class TraitSweetenerArmor extends ArmorModifierTrait {

    /** 每级增加的槽位数。 */
    private final int slotsPerLevel;

    public TraitSweetenerArmor(int maxLevel, int slotsPerLevel) {
        // 盔甲词条的 identifier 会自动加 "_armor" 后缀（见 AbstractArmorTrait）。
        super("sweetener", 0xE8C45A, maxLevel, 0); // 信标金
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
