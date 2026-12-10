package com.fox.health;

import com.fox.config.FoxConfig;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 有血死亡兜底：把「生命值明明还没到 0 却被判定死亡」的死亡拦掉。
 *
 * <h3>为什么需要它</h3>
 * 有些模组在造成伤害时不用 {@code attackEntityFrom}，而是自己算一个
 * {@code newHealth = max(0, current - damage)} 直接 {@code setHealth(newHealth)}，
 * 然后拿<b>局部变量</b> {@code newHealth <= 0} 判断死亡并直接调用 {@code entity.onDeath(source)}：
 *
 * <pre>
 *   float newHealth = Math.max(0, living.getHealth() - amount);
 *   living.setHealth(newHealth);
 *   if (newHealth <= 0) living.onDeath(source);   // ← 用的是局部变量，不看真实血量
 * </pre>
 *
 * 本模组的生命值写入减伤（半神 / 乌龟 / 落花 / 残命 / 多层护盾 / 不死下限 …）是在
 * {@code EntityDataManager.set(HEALTH, …)} 这一层把致命写入抬回正数的，所以
 * {@code living.getHealth()} 已经是正数，但那个局部变量仍然是 0 —— 于是死亡照样触发。
 *
 * <h3>后果（原版 {@code EntityPlayerMP#onDeath} 不检查真实血量）</h3>
 * <ul>
 *   <li>服务端发 {@code SPacketCombatEvent(ENTITY_DIED)}，客户端直接开原版死亡界面；</li>
 *   <li>服务端发死亡提示、记死亡次数、掉背包、清着火；</li>
 *   <li>但玩家真实血量 &gt; 0，客户端点「重生」时
 *       {@code NetHandlerPlayServer} 发现 {@code getHealth() > 0} 直接 return ——
 *       表现就是「死亡界面 + 死亡提示，但点复活还在原地」；</li>
 *   <li>不死图腾的判定在 {@code EntityLivingBase#attackEntityFrom} 里，这条路径根本不会经过，
 *       所以图腾也不会触发。</li>
 * </ul>
 *
 * <h3>拦截方式：ASM 入口钩子为主，事件监听只做兜底</h3>
 * <ol>
 *   <li><b>主路径（ASM）</b>：{@link #blockPlayerDeath(EntityPlayerMP, DamageSource)} 被注入在
 *       {@code EntityPlayerMP#onDeath} 方法最开头，在 {@code ForgeHooks.onLivingDeath} 之前直接
 *       {@code return}。优点是<b>不依赖任何事件监听的优先级/注册顺序</b>：连
 *       {@code LivingDeathEvent} 都不会发出去。</li>
 *   <li><b>兜底路径（事件）</b>：{@link #onLivingDeath(LivingDeathEvent)} 只用于「自己重写了
 *       {@code onDeath} 并绕过 {@code EntityPlayerMP#onDeath}」的模组。正常经
 *       {@code EntityPlayerMP#onDeath} 的死亡到不了这里（入口已经返回）。</li>
 * </ol>
 *
 * <h3>兜底模式（{@code death/guardMode}，默认 2）</h3>
 * <ul>
 *   <li><b>1</b>：完全不干预 —— 有生命值却触发的死亡照原版/别的模组的行为走；</li>
 *   <li><b>2</b>（默认）：完全干预 —— 只要服务端玩家的真实血量 &gt; 0 就拦下这次死亡。</li>
 * </ul>
 *
 * <p>两条边界：
 * <ol>
 *   <li>只处理服务端玩家（{@link EntityPlayerMP}）：只有它发死亡界面包 / 掉背包 / 死亡提示；
 *       生物不处理 —— 生物在血量不为 0 时调 {@code onDeath} 是很多模组的正常写法
 *       （自杀、死亡演出），拦下来会让生物卡死；</li>
 *   <li>真实血量 ≤ 0 时一律放行（真死）；本模组 {@code no_death_cancel} 的效果伤害源按约定不可取消，
 *       同样放行。</li>
 * </ol>
 */
public final class FakeDeathGuard {

    private FakeDeathGuard() {
    }

    /**
     * 主路径：{@code EntityPlayerMP#onDeath} 方法入口（ASM 注入）。
     *
     * @return true = 直接跳过整个原版死亡流程（不发死亡事件、不发包、不掉背包）
     */
    public static boolean blockPlayerDeath(EntityPlayerMP player, DamageSource source) {
        return shouldBlock(player, source);
    }

    /**
     * 兜底路径：自己发 {@code LivingDeathEvent}、绕过 {@code EntityPlayerMP#onDeath} 时取消它。
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled()) {
            return;
        }
        EntityLivingBase entity = event.getEntityLiving();
        if (!(entity instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) entity;
        if (!shouldBlock(player, event.getSource())) {
            return;
        }
        event.setCanceled(true);
    }

    /** 两条路径共用的判定：模式、是否服务端玩家、真实血量、no_death_cancel 例外。 */
    private static boolean shouldBlock(EntityPlayerMP player, DamageSource source) {
        if (FoxConfig.deathGuardMode != 2) {
            return false;
        }
        if (player == null || player.world == null || player.world.isRemote) {
            return false;
        }
        if (player.getHealth() <= 0.0F) {
            // 真死了：不干预。
            return false;
        }
        // 本模组 no_death_cancel 的效果伤害源：按约定“这一击必须能杀死”，不拦。
        return !(source instanceof com.fox.effect.FoxDamageSource
                && ((com.fox.effect.FoxDamageSource) source).isNoDeathCancel());
    }
}
