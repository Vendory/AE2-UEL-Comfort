/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.AEApi;
import appeng.api.definitions.IItemDefinition;
import appeng.api.definitions.IParts;
import appeng.container.interfaces.IInventorySlotAware;
import com.example.ae2craftableplus.client.SettingsWriter;
import com.example.ae2craftableplus.client.TabOrder;
import org.apache.logging.log4j.LogManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Mouse;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;

/**
 * Клиент: столбец из четырёх маленьких кнопок-иконок слева от окна терминала: «Крафт», «Жидкости», «Шаблоны», «Интерфейсы».
 * Название показывается подсказкой при наведении. Столбец стоит левее колонки кнопок AE2, на уровне верха окна,
 * поэтому не закрывает ни инвентарь, ни слоты, как бы ни была высока окно. Показывается только если открыт
 * один из беспроводных терминалов именно нашего универсального предмета. Активная вкладка подсвечена.
 * Под столбцом стоит кнопка настроек (шестерёнка-компаратор): она открывает {@link TerminalSettingsPanel}.
 * Порядок вкладок меняется там и запоминается в config/ae2craftableplus-tab-order.txt.
 *
 * Кнопки НЕ лежат в списке кнопок окна: окно интерфейсов AE2 очищает его каждый кадр
 * (GuiInterfaceTerminal.drawScreen). Поэтому мы сами рисуем столбец после отрисовки окна
 * и сами ловим клик мыши до того, как его получит окно.
 */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID, value = Side.CLIENT)
public final class UniversalTerminalTabs {

    /** Сторона квадратной кнопки и просвет между кнопками. */
    private static final int S = 22;
    private static final int GAP = 2;
    /** Колонка кнопок AE2 стоит в 18 пикселях левее окна; наш столбец ещё левее неё. */
    private static final int AE2_COLUMN = 18;

    /** Порядок вкладок сверху вниз, который игрок может изменить в настройках. Окна хранения тут нет: его заменяет «Крафт» (в нём та же сетка предметов). */
    private static final int[] ORDER = {
        UniversalTerminalItem.TAB_CRAFTING,
        UniversalTerminalItem.TAB_FLUID,
        UniversalTerminalItem.TAB_PATTERNS,
        UniversalTerminalItem.TAB_INTERFACES
    };

    /** Иконки по номеру вкладки, берутся из AE2 один раз. */
    private static final ItemStack[] ICONS = new ItemStack[UniversalTerminalItem.TAB_COUNT];

    private static boolean loaded;

    /** Значок кнопки настроек: предмет Minecraft (компаратор), своих текстур не нужно. */
    private static ItemStack settingsIcon;

    private UniversalTerminalTabs() { }

    /**
     * Наше окно? Возвращает вкладку окна (0..4) или -1, если окно не от нашего предмета.
     *
     * @param screen проверяемый экран
     */
    public static int tabOf(Object screen) {
        if (!(screen instanceof GuiContainer)) {
            return -1;
        }
        Container c = ((GuiContainer) screen).inventorySlots;
        int tab = UniversalTerminalItem.tabOfContainer(c);
        if (tab < 0 || Minecraft.getMinecraft().player == null) {
            return -1;
        }
        IInventorySlotAware aware = (IInventorySlotAware) c;
        ItemStack st = TerminalSlots.stack(Minecraft.getMinecraft().player, aware.getInventorySlot(),
            aware.isBaubleSlot()
        );
        return !st.isEmpty() && st.getItem() instanceof UniversalTerminalItem ? tab : -1;
    }

    private static String nameKey(int tab) {
        switch (tab) {
            case UniversalTerminalItem.TAB_PATTERNS -> {
                return "ae2craftableplus.tab.patterns";
            }
            case UniversalTerminalItem.TAB_INTERFACES -> {
                return "ae2craftableplus.tab.interfaces";
            }
            case UniversalTerminalItem.TAB_CRAFTING -> {
                return "ae2craftableplus.tab.crafting";
            }
            case UniversalTerminalItem.TAB_FLUID -> {
                return "ae2craftableplus.tab.fluids";
            }
            default -> {
                return "ae2craftableplus.tab.storage";
            }
        }
    }

