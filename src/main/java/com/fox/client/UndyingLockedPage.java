package com.fox.client;

import c4.conarm.lib.book.content.ContentArmorModifier;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import slimeknights.mantle.client.book.data.BookData;
import slimeknights.mantle.client.book.data.element.TextData;
import slimeknights.mantle.client.gui.book.GuiBook;
import slimeknights.mantle.client.gui.book.element.BookElement;
import slimeknights.mantle.client.gui.book.element.ElementText;
import slimeknights.tconstruct.library.client.CustomFontColor;

import java.util.ArrayList;

/**
 * 「不死」在配置里关闭时显示的占位页。
 *
 * <p>不死默认关闭、关闭时不会注册词条，但书里仍然保留这一页，方便玩家知道有这个强化；
 * 标题写成「不死？」，正文只提示尚未开启。开启配置后 {@link FoxBookHandler} 不会替换页面，
 * 由原版 {@link ContentArmorModifier} 正常渲染词条说明、效果与强化物。
 */
@SideOnly(Side.CLIENT)
public final class UndyingLockedPage extends ContentArmorModifier {

    public UndyingLockedPage() {
    }

    static String title() {
        return I18n.format("modifier.undying_armor.locked.name");
    }

    static String text() {
        return I18n.format("modifier.undying_armor.locked.desc");
    }

    @Override
    public void build(BookData book, ArrayList<BookElement> list, boolean rightSide) {
        addTitle(list, CustomFontColor.encodeColor(0xFFFF00) + title(), true);
        list.add(new ElementText(10, 20, GuiBook.PAGE_WIDTH - 20, GuiBook.PAGE_WIDTH / 3 - 10,
                new TextData[]{new TextData(text())}));
    }
}
