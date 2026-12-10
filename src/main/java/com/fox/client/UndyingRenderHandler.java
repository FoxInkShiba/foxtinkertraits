package com.fox.client;

import com.fox.config.FoxConfig;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TagUtil;
import slimeknights.tconstruct.library.utils.ToolHelper;

/**
 * 不死词条的客户端外观：穿戴者渲染成半透明的暗色剪影。
 *
 * <p>颜色刻意压到接近黑色（略微偏冷），透明度比幽灵模式的 0.5 更低（默认 0.32），
 * 用来和普通玩家、以及其它模组的“幽灵/虚化”效果区分开。
 *
 * <p>判定不读 conarm 的能力表：那张表在客户端只为本地玩家重建，其他玩家的数据恒为空；
 * 这里直接扫描渲染对象盔甲槽里同步过来的 NBT（{@code undying_armor} 词条），
 * 双方都能正确判定。NBT 缺失或装备损坏时不显示。
 *
 * <p>只做状态设置，不改模型；{@link RenderPlayerEvent.Post} 里完整还原，
 * 避免把混合/深度状态泄漏给后续实体渲染。
 */
@SideOnly(Side.CLIENT)
public final class UndyingRenderHandler {

    /** conarm 的盔甲词条 identifier 统一带 _armor 后缀。 */
    private static final String MODIFIER_ID = "undying_armor";

    /** 近黑的冷色，保留一点明暗层次，避免完全变成纯黑剪影。 */
    private static final float TINT_R = 0.12f;
    private static final float TINT_G = 0.12f;
    private static final float TINT_B = 0.15f;

    private UndyingRenderHandler() {
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        if (!shouldTint(event.getEntityPlayer())) {
            return;
        }

        GlStateManager.enableBlend();
        GlStateManager.blendFunc(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.enableAlpha();
        GlStateManager.color(TINT_R, TINT_G, TINT_B, FoxConfig.undyingRenderAlpha);
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        if (!shouldTint(event.getEntityPlayer())) {
            return;
        }

        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        GlStateManager.disableBlend();
    }

    private static boolean shouldTint(EntityPlayer player) {
        return FoxConfig.undyingEnabled
                && FoxConfig.undyingRenderEnabled
                && hasUndyingArmor(player);
    }

    public static boolean hasUndyingArmor(EntityPlayer player) {        if (player == null || player.inventory == null) {
            return false;
        }
        java.util.List<ItemStack> armor = player.inventory.armorInventory;
        if (armor == null) {
            return false;
        }
        for (ItemStack stack : armor) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            if (getUndyingLevel(stack) > 0) {
                return true;
            }
        }
        return false;
    }

    private static int getUndyingLevel(ItemStack stack) {
        if (ToolHelper.isBroken(stack)) {
            return 0;
        }
        NBTTagList modifiers = TagUtil.getModifiersTagList(stack);
        for (int i = 0; i < modifiers.tagCount(); i++) {
            NBTTagCompound compound = modifiers.getCompoundTagAt(i);
            if (!MODIFIER_ID.equals(compound.getString("identifier"))) {
                continue;
            }
            int level = ModifierNBT.readTag(compound).level;
            if (level > 0) {
                return level;
            }
        }
        return 0;
    }
}
