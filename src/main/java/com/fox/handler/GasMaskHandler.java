package com.fox.handler;

import com.fox.config.FoxConfig;
import com.fox.formula.FormulaEngine;
import com.fox.formula.Vars;
import com.fox.util.FoxFields;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraftforge.event.entity.living.PotionEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;

import java.util.Random;

/**
 * 防毒面具 / 超级防毒面具：穿戴在头上时，按模式与概率取消药水效果的施加。
 *
 * <p>模式（由「模式强化」{@code gasmask_mode<N>_armor} 覆盖，默认取配置值）：
 * <ul>
 *   <li>模式 1：只取消<b>负面</b>效果（原有行为）；</li>
 *   <li>模式 2：取消<b>负面 + 中立</b>效果（中立 = 既非负面也非增益）；</li>
 *   <li>模式 3：取消<b>所有</b>效果（负面 + 中立 + 增益）。</li>
 * </ul>
 *
 * <p>普通防毒面具按「等级 × perLevel」的概率取消；超级防毒面具 100% 取消。
 */
public final class GasMaskHandler {

    /** 两个面具共用同一族模式强化。 */
    public static final String MODE_BASE_ID = "gasmask";
    public static final int MAX_MODE = 3;

    private static final Random RANDOM = new Random();

    private GasMaskHandler() {
    }

    @SubscribeEvent
    public static void onPotionApplicable(PotionEvent.PotionApplicableEvent event) {
        EntityLivingBase living = event.getEntityLiving();
        if (!(living instanceof EntityPlayer)) {
            return;
        }

        EntityPlayer player = (EntityPlayer) living;

        // 检查头盔
        ItemStack helmet = player.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
        if (helmet.isEmpty()) {
            return;
        }

        int superLevel = getLevel(helmet, "supergasmask_armor");
        int level = getLevel(helmet, "gasmask_armor");
        if (superLevel <= 0 && level <= 0) {
            return;
        }

        // 解析模式：两个面具共用，默认取配置值。
        int mode = TimingResolver.resolve(player, MODE_BASE_ID, FoxConfig.gasMaskMode, MAX_MODE);
        if (!shouldBlock(event.getPotionEffect().getPotion(), mode)) {
            return;
        }

        // 超级防毒面具：默认 100% 取消，可用公式改概率。
        if (superLevel > 0) {
            Double fromFormula = FormulaEngine.eval(
                    FormulaEngine.SUPER_GASMASK,
                    player,
                    Vars.of()
                            .put("level", superLevel)
                            .put("mode", mode));
            double chance = fromFormula != null ? fromFormula : 1.0;
            if (chance >= 1.0 || RANDOM.nextFloat() < chance) {
                event.setResult(Event.Result.DENY);
            }
            return;
        }

        // 普通防毒面具：默认「等级 × perLevel」概率取消，可用公式改。
        double perLevel = FoxConfig.gasMaskPerLevel;
        Double fromFormula = FormulaEngine.eval(
                FormulaEngine.GASMASK,
                player,
                Vars.of()
                        .put("level", level)
                        .put("perLevel", perLevel)
                        .put("mode", mode));
        double chance = fromFormula != null ? fromFormula : level * perLevel;
        if (chance >= 1.0 || RANDOM.nextFloat() < chance) {
            event.setResult(Event.Result.DENY);
        }
    }

    /**
     * 按模式判断该药水是否应被取消。
     *
     * @param mode 1=仅负面；2=负面+中立；3=全部
     */
    private static boolean shouldBlock(Potion potion, int mode) {
        boolean bad = FoxFields.isBadEffect(potion);
        boolean good = FoxFields.isBeneficial(potion);

        switch (mode) {
            case 3:
                return true;                 // 全部
            case 2:
                return bad || (!bad && !good); // 负面 + 中立
            default:
                return bad;                  // 仅负面
        }
    }

    private static int getLevel(ItemStack stack, String identifier) {
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, identifier);
        if (tag == null) {
            return 0;
        }
        return ModifierNBT.readTag(tag).level;
    }
}