    /** Иконка вкладки: предмет-часть AE2 (терминал). Если AE2 не отдал предмет, иконки не будет. */
    static ItemStack iconOf(int tab) {
        ItemStack cached = ICONS[tab];
        if (cached != null) {
            return cached;
        }
        IParts parts = AEApi.instance().definitions().parts();
        IItemDefinition def;
        switch (tab) {
            case UniversalTerminalItem.TAB_PATTERNS -> def = parts.patternTerminal();
            case UniversalTerminalItem.TAB_INTERFACES -> def = parts.interfaceTerminal();
            case UniversalTerminalItem.TAB_CRAFTING -> def = parts.craftingTerminal();
            case UniversalTerminalItem.TAB_FLUID -> def = parts.fluidTerminal();
            default -> def = parts.terminal();
        }
        ItemStack st = def.maybeStack(1).orElse(ItemStack.EMPTY);
        ICONS[tab] = st;
        return st;
    }

    /** Левый край столбца: левее колонки кнопок AE2, но не за краем экрана. */
    private static int columnX(GuiContainer gui) {
        return Math.max(2, gui.getGuiLeft() - AE2_COLUMN - 4 - S);
    }

    /** Верх i-й кнопки (i = 0.. сверху вниз): на уровне верха окна. */
    private static int buttonY(GuiContainer gui, int i) {
        return gui.getGuiTop() + 8 + i * (S + GAP);
    }

    private static File orderFile() {
        return new File(Loader.instance().getConfigDir(), "ae2craftableplus-tab-order.txt");
    }

