package com.fox.health;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.TinkerUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 盔甲词条等级缓存。
 *
 * <p><b>为什么要自建缓存</b>：construct's armory 自带的 {@code ArmorAbilityHandler}
 * 在装备变化时采用「先 {@code clearAllAbilities()} 清空、再逐件加回」的方式重建能力表。
 * 清空与重建之间存在窗口，若此刻读取（例如火焰/岩浆伤害恰好落在窗口内），
 * 所有依赖该能力表的词条都会读到 0 而失效——表现为「概率性」掉血。
 *
 * <p><b>本缓存的差异</b>：重建时先完整遍历盔甲 NBT 构建一份新表，再<b>整体原子替换</b>，
 * 因此<em>不存在</em>读到中间状态的窗口。读取时命中直接返回；未命中（首次或刚失效）才重建。
 *
 * <p>失效时机：装备变化、死亡重生、换维度、登录。
 */
public final class ArmorAbilityCache {

    /** 玩家 UUID -> (词条 identifier -> 合计等级)。整体替换，保证无中间状态。 */
    private static final Map<UUID, Map<String, Integer>> CACHE = new ConcurrentHashMap<>();

    private ArmorAbilityCache() {
    }

    /**
     * 读取玩家某盔甲词条的合计等级（多件叠加）。
     *
     * @param player     玩家
     * @param identifier 词条 identifier（含 conarm 的 {@code _armor} 后缀）
     * @return 合计等级；无该词条返回 0
     */
    public static int getLevel(EntityPlayer player, String identifier) {
        if (player == null || player instanceof FakePlayer) {
            return 0;
        }
        UUID uuid = player.getUniqueID();
        Map<String, Integer> map = CACHE.get(uuid);
        if (map == null) {
            map = rebuild(player);
            CACHE.put(uuid, map);
        }
        Integer level = map.get(identifier);
        return level == null ? 0 : level;
    }

    /** 使某玩家的缓存失效，下次读取时重建。 */
    public static void invalidate(EntityPlayer player) {
        if (player != null) {
            CACHE.remove(player.getUniqueID());
        }
    }

    /**
     * 遍历玩家全部盔甲，构建完整的 词条 -> 等级 表。
     *
     * <p>返回的是一份全新的表，调用方整体替换，因此不会出现「部分词条缺失」的中间状态。
     */
    private static Map<String, Integer> rebuild(EntityPlayer player) {
        Map<String, Integer> map = new HashMap<>();
        if (player.inventory == null || player.inventory.armorInventory == null) {
            return map;
        }
        for (ItemStack stack : player.inventory.armorInventory) {
            if (stack == null || stack.isEmpty() || ToolHelper.isBroken(stack)) {
                continue;
            }
            NBTTagList modifiers = TagUtil.getModifiersTagList(stack);
            for (int i = 0; i < modifiers.tagCount(); i++) {
                NBTTagCompound compound = modifiers.getCompoundTagAt(i);
                String identifier = compound.getString("identifier");
                if (identifier.isEmpty()) {
                    continue;
                }
                int level = ModifierNBT.readTag(compound).level;
                if (level <= 0) {
                    continue;
                }
                Integer old = map.get(identifier);
                map.put(identifier, old == null ? level : old + level);
            }
        }
        return map;
    }

    // ------------------------------------------------------------------
    // 失效触发
    // ------------------------------------------------------------------

    /** 装备变化（任一盔甲槽）。 */
    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getEntityLiving() instanceof EntityPlayer) {
            invalidate((EntityPlayer) event.getEntityLiving());
        }
    }

    /** 死亡重生。 */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        invalidate(event.player);
    }

    /** 换维度（PlayerEvent.Clone 由 Forge 在维度切换/重生时触发）。 */
    @SubscribeEvent
    public static void onClone(net.minecraftforge.event.entity.player.PlayerEvent.Clone event) {
        invalidate(event.getEntityPlayer());
    }

    /** 登录。 */
    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        invalidate(event.player);
    }
}
