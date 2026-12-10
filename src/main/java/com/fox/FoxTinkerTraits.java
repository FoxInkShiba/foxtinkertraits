package com.fox;

import com.fox.config.FoxConfig;
import com.fox.autoattack.CapabilityOffhandCooldown;
import com.fox.autoattack.OffhandCooldownHandler;
import com.fox.handler.BlossomHandler;
import com.fox.handler.CounterHandler;
import com.fox.handler.GasMaskHandler;
import com.fox.health.LifeContractHandler;
import com.fox.network.AutoAttackNetwork;
import com.fox.recipe.RecipeMatchCombined;
import com.fox.traits.TraitAutoAttack;
import com.fox.traits.TraitDemigod;
import com.fox.traits.TraitTurtle;
import com.fox.traits.TraitBlossom;
import com.fox.traits.TraitLifeContract;
import com.fox.traits.TraitCounter;
import com.fox.traits.TraitGasMask;
import com.fox.traits.TraitSuperGasMask;
import com.fox.traits.TraitWeaponMaster;
import com.fox.traits.TraitMultiStrike;
import com.fox.traits.TraitPiercingProtection;
import com.fox.traits.TraitStarAbsorb;
import com.fox.traits.TraitMultiLayerArmor;
import com.fox.traits.TraitSans;
import com.fox.traits.TraitRooted;
import com.fox.traits.TraitEssence;
import com.fox.traits.TraitTimingMode;
import com.fox.traits.TraitBlue;
import com.fox.traits.TraitRed;
import com.fox.traits.TraitPurple;
import com.fox.traits.TraitElytraFlight;
import com.fox.traits.TraitThruster;
import com.fox.traits.TraitSlam;
import com.fox.traits.TraitSweetener;
import com.fox.traits.TraitSweetenerArmor;
import com.fox.elytra.ElytraFlight;
import com.fox.elytra.ElytraFlightRecipe;
import com.fox.network.ElytraFlightNetwork;
import com.fox.network.ThrusterNetwork;
import com.fox.thruster.ThrusterFuelRecipeMatch;
import com.fox.entity.EntityBlue;
import com.fox.entity.EntityRed;
import com.fox.entity.EntityPurple;
import com.fox.handler.BlueHandler;
import com.fox.network.BlueNetwork;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import com.fox.handler.StarAbsorbHandler;
import com.fox.handler.MultiLayerArmorHandler;
import com.fox.handler.SansHandler;
import com.fox.handler.RootedHandler;
import com.fox.handler.EssenceHandler;
import com.fox.network.MultiLayerSync;
import com.fox.undying.TraitUndying;
import com.fox.undying.UndyingPresenceHandler;
import c4.conarm.lib.modifiers.ArmorModifierTrait;
import c4.conarm.lib.utils.RecipeMatchHolder;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import slimeknights.tconstruct.library.modifiers.Modifier;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.common.MinecraftForge;

import java.util.ArrayList;
import java.util.List;

@Mod(
        modid = FoxTinkerTraits.MODID,
        name = FoxTinkerTraits.NAME,
        version = FoxTinkerTraits.VERSION,
        dependencies = "required-after:conarm;required-after:tconstruct"
)
public class FoxTinkerTraits {

    public static final String MODID = "foxtinkertraits";
    public static final String NAME = "Fox's Tinker Traits";
    public static final String VERSION = "1.0";

