package com.fox.handler;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.FakePlayer;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

/**
 * 模式（时机）解析器：决定某词条本次使用哪个模式。
 *
 * <p>规则（与「覆盖原词条模式」的研磨式语义一致）：
 * <ol>
 *   <li>玩家每件盔甲的 {@code Modifiers} 列表里，该词条的所有模式强化
 *       {@code <baseId>_mode<N>_armor} 按<b>列表顺序</b>排列，
 *       <b>后添加的覆盖前面的</b>，因此一件盔甲内取<b>最后出现的那个模式</b>。</li>
 *   <li>跨盔甲之间没有天然顺序，取各件所得模式的<b>最大值</b>。</li>
 *   <li>若没有任何模式强化，则使用配置默认值。</li>
 * </ol>
 *
 * <p>本解析器需要保留 NBT 列表顺序，因此直接读取盔甲 NBT，而不走只存"等级合计"的
 * {@link com.fox.health.ArmorAbilityCache}。读取频率较高（每次受伤/写血量），
 * 命中数很少（通常 0~2 件盔甲带模式强化），开销可接受。
 */
public final class TimingResolver {

    private TimingResolver() {
    }

    /**
     * 解析模式值。
     *
     * @param player      玩家
     * @param baseId      词条基 ID（不含 {@code _armor}），如 {@code multilayerarmor}
     * @param defaultMode 配置里的默认模式
     * @param maxMode     该词条支持的最大模式
     * @return 最终模式值
     */
    public static int resolve(EntityPlayer player, String baseId, int defaultMode, int maxMode) {
        int mode = resolveRaw(player, baseId, maxMode);
        return mode > 0 ? mode : defaultMode;
    }

    /** 是否装备了该词条的任一模式强化。 */
    public static boolean hasAnyMode(EntityPlayer player, String baseId, int maxMode) {
        return resolveRaw(player, baseId, maxMode) > 0;
    }

    /**
     * 求出模式值；没有任何模式强化时返回 0。
     *
     * <p>同一件盔甲内按 NBT 列表顺序取"最后者"（后强化者胜）；
     * 跨盔甲取最大值。
     */
    private static int resolveRaw(EntityPlayer player, String baseId, int maxMode) {
        if (player == null || player instanceof FakePlayer) {
            return 0;
        }
        if (player.inventory == null || player.inventory.armorInventory == null) {
            return 0;
        }
        String prefix = baseId + "_mode";
        String suffix = "_armor";
        int best = 0;

        for (ItemStack stack : player.inventory.armorInventory) {
            if (stack == null || stack.isEmpty() || ToolHelper.isBroken(stack)) {
                continue;
            }
            NBTTagList modifiers = TagUtil.getModifiersTagList(stack);
            int lastInPiece = 0;
            for (int i = 0; i < modifiers.tagCount(); i++) {
                NBTTagCompound compound = modifiers.getCompoundTagAt(i);
                String identifier = compound.getString("identifier");
                if (identifier.isEmpty()) {
                    continue;
                }
                int mode = parseMode(identifier, prefix, suffix, maxMode);
                if (mode > 0) {
                    // 列表顺序后面者覆盖前面者。
                    lastInPiece = mode;
                }
            }
            if (lastInPiece > best) {
                best = lastInPiece;
            }
        }
        return best;
    }

    /**
     * 若 identifier 形如 {@code <prefix><N><suffix>} 且 N 在 [1, maxMode] 内，返回 N；否则返回 0。
     */
    private static int parseMode(String identifier, String prefix, String suffix, int maxMode) {
        if (!identifier.startsWith(prefix) || !identifier.endsWith(suffix)) {
            return 0;
        }
        String num = identifier.substring(prefix.length(), identifier.length() - suffix.length());
        if (num.isEmpty()) {
            return 0;
        }
        try {
            int mode = Integer.parseInt(num);
            return (mode >= 1 && mode <= maxMode) ? mode : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
