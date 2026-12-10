package com.fox.client;

import com.fox.config.FoxConfig;
import com.fox.elytra.ElytraFlight;
import com.fox.network.ThrusterFuelMessage;
import com.fox.network.ThrusterNetwork;
import com.fox.thruster.ThrusterFlight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * 推进器的客户端处理：跳跃手势、推进/滑翔助推的物理、燃料消耗与上报。
 *
 * <p>按键判定（不含界面输入时）：
 * <ul>
 *   <li><b>没鞘翅</b>：地面起跳后在空中再按两次跳跃（共 3 击）解锁推进，之后按住跳跃推进；
 *       松开后只要还在空中，再按住依旧是推进。</li>
 *   <li><b>有鞘翅</b>（原版鞘翅或鞘翅飞行胸甲）：鞘翅飞行触发方式<strong>和原版一致</strong>
 *       （空中按住跳跃起飞）；要纯垂直推进则蹲下<b>双击跳跃</b>解锁（第一下就是地面起跳也行，
 *       不要求先进入滑翔），然后按住跳跃上升。蹲下时服务端会跳过原版起飞包，避免刚解锁推进
 *       就被切成滑翔。</li>
 *   <li><b>鞘翅滑翔中</b>：自动消耗燃料做烟花火箭式助推维持速度，速度已经超过烟花能推到的
 *       速度时不消耗、也不助推。</li>
 * </ul>
 */
public final class ThrusterClientHandler {

    /** 客户端 tick 计数，用来算双击间隔/同步间隔。 */
    private static int tick;

    /** 上一 tick 的跳跃键状态：只在新按下时计数。 */
    private static boolean lastJumpDown;

    /** 上一次跳跃按下的 tick、当时是否蹲着（双击判定用）。 */
    private static int lastPressTick = -1000;
    private static boolean lastPressSneaking;

    /** 没鞘翅时本次滞空已经按了几次跳跃（地面起跳算重置，空中两次解锁）。 */
    private static int airPresses;

    /** 本轮滞空是否已经解锁推进模式。 */
    private static boolean armed;

    /** 本轮滞空是否已经给过「刚起飞」的初速度（只在第一次推进时给，空中重新按不给）。 */
    private static boolean impulseGiven;

    /** 当前是否正在推进；上一 tick 的活跃状态用于在停止时补一次燃料同步。 */
    private static boolean thrusting;
    private static boolean wasActive;

    /** 当前是否正在做鞘翅滑翔助推（和下砸的「推进器优先」判定共用）。 */
    private static boolean boosting;

    /** 客户端燃料镜像（服务端会把上报值写回 NBT，NBT 只增不减，不会覆盖本地消耗）。 */
    private static double fuel;
    private static boolean fuelInit;

    /** 上次上报燃料的 tick。 */
    private static int lastSentTick = -1000;

    /** 上一 tick 是否在地面：用来把「地面起跳那一下」和空中连按区分开。 */
    private static boolean wasOnGround = true;

    /** 当前玩家，换人/重进世界时重置状态。 */
    private static EntityPlayerSP lastPlayer;

    private ThrusterClientHandler() {
    }

    /** preInit 调用：注册客户端 tick。 */
    public static void init() {
        MinecraftForge.EVENT_BUS.register(ThrusterClientHandler.class);
    }

    /**
     * 当前这一 tick 推进器是否真的在工作（垂直推进或鞘翅滑翔助推）。
     *
     * <p>供下砸的客户端处理器让路用：玩家同时按着蹲 + 跳时，只要推进器已经推进起来，
     * 推进器优先，下砸不再额外往下拽。
     */
    public static boolean isPropelling() {
        return thrusting || boosting;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ++tick;
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null) {
            resetAll(null);
            lastJumpDown = false;
            return;
        }
        if (player != lastPlayer) {
            resetAll(player);
        }

        boolean jumpDown = mc.currentScreen == null && mc.gameSettings.keyBindJump.isKeyDown();
        boolean jumpPressed = jumpDown && !lastJumpDown;
        lastJumpDown = jumpDown;