    public static TraitDemigod demigod;
    public static TraitTurtle turtle;
    public static TraitBlossom blossom;
    public static TraitLifeContract lifeContract;
    public static TraitGasMask gasMask;
    public static TraitSuperGasMask superGasMask;
    public static TraitCounter counter;
    public static TraitAutoAttack autoAttack;
    public static TraitWeaponMaster weaponMaster;
    public static TraitMultiStrike multiStrike;
    public static TraitPiercingProtection piercingProtection;
    public static TraitStarAbsorb starAbsorb;
    public static TraitMultiLayerArmor multiLayerArmor;
    public static TraitSans sans;
    public static TraitRooted rooted;
    public static TraitEssence essence;
    public static TraitBlue blue;
    public static TraitRed red;
    public static TraitPurple purple;
    public static TraitElytraFlight elytraFlight;
    public static TraitThruster thruster;
    public static TraitSlam slam;
    public static TraitSweetener sweetener;
    public static TraitSweetenerArmor sweetenerArmor;
    public static TraitUndying undying;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent evt) {
        FoxConfig.load(evt.getSuggestedConfigurationFile());
        // 鞘翅飞行：必须赶在 ModelRegistryEvent 之前创建（该事件在所有 mod 的 preInit 之后触发），
        // 客户端才能给它注册物品栏图标的叠层模型。只创建这一个词条，其余仍在 init 里创建。
        elytraFlight = new TraitElytraFlight(
                FoxConfig.elytraFlightMaxLevel, FoxConfig.elytraFlightFreeModifiers);
        // 效果表（effects.js）：确定配置目录，缺文件时生成参考脚本；实际加载在 init。
        com.fox.effect.EffectTable.init(evt.getSuggestedConfigurationFile().getParentFile());
        // 苍球实体：id 在本 mod 内唯一（0），跟踪距离 128、每 tick 同步一次位置。
        // 位置每 tick 同步 + 客户端插值，飞行才平滑；球体不靠 motion 移动，不做速度同步。
        EntityRegistry.registerModEntity(
                new ResourceLocation(MODID, "blue"), EntityBlue.class, "blue",
                0, this, 128, 1, false);
        // 赫球实体：和苍球同一套同步参数，只是力反过来。
        EntityRegistry.registerModEntity(
                new ResourceLocation(MODID, "red"), EntityRed.class, "red",
                1, this, 128, 1, false);
        // 茈球实体：没有力，只有卷入与每 tick 绝对伤害。
        EntityRegistry.registerModEntity(
                new ResourceLocation(MODID, "purple"), EntityPurple.class, "purple",
                2, this, 128, 1, false);
        // 无限制「茈」：不是词条，由苍 + 赫融合产生。
        EntityRegistry.registerModEntity(
                new ResourceLocation(MODID, "infinity"), com.fox.entity.EntityInfinity.class, "infinity",
                3, this, 128, 1, false);
        // 客户端初始化必须放在 preInit：方块图集在 FML init 之前就拼好了，
        // 贴图注册（TextureStitchEvent.Pre）放在 init 会赶不上这次拼图集。
        if (net.minecraftforge.fml.common.FMLCommonHandler.instance().getSide().isClient()) {
            try {
                Class.forName("com.fox.client.BlueClientHandler")
                        .getMethod("init").invoke(null);
                Class.forName("com.fox.client.ElytraFlightClientHandler")
                        .getMethod("init").invoke(null);
                Class.forName("com.fox.client.ThrusterClientHandler")
                        .getMethod("init").invoke(null);
                Class.forName("com.fox.client.SlamClientHandler")
                        .getMethod("init").invoke(null);
                // 匠魂宝典 / 匠魂盔甲宝典的词条页：必须等匠魂、匠魂盔甲的 preInit 里 book init 之后。
                Class.forName("com.fox.client.FoxBookHandler")
                        .getMethod("init").invoke(null);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException("Failed to initialise Blue client handler", e);
            }
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent evt) {
        demigod = new TraitDemigod(FoxConfig.demigodMaxLevel, FoxConfig.demigodFreeModifiers);
        turtle = new TraitTurtle(FoxConfig.turtleMaxLevel, FoxConfig.turtleFreeModifiers);
        blossom = new TraitBlossom(FoxConfig.blossomMaxLevel, FoxConfig.blossomFreeModifiers);
        lifeContract = new TraitLifeContract(FoxConfig.lifeContractMaxLevel, FoxConfig.lifeContractFreeModifiers);
        gasMask = new TraitGasMask(FoxConfig.gasMaskMaxLevel, FoxConfig.gasMaskFreeModifiers);
        superGasMask = new TraitSuperGasMask(FoxConfig.gasMaskFreeModifiers);
        counter = new TraitCounter(FoxConfig.counterMaxLevel, FoxConfig.counterFreeModifiers);
        autoAttack = new TraitAutoAttack(FoxConfig.autoAttackMaxLevel, FoxConfig.autoAttackFreeModifiers);
        weaponMaster = new TraitWeaponMaster(FoxConfig.weaponMasterMaxLevel, FoxConfig.weaponMasterFreeModifiers);
        multiStrike = new TraitMultiStrike(FoxConfig.multiStrikeMaxLevel, FoxConfig.multiStrikeFreeModifiers);
        piercingProtection = new TraitPiercingProtection(
                FoxConfig.piercingProtectionMaxLevel, FoxConfig.piercingProtectionFreeModifiers);
        starAbsorb = new TraitStarAbsorb(FoxConfig.starAbsorbMaxLevel, FoxConfig.starAbsorbFreeModifiers);
        multiLayerArmor = new TraitMultiLayerArmor(FoxConfig.multiLayerMaxLevel, FoxConfig.multiLayerFreeModifiers);
        sans = new TraitSans(FoxConfig.sansMaxLevel, FoxConfig.sansFreeModifiers);
        rooted = new TraitRooted(FoxConfig.rootedMaxLevel, FoxConfig.rootedFreeModifiers);
        essence = new TraitEssence(FoxConfig.essenceMaxLevel, FoxConfig.essenceFreeModifiers);
        blue = new TraitBlue(FoxConfig.blueMaxLevel, FoxConfig.blueFreeModifiers);
        red = new TraitRed(FoxConfig.redMaxLevel, FoxConfig.redFreeModifiers);
        purple = new TraitPurple(FoxConfig.purpleMaxLevel, FoxConfig.purpleFreeModifiers);
        thruster = new TraitThruster(FoxConfig.thrusterMaxLevel, FoxConfig.thrusterFreeModifiers);
        slam = new TraitSlam(FoxConfig.slamMaxLevel, FoxConfig.slamFreeModifiers);
        sweetener = new TraitSweetener(FoxConfig.sweetenerMaxLevel, FoxConfig.sweetenerSlotsPerLevel);
        // 甜头盔甲版：同一个配置、同一套强化物，给盔甲加强化槽位。
        sweetenerArmor = new TraitSweetenerArmor(FoxConfig.sweetenerMaxLevel, FoxConfig.sweetenerSlotsPerLevel);
        // 不死词条：默认关闭。关闭时不创建（构造会注册到 TinkerRegistry / ArmoryRegistry）；
        // 其唯一的字节码效果（getHealth 下限）由 VanillaTransformer 注入，
        // 钩子内部按 FoxConfig.undyingEnabled 短路。
        if (FoxConfig.undyingEnabled) {
            undying = new TraitUndying(FoxConfig.undyingMaxLevel, FoxConfig.undyingFreeModifiers);
        }
        AutoAttackNetwork.init();
        ElytraFlightNetwork.init();
        ThrusterNetwork.init();
        MultiLayerSync.init();
        BlueNetwork.init();
        CapabilityOffhandCooldown.register();
        // 公式通用变量（饱食度/护甲/对手三围等）的上下文采集。
        // 必须排在最前面注册：同为 HIGHEST 优先级时 Forge 按注册顺序调用，
        // 否则 StarAbsorb / sans 这些 HIGHEST 处理器会先于上下文就位。
        MinecraftForge.EVENT_BUS.register(com.fox.formula.FormulaContext.class);
        // 效果表（effects.js）：加载脚本 + 注册伤害/药水/属性事件。
        com.fox.effect.EffectTable.reload();
        // 通用 Forge 事件桥要排在内置效果监听器之前注册：
        // 同优先级时 Forge 按注册顺序调用，脚本才可能在自定义效果之前取消/改事件。
        MinecraftForge.EVENT_BUS.register(com.fox.effect.ForgeEventBridge.class);
        MinecraftForge.EVENT_BUS.register(com.fox.effect.EffectEvents.class);
        MinecraftForge.EVENT_BUS.register(BlossomHandler.class);
        MinecraftForge.EVENT_BUS.register(LifeContractHandler.class);
        MinecraftForge.EVENT_BUS.register(GasMaskHandler.class);
        MinecraftForge.EVENT_BUS.register(StarAbsorbHandler.class);
        MinecraftForge.EVENT_BUS.register(MultiLayerArmorHandler.class);
        MinecraftForge.EVENT_BUS.register(SansHandler.class);
        MinecraftForge.EVENT_BUS.register(RootedHandler.class);
        // 下砸：服务端在摔落伤害结算前把伤害转给落点下方的活体。
        MinecraftForge.EVENT_BUS.register(com.fox.handler.SlamHandler.class);
        MinecraftForge.EVENT_BUS.register(EssenceHandler.class);
        MinecraftForge.EVENT_BUS.register(BlueHandler.class);
        MinecraftForge.EVENT_BUS.register(com.fox.handler.PurpleHandler.class);
        MinecraftForge.EVENT_BUS.register(com.fox.health.ArmorAbilityCache.class);
        // 有血死亡兜底的事件兜底层：主拦截是 ASM 注入的 EntityPlayerMP#onDeath 入口钩子，
        // 这里只兜「自己发死亡事件、绕过 onDeath」的模组。
        MinecraftForge.EVENT_BUS.register(com.fox.health.FakeDeathGuard.class);
        MinecraftForge.EVENT_BUS.register(CounterHandler.class);
        MinecraftForge.EVENT_BUS.register(com.fox.handler.SoulboundHandler.class);
        // 不死玩家被绕过 World.removeEntity 的路径移出实体表时，兜底重新加入。
        MinecraftForge.EVENT_BUS.register(UndyingPresenceHandler.class);
        // 穿甲保护的减伤走独立乘区（LivingHurtEvent 的 LOWEST），需要注册事件处理器。
        MinecraftForge.EVENT_BUS.register(com.fox.traits.TraitPiercingProtection.class);
        // 进世界时重新读取并编译配置里的减伤公式。
        MinecraftForge.EVENT_BUS.register(com.fox.formula.FormulaEngine.class);
        MinecraftForge.EVENT_BUS.register(OffhandCooldownHandler.class);
        if (net.minecraftforge.fml.common.FMLCommonHandler.instance().getSide().isClient()) {
            try {
                MinecraftForge.EVENT_BUS.register(
                        Class.forName("com.fox.client.AutoAttackHandler")
                );
                MinecraftForge.EVENT_BUS.register(
                        Class.forName("com.fox.client.MultiLayerHudRenderer")
                );
                MinecraftForge.EVENT_BUS.register(
                        Class.forName("com.fox.client.UndyingRenderHandler")
                );
                MinecraftForge.EVENT_BUS.register(
                        Class.forName("com.fox.client.UndyingClientHandler")
                );
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException("Failed to register client handlers", e);
            }
        }
    }

    /**
     * 注册效果表指令：/foxtinkertraits reload（无权限要求）。
     */
    @Mod.EventHandler
    public void serverStarting(net.minecraftforge.fml.common.event.FMLServerStartingEvent evt) {
        evt.registerServerCommand(new com.fox.effect.EffectCommand());
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent evt) {
        registerItems(demigod, FoxConfig.demigodItems);
        registerItems(turtle, FoxConfig.turtleItems, FoxConfig.turtleItemAmount);
        registerItems(blossom, FoxConfig.blossomItems, FoxConfig.blossomItemAmount);
        registerItems(lifeContract, FoxConfig.lifeContractItems);
        registerItems(gasMask, FoxConfig.gasMaskItems, FoxConfig.gasMaskCoalAmount);
        registerItems(superGasMask, FoxConfig.superGasMaskItems, FoxConfig.superGasMaskPaperAmount);
        registerItems(counter, FoxConfig.counterItems);
        registerItems(autoAttack, FoxConfig.autoAttackItems);
        registerItems(weaponMaster, FoxConfig.weaponMasterItems, FoxConfig.weaponMasterItemAmount);
        registerItems(multiStrike, FoxConfig.multiStrikeItems, FoxConfig.multiStrikeItemAmount);
        registerItems(piercingProtection, FoxConfig.piercingProtectionItems, FoxConfig.piercingProtectionItemAmount);
        registerItems(starAbsorb, FoxConfig.starAbsorbItems, FoxConfig.starAbsorbItemAmount);
        registerItems(multiLayerArmor, FoxConfig.multiLayerItems, FoxConfig.multiLayerItemAmount);
        registerItems(sans, FoxConfig.sansItems);
        registerItems(rooted, FoxConfig.rootedItems);
        registerItems(essence, FoxConfig.essenceItems);
        registerItems(blue, FoxConfig.blueItems, FoxConfig.blueItemAmount);
        registerItems(red, FoxConfig.redItems, FoxConfig.redItemAmount);
        registerItems(purple, FoxConfig.purpleItems, FoxConfig.purpleItemAmount);
        registerItems(slam, FoxConfig.slamItems);
        registerCombinedItems(sweetener, FoxConfig.sweetenerItems);
        registerCombinedItems(sweetenerArmor, FoxConfig.sweetenerItems);
        if (FoxConfig.undyingEnabled && undying != null) {
            registerItems(undying, FoxConfig.undyingItems);
        }
        registerElytraFlightRecipe();
        registerThrusterRecipes();
        registerTimingModes();
    }

    /**
     * 鞘翅飞行的强化台配方：1 个鞘翅 + 2 个骑士史莱姆锭。
     *
     * <p>不用 {@code RecipeMatch.ItemCombination}：它要求两个模板各占一个输入槽，
     * 玩家把 2 个锭叠在一格时匹配不上；{@link ElytraFlightRecipe} 按总数统计。
     */
    private static void registerElytraFlightRecipe() {
        if (elytraFlight == null) {
            return;
        }
        ItemStack ingot = ElytraFlight.knightslimeIngot();
        if (ingot.isEmpty()) {
            return;
        }
        RecipeMatchHolder.addRecipeMatch(elytraFlight, new ElytraFlightRecipe(ingot));
    }

    /**
     * 推进器的强化台配方：默认 1 个烟花火箭强化一次。
     *
     * <p>不用 {@link #registerItems}：每次强化加多少 current 取决于该火箭 NBT 里的飞行时长
     * （{@code Fireworks.Flight}），需要在匹配阶段就读出来，所以换成
     * {@link ThrusterFuelRecipeMatch}。
     */
    private static void registerThrusterRecipes() {
        if (thruster == null) {
            return;
        }
        for (String entry : parseItems(FoxConfig.thrusterItems)) {
            String id = entry;
            int meta = 0;
            int colon = entry.lastIndexOf(':');
            if (colon > 0 && colon < entry.length() - 1) {
                String suffix = entry.substring(colon + 1);
                try {
                    meta = Integer.parseInt(suffix);
                    id = entry.substring(0, colon);
                } catch (NumberFormatException ignored) {
                    // 不是数字，当作普通物品 id
                }
            }
            Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
            if (item == null) {
                continue;
            }
            ItemStack ingredient = new ItemStack(item, 1, meta);
            RecipeMatchHolder.addRecipeMatch(
                    thruster, new ThrusterFuelRecipeMatch(ingredient, 1, 1));
        }
    }

    /**
     * 注册「模式强化」。
     *
     * <p>为每个可切换模式的词条、每个模式值生成一个独立词条，形如
     * {@code multilayerarmor_mode3}（NBT 中为 {@code multilayerarmor_mode3_armor}）。
     *
     * <p>默认不提供任何强化物（强化台配方为空），以避免与原词条的强化物配方相互覆盖；
     * 需要时可在配置里为每族指定「原强化物 + N 个燧石」，或由外部项目（如匠魂宝典）自行实现。
     *
     * <p>运行时由 {@link com.fox.handler.TimingResolver} 扫描装备决定使用哪个模式。
     */
    private static void registerTimingModes() {
        if (FoxConfig.timingModeMultiLayer) {
            registerTimingModeFamily("multilayerarmor", 4, FoxConfig.timingModeMultiLayerItems, 0x8FD3F0);
        }
        if (FoxConfig.timingModeBlossom) {
            registerTimingModeFamily("blossom", 3, FoxConfig.timingModeBlossomItems, 0xFF9ED0);
        }
        if (FoxConfig.timingModeLifeContract) {
            registerTimingModeFamily("lifecontract", 3, FoxConfig.timingModeLifeContractItems, 0xC06060);
        }
        if (FoxConfig.timingModeStarAbsorb) {
            registerTimingModeFamily("starabsorb", 3, FoxConfig.timingModeStarAbsorbItems, 0xB39DDB);
        }
        // 防毒面具 / 超级防毒面具 共用同一族模式强化（gasmask_modeN）。
        if (FoxConfig.timingModeGasMask) {
            registerTimingModeFamily("gasmask", 3, FoxConfig.timingModeGasMaskItems, 0x4B5320);
        }
    }

    /**
     * 为一族模式强化创建实例。
     *
     * @param baseId   词条基 ID（不含 _armor），如 multilayerarmor
     * @param maxMode  支持的最大模式
     * @param itemsCsv 该族模式强化的强化物列表（逗号/分号分隔）；
     *                 为空表示不提供强化台配方（默认），此时词条仅可被外部项目赋予
     * @param color    词条颜色
     */
    private static void registerTimingModeFamily(String baseId, int maxMode, String itemsCsv, int color) {
        List<String> bases = parseItems(itemsCsv);
        for (int mode = 1; mode <= maxMode; mode++) {
            // 每个模式只创建一个实例（ID 唯一），多个强化物各自挂一条配方。
            new TraitTimingMode(baseId, mode, color, bases, 1, maxMode);
        }
    }

    /**
     * 所有 mod 的 postInit 完成后调用。
     *
     * <p>Classic Bar 在它自己的 postInit 里注册内置条并 setup()，
     * 因此我们的护盾条必须在更晚的时机追加，否则会被它重建 combined 时丢弃。
     */
    @Mod.EventHandler
    public void loadComplete(net.minecraftforge.fml.common.event.FMLLoadCompleteEvent evt) {
        if (!net.minecraftforge.fml.common.FMLCommonHandler.instance().getSide().isClient()) {
            return;
        }
        try {
            Class<?> compat = Class.forName("com.fox.client.ClassicBarCompat");
            compat.getMethod("register").invoke(null);
        } catch (Throwable t) {
        }
        try {
            // 鞘翅飞行的渲染层：此时 RenderManager 的皮肤渲染器已创建。
            Class<?> elytra = Class.forName("com.fox.client.ElytraFlightClientHandler");
            elytra.getMethod("initRenderLayers").invoke(null);
        } catch (Throwable t) {
        }
    }

    private static void registerItems(Modifier trait, String itemList) {
        registerItems(trait, itemList, 1);
    }

    private static void registerItems(Modifier trait, String itemList, int amount) {
        for (String entry : parseItems(itemList)) {
            ParsedItem parsed = parseItem(entry);
            if (parsed == null) {
                continue;
            }
            // 条目里显式写了 *数量 就用它，否则用该词条的统一消耗量。
            int count = parsed.count > 0 ? parsed.count : amount;
            ItemStack ingredient = new ItemStack(parsed.item, 1, parsed.meta);
            // 两种强化台使用各自的配方表；消耗 count 个物品执行一次强化。
            if (trait instanceof ArmorModifierTrait) {
                RecipeMatchHolder.addItem(trait, ingredient, count, 1);
            } else {
                trait.addItem(ingredient, count, 1);
            }
        }
    }

    /**
     * 注册「组合强化物」配方：一次强化要同时凑齐全部列出的物品。
     *
     * <p>条目格式与 {@link #registerItems} 相同，额外支持 {@code 物品id*数量}，
     * 例如 {@code minecraft:end_crystal*4, minecraft:beacon} 表示 4 个末影水晶 + 1 个信标。
     * 同一种物品可以分散在强化台的多个输入格子里。
     */
    private static void registerCombinedItems(Modifier trait, String itemList) {
        List<ItemStack> requirements = new ArrayList<>();
        for (String entry : parseItems(itemList)) {
            ParsedItem parsed = parseItem(entry);
            if (parsed == null) {
                continue;
            }
            requirements.add(new ItemStack(parsed.item, Math.max(1, parsed.count), parsed.meta));
        }
        if (requirements.isEmpty()) {
            return;
        }
        RecipeMatchCombined match = new RecipeMatchCombined(requirements);
        if (trait instanceof ArmorModifierTrait) {
            RecipeMatchHolder.addRecipeMatch(trait, match);
        } else {
            trait.addRecipeMatch(match);
        }
    }

    /** 解析出的强化物：物品、meta、以及条目里可选的 {@code *数量}（没写时为 0）。 */
    private static final class ParsedItem {
        final Item item;
        final int meta;
        final int count;

        ParsedItem(Item item, int meta, int count) {
            this.item = item;
            this.meta = meta;
            this.count = count;
        }
    }

    /**
     * 解析一个强化物条目：{@code modid:item}、{@code modid:item:meta}，
     * 以及可选的 {@code *数量} 后缀（例如 {@code minecraft:end_crystal*4}）。
     */
    private static ParsedItem parseItem(String entry) {
        String id = entry;
        int count = 0;
        // 先剥掉 *数量，再解析末尾的 meta，避免把数量当成 meta。
        int star = id.lastIndexOf('*');
        if (star > 0 && star < id.length() - 1) {
            try {
                count = Integer.parseInt(id.substring(star + 1));
                id = id.substring(0, star);
            } catch (NumberFormatException ignored) {
                // 不是数字，保持原样
            }
        }
        int meta = 0;
        int colon = id.lastIndexOf(':');
        if (colon > 0 && colon < id.length() - 1) {
            try {
                meta = Integer.parseInt(id.substring(colon + 1));
                id = id.substring(0, colon);
            } catch (NumberFormatException ignored) {
                // 不是数字，当作普通物品 id
            }
        }
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        return item == null ? null : new ParsedItem(item, meta, count);
    }

    private static List<String> parseItems(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) {
            return out;
        }
        for (String part : raw.split("[,;\\s]+")) {
            String id = part.trim();
            if (!id.isEmpty()) {
                out.add(id);
            }
        }
        return out;
    }
}
