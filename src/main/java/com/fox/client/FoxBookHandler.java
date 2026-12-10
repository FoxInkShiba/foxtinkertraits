package com.fox.client;

import c4.conarm.lib.ArmoryRegistry;
import c4.conarm.lib.book.ArmoryBook;
import c4.conarm.lib.book.content.ContentArmorModifier;
import c4.conarm.lib.utils.RecipeMatchHolder;
import com.fox.config.FoxConfig;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import slimeknights.mantle.client.book.BookTransformer;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.data.PageData;
import slimeknights.mantle.client.book.data.SectionData;
import slimeknights.mantle.client.book.data.element.TextData;
import slimeknights.mantle.client.book.repository.FileRepository;
import slimeknights.mantle.util.RecipeMatch;
import slimeknights.mantle.util.RecipeMatchRegistry;
import slimeknights.tconstruct.library.TinkerRegistry;
import slimeknights.tconstruct.library.book.TinkerBook;
import slimeknights.tconstruct.library.book.content.ContentListing;
import slimeknights.tconstruct.library.book.content.ContentModifier;
import slimeknights.tconstruct.library.modifiers.IModifier;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;

/**
 * 把本模组的词条页挂进匠魂宝典（工具）与匠魂盔甲宝典（盔甲）的「强化」章节。
 *
 * <p>书本身是 Mantle 的 Json 驱动的：给对应的 {@code BookData} 追加一个
 * {@link FileRepository}，它在 {@code assets/foxtinkertraits/tinkers_book} 与
 * {@code .../armory_book} 下找 index.json / sections / 各语言页面；同名章节会在
 * {@code BookData#load} 里自动合并，所以只需要提供一个名为 {@code modifiers} 的章节。
 *
 * <p>另外挂一个收尾 transformer：
 * <ul>
 *   <li>词条页按 ID 反查注册表，查不到的页会被移除，避免书里出现空白页；</li>
 *   <li>「不死」是例外：配置关闭时词条不注册，但页面仍然保留，标题改成「不死？」，
 *       正文提示尚未开启；开启后保持正常页面。</li>
 *   <li>每个强化页的效果列表末尾补一行实际强化物需求（从强化台配方表读取，配置改了书里也跟着变）；</li>
 *   <li>匠魂/匠魂盔甲本体的灵魂绑定页末尾补一行防缴械说明。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public final class FoxBookHandler {

    private static final String ARMOR_MODIFIERS = "modifiers";
    private static final String UNDYING_ID = "undying_armor";
    /** 「强化物：%s」整行的语言键；用空参数取到前缀用于去重。 */
    private static final String RECIPE_LINE_KEY = "book.foxtinkertraits.recipe.line";
    /** 匠魂本体灵魂绑定的词条 ID。 */
    private static final String SOULBOUND_ID = "soulbound";
    /** 匠魂盔甲灵魂绑定的词条 ID。 */
    private static final String SOULBOUND_ARMOR_ID = "soulbound_armor";

    private static boolean initialized;

    /**
     * {@link RecipeMatchRegistry#items} 的反射句柄：匠魂没有给「某种词条需要什么强化物」开公开方法，
     * 只能从这个受保护字段读。取不到时只是少一行说明，不影响书本身。
     */
    private static final Field RECIPE_ITEMS_FIELD = findRecipeItemsField();

    private FoxBookHandler() {
    }

    /** preInit 调用（客户端）。必须排在匠魂/匠魂盔甲的 book init 之后，transformer 才会排在索引与目录之后。 */
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        TinkerBook.INSTANCE.addRepository(new FileRepository("foxtinkertraits:tinkers_book"));
        ArmoryBook.INSTANCE.addRepository(new FileRepository("foxtinkertraits:armory_book"));
        ModifierPageCleanup cleanup = new ModifierPageCleanup();
        TinkerBook.INSTANCE.addTransformer(cleanup);
        ArmoryBook.INSTANCE.addTransformer(cleanup);
    }

    /**
     * 收尾处理「强化」章节：按配置把不死的页面锁起来，再移除查不到对应词条的页面，
     * 最后补上强化物说明与灵魂绑定的防缴械说明。
     *
     * <p>词条页在 {@code load()} 时就会解析 ID 并缓存，缺失的页渲染出来是空白，
     * 所以按内容类型分别到 {@link TinkerRegistry} / {@link ArmoryRegistry} 里确认。
     */
    private static final class ModifierPageCleanup extends BookTransformer {

        @Override
        public void transform(BookData book) {
            for (SectionData section : book.sections) {
                if (!ARMOR_MODIFIERS.equals(section.name)) {
                    continue;
                }
                // 先把不死替换成「未开启」占位页；此时 ConArm 的目录 transformer 已经跑过，
                // 它查不到注册表里的不死词条、不会加入目录项，所以这里手动补一条「不死？」。
                for (PageData page : section.pages) {
                    if (!(page.content instanceof ContentArmorModifier)) {
                        continue;
                    }
                    ContentArmorModifier modifierPage = (ContentArmorModifier) page.content;
                    if (UNDYING_ID.equals(modifierPage.modifierName)
                            && !(page.content instanceof UndyingLockedPage)
                            && !FoxConfig.undyingEnabled) {
                        lockUndyingPage(section, page, modifierPage);
                    }
                }
                section.pages.removeIf(page -> !isKnownModifier(page));
            }
            appendRecipeLines(book);
            appendSoulboundExtraLine(book);
        }

        /**
         * 在每个强化页的效果列表末尾补一行「强化物：…」。
         *
         * <p>内容不是写死在页面 JSON 里，而是从强化台真正使用的配方表读出来的：工具词条读
         * {@link RecipeMatchRegistry#items}，盔甲词条读 {@link RecipeMatchHolder#getRecipes}。
         * 这样配置里的强化物/数量一改，书里的说明也跟着变，不需要重新生成页面。
         */
        private void appendRecipeLines(BookData book) {
            // 语言文件会 trim 行尾空格，所以「强化物：%s」整行放在一个键里，空格只出现在 %s 前。
            String prefix = I18n.format(RECIPE_LINE_KEY, "");
            for (SectionData section : book.sections) {
                if (!ARMOR_MODIFIERS.equals(section.name)) {
                    continue;
                }
                for (PageData page : section.pages) {
                    // 「不死？」占位页没有词条，也没有强化物。
                    if (page.content instanceof UndyingLockedPage) {
                        continue;
                    }
                    if (page.content instanceof ContentModifier) {
                        ContentModifier content = (ContentModifier) page.content;
                        String line = recipeLine(content.modifierName, false);
                        if (line != null) {
                            content.effects = appendEffect(content.effects, prefix, line);
                        }
                    } else if (page.content instanceof ContentArmorModifier) {
                        ContentArmorModifier content = (ContentArmorModifier) page.content;
                        String line = recipeLine(content.modifierName, true);
                        if (line != null) {
                            content.effects = appendEffect(content.effects, prefix, line);
                        }
                    }
                }
            }
        }

        /** 生成「强化物：…」整行；没有配方或查不到词条时返回 {@code null}。 */
        private String recipeLine(String modifierName, boolean armor) {
            if (modifierName == null) {
                return null;
            }
            Collection<RecipeMatch> matches = recipesOf(modifierName, armor);
            if (matches == null || matches.isEmpty()) {
                return null;
            }
            String alt = " " + I18n.format("book.foxtinkertraits.recipe.alt") + " ";
            String more = " " + I18n.format("book.foxtinkertraits.recipe.more");
            StringBuilder line = new StringBuilder();
            int shown = 0;
            for (RecipeMatch match : matches) {
                String one = describeMatch(match, more);
                if (one == null) {
                    continue;
                }
                // 最多列 2 种配方，再多就加「等」，避免长句把书页撑出格。
                if (shown >= 2) {
                    line.append(more);
                    break;
                }
                if (shown > 0) {
                    line.append(alt);
                }
                line.append(one);
                shown++;
            }
            return shown == 0 ? null : I18n.format(RECIPE_LINE_KEY, line.toString());
        }

        /** 取某个词条在强化台里的全部配方（每个元素是一种可选配方）。 */
        private Collection<RecipeMatch> recipesOf(String modifierName, boolean armor) {
            if (armor) {
                IModifier modifier = ArmoryRegistry.getArmorModifier(modifierName);
                if (modifier == null) {
                    return null;
                }
                Optional<PriorityQueue<RecipeMatch>> recipes = RecipeMatchHolder.getRecipes(modifier);
                return recipes.isPresent() ? recipes.get() : null;
            }
            IModifier modifier = TinkerRegistry.getModifier(modifierName);
            return modifier == null ? null : toolRecipesOf(modifier);
        }

        /** 描述一种配方，例如「4×末影水晶 + 1×信标」。 */
        private String describeMatch(RecipeMatch match, String more) {
            List<ItemStack> inputs = match.getInputs();
            if (inputs == null || inputs.isEmpty()) {
                return null;
            }
            // 同一种物品可能拆成多个栈出现（例如 4 个水晶写成 4 条），按物品名合并计数。
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (ItemStack stack : inputs) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                String name = stack.getDisplayName();
                if (name == null || name.isEmpty()) {
                    continue;
                }
                int count = Math.max(1, stack.getCount());
                Integer old = counts.get(name);
                counts.put(name, old == null ? count : old + count);
            }
            if (counts.isEmpty()) {
                return null;
            }
            boolean truncated = false;
            if (counts.size() == 1 && match.amountNeeded > 1) {
                // 单一物品配方：模板栈数量恒为 1，真实需求量在 amountNeeded 里。
                String only = counts.keySet().iterator().next();
                counts.put(only, match.amountNeeded);
            } else if (match instanceof RecipeMatch.Oredict && counts.size() > 1) {
                // 矿物词典配方：多个输入是同一需求的候选，不是要同时消耗。
                String first = counts.keySet().iterator().next();
                int amount = match.amountNeeded > 1 ? match.amountNeeded : 1;
                counts.clear();
                counts.put(first, amount);
                truncated = true;
            }
            StringBuilder text = new StringBuilder();
            for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                if (text.length() > 0) {
                    text.append(" + ");
                }
                if (entry.getValue() > 1) {
                    text.append(I18n.format("book.foxtinkertraits.recipe.item",
                            entry.getKey(), entry.getValue()));
                } else {
                    text.append(entry.getKey());
                }
            }
            if (truncated) {
                text.append(more);
            }
            return text.toString();
        }

        /**
         * 在匠魂本体「灵魂绑定」和匠魂盔甲「灵魂绑定」页面末尾追加防缴械说明。
         *
         * <p>灵魂绑定的防缴械是本模组在 {@code setItemStackToSlot} / {@code spawnEntity} 层拦截实现的，
         * 词条本身还是匠魂/匠魂盔甲的，所以只能在这里改它们的书页文案；语言文件键：
         * {@code book.foxtinkertraits.soulbound.extra}。
         */
        private void appendSoulboundExtraLine(BookData book) {
            boolean toolBook = book == TinkerBook.INSTANCE;
            String targetId = toolBook ? SOULBOUND_ID : SOULBOUND_ARMOR_ID;
            String line = I18n.format("book.foxtinkertraits.soulbound.extra");
            for (SectionData section : book.sections) {
                if (!ARMOR_MODIFIERS.equals(section.name)) {
                    continue;
                }
                for (PageData page : section.pages) {
                    if (toolBook && page.content instanceof ContentModifier) {
                        ContentModifier content = (ContentModifier) page.content;
                        if (targetId.equals(content.modifierName)) {
                            content.text = appendTextLine(content.text, line);
                            return;
                        }
                    } else if (!toolBook && page.content instanceof ContentArmorModifier) {
                        ContentArmorModifier content = (ContentArmorModifier) page.content;
                        if (targetId.equals(content.modifierName)) {
                            content.text = appendTextLine(content.text, line);
                            return;
                        }
                    }
                }
            }
        }

        private void lockUndyingPage(SectionData section, PageData page, ContentArmorModifier original) {
            UndyingLockedPage locked = new UndyingLockedPage();
            locked.modifierName = original.modifierName;
            locked.text = new TextData[]{new TextData(UndyingLockedPage.text())};
            locked.effects = new String[0];
            locked.parent = page;
            locked.source = page.source;
            page.content = locked;

            for (PageData listingPage : section.pages) {
                if (listingPage.content instanceof ContentListing) {
                    ((ContentListing) listingPage.content).addEntry(UndyingLockedPage.title(), page);
                    break;
                }
            }
        }

        private boolean isKnownModifier(PageData page) {
            if (page.content instanceof UndyingLockedPage) {
                return true;
            }
            if (page.content instanceof ContentModifier) {
                String id = ((ContentModifier) page.content).modifierName;
                return id != null && TinkerRegistry.getModifier(id) != null;
            }
            if (page.content instanceof ContentArmorModifier) {
                String id = ((ContentArmorModifier) page.content).modifierName;
                // 不死在配置关闭时未注册，但页面要保留（占位页或已开启的正常页）。
                if (UNDYING_ID.equals(id)) {
                    return true;
                }
                return id != null && ArmoryRegistry.getArmorModifier(id) != null;
            }
            return true;
        }
    }

    /** 读取匠魂 {@code Modifier} 的配方表；读不到（字段改名/被安全策略拦下）时返回 {@code null}。 */
    @SuppressWarnings("unchecked")
    private static Collection<RecipeMatch> toolRecipesOf(IModifier modifier) {
        if (RECIPE_ITEMS_FIELD == null || !(modifier instanceof RecipeMatchRegistry)) {
            return null;
        }
        try {
            Object value = RECIPE_ITEMS_FIELD.get(modifier);
            if (value instanceof Collection) {
                return new ArrayList<>((Collection<RecipeMatch>) value);
            }
        } catch (Throwable ignored) {
            // 拿不到就只是少一行说明，不影响书。
        }
        return null;
    }

    private static Field findRecipeItemsField() {
        try {
            Field field = RecipeMatchRegistry.class.getDeclaredField("items");
            field.setAccessible(true);
            return field;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 追加一条效果；已经有同样前缀的说明时不再重复（书重载时 transformer 可能再跑一次）。 */
    private static String[] appendEffect(String[] effects, String prefix, String line) {
        String[] current = effects == null ? new String[0] : effects;
        for (String effect : current) {
            if (effect != null && effect.startsWith(prefix)) {
                return current;
            }
        }
        String[] out = Arrays.copyOf(current, current.length + 1);
        out[current.length] = line;
        return out;
    }

    /** 追加一行正文；已经有同样内容时不再重复。 */
    private static TextData[] appendTextLine(TextData[] text, String line) {
        TextData[] current = text == null ? new TextData[0] : text;
        for (TextData data : current) {
            if (data != null && line.equals(data.text)) {
                return current;
            }
        }
        TextData[] out = Arrays.copyOf(current, current.length + 2);
        out[current.length] = new TextData("\n");
        out[current.length + 1] = new TextData(line);
        return out;
    }
}
