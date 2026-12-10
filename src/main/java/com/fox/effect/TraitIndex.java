package com.fox.effect;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 词条等级索引：完全走 NBT（和现有词条读取方式一致）。
 *
 * <p>同时读物品的强化列表（{@code Modifiers}，有 level / current / max）和
 * 材料词条列表（{@code Traits}，只有 identifier，按 1 级算）。
 *
 * <p>聚合信息里同时保留几种「等级」概念，由效果配置的 {@code levelMode} 选：
 * <ul>
 *   <li>{@code level}：所有命中物品的等级**合计**（默认，多件叠加）；</li>
 *   <li>{@code maxLevel}：命中物品里**单件最高**的等级（多件只生效一次）；</li>
 *   <li>{@code applications}：强化次数合计（锋利/急速这种看 current；材料词条按 1 次算），
 *       对应 {@code levelMode:"count"} 和脚本里的 {@code e.count}；</li>
 *   <li>{@code pieces}：命中**件数**（每件只算 1 次时用它，脚本里是 {@code e.pieces}）。</li>
 * </ul>
 */
final class TraitIndex {

    private TraitIndex() {
    }

    static final class Info {
        /** 等级合计。 */
        long level;
        /** 单件最高等级。 */
        long maxLevel;
        /** 强化点数合计（锋利/急速那类 modifier 的 current）。 */
        long current;
        /**
         * “次数”合计：锋利/急速这种按 current 算，材料词条按自身等级/件数算。
         * 对应 levelMode "count" 与 e.count。
         */
        long applications;
        int pieces;
        NBTTagCompound tag;
        ItemStack stack;

        void add(Info other) {
            level += other.level;
            maxLevel = Math.max(maxLevel, other.maxLevel);
            current += other.current;
            applications += other.applications;
            pieces += other.pieces;
            if (tag == null) {
                tag = other.tag;
                stack = other.stack;
            }
        }

        static Info ofSingle(long level, long current, long applications, NBTTagCompound tag, ItemStack stack) {
            Info info = new Info();
            info.level = level;
            info.maxLevel = level;
            info.current = current;
            info.applications = applications;
            info.pieces = 1;
            info.tag = tag;
            info.stack = stack;
            return info;
        }
    }

    /** 单个物品上某词条的信息（强化/材料词条都查）。 */
    static Info forStack(ItemStack stack, String identifier) {
        Map<String, Info> map = new HashMap<>();
        readItem(stack, identifier, map);
        Info info = map.get(identifier);
        return info == null ? new Info() : info;
    }

    /**
     * 某来源下的全部词条索引。
     *
     * <p>{@code source}：
     * <ul>
     *   <li>{@code armor}：全部护甲槽；</li>
     *   <li>{@code mainhand} / {@code offhand}：对应手；</li>
     *   <li>{@code hand}：主副手取较高；</li>
     *   <li>{@code hands}：主副手**合计**；</li>
     *   <li>{@code any}：护甲合计与手部较高值 取较高；</li>
     *   <li>{@code all}：护甲 + 主手 + 副手**全部合计**。</li>
     * </ul>
     */
    static Map<String, Info> forSource(EntityPlayer player, String source) {
        Map<String, Info> index = new LinkedHashMap<>();
        if (player == null) {
            return index;
        }
        Map<String, Info> armor = armorIndex(player);
        Map<String, Info> main = handIndex(player.getHeldItemMainhand());
        Map<String, Info> off = handIndex(player.getHeldItemOffhand());
        switch (source) {
            case "armor":
                return armor;
            case "mainhand":
                return main;
            case "offhand":
                return off;
            case "hands":
                mergeSum(index, main);
                mergeSum(index, off);
                return index;
            case "all":
                mergeSum(index, armor);
                mergeSum(index, main);
                mergeSum(index, off);
                return index;
            case "any": {
                mergeSum(index, armor);
                Map<String, Info> hands = new LinkedHashMap<>();
                mergeSum(hands, main);
                mergeSum(hands, off);
                keepHigher(index, hands);
                return index;
            }
            case "hand":
            default: {
                // hand = 主副手取较高：同一个词条比较两只手，取等级更高的那只（件数按 1 算）
                index.putAll(main);
                keepHigher(index, off);
                return index;
            }
        }
    }

