package com.fox.traits;

import c4.conarm.lib.modifiers.ArmorModifierTrait;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import slimeknights.tconstruct.library.modifiers.ModifierAspect;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;

public class TraitPiercingProtection extends ArmorModifierTrait {

    /**
     * crashguard 的探测标记。
     *
     * <p>crashguard 会把 conarm 的「抗性」类词条（{@code ModResistantType}）整体重写成
     * 「只累加保护值、不改 newDamage」，最后统一用
     * {@code (newDamage - originalDamage) + originalDamage * remain} 结算。
     *
     * <p>如果本词条仍然直接改 {@code newDamage}，两份减伤就会<b>相加</b>：
     * 例如抗性 84% + 穿甲 18% = 102%，伤害变负被夹成 0，等于完全免伤
     * （这正是「3 级穿甲 + 50 级抗性可硬抗 /kill」的原因）。
     *
     * <p>所以本词条的减伤不再放在 conarm 的 {@code onHurt} 循环里，
     * 而是改为<b>独立乘区</b>：在 {@link LivingHurtEvent} 的最后（LOWEST）再乘一次
     * {@code (1 - 减伤率)}。这样它与 crashguard 的曲线互不干扰，也不会相加。
     *
     * <p>是否安装 crashguard 不影响本词条的计算方式，这里只保留探测能力供排查使用。
     */
    private static final String CRASHGUARD_MARKER = "com.crashguard.util.ProtectionAccumulator";

    /** crashguard 是否在场（懒检测 + 缓存）。仅用于诊断，不参与计算。 */
    private static Boolean crashguardPresent;

    public TraitPiercingProtection(int maxLevel, int freeModifiers) {
        super("piercingprotection", 0x8B7355, maxLevel, 0);
        aspects.replaceAll(aspect -> aspect == ModifierAspect.freeModifier
                ? new ModifierAspect.FreeFirstModifierAspect(this, freeModifiers)
                : aspect);
    }

    @Override
    public float onHurt(ItemStack armor, EntityPlayer player, DamageSource source,
                        float damage, float newDamage, LivingHurtEvent evt) {
        // 减伤统一放到独立的 LOWEST 监听器里做（见 onHurtFinal）。
        // 这里必须原样返回，否则会同时被 conarm 的 crashguard 结算再算一次。
        return newDamage;
    }

    /**
     * 独立乘区：在 {@code LivingHurtEvent} 的最后对「无视护甲的伤害」再乘一次减伤。
     *
     * <p>用 {@code LOWEST} 是为了排在 conarm / crashguard 之后：
     * 它们已把伤害结算完，这里再乘 {@code (1 - r)}，属于纯粹的独立乘区，
     * 不会与它们的曲线相加。
     *
     * <p>减伤率按玩家身上所有带该词条的护甲<b>累加</b>（与原实现的多件叠加语义一致），
     * 并夹到 {@code [0, 1]}。
     */
    @net.minecraftforge.fml.common.eventhandler.SubscribeEvent(
            priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
    public static void onHurtFinal(LivingHurtEvent evt) {
        if (!(evt.getEntityLiving() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) evt.getEntityLiving();
        if (player.world == null || player.world.isRemote) {
            return;
        }
        // 只处理「无视护甲」的伤害（凋零、魔法、摔落、着火、溺水等）。
        if (!evt.getSource().isUnblockable()) {
            return;
        }

        double levelSum = 0.0;
        int pieces = 0;
        // 用 getArmorInventoryList() 而不是 armorInventory：
        // 本词条原本是材料词条，由 conarm 的 onHurt 循环触发，那个循环遍历的就是
        // getArmorInventoryList()（包含 crashguard 追加的戒指）。
        // 改成独立监听器后如果只扫 armorInventory，戒指上的穿甲保护会静默失效。
        for (ItemStack stack : player.getArmorInventoryList()) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            int level = getLevelStatic(stack);
            if (level <= 0) {
                continue;
            }
            levelSum += level;
            pieces++;
        }
        if (pieces <= 0) {
            return;
        }

        final double totalLevel = levelSum;
        final double perLevel = com.fox.config.FoxConfig.piercingProtectionPerLevel;
        final double damage = evt.getAmount();
        // 配置里填了公式就用公式（返回减伤率 r），留空走内置默认实现。
        Double fromFormula = com.fox.formula.FormulaEngine.eval(
                com.fox.formula.FormulaEngine.PIERCING,
                player,
                com.fox.formula.Vars.of()
                        .put("level", totalLevel)
                        .put("pieces", pieces)
                        .put("perLevel", perLevel)
                        .put("damage", damage));
        double r = fromFormula != null
                ? fromFormula
                : Math.max(0.0, Math.min(1.0, totalLevel * perLevel));
        evt.setAmount((float) (damage * (1.0 - r)));
    }

    private int getLevel(ItemStack armor) {
        NBTTagCompound tag = TinkerUtil.getModifierTag(armor, getModifierIdentifier());
        if (tag == null) {
            return 0;
        }
        return ModifierNBT.readTag(tag).level;
    }

    /** 静态版本：供 {@link #onHurtFinal} 扫描所有护甲时使用。 */
    private static int getLevelStatic(ItemStack armor) {
        NBTTagCompound tag = TinkerUtil.getModifierTag(armor, "piercingprotection_armor");
        if (tag == null) {
            return 0;
        }
        return ModifierNBT.readTag(tag).level;
    }
}
