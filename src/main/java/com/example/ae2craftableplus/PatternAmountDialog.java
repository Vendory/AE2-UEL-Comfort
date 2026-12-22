/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.container.implementations.ContainerWirelessPatternTerminal;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

@Mod.EventBusSubscriber(modid = CraftablePlus.MODID, value = Side.CLIENT)
public final class PatternAmountDialog {

    private static final int[] STEPS = { 1, 10, 100, 1000 };
    private static final int[] SHIFT_STEPS = { 1, 16, 32, 64 };

    private static PatternAmountDialog open;

    private final GuiContainer gui;
    private final Slot slot;
    private final ItemStack icon;
    private final GuiTextField field;
    private final GuiButton[] buttons = new GuiButton[9];
    private final int x;
    private final int y;

    private boolean shifted;

    private PatternAmountDialog(GuiContainer gui, Slot slot) {
        this.gui = gui;
        this.slot = slot;
        icon = slot.getStack().copy();
        x = gui.width / 2 - 88;
        y = gui.height / 2 - 54;
        field = new GuiTextField(0, Minecraft.getMinecraft().fontRenderer, x + 36, y + 46, 78, 18);
        field.setMaxStringLength(10);
        field.setValidator(s -> s.isEmpty() || (s.matches("[0-9]{1,10}") && Long.parseLong(s) <= Integer.MAX_VALUE));
        field.setCanLoseFocus(false);
        field.setFocused(true);
        field.setText(Integer.toString(icon.getCount()));
        field.setSelectionPos(0);
        for (int i = 0; i < 8; i++) {
            buttons[i] = new GuiButton(i, x + 10 + i % 4 * 40, y + (i < 4 ? 21 : 69), 37, 20, label(i, shifted));
        }
        buttons[8] = new GuiButton(8, x + 119, y + 45, 48, 20, I18n.format("gui.done"));
    }

    private static int step(int id, boolean shift) {
        return (id < 4 ? 1 : -1) * (shift ? SHIFT_STEPS : STEPS)[id % 4];
    }

    private static String label(int id, boolean shift) {
        return (id < 4 ? "+" : "") + step(id, shift);
    }

    @SubscribeEvent
    public static void onOpen(GuiOpenEvent event) {
        open = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void mouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (!(event.getGui() instanceof GuiContainer g)) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int mx = Mouse.getEventX() * g.width / mc.displayWidth;
        int my = g.height - Mouse.getEventY() * g.height / mc.displayHeight - 1;
        if (open == null) {
            if (Mouse.getEventButton() != 2 ||
                !Mouse.getEventButtonState() ||
                !(g.inventorySlots instanceof ContainerWirelessPatternTerminal t) ||
                t.isCraftingMode() ||
                UniversalTerminalTabs.tabOf(g) != UniversalTerminalItem.TAB_PATTERNS ||
                TerminalSettingsPanel.isOpen(g) ||
                !mc.player.inventory.getItemStack().isEmpty()) {
                return;
            }
            for (Slot s : t.inventorySlots) {
                int dx = mx - g.getGuiLeft() - s.xPos;
                int dy = my - g.getGuiTop() - s.yPos;
                if (dx >= 0 && dx < 16 && dy >= 0 && dy < 16 && PacketPatternAmount.editable(s)) {
                    open = new PatternAmountDialog(g, s);
                    event.setCanceled(true);
                    break;
                }
            }
            return;
        }
        // Пока открыто окно, клики и прокрутка не должны попадать в терминал.
        event.setCanceled(true);
        if (Mouse.getEventButtonState() && Mouse.getEventButton() == 0) {
            open.click(mc, mx, my);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void key(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (open == null) {
            return;
        }
        event.setCanceled(true);
        if (!Keyboard.getEventKeyState()) {
            return;
        }
        int key = Keyboard.getEventKey();
        if (key == Keyboard.KEY_ESCAPE) {
            open = null;
        } else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            open.confirm();
        } else {
            open.field.textboxKeyTyped(Keyboard.getEventCharacter(), key);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void draw(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (open == null) {
            return;
        }
        if (event.getGui() != open.gui ||
            !open.valid() ||
            open.gui.width / 2 != open.x + 88 ||
            open.gui.height / 2 != open.y + 54) {
            open = null;
            return;
        }
        open.render(Minecraft.getMinecraft(), event.getMouseX(), event.getMouseY(), event.getRenderPartialTicks());
    }

    private int value() {
        try {
            return Integer.parseInt(field.getText());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private boolean valid() {
        return gui.inventorySlots instanceof ContainerWirelessPatternTerminal t &&
            !t.isCraftingMode() &&
            ItemStack.areItemStacksEqual(slot.getStack(), icon);
    }

    private void confirm() {
        if (value() > 0 && valid()) {
            CpuSync.net.sendToServer(new PacketPatternAmount(gui.inventorySlots.windowId, slot, value()));
            open = null;
        }
    }

    private void click(Minecraft mc, int mx, int my) {
        if (mx < x || mx >= x + 176 || my < y || my >= y + 108) {
            open = null;
            return;
        }
        field.mouseClicked(mx, my, 0);
        for (GuiButton b : buttons) {
            if (!b.mousePressed(mc, mx, my)) {
                continue;
            }
            b.playPressSound(mc.getSoundHandler());
            if (b.id == 8) {
                confirm();
            } else {
                int current = value();
                int delta = step(b.id, GuiScreen.isShiftKeyDown());
                // От единицы крупный шаг сразу задаёт выбранное количество.
                long n = current == 1 && delta > 1 ? delta : (long) current + delta;
                field.setText(Long.toString(Math.max(1, Math.min(Integer.MAX_VALUE, n))));
            }
            return;
        }
    }

    private void render(Minecraft mc, int mx, int my, float ticks) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 400);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        Gui.drawRect(0, 0, gui.width, gui.height, 0x99000000);
        Gui.drawRect(x, y, x + 176, y + 108, 0xFF000000);
        Gui.drawRect(x + 1, y + 1, x + 175, y + 107, 0xFFFFFFFF);
        Gui.drawRect(x + 3, y + 3, x + 175, y + 107, 0xFF555555);
        Gui.drawRect(x + 3, y + 3, x + 173, y + 105, 0xFFC6C6C6);
        mc.fontRenderer.drawString(I18n.format("ae2craftableplus.pattern.amount"), x + 10, y + 8, 0x404040);
        mc.fontRenderer.drawString(I18n.format("ae2craftableplus.pattern.cancel"), x + 10, y + 93, 0x555555);
        boolean shift = GuiScreen.isShiftKeyDown();
        if (shifted != shift) {
            shifted = shift;
            for (int i = 0; i < 8; i++) {
                buttons[i].displayString = label(i, shifted);
            }
        }
        buttons[8].enabled = value() > 0;
        for (GuiButton b : buttons) {
            b.drawButton(mc, mx, my, ticks);
        }
        field.drawTextBox();
        GlStateManager.enableDepth();
        RenderHelper.enableGUIStandardItemLighting();
        mc.getRenderItem().renderItemAndEffectIntoGUI(icon, x + 12, y + 47);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
    }

}