    /** 某来源下单个词条的等级信息。 */
    static Info forPlayer(EntityPlayer player, String source, String identifier) {
        Info info = forSource(player, source).get(identifier);
        return info == null ? new Info() : info;
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private static Map<String, Info> armorIndex(EntityPlayer player) {
        Map<String, Info> index = new LinkedHashMap<>();
        for (ItemStack stack : player.getArmorInventoryList()) {
            addItem(stack, index);
        }
        return index;
    }

    private static Map<String, Info> handIndex(ItemStack stack) {
        Map<String, Info> index = new LinkedHashMap<>();
        addItem(stack, index);
        return index;
    }

    private static void mergeSum(Map<String, Info> target, Map<String, Info> add) {
        for (Map.Entry<String, Info> e : add.entrySet()) {
            Info old = target.get(e.getKey());
            if (old == null) {
                target.put(e.getKey(), e.getValue());
            } else {
                old.add(e.getValue());
            }
        }
    }

    /** 同一个词条两边都有时，保留等级更高的一边（件数按 1 算）。 */
    private static void keepHigher(Map<String, Info> base, Map<String, Info> other) {
        for (Map.Entry<String, Info> e : other.entrySet()) {
            Info old = base.get(e.getKey());
            if (old == null || e.getValue().level > old.level) {
                base.put(e.getKey(), Info.ofSingle(e.getValue().level, e.getValue().current,
                        e.getValue().applications, e.getValue().tag, e.getValue().stack));
            }
        }
    }

    private static void addItem(ItemStack stack, Map<String, Info> out) {
        if (stack == null || stack.isEmpty() || stack.getTagCompound() == null) {
            return;
        }
        try {
            if (ToolHelper.isBroken(stack)) {
                return;
            }
        } catch (Throwable ignored) {
            // 非匠魂物品没有耐久，忽略
        }
        readAll(stack, null, out);
    }

    private static void readItem(ItemStack stack, String identifier, Map<String, Info> out) {
        if (stack == null || stack.isEmpty() || stack.getTagCompound() == null) {
            return;
        }
        try {
            if (ToolHelper.isBroken(stack)) {
                return;
            }
        } catch (Throwable ignored) {
        }
        readAll(stack, identifier, out);
    }

    private static void readAll(ItemStack stack, String only, Map<String, Info> out) {
        // 强化列表：有 level / current / max
        NBTTagList modifiers = TagUtil.getModifiersTagList(stack);
        if (modifiers != null) {
            for (int i = 0; i < modifiers.tagCount(); i++) {
                NBTTagCompound tag = modifiers.getCompoundTagAt(i);
                String id = tag.getString("identifier");
                if (id.isEmpty() || (only != null && !only.equals(id))) {
                    continue;
                }
                long level = tag.getInteger("level");
                long current = tag.getInteger("current");
                long max = tag.getInteger("max");
                long eff = level > 0 ? level : (current > 0 ? current : 1);
                long applications = current > 0 ? current : Math.max(1L, level);
                out.put(id, Info.ofSingle(eff, current, applications, tag, stack));
            }
        }
        // 材料词条列表：只有 identifier，按 1 级算
        NBTTagList traits = TagUtil.getTraitsTagList(stack);
        if (traits != null) {
            for (int i = 0; i < traits.tagCount(); i++) {
                String id = traits.getStringTagAt(i);
                if (id.isEmpty() || (only != null && !only.equals(id)) || out.containsKey(id)) {
                    continue;
                }
                out.put(id, Info.ofSingle(1, 0, 1, null, stack));
            }
        }
    }
}
