package com.fox.effect;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** 效果表的事件入口：伤害三阶段、药水命中、属性/药水生命周期。 */
public final class EffectEvents {

    private EffectEvents() {
    }

    // ------------------------------------------------------------------
    // LivingHurtEvent：hurt 乘区 + 命中药水
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hurtHighest(LivingHurtEvent evt) {
        hurt(evt, EventPriority.HIGHEST);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hurtHigh(LivingHurtEvent evt) {
        hurt(evt, EventPriority.HIGH);
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void hurtNormal(LivingHurtEvent evt) {
        hurt(evt, EventPriority.NORMAL);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void hurtLow(LivingHurtEvent evt) {
        hurt(evt, EventPriority.LOW);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hurtLowest(LivingHurtEvent evt) {
        hurt(evt, EventPriority.LOWEST);
    }

    private static void hurt(LivingHurtEvent evt, EventPriority priority) {
        if (evt.isCanceled() || evt.getEntityLiving() == null) {
            return;
        }
        EntityLivingBase victim = evt.getEntityLiving();
        float amount = evt.getAmount();
        float modified = EffectTable.dispatchTaken(EffectTable.Phase.HURT, priority, victim, evt.getSource(), amount);
        modified = EffectTable.dispatchDealt(EffectTable.Phase.HURT, priority, victim, evt.getSource(), modified);
        EffectTable.dispatchPotionHit(priority, victim, evt.getSource());
        // 被打侧：target=self 给自己、target=enemy 给攻击者（攻击者是怪物也生效）
        EffectTable.dispatchPotionTaken(priority, victim, evt.getSource());
        if (priority == EventPriority.LOWEST) {
            // 选择 phase:"hurt" 的附加伤害在护甲/保护之前结算
            EffectTable.extraAtHurt(victim, evt.getSource(), modified);
            if (victim.getHealth() <= 0.0F) {
                // 附加伤害已经把目标打死：主伤害不要再打第二次
                evt.setAmount(0.0F);
                return;
            }
        }
        if (modified != amount) {
            evt.setAmount(modified);
        }
    }

    // ------------------------------------------------------------------
    // LivingDamageEvent：final 乘区（全部减伤与吸收之后、写血之前）
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void damageHighest(LivingDamageEvent evt) {
        finalDamage(evt, EventPriority.HIGHEST);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void damageHigh(LivingDamageEvent evt) {
        finalDamage(evt, EventPriority.HIGH);
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void damageNormal(LivingDamageEvent evt) {
        finalDamage(evt, EventPriority.NORMAL);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void damageLow(LivingDamageEvent evt) {
        finalDamage(evt, EventPriority.LOW);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damageLowest(LivingDamageEvent evt) {
        finalDamage(evt, EventPriority.LOWEST);
    }

    private static void finalDamage(LivingDamageEvent evt, EventPriority priority) {
        if (evt.isCanceled() || evt.getEntityLiving() == null) {
            return;
        }
        EntityLivingBase victim = evt.getEntityLiving();
        float amount = evt.getAmount();
        float modified = EffectTable.dispatchTaken(EffectTable.Phase.FINAL, priority, victim, evt.getSource(), amount);
        modified = EffectTable.dispatchDealt(EffectTable.Phase.FINAL, priority, victim, evt.getSource(), modified);
        if (modified != amount) {
            evt.setAmount(modified);
        }
        if (priority == EventPriority.LOWEST) {
            // 最终伤害确定后：独立附加伤害 + 给物品（只在这里执行一次）
            EffectTable.afterFinalDamage(victim, evt.getSource(), modified);
            if (victim.getHealth() <= 0.0F) {
                evt.setAmount(0.0F);
                return;
            }
        }
    }

    // ------------------------------------------------------------------
    // 击杀给物品
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent evt) {
        if (evt.getEntityLiving() != null) {
            // 清掉所有玩家对这只怪的 victimCounter，避免刷怪累积
            EffectTable.clearVictimCounters(evt.getEntityLiving());
            // 死亡实体也可能是攻击者：清掉玩家按它记录的 attackerCounter
            EffectTable.clearAttackerCounters(evt.getEntityLiving());
        }
        if (evt.getEntityLiving() == null || evt.getSource() == null) {
            return;
        }
        Entity killer = evt.getSource().getTrueSource();
        if (killer instanceof EntityPlayer) {
            EffectTable.dispatchGive("kill", (EntityPlayer) killer, evt.getEntityLiving());
        }
    }

    // ------------------------------------------------------------------
    // 破坏方块给物品
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent evt) {
        if (evt.getPlayer() == null || evt.getWorld() == null || evt.getWorld().isRemote) {
            return;
        }
        EffectTable.dispatchGive("block", evt.getPlayer(), null);
    }

    // ------------------------------------------------------------------
    // 生命周期：属性修饰符重算
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent evt) {
        if (evt.getEntityLiving() instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) evt.getEntityLiving();
            EffectTable.applyAttributes(player);
            EffectTable.applyNbtStats(player);
        }
    }

    @SubscribeEvent
    public static void onLoggedIn(PlayerLoggedInEvent evt) {
        if (evt.player != null) {
            EffectTable.applyAttributes(evt.player);
            EffectTable.applyNbtStats(evt.player);
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerLoggedOutEvent evt) {
        if (evt.player != null) {
            EffectTable.clearPlayerState(evt.player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent evt) {
        if (evt.player != null) {
            EffectTable.applyAttributes(evt.player);
            EffectTable.applyNbtStats(evt.player);
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone evt) {
        if (evt.getEntityPlayer() != null) {
            EffectTable.applyAttributes(evt.getEntityPlayer());
            EffectTable.applyNbtStats(evt.getEntityPlayer());
        }
    }

    // ------------------------------------------------------------------
    // 持久化存储（存档级）
    // ------------------------------------------------------------------

    /** 主世界加载时把存档里的持久计数器/文本读进来。 */
    @SubscribeEvent
    public static void onWorldLoad(WorldEvent.Load evt) {
        if (evt.getWorld() == null || evt.getWorld().isRemote) {
            return;
        }
        if (evt.getWorld().provider != null && evt.getWorld().provider.getDimension() == 0) {
            EffectStore.attach(evt.getWorld());
        }
    }

    /** 主世界保存时确保持久化存储标记为脏（写入时其实已经标过）。 */
    @SubscribeEvent
    public static void onWorldSave(WorldEvent.Save evt) {
        if (evt.getWorld() == null || evt.getWorld().isRemote) {
            return;
        }
        if (evt.getWorld().provider != null && evt.getWorld().provider.getDimension() == 0) {
            EffectStore.flush();
        }
    }

    // ------------------------------------------------------------------
    // 每 tick：自身药水刷新
    // ------------------------------------------------------------------

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent evt) {
        if (evt.phase != TickEvent.Phase.END || evt.player == null || evt.player.world == null
                || evt.player.world.isRemote) {
            return;
        }
        EffectTable.tickPlayer(evt.player);
    }
}