    /** Один раз читаем сохранённый порядок. Если файл битый или в нём не те вкладки, остаётся порядок по умолчанию. */
    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        try {
            File f = orderFile();
            if (!f.isFile()) {
                return;
            }
            List<String> lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            if (lines.isEmpty()) {
                return;
            }
            if (!TabOrder.load(lines.get(0), ORDER)) {
                LogManager.getLogger(CraftablePlus.MODID).warn("Ignoring invalid tab order in {}", f);
            }
        } catch (IOException | SecurityException error) {
            LogManager.getLogger(CraftablePlus.MODID).warn("Could not read terminal tab order", error);
        }
    }

    private static void saveOrder() {
        SettingsWriter.write(orderFile().toPath(), TabOrder.encode(ORDER) + System.lineSeparator());
    }

    static int count() {
        return ORDER.length;
    }

    /** Для окна настроек: какая вкладка стоит на месте i (сверху вниз). */
    static int tabAt(int i) {
        ensureLoaded();
        return ORDER[i];
    }

    /** Для окна настроек: название вкладки на языке игрока. */
    static String title(int tab) {
        return I18n.format(nameKey(tab));
    }

    /** Для окна настроек: меняет местами вкладки на местах i и j и запоминает порядок. */
    static void swap(int i, int j) {
        ensureLoaded();
        if (i < 0 || j < 0 || i >= ORDER.length || j >= ORDER.length) {
            return;
        }
        int t = ORDER[i];
        ORDER[i] = ORDER[j];
        ORDER[j] = t;
        saveOrder();
    }

    private static ItemStack settingsIcon() {
        if (settingsIcon == null) {
            settingsIcon = new ItemStack(Items.COMPARATOR);
        }
        return settingsIcon;
    }

    /**
     * Рисуем столбец поверх окна, после всего остального.
     *
     * @param event завершение отрисовки основного экрана
     */
    @SubscribeEvent
    public static void onDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        int current = tabOf(event.getGui());
        if (current < 0) {
            return;
        }
        ensureLoaded();
        GuiContainer gui = (GuiContainer) event.getGui();
        Minecraft mc = Minecraft.getMinecraft();
        int x = columnX(gui);
        int mx = event.getMouseX();
        int my = event.getMouseY();
        int hoveredTab = -1;
        boolean gearHovered = false;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 400.0F); // поверх предметов окна
        for (int i = 0; i < ORDER.length; i++) {
            int tab = ORDER[i];
            int y = buttonY(gui, i);
            boolean hovered = mx >= x && my >= y && mx < x + S && my < y + S;
            if (hovered) {
                hoveredTab = tab;
            }
            drawButton(mc, iconOf(tab), x, y, tab == current, hovered);
        }
        // кнопка настроек: отдельно, ниже вкладок
        int gy = buttonY(gui, ORDER.length);
        gearHovered = mx >= x && my >= gy && mx < x + S && my < gy + S;
        drawButton(mc, settingsIcon(), x, gy, false, gearHovered);
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        if (hoveredTab >= 0 || gearHovered) {
            // подсказка с названием
            String name = gearHovered ? I18n.format("ae2craftableplus.tab.settings") : I18n.format(nameKey(hoveredTab));
            GuiUtils.drawHoveringText(Collections.singletonList(name), mx, my, gui.width, gui.height, -1,
                mc.fontRenderer
            );
            RenderHelper.disableStandardItemLighting();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    /** Одна кнопка: тёмная плитка с иконкой; активная светлее, с рамкой и акцентной чертой слева. */
    private static void drawButton(Minecraft mc, ItemStack icon, int x, int y, boolean active, boolean hovered) {
        int x2 = x + S;
        int y2 = y + S;
        int border = active ? 0xFFB9A6E8 : (hovered ? 0xFF6A6490 : 0xFF3A3650);
        int fill = active ? 0xF03B3558 : (hovered ? 0xF02A2740 : 0xF0171526);
        if (TerminalStyle.graphite()) {
            border = active ? 0xFFBEC9D8 : hovered ? 0xFF8592A3 : 0xFF454D59;
            fill = active ? 0xFF424B58 : hovered ? 0xFF343C46 : 0xFF1D2129;
        }
        Gui.drawRect(x, y, x2, y2, border);
        Gui.drawRect(x + 1, y + 1, x2 - 1, y2 - 1, fill);
        if (active) {
            Gui.drawRect(x + 1, y + 1, x + 3, y2 - 1, border); // акцентная черта слева
        }
        if (!icon.isEmpty()) {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            RenderHelper.enableGUIStandardItemLighting();
            mc.getRenderItem().renderItemIntoGUI(icon, x + (S - 16) / 2 + (active ? 1 : 0), y + (S - 16) / 2);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableLighting();
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * Клик левой кнопкой по столбцу: забираем себе, окну AE2 не отдаём.
     *
     * @param event ввод мыши до обработки основным экраном
     */
    @SubscribeEvent
    public static void onMouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (!Mouse.getEventButtonState() || Mouse.getEventButton() != 0) {
            return;
        }
        int current = tabOf(event.getGui());
        if (current < 0) {
            return;
        }
        ensureLoaded();
        GuiContainer gui = (GuiContainer) event.getGui();
        Minecraft mc = Minecraft.getMinecraft();
        // тот же пересчёт координат, что в GuiScreen.handleMouseInput
        int mx = Mouse.getEventX() * gui.width / mc.displayWidth;
        int my = gui.height - Mouse.getEventY() * gui.height / mc.displayHeight - 1;
        int x = columnX(gui);
        if (mx < x || mx >= x + S) {
            return;
        }
        for (int i = 0; i < ORDER.length; i++) {
            int y = buttonY(gui, i);
            if (my >= y && my < y + S) {
                event.setCanceled(true);
                if (ORDER[i] != current && CpuSync.net != null) {
                    CpuSync.net.sendToServer(new PacketSwitchTab(ORDER[i]));
                }
                return;
            }
        }
        int gy = buttonY(gui, ORDER.length);
        if (my >= gy && my < gy + S) {
            event.setCanceled(true);
            TerminalSettingsPanel.toggle(gui);
        }
    }

}
