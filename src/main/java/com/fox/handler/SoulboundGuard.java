package com.fox.handler;

import com.fox.config.FoxConfig;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import java.util.List;
import java.util.UUID;

/**
 * 灵魂绑定的「拦截式」防缴械核心判定。
 *
 * <h3>要解决的根本问题：防刷物品</h3>
 * 缴械不是一个动作，而是<b>两个动作的组合</b>，各家的先后顺序还不一样：
 * <pre>
 *   冰火 Undone / 更多附魔 / 分离术卷轴：  先 entityDropItem(...) → 后 setItemStackToSlot(EMPTY)
 *   星辉 KeyDisarm：                      先 setItemStackToSlot(EMPTY) → 后 dropItemNaturally(...)
 * </pre>
 * 只拦一半必定出事：
 * <ul>
 *   <li>只拦掉落 → 栏位照旧被清空 → <b>物品凭空消失</b>；</li>
 *   <li>只拦清空 → 原件留在栏位、地上又多一份 → <b>刷物品</b>。</li>
 * </ul>
 * 因此这里设置<b>两条互相独立、与先后顺序无关</b>的不变式，各自在自己那一层拦住：
 * <ul>
 *   <li><b>不变式 A（清空侧）</b>：{@link #shouldBlockSlotClear} —— 清空一个「此刻仍然装着
 *       完好灵魂绑定物品」的栏位，就是缴械；</li>
 *   <li><b>不变式 B（掉落侧）</b>：{@link #shouldBlockDrop} —— 一件「此刻仍在某个存活玩家背包里」
 *       的灵魂绑定物品被丢出来，就是缴械产生的副本。</li>
 * </ul>
 * 两条合起来：无论缴械方先掉后清还是先清后掉，<b>既不刷物品、也不丢物品</b>。
 *
 * <h3>为什么这样能自动区分「缴械」与「玩家自己的操作」</h3>
 * <b>不变式 A</b> 的关键在于：原版所有「合法消耗物品」的写法都是
 * 「先把物品 <b>原地 shrink 到 0</b>，再清空栏位」——
 * <pre>
 *   工具打坏：  itemstack.hitEntity(...);        if (itemstack.isEmpty()) setHeldItem(EMPTY);
 *   护盾破碎：  activeItemStack.damageItem(...); if (isEmpty())           setItemStackToSlot(EMPTY);
 *   星辉献祭：  held.shrink(1);                  if (held.getCount() &lt;= 0) setHeldItem(EMPTY);
 *   知识之书：  （使用后直接清空，槽里此刻已空）
 * </pre>
 * 也就是说，调用清空的那一刻，<b>槽里已经是空的</b>，判据自然不成立 → 放行。
 * 而缴械是<b>直接清掉一个满槽</b> → 命中。这条判据不需要知道是谁在缴械，也不需要调用栈。
 *
 * <p><b>不变式 B</b> 的关键在于：正因为 A 保住了栏位，缴械掉落发生时原件必然还在背包里，
 * 于是「掉落物仍在某存活玩家背包中」就成了缴械的充分特征。反过来，从<b>箱子/地面/死亡掉落</b>
 * 产生的灵魂绑定物品不在任何人背包里 → 放行，不会误杀。
 *
 * <h3>与旧实现的区别</h3>
 * 旧实现靠「是否处于攻击调用栈内」来识别缴械，这只能覆盖「攻击流程内」的缴械，
 * 对分离术卷轴（网络包回调）、投射物（早于 attackEntityFrom）等一律漏拦。
 * 现在改用上面两条与来源无关的不变式，不再依赖调用栈。
 */
public final class SoulboundGuard {

    private SoulboundGuard() {
    }

    // ==================================================================
    // 不变式 A：栏位清空（EntityPlayer#setItemStackToSlot 的 HEAD）
    // ==================================================================