        ItemStack boots = ThrusterFlight.bootsOf(player);
        int level = ThrusterFlight.traitLevel(boots);
        if (level <= 0) {
            // 没穿推进器：只清状态，不上报 fuel=0（否则会把靴子 NBT 里的燃料写没）。
            resetFlightState();
            wasActive = false;
            fuel = 0.0D;
            fuelInit = false;
            return;
        }
        // 燃料镜像：NBT 明显变大 = 强化台加了新烟花；其它变化都是自己上报后的回显，忽略。
        double nbtFuel = ThrusterFlight.readFuel(boots);
        if (!fuelInit || nbtFuel > fuel + 0.5D) {
            fuel = nbtFuel;
            fuelInit = true;
        }

        ItemStack chest = player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
        boolean elytraCapable = ElytraFlight.isFlightChest(chest);
        boolean onGround = player.onGround;
        boolean prevOnGround = wasOnGround;
        wasOnGround = onGround;

        // 落地 / 入水 / 创造飞行：本轮手势与推进全部作废。
        if (onGround || player.isInWater() || player.capabilities.isFlying) {
            resetFlightState();
        }

        if (jumpPressed) {
            // 真·空中按下：起跳那一下（上一 tick 还在地面）不算空中连按。
            boolean midairPress = !onGround && !prevOnGround;
            boolean sneaking = player.isSneaking();
            if (elytraCapable) {
                // 有鞘翅：蹲下双击跳跃解锁纯垂直推进（第一下可以就是地面起跳，不用先飞起来）。
                if (sneaking && lastPressSneaking
                        && tick - lastPressTick
                        <= Math.max(1, FoxConfig.thrusterDoubleTapTicks)) {
                    armed = true;
                }
                lastPressSneaking = sneaking;
            } else if (midairPress) {
                // 没鞘翅：空中再按两次，第 3 击解锁推进。
                ++airPresses;
                if (airPresses >= 2) {
                    armed = true;
                }
                lastPressSneaking = false;
            } else {
                // 地面起跳那一下：清空空中连击，避免把起跳算成空中第一次按下。
                airPresses = 0;
                lastPressSneaking = false;
            }
            lastPressTick = tick;
        }

        boolean wasThrusting = thrusting;
        if (player.isElytraFlying()) {
            // 已经滑翔：交给下面的火箭助推，推进模式不参与。
            armed = false;
            airPresses = 0;
            thrusting = false;
        } else {
            thrusting = armed && jumpDown && !onGround && fuel > 0.0D;
        }

        boosting = false;
        if (thrusting) {
            if (!wasThrusting && !impulseGiven) {
                // 刚起飞：只给一次刚好抵消重力的初速度；空中重新按不再给，只靠每 tick 加速慢慢升。
                ThrusterFlight.applyHoverImpulse(player, level);
                impulseGiven = true;
            }
            ThrusterFlight.applyHover(player, level);
            player.fallDistance = 0.0F;
            fuel = Math.max(0.0D, fuel - ThrusterFlight.hoverFuelPerTick(player, level));
            if (fuel <= 0.0D) {
                thrusting = false;
            }
        } else if (player.isElytraFlying() && fuel > 0.0D) {
            if (ThrusterFlight.applyGlideBoost(player, level)) {
                boosting = true;
                fuel = Math.max(0.0D, fuel - ThrusterFlight.glideFuelPerTick(player, level));
            }
        }

        boolean active = thrusting || boosting;
        if (active) {
            // 刚开始推进立刻报一次（服务端要靠它重置摔落高度），之后每 10 tick 报一次。
            if (!wasActive || tick - lastSentTick >= 10) {
                sendFuel(true);
            }
        } else if (wasActive) {
            // 停止消耗时补一次，别让最后不到 1 秒的消耗留在客户端。
            sendFuel(false);
        }
        wasActive = active;
    }

    /** 上报当前燃料，服务端写回物品 NBT；active 时顺便清零服务端摔落高度。 */
    private static void sendFuel(boolean active) {
        lastSentTick = tick;
        ThrusterNetwork.CHANNEL.sendToServer(new ThrusterFuelMessage(fuel, active));
    }

    private static void resetAll(EntityPlayerSP player) {
        lastPlayer = player;
        resetFlightState();
        wasOnGround = true;
        fuel = 0.0D;
        fuelInit = false;
        wasActive = false;
        lastSentTick = -1000;
    }

    /** 只清手势/推进状态，不动燃料镜像（卸下再穿上靴子时还能接着用）。 */
    private static void resetFlightState() {
        armed = false;
        thrusting = false;
        boosting = false;
        impulseGiven = false;
        airPresses = 0;
        lastPressSneaking = false;
        lastPressTick = -1000;
    }
}
