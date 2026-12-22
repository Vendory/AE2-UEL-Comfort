/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Клиент: окно настроек поверх окна терминала. Открывается кнопкой под столбцом вкладок ({@link UniversalTerminalTabs}).
 *
 * Это не отдельный экран Minecraft, а панель, которую мы рисуем поверх того же окна терминала: так окно AE2
 * остаётся открытым (отдельный экран закрыл бы терминал). Пока панель открыта, все клики и клавиши забираем себе,
 * окну AE2 они не доходят. Закрыть: крестик, клик вне панели, Esc или клавиша инвентаря.
 *
 * Сейчас в панели один раздел: порядок вкладок (кнопки со стрелками). Новые функции (например, пополнение
 * предметов в хотбаре) добавляются как новые разделы: место под них уже есть (см. {@link #sectionsBottom}),
 * а настройки удобно хранить рядом с порядком вкладок, в config/.
 */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID, value = Side.CLIENT)
public final class TerminalSettingsPanel {

    private static final int W = 224;
    private static final int PAD = 8;
    private static final int ROW = 20;
    /** Сторона маленькой кнопки (стрелки, крестик). */
    private static final int B = 14;
    /** Высота шапки: заголовок и подпись раздела. */
    private static final int HEAD = 34;

    /** Заголовок и пять строк с галочками. */
    private static final int RESTOCK_H = 14 + 5 * ROW;

    /** Окно терминала, над которым панель открыта; null, если закрыта. Другое окно (смена вкладки) закрывает панель. */
    private static GuiScreen openFor;

    private TerminalSettingsPanel() { }

    static void toggle(GuiScreen gui) {
        openFor = openFor == gui ? null : gui;
    }

    static boolean isOpen(GuiScreen gui) {
        return gui != null && gui == openFor;
    }

    private static int left(GuiScreen gui) {
        return (gui.width - W) / 2;
    }

    /** Нижняя граница раздела «порядок вкладок» относительно верха панели: ниже могут идти новые разделы. */
    private static int sectionsBottom() {
        return HEAD + UniversalTerminalTabs.count() * ROW + RESTOCK_H;
    }

    /** Верх строки с галочкой раздела «пополнение» (координата y экрана). */
    private static int restockRowY(GuiScreen gui) {
        return top(gui) + HEAD + UniversalTerminalTabs.count() * ROW + 14;
    }

    private static int height() {
        return sectionsBottom() + PAD;
    }

    private static int top(GuiScreen gui) {
        return (gui.height - height()) / 2;
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    /** Маленькая кнопка с надписью. */
    private static void button(FontRenderer fr, String label, int x, int y, boolean enabled, boolean hovered) {
        int border = !enabled ? 0xFF2A2840 : (hovered ? 0xFFFFFFFF : 0xFF6A6490);
        int fill = !enabled ? 0xF0121120 : (hovered ? 0xF02A2740 : 0xF0171526);
        Gui.drawRect(x, y, x + B, y + B, border);
        Gui.drawRect(x + 1, y + 1, x + B - 1, y + B - 1, fill);
        int color = enabled ? 0xFFFFFFFF : 0xFF555066;
        fr.drawStringWithShadow(label, x + (B - fr.getStringWidth(label)) / 2, y + (B - 8) / 2, color);
    }

    @SubscribeEvent
    public static void onDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        GuiScreen gui = event.getGui();
        if (!isOpen(gui)) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer fr = mc.fontRenderer;
        int mx = event.getMouseX();
        int my = event.getMouseY();
        int x = left(gui);
        int y = top(gui);
        int n = UniversalTerminalTabs.count();

        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 500.0F); // поверх окна и столбца вкладок
        Gui.drawRect(0, 0, gui.width, gui.height, 0x90000000); // затемнение окна под панелью
        Gui.drawRect(x, y, x + W, y + height(), 0xFFB9A6E8);
        Gui.drawRect(x + 1, y + 1, x + W - 1, y + height() - 1, 0xF0171526);

        fr.drawStringWithShadow(I18n.format("ae2craftableplus.settings.title"), x + PAD, y + PAD, 0xFFFFFFFF);
        button(fr, "x", x + W - PAD - B, y + PAD - 3, true, inside(mx, my, x + W - PAD - B, y + PAD - 3, B, B));
        String order = I18n.format("ae2craftableplus.settings.order");
        fr.drawString(fr.trimStringToWidth(order, W - 2 * PAD - 125), x + PAD, y + PAD + 16, 0xFFB9A6E8);
        int sx = x + W - PAD - 122;
        int styleY = y + HEAD - B;
        boolean hover = inside(mx, my, sx, styleY, 122, B);
        Gui.drawRect(sx, styleY, sx + 122, styleY + B, hover ? 0xFFFFFFFF : 0xFF8979B0);
        Gui.drawRect(sx + 1, styleY + 1, sx + 121, styleY + B - 1, 0xFF29243D);
        String style = TerminalStyle.label();
        int textWidth = fr.getStringWidth(style);
        float scale = Math.min(1F, 116F / Math.max(1, textWidth));
        GlStateManager.pushMatrix();
        GlStateManager.translate(sx + (122 - textWidth * scale) / 2, styleY + 3, 0);
        GlStateManager.scale(scale, scale, 1F);
        fr.drawString(style, 0, 0, 0xFFFFFFFF);
        GlStateManager.popMatrix();

        for (int i = 0; i < n; i++) {
            int ry = y + HEAD + i * ROW;
            int tab = UniversalTerminalTabs.tabAt(i);
            ItemStack icon = UniversalTerminalTabs.iconOf(tab);
            if (!icon.isEmpty()) {
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                RenderHelper.enableGUIStandardItemLighting();
                mc.getRenderItem().renderItemIntoGUI(icon, x + PAD, ry + (ROW - 16) / 2);
                RenderHelper.disableStandardItemLighting();
                GlStateManager.disableLighting();
            }
            fr.drawStringWithShadow(UniversalTerminalTabs.title(tab), x + PAD + 22, ry + (ROW - 8) / 2, 0xFFFFFFFF);
            int upX = x + W - PAD - 2 * B - 2;
            int btnY = ry + (ROW - B) / 2;
            button(fr, "\u2191", upX, btnY, i > 0, i > 0 && inside(mx, my, upX, btnY, B, B));
            button(fr, "\u2193", upX + B + 2, btnY, i < n - 1, i < n - 1 && inside(mx, my, upX + B + 2, btnY, B, B));
        }
        // раздел «пополнение стака из МЭ»: заголовок и галочка
        int sy = y + HEAD + n * ROW;
        fr.drawString(I18n.format("ae2craftableplus.settings.restock"), x + PAD, sy + 2, 0xFFB9A6E8);
        int cy = sy + 14 + (ROW - B) / 2;
        boolean on = RestockClient.isEnabled();
        button(fr, on ? "\u2713" : "", x + PAD, cy, true, inside(mx, my, x + PAD, cy, W - 2 * PAD, B));
        fr.drawStringWithShadow(I18n.format("ae2craftableplus.settings.restock.on"), x + PAD + B + 5, cy + (B - 8) / 2,
            on ? 0xFFFFFFFF : 0xFFAAAAAA
        );
        int cy2 = cy + ROW;
        boolean show = RestockClient.isShow();
        button(fr, show ? "\u2713" : "", x + PAD, cy2, true, inside(mx, my, x + PAD, cy2, W - 2 * PAD, B));
        fr.drawStringWithShadow(I18n.format("ae2craftableplus.settings.restock.show"), x + PAD + B + 5,
            cy2 + (B - 8) / 2, show ? 0xFFFFFFFF : 0xFFAAAAAA
        );
        for (int i = 0; i < 3; i++) {
            int rowY = cy + (2 + i) * ROW;
            boolean active = i != 1 || RestockClient.pickEnabled();
            boolean checked = i == 0
                ? RestockClient.pickEnabled()
                : i == 1 ? RestockClient.orderEnabled() : RestockClient.blankPatternsEnabled();
            button(fr, checked ? "\u2713" : "", x + PAD, rowY, active,
                active && inside(mx, my, x + PAD, rowY, W - 2 * PAD, B)
            );
            String key = i == 0 ? "pick" : i == 1 ? "orderMissing" : "blankPatterns";
            fr.drawStringWithShadow(I18n.format("ae2craftableplus.settings." + key), x + PAD + B + 5,
                rowY + (B - 8) / 2, active && checked ? 0xFFFFFFFF : 0xFFAAAAAA
            );
        }
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * Пока панель открыта, мышь принадлежит ей: окно AE2 и JEI ничего не получают.
     *
     * @param event ввод мыши до обработки терминалом
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        GuiScreen gui = event.getGui();
        if (!isOpen(gui)) {
            return;
        }
        event.setCanceled(true);
        if (!Mouse.getEventButtonState() || Mouse.getEventButton() != 0) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        // тот же пересчёт координат, что в GuiScreen.handleMouseInput
        int mx = Mouse.getEventX() * gui.width / mc.displayWidth;
        int my = gui.height - Mouse.getEventY() * gui.height / mc.displayHeight - 1;
        int x = left(gui);
        int y = top(gui);
        int n = UniversalTerminalTabs.count();
        if (!inside(mx, my, x, y, W, height()) || inside(mx, my, x + W - PAD - B, y + PAD - 3, B, B)) {
            openFor = null; // клик вне панели или по крестику
            click(mc);
            return;
        }
        if (inside(mx, my, x + W - PAD - 122, y + HEAD - B, 122, B)) {
            TerminalStyle.next();
            click(mc);
            return;
        }
        int cy = restockRowY(gui) + (ROW - B) / 2;
        if (inside(mx, my, x + PAD, cy, W - 2 * PAD, B)) {
            RestockClient.toggle();
            click(mc);
            return;
        }
        if (inside(mx, my, x + PAD, cy + ROW, W - 2 * PAD, B)) {
            RestockClient.toggleShow();
            click(mc);
            return;
        }
        for (int i = 0; i < 2; i++) {
            if (inside(mx, my, x + PAD, cy + (2 + i) * ROW, W - 2 * PAD, B)) {
                if (i == 0 || RestockClient.pickEnabled()) {
                    RestockClient.togglePick(i == 1);
                    click(mc);
                }
                return;
            }
        }
        if (inside(mx, my, x + PAD, cy + 4 * ROW, W - 2 * PAD, B)) {
            RestockClient.toggleBlankPatterns();
            click(mc);
            return;
        }
        int upX = x + W - PAD - 2 * B - 2;
        for (int i = 0; i < n; i++) {
            int btnY = y + HEAD + i * ROW + (ROW - B) / 2;
            if (i > 0 && inside(mx, my, upX, btnY, B, B)) {
                UniversalTerminalTabs.swap(i, i - 1);
                click(mc);
                return;
            }
            if (i < n - 1 && inside(mx, my, upX + B + 2, btnY, B, B)) {
                UniversalTerminalTabs.swap(i, i + 1);
                click(mc);
                return;
            }
        }
    }

    /**
     * Клавиши тоже наши: иначе Esc или клавиша инвентаря закрыли бы сам терминал.
     *
     * @param event ввод с клавиатуры до обработки терминалом
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onKey(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (!isOpen(event.getGui())) {
            return;
        }
        event.setCanceled(true);
        if (Keyboard.getEventKeyState()) {
            int key = Keyboard.getEventKey();
            if (key == Keyboard.KEY_ESCAPE ||
                Minecraft.getMinecraft().gameSettings.keyBindInventory.isActiveAndMatches(key)) {
                openFor = null;
            }
        }
    }

    private static void click(Minecraft mc) {
        mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

}