    /**
     * 是否应拦下这次「清空栏位」。
     *
     * <p>判据：<b>准备写入空物品</b> 且 <b>该栏位此刻仍装着完好的灵魂绑定物品</b>
     * 且 <b>持有者存活</b> 且 <b>不是「同一对象被搬到另一个栏位」的搬移</b>。
     *
     * <p>合法消耗（工具打坏 / 护盾破碎 / 献祭物品）在调用本方法前已经把物品
     * {@code shrink} 到空，因此「槽里仍是完好物品」不成立，自动放行。
     *
     * @param player   被清空栏位的玩家
     * @param slot     目标栏位
     * @param incoming 准备写入的物品（{@code setItemStackToSlot} 的入参）
     * @return true 表示这次清空是缴械，应取消
     */
    public static boolean shouldBlockSlotClear(EntityPlayer player, EntityEquipmentSlot slot,
                                               ItemStack incoming) {
        if (!FoxConfig.soulboundProtection || !FoxConfig.soulboundIntercept) {
            return false;
        }
        // 只处理「清空」：传非空是换装/交换，放行。
        if (incoming != null && !incoming.isEmpty()) {
            return false;
        }
        if (player == null || slot == null || player.world == null) {
            return false;
        }
        // 死亡掉落交给匠魂本体 / conarm 的 ModSoulbound 处理，这里不插手。
        if (player.isDead || !player.isEntityAlive()) {
            return false;
        }
        // 核心判据：此刻槽里必须还装着「完好的灵魂绑定物品」。
        // 工具打坏 / 护盾破碎 / 献祭时槽里已经是空的，因此这里会放行。
        ItemStack current = player.getItemStackFromSlot(slot);
        if (current == null || current.isEmpty() || !SoulboundHandler.hasSoulbound(current)) {
            return false;
        }
        // 署名属于别人时不拦（避免误伤他人的物品）。
        UUID owner = SoulboundHandler.getOwner(current);
        if (owner != null && !owner.equals(player.getUniqueID())) {
            return false;
        }
        // 排除「同一件物品被搬到另一个栏位」的搬移（典型：按 F 换手）。
        //
        // 原版换手（NetHandlerPlayServer 的 SWAP_HELD_ITEMS）是两步：
        //   ① setHeldItem(OFF_HAND, 主手物品)   ← 副手先拿到主手那个对象
        //   ② setHeldItem(MAIN_HAND, 空的副手)  ← 再来清空主手
        // 第 ② 步会命中「槽里仍是完好灵魂绑定物品」。若不排除，换手会被取消，
        // 结果是主手与副手同时持有同一个对象 —— 反而刷了物品。
        //
        // 判据是「同一个对象同时出现在两个以上栏位」，只比引用相等：
        // 背包里两件同名同署名的工具是两个不同对象，不会被误排除。
        if (heldInMultipleSlots(player, current)) {
            return false;
        }
        return true;
    }

    // ==================================================================
    // 不变式 B：掉落物生成（World#spawnEntity / WorldClient#spawnEntity 的 HEAD）
    // ==================================================================

    /**
     * 是否应拦下这个灵魂绑定掉落物的生成。
     *
     * <p>判据：<b>该物品此刻仍在某个存活玩家的背包（含装备栏/副手）里</b>。
     *
     * <p>因为不变式 A 保证了缴械不会真的清空栏位，所以缴械方丢出来的那份
     * 「副本」出现时，原件必然还在主人身上 —— 这就是刷物品，必须拦。
     * 而箱子/地面/死亡掉落的灵魂绑定物品不在任何人背包里，因此放行。
     *
     * <p>注意：<b>不能</b>因为 {@code world.isRemote} 就放行 —— 客户端 {@code WorldClient}
     * 也是 remote，而客户端本地预测同样会生成缴械掉落物，必须一并拦下。
     */
    public static boolean shouldBlockDrop(World world, EntityItem item) {
        if (!FoxConfig.soulboundProtection || !FoxConfig.soulboundIntercept) {
            return false;
        }
        if (world == null || item == null) {
            return false;
        }
        ItemStack stack = item.getItem();
        if (stack == null || stack.isEmpty() || !SoulboundHandler.hasSoulbound(stack)) {
            return false;
        }
        // 找出「此刻背包/装备栏里还带着这件物品」的存活玩家。
        //
        // 用 world.playerEntities：服务端是本世界全部玩家；客户端是本地玩家 + 已知的其他玩家
        // （客户端拿不到服务端玩家列表，但本地玩家与远程玩家的装备栏都是同步的，足以覆盖缴械）。
        if (!isHeldByLivingPlayer(world, stack)) {
            // 不在任何人背包里：箱子/地面/死亡掉落的正常物品，放行。
            return false;
        }
        return true;
    }

    // ==================================================================
    // 工具方法
    // ==================================================================

