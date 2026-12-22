/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.client.gui.widgets.GuiImgButton;
import appeng.client.gui.widgets.GuiScrollbar;
import appeng.client.gui.widgets.GuiTabButton;
import appeng.client.me.InternalSlotME;
import appeng.client.me.ItemRepo;
import appeng.client.me.SlotME;
import appeng.container.slot.AppEngSlot;
import com.example.ae2craftableplus.client.layout.TerminalBackground;
import com.example.ae2craftableplus.client.layout.TerminalLayout;
import com.example.ae2craftableplus.compat.GridEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;

import java.lang.reflect.Field;
import java.util.List;

/** Сетка предметных вкладок универсального терминала. Пины не являются слотами инвентаря. */
public final class TerminalGrid {

    private static final ResourceLocation STATES = new ResourceLocation("appliedenergistics2",
        "textures/guis/states.png"
    );

    private final TerminalPins pins = new TerminalPins();
    private final TerminalLayout layout;
    private final List<AppEngSlot> workSlots = new java.util.ArrayList<>();
    private final int columns;
    private final int extra;
    private final ItemRepo repo;
    private final GuiScrollbar bar;

    private boolean showingPins;
    private boolean arranged;
    private GuiTextField search;

    private TerminalGrid(TerminalLayout layout, ItemRepo repo, GuiScrollbar bar) {
        this.layout = layout;
        this.columns = layout.columns();
        this.extra = layout.extra();
        this.repo = repo;
        this.bar = bar;
    }

    static void setPins(int window, NBTTagList list) {
        TerminalPins.setPins(window, list);
    }

    public static TerminalGrid prepare(GuiContainer gui, List<InternalSlotME> slots, GuiScrollbar bar) {
        int tab = UniversalTerminalTabs.tabOf(gui);
        if ((tab != UniversalTerminalItem.TAB_CRAFTING &&
                tab != UniversalTerminalItem.TAB_PATTERNS &&
                tab != UniversalTerminalItem.TAB_STORAGE) ||
            bar == null ||
            slots.isEmpty()) {
            return null;
        }
        try {
            // Класс окна ищем только по имени, чтобы не мешать Mouse Tweaks.
            Class<?> type = gui.getClass();
            while (type != null && !TerminalGui.MONITORABLE.equals(type.getName())) {
                type = type.getSuperclass();
            }
            if (type == null) {
                return null;
            }
            Field items = type.getDeclaredField("repo");
            Field height = type.getDeclaredField("rows");
            Field stride = type.getDeclaredField("perRow");
            items.setAccessible(true);
            height.setAccessible(true);
            stride.setAccessible(true);
            ItemRepo repo = (ItemRepo) items.get(gui);
            int rows = height.getInt(gui) - 1;
            if (repo == null || rows < 2) {
                return null;
            }
            // Слева оставляем место вкладкам и закладкам, справа — списку JEI.
            TerminalLayout.Panel panel = switch (tab) {
                case UniversalTerminalItem.TAB_PATTERNS -> TerminalLayout.Panel.PATTERNS;
                case UniversalTerminalItem.TAB_CRAFTING -> TerminalLayout.Panel.CRAFTING;
                default -> TerminalLayout.Panel.STORAGE;
            };
            var geometry = TerminalLayout.fit(panel, rows, gui.width, Loader.isModLoaded("jei"));
            int columns = geometry.columns();
            TerminalGrid layout = new TerminalGrid(geometry, repo, bar);
            stride.setInt(gui, columns);
            repo.setRowSize(columns);
            layout.buildSlots(slots, false);
            for (Slot slot : gui.inventorySlots.inventorySlots) {
                if (slot instanceof AppEngSlot side && side.getX() == 206) {
                    slot.xPos = side.getX() + layout.extra;
                } else if (slot instanceof AppEngSlot work && work.getY() < 0 && slot.xPos >= 0) {
                    // При смене масштаба возвращаем исходный X до штатной расстановки слотов AE2.
                    slot.xPos = work.getX();
                }
            }
            return layout;
        } catch (ReflectiveOperationException ex) {
            org.apache
                .logging
                .log4j
                .LogManager
                .getLogger(CraftablePlus.MODID)
                .warn("Не найдена сетка терминала AE2", ex);
            return null;
        }
    }

