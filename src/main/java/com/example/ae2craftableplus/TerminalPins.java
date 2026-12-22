/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.util.ArrayList;
import java.util.List;

/** Only the pins from the last rendered row can receive clicks. */
final class TerminalPins {

    private record Pin(long id, ItemStack icon, long amount) { }

    private static int pinWindow = -1;
    private static int acknowledged;

    private List<Pin> drawn = List.of();

    private static final List<Pin> PINS = new ArrayList<>();

    static void setPins(int window, NBTTagList list) {
        pinWindow = window;
        acknowledged = 0;
        PINS.clear();
        for (int i = list.tagCount() - 1; i >= 0 && PINS.size() < TerminalOrders.LIMIT; i--) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            ItemStack icon = new ItemStack(entry.getCompoundTag("item"));
            if (!icon.isEmpty()) {
                PINS.add(new Pin(entry.getLong("pinId"), icon, entry.getLong("amount")));
            }
        }
    }

    boolean visible(GuiContainer gui) {
        return gui.inventorySlots.windowId == pinWindow && !PINS.isEmpty();
    }

    void reset() {
        drawn = List.of();
    }

    void drawOrders(GuiContainer gui, int left, int top, int columns) {
        int count = Math.min(columns, PINS.size());
        // Новый пакет между отрисовкой и кликом не должен подменить выбранный заказ.
        if (drawn.size() != count || (count > 0 && drawn.get(0) != PINS.get(0))) {
            drawn = List.copyOf(PINS.subList(0, count));
        }
        int right = left + columns * 18;
        boolean dark = TerminalStyle.graphite();
        Gui.drawRect(left, top, right, top + 18, dark ? 0xFF222832 : 0xFFC6C6C6);
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        String title = I18n.format("ae2craftableplus.pins.title");
        int labelX = left + count * 18 + 5;
        if (labelX + font.getStringWidth(title) < right) {
            font.drawString(title, labelX, top + 5, dark ? 0xCBD6E4 : 0x404040);
        }
        for (int i = 0; i < count; i++) {
            int x = left + i * 18;
            Gui.drawRect(x, top, x + 18, top + 18, dark ? 0xFF788799 : 0xFFFFFFFF);
            Gui.drawRect(x, top, x + 17, top + 17, dark ? 0xFFBDCDDE : 0xFF50634B);
            Gui.drawRect(x + 1, top + 1, x + 17, top + 17, dark ? 0xFF354250 : 0xFF91A78A);
            drawPin(PINS.get(i), x + 1, top + 1);
        }
        if (count > acknowledged && !TerminalSettingsPanel.isOpen(gui) && CpuSync.net != null) {
            long[] ids = new long[count];
            for (int i = 0; i < count; i++) {
                ids[i] = PINS.get(i).id();
            }
            CpuSync.net.sendToServer(new PacketPinAction(pinWindow, PacketPinAction.SEEN, ids));
            acknowledged = count;
        }
    }

    private static void drawPin(Pin pin, int x, int y) {
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = mc.fontRenderer;
        GlStateManager.enableDepth();
        RenderHelper.enableGUIStandardItemLighting();
        mc.getRenderItem().renderItemAndEffectIntoGUI(pin.icon(), x, y);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableDepth();
        String label = HotbarCountsClient.format(pin.amount());
        int width = font.getStringWidth(label);
        float scale = Math.min(0.85F, 16F / width);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 16 - width * scale, y + 16 - 8 * scale, 0);
        GlStateManager.scale(scale, scale, 1);
        font.drawStringWithShadow(label, 0, 0, 0xFFFFFFFF);
        GlStateManager.popMatrix();
    }

    private Pin pinAt(GuiContainer gui, int mx, int my) {
        int x = mx - gui.getGuiLeft() - 8;
        int y = my - gui.getGuiTop() - 17;
        if (!visible(gui) || TerminalSettingsPanel.isOpen(gui) || x < 0 || x >= drawn.size() * 18 || y < 0 || y >= 18) {
            return null;
        }
        return drawn.get(x / 18);
    }

    public boolean click(GuiContainer gui, int mx, int my, int button) {
        Pin pin = pinAt(gui, mx, my);
        if (pin == null) {
            return false;
        }
        if ((button == 0 || button == 1) && CpuSync.net != null) {
            int action = net.minecraft.client.gui.GuiScreen.isShiftKeyDown()
                ? (button == 0 ? PacketPinAction.INVENTORY : PacketPinAction.SINGLE)
                : (button == 0 ? PacketPinAction.STACK : PacketPinAction.HALF);
            CpuSync.net.sendToServer(new PacketPinAction(pinWindow, action, pin.id()));
        }
        return true;
    }

    ItemStack hovered(GuiContainer gui, int mx, int my) {
        Pin pin = pinAt(gui, mx, my);
        return pin == null ? ItemStack.EMPTY : pin.icon();
    }

    public String tooltip(GuiContainer gui, int mx, int my) {
        Pin pin = pinAt(gui, mx, my);
        return pin == null
            ? null
            : I18n.format("ae2craftableplus.pins.ready", pin.icon().getDisplayName(), pin.amount()) + "\n" +
                I18n.format("ae2craftableplus.pins.mouse") + "\n" + I18n.format("ae2craftableplus.pins.shift");
    }

}