    /**
     * 这件物品（<b>同一个对象</b>）此刻是否被玩家<b>同时</b>放在两个以上的栏位里。
     *
     * <p>只比较引用相等，用于识别「搬移」（如换手）而不是「清空」。
     *
     * <p>为什么是「计数 &gt; 1」而不是「别处也能找到」：调用清空的那一刻，
     * 被清空的那个栏位<b>本身还装着这个对象</b>（写入尚未发生），若只问「别处有没有」，
     * 遍历时必然先找到它自己，导致所有清空都被误放行、拦截完全失效。
     * 只有「同一个对象同时出现在两处」才是搬移（换手），此时才放行。
     */
    private static boolean heldInMultipleSlots(EntityPlayer player, ItemStack stack) {
        if (player.inventory == null || stack == null) {
            return false;
        }
        int count = 0;
        if (player.inventory.mainInventory != null) {
            for (ItemStack held : player.inventory.mainInventory) {
                if (held == stack) {
                    count++;
                }
            }
        }
        if (player.inventory.armorInventory != null) {
            for (ItemStack held : player.inventory.armorInventory) {
                if (held == stack) {
                    count++;
                }
            }
        }
        if (player.inventory.offHandInventory != null) {
            for (ItemStack held : player.inventory.offHandInventory) {
                if (held == stack) {
                    count++;
                }
            }
        }
        return count > 1;
    }

    /**
     * 在所有在线玩家中寻找「此刻背包里仍带着这件灵魂绑定物品」的人。
     *
     * <p>覆盖主背包、盔甲栏、副手与主手。死亡玩家跳过（死亡掉落交给 ModSoulbound）。
     */
    private static boolean isHeldByLivingPlayer(World world, ItemStack dropped) {
        List<EntityPlayer> players = world.playerEntities;
        if (players == null) {
            return false;
        }
        for (EntityPlayer player : players) {
            if (player == null || player.inventory == null) {
                continue;
            }
            if (player.isDead || !player.isEntityAlive()) {
                continue;
            }
            if (holdsItem(player, dropped)) {
                return true;
            }
        }
        return false;
    }

    /** 玩家当前是否带着这件物品（背包 / 盔甲 / 副手）。 */
    private static boolean holdsItem(EntityPlayer player, ItemStack dropped) {
        if (player.inventory == null) {
            return false;
        }
        if (player.inventory.mainInventory != null) {
            for (ItemStack held : player.inventory.mainInventory) {
                if (sameSoulItem(held, dropped)) {
                    return true;
                }
            }
        }
        if (player.inventory.armorInventory != null) {
            for (ItemStack held : player.inventory.armorInventory) {
                if (sameSoulItem(held, dropped)) {
                    return true;
                }
            }
        }
        if (player.inventory.offHandInventory != null) {
            for (ItemStack held : player.inventory.offHandInventory) {
                if (sameSoulItem(held, dropped)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 两个物品是否「同一件灵魂绑定物品」。
     *
     * <p>先比引用（星辉 / 分离术丢的就是原对象），再比「物品类型 + 灵魂绑定词条 + 署名 UUID」。
     * 冰火丢的是扣过耐久的 {@code copy()}，NBT 不完全相等，因此这里<b>不比较耐久</b>。
     */
    private static boolean sameSoulItem(ItemStack a, ItemStack b) {
        if (a == b) {
            return true;
        }
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) {
            return false;
        }
        if (a.getItem() != b.getItem()) {
            return false;
        }
        // 比较耐久之外的 NBT（忽略 ItemDamage）：冰火丢的是扣过耐久的副本。
        if (!ignoreDamageTagsEqual(a, b)) {
            return false;
        }
        if (!SoulboundHandler.hasSoulbound(a) || !SoulboundHandler.hasSoulbound(b)) {
            return false;
        }
        UUID ownerA = SoulboundHandler.getOwner(a);
        UUID ownerB = SoulboundHandler.getOwner(b);
        if (ownerA != null || ownerB != null) {
            return ownerA != null && ownerA.equals(ownerB);
        }
        return true;
    }

    /**
     * 忽略耐久（{@code ItemDamage}）比较两个物品的 NBT。
     *
     * <p>{@code ItemStack.areItemStackTagsEqual} 会把耐久算进去，而冰火 {@code Undone}
     * 丢出来的是 {@code copy()} 且已 {@code attemptDamageItem} 扣过耐久，直接比较会失败。
     */
    private static boolean ignoreDamageTagsEqual(ItemStack a, ItemStack b) {
        boolean aHas = a.hasTagCompound();
        boolean bHas = b.hasTagCompound();
        if (!aHas && !bHas) {
            return true;
        }
        if (aHas != bHas) {
            return false;
        }
        NBTTagCompound ta = a.getTagCompound().copy();
        NBTTagCompound tb = b.getTagCompound().copy();
        ta.removeTag("Damage");
        tb.removeTag("Damage");
        return ta.equals(tb);
    }
}
