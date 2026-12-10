package com.fox.thruster;

import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import slimeknights.mantle.util.RecipeMatch;

import java.util.Optional;

/**
 * 推进器的强化台匹配：在普通「物品匹配」的基础上，把被消耗的烟花火箭的飞行时长
 * （{@code Fireworks.Flight}）记到 {@link ThrusterFlight#captureFuel(int)}，
 * 供紧接着的 {@code Modifier#apply} 把对应数量的 current 加进词条。
 *
 * <p>为什么不能直接读强化物：匠魂的 {@code tryModifyArmor} 只把「匹配结果」交给
 * {@code apply}，拿不到原始物品栈；而 {@code matches} 正好能拿到输入列表。
 * 匹配与施加在同一线程里紧挨着执行，所以线程本地变量足够。
 */
public final class ThrusterFuelRecipeMatch extends RecipeMatch.Item {

    public ThrusterFuelRecipeMatch(ItemStack template, int amountNeeded, int amountMatched) {
        super(template, amountNeeded, amountMatched);
    }

    @Override
    public Optional<Match> matches(NonNullList<ItemStack> input) {
        Optional<Match> result = super.matches(input);
        if (result.isPresent()) {
            int fuel = 1;
            for (ItemStack stack : result.get().stacks) {
                fuel = ThrusterFlight.fireworkFuel(stack);
                break;
            }
            ThrusterFlight.captureFuel(fuel);
        }
        return result;
    }
}
