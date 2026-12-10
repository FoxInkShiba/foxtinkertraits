package com.fox.handler;

import com.fox.config.FoxConfig;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import slimeknights.tconstruct.library.modifiers.ModifierNBT;
import slimeknights.tconstruct.library.utils.TinkerUtil;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 扎根——工具强化。
 *
 * <p>用带该词条的工具命中目标后，目标被「扎根」一段时间（默认 5 秒，每次命中刷新）：
 * <ul>
 *   <li><b>1 级</b>：目标获得击退抗性加成（默认 +10，属性上限 1.0，实际即免疫击退）；</li>
 *   <li><b>2 级</b>：在 1 级基础上，每 tick 把目标的动量清零，使其无法移动。</li>
 * </ul>
 *
 * <p>为了不每 tick 遍历全部实体，这里维护一个「被扎根目标」的小集合，
 * 每 tick 只处理集合内的实体（通常为 0～几个）。
 */
public final class RootedHandler {

    /** 被扎根的目标 -> [到期世界时间, 等级]。 */
    private static final Map<EntityLivingBase, long[]> ROOTED = new ConcurrentHashMap<>();

    /** 击退抗性修饰符的固定 UUID（同一目标只用一个，避免叠加）。 */
    private static final UUID KB_MODIFIER_ID =
            UUID.fromString("3a1d5c7e-2b46-4d18-9f0a-5c6d7e8f9012");
    private static final String KB_MODIFIER_NAME = "foxtinkertraits.rooted";

    /** 触发攻击的工具需要持有的词条 identifier。 */
    private static final String MODIFIER_ID = "rooted";

    private RootedHandler() {
    }

    // ------------------------------------------------------------------
    // 命中：登记/刷新目标
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        EntityLivingBase target = event.getEntityLiving();
        if (target == null || target.world == null || target.world.isRemote) {
            return;
        }

        // 攻击者必须是玩家，且主手/副手持有带 rooted 的工具。
        if (!(event.getSource().getTrueSource() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer attacker = (EntityPlayer) event.getSource().getTrueSource();
        int level = getToolLevel(attacker);
        if (level <= 0) {
            return;
        }

        long until = target.world.getTotalWorldTime() + Math.max(1, FoxConfig.rootedDurationTicks);
        long[] state = ROOTED.get(target);
        if (state == null) {
            state = new long[] { until, level };
            ROOTED.put(target, state);
        } else {
            state[0] = until;                        // 刷新时间
            state[1] = Math.max(state[1], level);    // 等级不降级
        }

        // 立即施加一次，避免最多 1 tick 的延迟。
        applyEffects(target, (int) state[1]);
    }

    /** 取攻击者主手/副手工具上 rooted 的等级（取较高者）。 */
    private static int getToolLevel(EntityPlayer attacker) {
        ItemStack main = attacker.getHeldItemMainhand();
        ItemStack off = attacker.getHeldItemOffhand();
        int mainLevel = readLevel(main);
        int offLevel = readLevel(off);
        return Math.max(mainLevel, offLevel);
    }

    private static int readLevel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        NBTTagCompound tag = TinkerUtil.getModifierTag(stack, MODIFIER_ID);
        if (tag == null) {
            return 0;
        }
        return ModifierNBT.readTag(tag).level;
    }

    // ------------------------------------------------------------------
    // 每 tick 维护（只遍历被扎根的小集合）
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        // 必须在 START：实体是在本 tick 内用当时的 motion 移动的，
        // 若在 END 清零，本 tick 已经移动完毕，清零只影响下一 tick 的初始值，
        // 而下一 tick 的 onUpdate 又会重新赋值，表现为「完全没效果」。
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        if (ROOTED.isEmpty()) {
            return;
        }
        long now = 0L;
        boolean haveNow = false;

        Iterator<Map.Entry<EntityLivingBase, long[]>> it = ROOTED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<EntityLivingBase, long[]> entry = it.next();
            EntityLivingBase target = entry.getKey();
            long[] state = entry.getValue();

            // 目标已死亡/移除/换世界：清理并移除。
            if (target.isDead || target.world == null) {
                removeKbModifier(target);
                it.remove();
                continue;
            }
            if (!haveNow) {
                now = target.world.getTotalWorldTime();
                haveNow = true;
            }
            if (now >= state[0]) {
                removeKbModifier(target);
                it.remove();
                continue;
            }
            applyEffects(target, (int) state[1]);
        }
    }

    // ------------------------------------------------------------------
    // 效果
    // ------------------------------------------------------------------

    private static void applyEffects(EntityLivingBase target, int level) {
        applyKbModifier(target);
        if (level >= 2) {
            // 2 级：动量清零，无法移动。
            target.motionX = 0.0D;
            target.motionY = 0.0D;
            target.motionZ = 0.0D;
        }
    }

    private static void applyKbModifier(EntityLivingBase target) {
        IAttributeInstance attr = target.getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE);
        if (attr == null) {
            return;
        }
        double amount = FoxConfig.rootedKnockbackResistanceBonus;
        AttributeModifier existing = attr.getModifier(KB_MODIFIER_ID);
        if (existing != null) {
            if (Math.abs(existing.getAmount() - amount) < 1.0E-6D) {
                return; // 已是正确值
            }
            attr.removeModifier(KB_MODIFIER_ID);
        }
        attr.applyModifier(new AttributeModifier(KB_MODIFIER_ID, KB_MODIFIER_NAME, amount, 0)); // 0 = ADDITION
    }

    private static void removeKbModifier(EntityLivingBase target) {
        IAttributeInstance attr = target.getEntityAttribute(SharedMonsterAttributes.KNOCKBACK_RESISTANCE);
        if (attr != null && attr.getModifier(KB_MODIFIER_ID) != null) {
            attr.removeModifier(KB_MODIFIER_ID);
        }
    }
}
