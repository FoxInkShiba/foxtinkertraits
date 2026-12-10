package com.fox.handler;

import com.fox.config.FoxConfig;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import slimeknights.tconstruct.library.events.TinkerCraftingEvent;
import slimeknights.tconstruct.library.utils.TinkerUtil;

import java.util.UUID;

/**
 * 「灵魂绑定」的署名与保护。
 *
 * <p>覆盖工具（{@code soulbound}）与盔甲（{@code soulbound_armor}）两种词条。
 *
 * <h3>整体思路：拦截式，而不是事后回收</h3>
 * 早先的做法是「等物品掉出来再捡回去」，它有两个无法根治的问题：
 * <ul>
 *   <li><b>物品喷泉</b>：客户端 {@code WorldClient#spawnEntity} 在事件被取消时会把实体塞进
 *       {@code entitySpawnQueue}，每 tick 重试 10 次、永远失败、永远塞回，于是客户端不停重建
 *       这个实体；</li>
 *   <li><b>空窗期</b>：从「物品离开栏位」到「tick 末回收」之间，物品确实在地上，别人能捡、
 *       能烧、能炸，而且容器打开时视觉不同步。</li>
 * </ul>
 * 现在改为在<b>物品离开栏位的那一瞬间</b>就拦下（见 {@link SoulboundGuard} 与
 * {@code EntityPlayer#setItemStackToSlot} 的 ASM 注入）：栏位根本不动 → 没有掉落物 → 没有喷泉 → 没有空窗期，
 * 盔甲自然留在盔甲栏。
 *
 * <h3>本类只负责两件「不该拦」的事</h3>
 * <ul>
 *   <li><b>防主动丢弃</b>：玩家按 Q、拖出 GUI、精英怪粘性 —— 都先走 {@link ItemTossEvent}
 *       （掉落物尚未生成），在这里塞回并取消即可，既无掉落物也无网络同步；</li>
 *   <li><b>署名</b>：强化台强化成功时记录强化者。</li>
 * </ul>
 * 缴械（星辉 {@code KeyDisarm} / 冰火 {@code Undone} / 更多附魔「缴械」）绕过 ItemTossEvent，
 * 由 {@link SoulboundGuard} 在 {@code setItemStackToSlot} / {@code spawnEntity} 层拦截。
 */
public final class SoulboundHandler {

    /** 工具灵魂绑定的 identifier。 */
    public static final String SOULBOUND_ID = "soulbound";
    /** 盔甲灵魂绑定的 identifier（conarm 会自动追加 _armor）。 */
    public static final String SOULBOUND_ARMOR_ID = "soulbound_armor";

    public static final String KEY_UUID = "foxSoulOwner";
    public static final String KEY_NAME = "foxSoulOwnerName";

    private SoulboundHandler() {
    }

    // ==================================================================
    // 防线 1：玩家主动丢弃 / 精英怪粘性
    // ==================================================================

    /**
     * {@link ItemTossEvent} 在掉落物<b>生成之前</b>触发（{@code ForgeHooks.onPlayerTossEvent}
     * 里事件被取消时直接返回 null，实体根本不会 spawn），因此在这里塞回去是最干净的：
     * 不会出现掉落物，也不会有网络同步。
     *
     * <p>优先放回<b>原栏位</b>（按 Q 丢的是当前选中的快捷栏，此栏此刻已被 {@code decrStackSize}
     * 清空），其次任意空位，最后背包满时把掉落物保护起来（不销毁、不消失、只有主人能捡）。
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onItemToss(ItemTossEvent event) {
        if (!FoxConfig.soulboundProtection) {
            return;
        }
        EntityPlayer player = event.getPlayer();
        if (player == null || player.world == null || player.world.isRemote) {
            return;
        }
        EntityItem entityItem = event.getEntityItem();
        if (entityItem == null) {
            return;
        }
        ItemStack stack = entityItem.getItem();
        if (stack == null || stack.isEmpty() || !isOwnedBy(stack, player)) {
            return;
        }

        // ① 原栏位：按 Q 丢出的就是当前选中的快捷栏，decrStackSize 已把它清空。
        if (player.inventory != null && player.inventory.mainInventory != null) {
            int selected = player.inventory.currentItem;
            if (selected >= 0 && selected < player.inventory.mainInventory.size()
                    && player.inventory.mainInventory.get(selected).isEmpty()) {
                player.inventory.mainInventory.set(selected, stack);
                event.setCanceled(true);
                return;
            }
        }

        // ② 任意空位（例如堆叠中丢出 1 个、原栏位仍留有其余数量）。
        ItemStack copy = stack.copy();
        if (player.inventory != null && player.inventory.addItemStackToInventory(copy)) {
            event.setCanceled(true);
            return;
        }

        // ③ 背包满：把没能放回去的剩余部分留在掉落物里，放行并保护。
        //    绝不销毁；该掉落物只有主人能捡，且不会自然消失。
        if (copy.getCount() != stack.getCount()) {
            entityItem.setItem(copy);
        }
        protectDrop(entityItem, player);
    }

    /** 保护一件掉落物：不自然消失、不被销毁、只有主人能捡。 */
    private static void protectDrop(EntityItem item, EntityPlayer owner) {
        if (item == null || item.isDead) {
            return;
        }
        try {
            if (owner != null) {
                item.setOwner(owner.getName());
            }
            item.setNoDespawn();
            item.setEntityInvulnerable(true);
            item.extinguish();
        } catch (Throwable t) {
        }
    }