    public static boolean wide(GuiContainer gui) {
        TerminalGrid grid = GridEvents.layout(gui);
        return grid != null && grid.extra > 0;
    }

    public static boolean graphite(GuiContainer gui) {
        return TerminalStyle.graphite() && wide(gui);
    }

    public int width() {
        return layout.width();
    }

    public int scrollCorrection() {
        return layout.scrollCorrection(showingPins);
    }

    /**
     * После initGui уже созданы кнопки и известны окончательные координаты окна.
     *
     * @param gui экран терминала
     * @param buttons кнопки, созданные при инициализации экрана
     * @param slots слоты хранилища ME
     */
    public void arrange(GuiContainer gui, List<GuiButton> buttons, List<InternalSlotME> slots) {
        boolean visible = pins.visible(gui);
        if (showingPins != visible) {
            pins.reset();
            // Перестраиваем только виртуальные ячейки списка AE2. Реальные слоты сохраняют свои номера.
            buildSlots(slots, visible);
            gui.inventorySlots.inventorySlots.removeIf(slot -> slot.getClass() == SlotME.class);
            for (InternalSlotME slot : slots) {
                gui.inventorySlots.inventorySlots.add(new SlotME(slot));
            }
        }
        if (extra == 0) {
            return;
        }
        int x = gui.getGuiLeft();
        int y = gui.getGuiTop();
        int height = gui.getYSize();
        if (!arranged) {
            arranged = true;
            for (GuiButton button : buttons) {
                if (!(button instanceof GuiImgButton || button instanceof GuiTabButton)) {
                    continue;
                }
                if (button.x == x + TerminalLayout.STATUS && button.y == y - 4) {
                    button.x += extra;
                    button.y = Math.max(0, button.y);
                } else if (button.x >= x &&
                    button.x < x + TerminalLayout.SIDE &&
                    button.y >= y + height - layout.reserve() - 99) {
                    button.x += layout.workX();
                    button.y += layout.workY();
                }
            }
            widenSearch(gui);
            for (Slot slot : gui.inventorySlots.inventorySlots) {
                if (slot instanceof AppEngSlot ae && ae.getY() < 0 && ae.getX() < TerminalLayout.SIDE) {
                    workSlots.add(ae);
                }
            }
        }
        // При смене режима AE2 восстанавливает x выходных слотов или прячет их за пределами окна.
        for (AppEngSlot slot : workSlots) {
            if (slot.xPos < 0) {
                continue;
            }
            slot.xPos = layout.workX() + slot.getX();
            slot.yPos = layout.slotOriginY(height) + slot.getY();
        }
    }

    private void widenSearch(GuiContainer gui) {
        try {
            Class<?> type = gui.getClass();
            while (type != null && !TerminalGui.MONITORABLE.equals(type.getName())) {
                type = type.getSuperclass();
            }
            if (type == null) {
                return;
            }
            Field field = type.getDeclaredField("searchField");
            field.setAccessible(true);
            GuiTextField input = (GuiTextField) field.get(gui);
            Field hitWidth = input.getClass().getDeclaredField("_width");
            hitWidth.setAccessible(true);
            hitWidth.setInt(input, 90 + extra);
            input.width += extra;
            search = input;
        } catch (ReflectiveOperationException ex) {
            org.apache
                .logging
                .log4j
                .LogManager
                .getLogger(CraftablePlus.MODID)
                .warn("Не удалось расширить поиск AE2", ex);
        }
    }

    private void buildSlots(List<InternalSlotME> slots, boolean visible) {
        showingPins = visible;
        slots.clear();
        int top = layout.firstRow(visible);
        int lines = layout.lines(visible);
        for (int i = 0; i < columns * lines; i++) {
            slots.add(new InternalSlotME(repo, i, 9 + i % columns * 18, top + i / columns * 18));
        }
        scroll();
    }

