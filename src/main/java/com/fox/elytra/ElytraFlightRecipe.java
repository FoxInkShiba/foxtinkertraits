package com.fox.elytra;

import slimeknights.mantle.util.RecipeMatch;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.oredict.OreDictionary;

/**
 * 鞘翅飞行的强化台配方：1 个原版鞘翅 + 2 个骑士史莱姆锭。
 *
 * <p>原版 {@link RecipeMatch.ItemCombination} 对同一物品的两个模板要求两个独立输入槽，
 * 这里改成按“总数”统计，一个槽里放 2 个骑士史莱姆锭也能匹配。
 */
public final class ElytraFlightRecipe extends RecipeMatch {

    private final ItemStack elytra = new ItemStack(Items.ELYTRA);
    private final ItemStack ingot;

    public ElytraFlightRecipe(ItemStack ingot) {
        // amountMatched = 1，amountNeeded = 0（本类自己统计数量）
        super(1, 0);
        this.ingot = ingot.copy();
    }

    @Override
    public List<ItemStack> getInputs() {
        List<ItemStack> inputs = new ArrayList<>();
        inputs.add(elytra.copy());
        inputs.add(ingot.copy());
        inputs.add(ingot.copy());
        return inputs;
    }

    @Override
    public Optional<Match> matches(NonNullList<ItemStack> stacks) {
        List<ItemStack> found = new ArrayList<>();
        boolean elytraFound = false;
        int ingots = 0;

        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            if (!elytraFound && OreDictionary.itemMatches(elytra, stack, false)) {
                ItemStack copy = stack.copy();
                copy.setCount(1);
                found.add(copy);
                elytraFound = true;
                continue;
            }
            if (ingots < 2 && OreDictionary.itemMatches(ingot, stack, false)) {
                int take = Math.min(stack.getCount(), 2 - ingots);
                ItemStack copy = stack.copy();
                copy.setCount(take);
                found.add(copy);
                ingots += take;
            }
            if (elytraFound && ingots >= 2) {
                break;
            }
        }

        if (elytraFound && ingots >= 2) {
            return Optional.of(new Match(found, 1));
        }
        return Optional.empty();
    }
}