    // ==================================================================
    // 署名写入（强化台强化成功后）
    // ==================================================================

    /**
     * 强化台每次成功强化后都会触发该事件，因此「后一次强化覆盖署名」天然成立：
     * 谁做的这次强化，署名就是谁。不需要放开匠魂的 {@code SingleAspect}
     * （那要改匠魂类，会与 tt2 等 coremod 冲突）。
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onToolModify(TinkerCraftingEvent.ToolModifyEvent event) {
        if (!FoxConfig.soulboundSignature) {
            return;
        }
        EntityPlayer player = event.getPlayer();
        ItemStack result = event.getItemStack();
        if (player == null || result == null || result.isEmpty()) {
            return;
        }
        NBTTagCompound tag = getSoulTag(result);
        if (tag == null) {
            return;
        }
        tag.setUniqueId(KEY_UUID, player.getUniqueID());
        tag.setString(KEY_NAME, player.getName());
    }

    // ==================================================================
    // 署名读写
    // ==================================================================

    /** 工具或盔甲任一带灵魂绑定。 */
    public static boolean hasSoulbound(ItemStack stack) {
        return getSoulTag(stack) != null;
    }

    /** 取灵魂绑定的 modifierTag（先工具后盔甲）；没有返回 null。 */
    private static NBTTagCompound getSoulTag(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTagCompound()) {
            return null;
        }
        if (TinkerUtil.hasModifier(stack.getTagCompound(), SOULBOUND_ID)) {
            return TinkerUtil.getModifierTag(stack, SOULBOUND_ID);
        }
        if (TinkerUtil.hasModifier(stack.getTagCompound(), SOULBOUND_ARMOR_ID)) {
            return TinkerUtil.getModifierTag(stack, SOULBOUND_ARMOR_ID);
        }
        return null;
    }

    /** 该物品是否「署名属于该玩家」；无署名时视为可保护（宽松）。 */
    public static boolean isOwnedBy(ItemStack stack, EntityPlayer player) {
        if (!hasSoulbound(stack)) {
            return false;
        }
        UUID owner = getOwner(stack);
        return owner == null || owner.equals(player.getUniqueID());
    }

    /** 读取署名 UUID；没有返回 null。 */
    public static UUID getOwner(ItemStack stack) {
        NBTTagCompound tag = getSoulTag(stack);
        if (tag == null || !tag.hasUniqueId(KEY_UUID)) {
            return null;
        }
        return tag.getUniqueId(KEY_UUID);
    }

    /** 读取署名玩家名；没有返回 null。 */
    public static String getOwnerName(ItemStack stack) {
        NBTTagCompound tag = getSoulTag(stack);
        if (tag == null || !tag.hasKey(KEY_NAME)) {
            return null;
        }
        String name = tag.getString(KEY_NAME);
        return name.isEmpty() ? null : name;
    }

    /** 署名显示后缀（含括号）；无署名或未启用返回空串。 */
    public static String getSignatureSuffixAny(ItemStack stack) {
        if (!FoxConfig.soulboundSignature) {
            return "";
        }
        String name = getOwnerName(stack);
        return name == null ? "" : "（" + name + "）";
    }
}
