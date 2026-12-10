package com.fox.traits;

import com.fox.thruster.ThrusterFlight;
import c4.conarm.lib.modifiers.ArmorModifierTrait;
import c4.conarm.lib.tinkering.TinkersArmor;
import net.minecraft.entity.EntityLiving;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.translation.I18n;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;

/**
 * 推进器——靴子强化。
 *
 * <p>默认强化物是烟花火箭：每强化一次，词条 {@code current} 增加该火箭的飞行时长
 * （{@code Fireworks.Flight}，1/2/3 秒）。等级线性放大推进加速度、初速度、上升速度上限与
 * 滑翔维持速度（2 级 = 2 倍，3 级 = 3 倍，默认 3 级）；{@code current} 不设上限，
 * 满级后继续强化只加燃料、不再升级。
 *
 * <p>和普通匠魂词条不同，这里替换掉了默认的 {@code LevelAspect}：
 * <ul>
 *   <li>{@link FuelAspect} 允许无限次强化，只把 level 夹在 maxLevel；</li>
 *   <li>每次强化加多少 current 由 {@code ThrusterFuelRecipeMatch} 在匹配阶段记录，
 *       {@link #apply(ItemStack)} 里再加进词条 NBT。</li>
 * </ul>
 *
 * <p>具体行为见 {@link ThrusterFlight}。
 */
public class TraitThruster extends ArmorModifierTrait {

    /** NBT 里注册的词条 ID（{@link c4.conarm.lib.traits.AbstractArmorTrait} 会自动加 {@code _armor}）。 */
    public static final String IDENTIFIER = "thruster_armor";

    public TraitThruster(int maxLevel, int freeModifiers) {
        // 配色：烟花橙红
        super("thruster", 0xFF7A45, Math.max(1, maxLevel), Math.max(0, freeModifiers));
        aspects.clear();
        addAspects(
                new FuelAspect(this, Math.max(1, maxLevel)),
                new ModifierAspect.FreeModifierAspect(Math.max(0, freeModifiers)),
                new ModifierAspect.DataAspect(this)
        );
    }

    /** 只允许强化到靴子上。 */
    @Override
    public boolean canApplyCustom(ItemStack stack) {
        if (!(stack.getItem() instanceof TinkersArmor)) {
            return false;
        }
        if (EntityLiving.getSlotForItemStack(stack) != EntityEquipmentSlot.FEET) {
            return false;
        }
        return super.canApplyCustom(stack);
    }

    /**
     * 每次强化：先让父类走一遍 aspect（等级 +1、封顶），再把烟花火箭对应的 current 加进去。
     */
    @Override
    public void apply(ItemStack stack) {
        int fuel = ThrusterFlight.takeCapturedFuel();
        super.apply(stack);
        ThrusterFlight.addFuel(stack, fuel);
    }

    /** 在词条名后面显示剩余燃料（秒），方便看还剩多少。 */
    @Override
    public String getTooltip(NBTTagCompound tag, boolean detailed) {
        double fuel = ThrusterFlight.fuelFromTag(tag);
        String seconds = String.format(java.util.Locale.ROOT, "%.1f", fuel);
        return super.getTooltip(tag, detailed) + " "
                + I18n.translateToLocalFormatted("modifier.thruster_armor.fuel", seconds);
    }

    /**
     * 替换默认的等级 aspect：允许无限次强化（current 无上限），只把 level 夹在 maxLevel，
     * 并且每次强化不额外写 current（current 由 {@link #apply(ItemStack)} 按烟花时长加）。
     */
    private static final class FuelAspect extends ModifierAspect {

        private final int maxLevel;

        FuelAspect(slimeknights.tconstruct.library.modifiers.IModifier parent, int maxLevel) {
            super(parent);
            this.maxLevel = maxLevel;
        }

        @Override
        public boolean canApply(ItemStack tool, ItemStack addition) {
            // 不拦：强化次数（current）本来就应该无上限。
            return true;
        }

        @Override
        public void updateNBT(NBTTagCompound root, NBTTagCompound modifierTag) {
            // 用普通 ModifierNBT 只动 level，别碰 current / max（那是燃料，由 apply 维护）。
            ModifierNBT data = ModifierNBT.readTag(modifierTag);
            data.level = Math.min(data.level + 1, maxLevel);
            data.write(modifierTag);
        }
    }
}