    private void scroll() {
        int lines = layout.lines(showingPins);
        bar.setLeft(175 + extra).setTop(layout.firstRow(showingPins)).setHeight(lines * 18 - 2);
        bar.setRange(0, (repo.size() + columns - 1) / columns - lines, Math.max(1, lines / 6));
    }

    // AE2 рисует кнопки после фона. Здесь уже известны их фактические границы.
    public void controls(GuiContainer gui, List<GuiButton> buttons, int mx, int my) {
        if (!TerminalStyle.graphite()) {
            return;
        }
        GlStateManager.disableDepth();
        for (GuiButton button : buttons) {
            if (!button.visible) {
                continue;
            }
            int x = button.x - gui.getGuiLeft();
            int y = button.y - gui.getGuiTop();
            boolean hover = mx >= button.x &&
                mx < button.x + button.width &&
                my >= button.y &&
                my < button.y + button.height;
            if (x == -18 && button instanceof GuiImgButton) {
                Gui.drawRect(x, y, x + 16, y + 16, hover ? 0x28111A27 : 0x65111A27);
            } else if (x == layout.status() && y <= 0 && button instanceof GuiTabButton) {
                // Текстура AE2 шире кнопки. Закрываем её чёрный угол до внутренней кромки окна.
                int right = layout.wide() ? layout.frameWidth() : x + 23;
                Gui.drawRect(x, y, right, 17, 0xFF343A43);
                Gui.drawRect(x + 1, y + 1, right - 1, 16, hover ? 0xFFADB8C6 : 0xFF88919D);
                GlStateManager.color(1, 1, 1, 1);
                Minecraft.getMinecraft().getTextureManager().bindTexture(STATES);
                gui.drawTexturedModalRect(x + (right - x - 16) / 2, Math.min(1, y + 3), 32, 176, 16, 16);
            }
        }
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableDepth();
    }

    public void inventoryTitle(GuiContainer gui) {
        if (!TerminalStyle.graphite()) {
            return;
        }
        int top = gui.getYSize() - TerminalLayout.TITLE_FROM_BOTTOM;
        // Сохраняем перевод AE2 и координаты штатного заголовка.
        Gui.drawRect(5, top - 1, extra > 0 ? 174 : 190, top + 9, 0xFF30343B);
        Minecraft.getMinecraft()
            .fontRenderer
            .drawString(appeng.core.localization.GuiText.inventory.getLocal(), 8, top, 0xDCE4EF);
    }

    public void background(GuiContainer gui) {
        scroll();
        int x = gui.getGuiLeft();
        int y = gui.getGuiTop();
        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        if (extra > 0) {
            TerminalBackground.draw(gui, x, y, layout, search);
        }
        TerminalStyle.draw(x, y, y + gui.getYSize(), layout);
        if (showingPins) {
            pins.drawOrders(gui, x + 8, y + 17, columns);
        }
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableDepth();
        GlStateManager.popMatrix();
    }

    public boolean click(GuiContainer gui, int mx, int my, int button) {
        return showingPins && pins.click(gui, mx, my, button);
    }

    public void updatePalette(GuiContainer gui, int mx, int my) {
        ItemStack item = ItemStack.EMPTY;
        if (TerminalStyle.graphite() && !TerminalSettingsPanel.isOpen(gui)) {
            ItemStack pin = pins.hovered(gui, mx, my);
            Slot hovered = gui.getSlotUnderMouse();
            if (!pin.isEmpty()) {
                item = pin;
            } else if (hovered instanceof SlotME me && me.getAEStack() != null) {
                item = me.getAEStack().getDefinition();
            } else if (hovered != null) {
                item = hovered.getStack();
            }
        }
        TerminalStyle.hover(item);
    }

    public String tooltip(GuiContainer gui, int mx, int my) {
        return showingPins ? pins.tooltip(gui, mx, my) : null;
    }

}
