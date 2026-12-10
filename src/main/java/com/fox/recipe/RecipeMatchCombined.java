package com.fox.recipe;

import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.oredict.OreDictionary;
import slimeknights.mantle.util.RecipeMatch;

import java.util.LinkedList;
import java.util.List;
import java.util.Optional;

/**
 * 「组合强化物」配方：一次强化要同时消耗多种物品，每种物品可以带自己的数量。
 *
 * <p>为什么不用原版的 RecipeMatch：{@link RecipeMatch.Item} 只能匹配单一物品；
 * {@link RecipeMatch.ItemCombination} 虽然能组合多种物品，但会把每个物品的数量强制当成 1，
 * 而且要求每种物品各占一个格子。这里自己实现：按每种物品的需求量在强化台输入里统计数量
 * （同一种物品可以分散在多个格子里），凑齐后把实际取走的数量写进 {@link Match#stacks}。
 *
 * <p>{@code amountMatched} 用所有物品的总需求量，配合 {@code RecipeMatchRegistry} 的优先队列
 * （按 amountMatched 降序）让需求更多的配方优先匹配。
 */
public class RecipeMatchCombined extends RecipeMatch {

    /** 每种物品的需求量（栈里存数量，meta/NBT 用于匹配）。 */
    private final List<ItemStack> requirements;

    public RecipeMatchCombined(List<ItemStack> requirements) {
        // 基类参数顺序为 (amountMatched, amountNeeded)。
        super(totalCount(requirements), totalCount(requirements));
        List<ItemStack> copy = new LinkedList<>();
        for (ItemStack stack : requirements) {
            if (stack != null && !stack.isEmpty() && stack.getCount() > 0) {
                copy.add(stack.copy());
            }
        }
        this.requirements = copy;
    }

    private static int totalCount(List<ItemStack> stacks) {
        int total = 0;
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.isEmpty()) {
                total += Math.max(1, stack.getCount());
            }
        }
        return Math.max(1, total);
    }

    @Override
    public List<ItemStack> getInputs() {
        List<ItemStack> out = new LinkedList<>();
        for (ItemStack stack : requirements) {
            out.add(stack.copy());
        }
        return out;
    }

    @Override
    public Optional<Match> matches(NonNullList<ItemStack> stacks) {
        if (requirements.isEmpty()) {
            return Optional.empty();
        }
        int[] remaining = new int[requirements.size()];
        for (int i = 0; i < remaining.length; i++) {
            remaining[i] = requirements.get(i).getCount();
        }
        List<ItemStack> found = new LinkedList<>();
        int missing = requirements.size();

        for (ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            for (int i = 0; i < requirements.size(); i++) {
                if (remaining[i] <= 0) {
                    continue;
                }
                if (!OreDictionary.itemMatches(requirements.get(i), stack, false)) {
                    continue;
                }
                int take = Math.min(stack.getCount(), remaining[i]);
                if (take <= 0) {
                    continue;
                }
                ItemStack copy = stack.copy();
                copy.setCount(take);
                found.add(copy);
                remaining[i] -= take;
                if (remaining[i] <= 0) {
                    missing--;
                }
                // 一个格子的物品都是同一种，匹配到一种需求后就不必再看别的需求。
                break;
            }
            if (missing <= 0) {
                return Optional.of(new Match(found, amountMatched));
            }
        }
        return Optional.empty();
    }
}
