package com.fox.traits;

import c4.conarm.lib.modifiers.ArmorModifierTrait;
import c4.conarm.lib.tinkering.TinkersArmor;
import net.minecraft.entity.EntityLiving;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;

/**
 * 鞘翅飞行——胸甲强化。
 *
 * <p>穿戴后按原版鞘翅的方式起飞/滑翔（跳跃键起跳、落地或卸下即停、烟花可助推、
 * 每秒消耗胸甲 1 点耐久）；等级只影响空气阻力，详见
 * {@link com.fox.elytra.ElytraFlight}。
 *
 * <p>实际“谁能飞”的判定不在这里：原版 {@code EntityLivingBase#updateElytra} 里写死的
 * {@code Items.ELYTRA} 检查由 {@link com.fox.asm.VanillaTransformer} 改写成
 * “鞘翅或带本词条的胸甲”。
 */
public class TraitElytraFlight extends ArmorModifierTrait {

    /** NBT 里注册的词条 ID（{@link c4.conarm.lib.traits.AbstractArmorTrait} 会自动加 {@code _armor}）。 */
    public static final String IDENTIFIER = "elytraflight_armor";

    public TraitElytraFlight(int maxLevel, int freeModifiers) {
        // 鞘翅配色：深紫灰
        super("elytraflight", 0x8E7CC3, maxLevel, 0);
        aspects.clear();
        addAspects(
                new ModifierAspect.LevelAspect(this, maxLevel),
                new ModifierAspect.FreeModifierAspect(freeModifiers),
                new ModifierAspect.DataAspect(this)
        );
    }

    /** 只允许强化到胸甲上。 */
    @Override
    public boolean canApplyCustom(ItemStack stack) {
        if (!(stack.getItem() instanceof TinkersArmor)) {
            return false;
        }
        if (EntityLiving.getSlotForItemStack(stack) != EntityEquipmentSlot.CHEST) {
            return false;
        }
        return super.canApplyCustom(stack);
    }
}
