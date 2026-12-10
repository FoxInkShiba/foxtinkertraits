package com.fox.effect;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 物品字符串解析（给物品效果用），格式参考匠魂宝典的高级 NBT 取物：
 *
 * <pre>
 *   modid:item
 *   modid:item:count
 *   modid:item:meta:count
 *   modid:item:{SNBT}
 *   modid:item:meta:count:{SNBT}
 *   ore:ingotIron            （矿辞，随机取一个）
 * </pre>
 *
 * <p>也接受 {@code {item:"...", weight:2}} 形式的权重项。
 */
final class ItemSpec {

    private ItemSpec() {
    }

    /** 一条候选项：字符串写法或对象写法（带权重）。 */
    static final class Entry {
        final String value;
        final int weight;

        Entry(String value, int weight) {
            this.value = value;
            this.weight = Math.max(1, weight);
        }
    }

    static List<Entry> parseList(JsonArray array) {
        List<Entry> out = new ArrayList<>();
        if (array == null) {
            return out;
        }
        for (JsonElement el : array) {
            if (el == null || el.isJsonNull()) {
                continue;
            }
            if (el.isJsonPrimitive()) {
                String s = el.getAsString();
                if (!s.trim().isEmpty()) {
                    out.add(new Entry(s.trim(), 1));
                }
            } else if (el.isJsonObject()) {
                JsonObject o = el.getAsJsonObject();
                String item = o.has("item") ? o.get("item").getAsString() : "";
                int weight = o.has("weight") ? o.get("weight").getAsInt() : 1;
                if (!item.trim().isEmpty()) {
                    out.add(new Entry(item.trim(), weight));
                }
            }
        }
        return out;
    }

    /** 按权重随机选一项；空列表返回 null。 */
    static Entry pick(List<Entry> entries, Random random) {
        if (entries == null || entries.isEmpty()) {
            return null;
        }
        int total = 0;
        for (Entry e : entries) {
            total += e.weight;
        }
        int roll = random.nextInt(Math.max(1, total));
        for (Entry e : entries) {
            roll -= e.weight;
            if (roll < 0) {
                return e;
            }
        }
        return entries.get(entries.size() - 1);
    }

    /** 解析单条字符串；{@code amountOverride > 0} 时覆盖数量。失败返回 EMPTY。 */
    static ItemStack parse(String s, int amountOverride) {
        if (s == null) {
            return ItemStack.EMPTY;
        }
        s = s.trim();
        if (s.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (s.startsWith("ore:")) {
            return parseOre(s.substring(4).trim(), amountOverride);
        }
        String head = s;
        String snbt = null;
        int brace = s.indexOf('{');
        if (brace >= 0) {
            head = s.substring(0, brace).trim();
            snbt = s.substring(brace).trim();
            if (head.endsWith(":")) {
                head = head.substring(0, head.length() - 1).trim();
            }
        }
        String[] parts = head.split(":");
        if (parts.length < 2) {
            return ItemStack.EMPTY;
        }
        try {
            int meta = 0;
            int count = 1;
            if (parts.length == 3) {
                count = Integer.parseInt(parts[2]);
            } else if (parts.length >= 4) {
                meta = Integer.parseInt(parts[2]);
                count = Integer.parseInt(parts[3]);
            } else if (parts.length > 4) {
                return ItemStack.EMPTY;
            }
            Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(parts[0], parts[1]));
            if (item == null) {
                return ItemStack.EMPTY;
            }
            int amount = amountOverride > 0 ? amountOverride : count;
            ItemStack stack = new ItemStack(item, Math.max(1, Math.min(64, amount)), meta);
            if (snbt != null && !snbt.isEmpty()) {
                NBTTagCompound tag = JsonToNBT.getTagFromJson(snbt);
                stack.setTagCompound(tag);
            }
            return stack;
        } catch (Throwable t) {
            return ItemStack.EMPTY;
        }
    }

    private static ItemStack parseOre(String oreName, int amountOverride) {
        try {
            List<ItemStack> ores = OreDictionary.getOres(oreName, false);
            if (ores.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack base = ores.get(0).copy();
            int amount = amountOverride > 0 ? amountOverride : base.getCount();
            base.setCount(Math.max(1, Math.min(64, amount)));
            return base;
        } catch (Throwable t) {
            return ItemStack.EMPTY;
        }
    }
}
