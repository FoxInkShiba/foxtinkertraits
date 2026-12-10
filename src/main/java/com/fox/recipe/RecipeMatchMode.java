package com.fox.recipe;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraftforge.oredict.OreDictionary;
import slimeknights.mantle.util.RecipeMatch;

import java.util.LinkedList;
import java.util.List;
import java.util.Optional;

/**
 * 「模式强化」专用配方：需要 {@code amount} 个原词条强化物外加 {@code flintAmount} 个燧石。
 *
 * <p>用途：让玩家在强化台上用「原强化物 + N 个燧石」打出对应的模式词条，
 * 例如「多层护甲强化物 + 3 燧石」→ 模式 3。燧石数量即模式值。
 *
 * <p>为什么不用原版的 RecipeMatch：{@code ItemCombination} 会把每个物品的数量强制视为 1，
 * 无法区分 2 个与 3 个燧石；{@code Item} 又只能匹配单一物品。故这里自行实现组合与计数。
 *
 * <p>{@code amountMatched} 设为燧石数量，配合 {@code RecipeMatchHolder} 的优先队列
 * （按 amountMatched 降序），可让"需要更多燧石"的配方优先匹配，避免放 3 个燧石时
 * 误匹配到需要 2 个的模式。
 */
public class RecipeMatchMode extends RecipeMatch {

    private final ItemStack base;
    private final int baseAmount;
    private final int flintAmount;

    public RecipeMatchMode(ItemStack base, int baseAmount, int flintAmount) {
        // 基类参数顺序为 (amountMatched, amountNeeded)。
        // amountMatched 用燧石数量：越多越优先（RecipeMatchHolder 按 amountMatched 降序）。
        super(flintAmount, flintAmount);
        this.base = base;
        this.baseAmount = Math.max(1, baseAmount);
        this.flintAmount = Math.max(1, flintAmount);
    }

    @Override
    public List<ItemStack> getInputs() {
        List<ItemStack> list = new LinkedList<>();
        list.add(base);
        list.add(new ItemStack(Items.FLINT, flintAmount));
        return list;
    }

    @Override
    public Optional<Match> matches(NonNullList<ItemStack> stacks) {
        int baseFound = 0;
        int flintFound = 0;
        List<ItemStack> found = new LinkedList<>();

        for (ItemStack stack : stacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            if (OreDictionary.itemMatches(base, stack, false)) {
                int take = Math.min(stack.getCount(), baseAmount - baseFound);
                if (take > 0) {
                    ItemStack copy = stack.copy();
                    copy.setCount(take);
                    found.add(copy);
                    baseFound += take;
                }
            } else if (stack.getItem() == Items.FLINT) {
                int take = Math.min(stack.getCount(), flintAmount - flintFound);
                if (take > 0) {
                    ItemStack copy = stack.copy();
                    copy.setCount(take);
                    found.add(copy);
                    flintFound += take;
                }
            }
            if (baseFound >= baseAmount && flintFound >= flintAmount) {
                return Optional.of(new Match(found, amountMatched));
            }
        }
        return Optional.empty();
    }
}
