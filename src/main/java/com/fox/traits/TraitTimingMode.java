package com.fox.traits;

import c4.conarm.lib.modifiers.ArmorModifierTrait;
import c4.conarm.lib.utils.RecipeMatchHolder;
import com.fox.config.FoxConfig;
import com.fox.recipe.RecipeMatchMode;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.List;

/**
 * 「模式强化」：用「原词条强化物 + N 个燧石」打出，用来覆盖某词条的默认模式（时机）。
 *
 * <p>本身不产生任何数值效果，只是一个标记；运行期的模式由
 * {@link com.fox.handler.TimingResolver} 扫描玩家装备上的这些词条得到。
 *
 * <p>识别的形式为 {@code <baseId>_mode<N>}（conarm 会自动追加 {@code _armor} 后缀）。
 * 例如多层护甲（{@code multilayerarmor}）的模式 3 词条为
 * {@code multilayerarmor_mode3} → 实际 NBT 中为 {@code multilayerarmor_mode3_armor}。
 */
public class TraitTimingMode extends ArmorModifierTrait {

    /** 所控制的词条基 ID，例如 {@code multilayerarmor}。 */
    private final String baseId;
    /** 该强化所代表的模式值。 */
    private final int mode;

    public TraitTimingMode(String baseId, int mode, int color,
                           List<String> baseItems, int baseAmount, int maxMode) {
        super(baseId + "_mode" + mode, color, 0, 0);
        this.baseId = baseId;
        this.mode = mode;

        // 为每个原强化物各挂一条配方：baseAmount 个原强化物 + mode 个燧石。
        for (String entry : baseItems) {
            ItemStack base = resolveItem(entry);
            if (base != null) {
                RecipeMatchHolder.addRecipeMatch(this, new RecipeMatchMode(base, baseAmount, mode));
            }
        }
    }

    public String getBaseId() {
        return baseId;
    }

    public int getMode() {
        return mode;
    }

    /** 从 {@code "modid:name"} 或 {@code "modid:name:meta"} 解析出物品。 */
    private static ItemStack resolveItem(String entry) {
        String id = entry;
        int meta = 0;
        int colon = entry.lastIndexOf(':');
        if (colon > 0 && colon < entry.length() - 1) {
            String suffix = entry.substring(colon + 1);
            try {
                meta = Integer.parseInt(suffix);
                id = entry.substring(0, colon);
            } catch (NumberFormatException ignored) {
                // 不是数字，当作普通物品 id
            }
        }
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        if (item == null) {
            return null;
        }
        return new ItemStack(item, 1, meta);
    }

    @Override
    public void applyEffect(NBTTagCompound rootCompound, NBTTagCompound modifierTag) {
        // 模式强化只作标记，不需要修改工具/盔甲 NBT。
    }
}
