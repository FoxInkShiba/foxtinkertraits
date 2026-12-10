package com.fox.handler;

import com.fox.config.FoxConfig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

public final class BlossomHandler {

    private BlossomHandler() {
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.getEntityLiving();
        int blossomTiming = TimingResolver.resolve(player, "blossom", FoxConfig.blossomDamageTiming, 3);
        if (blossomTiming != 2) {
            return;
        }
        double amount = event.getAmount();
        amount = reduceDamage(player, amount);
        event.setAmount((float) amount);
    }

    public static double reduceDamage(EntityPlayer player, double amount) {
        if (amount <= 0.0) {
            return amount;
        }
        double perDamage = FoxConfig.blossomDurabilityPerDamage;
        // 配了公式时 perDamage 只是公式的一个变量，不再当作「是否启用」的开关。
        if (!com.fox.formula.FormulaEngine.hasFormula(com.fox.formula.FormulaEngine.BLOSSOM)
                && perDamage <= 0.0) {
            return amount;
        }
        double totalDurability = 0.0;
        double totalLevel = 0.0;
        int pieces = 0;
        for (ItemStack stack : player.inventory.armorInventory) {
            if (stack.isEmpty() || ToolHelper.isBroken(stack)) {
                continue;
            }
            int level = getLevel(stack);
            if (level <= 0) {
                continue;
            }
            double maxDurability = stack.getMaxDamage();
            if (maxDurability <= 0.0 || maxDurability - stack.getItemDamage() <= 0) {
                continue;
            }
            totalDurability += maxDurability * level;
            totalLevel += level;
            pieces++;
        }
        if (pieces <= 0) {
            return amount;
        }

        double defaultReduce = perDamage > 0.0
                ? Math.min(amount, totalDurability / perDamage)
                : 0.0;
        // 公式返回「本次抵扣的伤害量」（绝对值）；留空走内置默认。
        Double fromFormula = com.fox.formula.FormulaEngine.eval(
                com.fox.formula.FormulaEngine.BLOSSOM,
                player,
                com.fox.formula.Vars.of()
                        .put("damage", amount)
                        .put("durability", totalDurability)
                        .put("perDamage", perDamage)
                        .put("level", totalLevel)
                        .put("pieces", pieces));
        double reduce = fromFormula != null ? fromFormula : defaultReduce;
        return amount - reduce;
    }

    public static double reduceHealthTarget(EntityPlayer player, double current, double target) {
        if (target >= current) {
            return target;
        }
        double actualLoss = current - target;
        double reducedLoss = reduceDamage(player, actualLoss);
        return current - reducedLoss;
    }

    private static int getLevel(ItemStack stack) {
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, "blossom_armor");
        if (tag == null) {
            return 0;
        }
        return ModifierNBT.readTag(tag).level;
    }
}
