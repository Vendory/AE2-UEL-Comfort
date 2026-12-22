/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client.layout;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;

/** AE2 artwork for the wide terminal. All four themes share the same bounds. */
public final class TerminalBackground {

    private static final ResourceLocation PANEL = new ResourceLocation("appliedenergistics2",
        "textures/guis/terminal.png"
    );
    private static final ResourceLocation UPGRADES = new ResourceLocation("appliedenergistics2",
        "textures/guis/wirelessupgrades.png"
    );
    private static final ResourceLocation PATTERN = new ResourceLocation("appliedenergistics2",
        "textures/guis/pattern.png"
    );
    private static final ResourceLocation PROCESSING = new ResourceLocation("appliedenergistics2",
        "textures/guis/pattern2.png"
    );
    private static final ResourceLocation CRAFT = new ResourceLocation("appliedenergistics2",
        "textures/guis/crafting.png"
    );

    private TerminalBackground() { }

    public static void draw(GuiContainer gui, int x, int y, TerminalLayout layout, GuiTextField search) {
        int extra = layout.extra();
        int end = layout.gridEnd() - 1;
        int side = x + layout.side();
        int edge = x + layout.frameWidth();
        int bottom = y + gui.getYSize();
        // Закрываем старые панели и рисуем полные ряды от левого до правого края.
        Gui.drawRect(x + 2, y + 2, edge - 2, bottom - 2, 0xFFC6C6C6);
        GlStateManager.color(1, 1, 1, 1);
        try (TextureBatch panel = new TextureBatch(PANEL)) {
            panel.region(x, y, 0, 0, 169, 18);
            for (int dx = 0; dx < extra; dx += 18) {
                panel.region(x + 169 + dx, y, search == null ? 44 : 90, 0, 18, 18);
            }
            panel.region(x + 169 + extra, y, 169, 0, 28, 18);
            for (int row = 0; row <= layout.rows(); row++) {
                int top = y + 18 + row * 18;
                panel.region(x, top, 0, 18, 170, 18);
                panel.region(x + 170, top, 8, 18, 162, 18);
                panel.region(x + layout.status(), top, 170, 18, 27, 18);
            }
            // Инвентарь слева и рабочая панель справа. Нижняя кромка единая для обеих половин.
            for (int line = y + end; line < bottom - 99; line++) {
                panel.region(x, line, 0, 73, 8, 1);
                panel.region(edge - 8, line, 189, 73, 8, 1);
            }
            panel.region(x, bottom - 97, 0, 72, 172, 97);
        }
        boolean processing = gui.inventorySlots instanceof appeng.container.implementations.ContainerWirelessPatternTerminal t &&
            !t.isCraftingMode();
        if (layout.panel() == TerminalLayout.Panel.CRAFTING) {
            // Сетка 54×54 и результат 26×26 из crafting.png имеют общий центр по вертикали.
            int left = x + layout.workX() + 36;
            int top = layout.craftingTop(bottom);
            Gui.drawRect(left - 9, top - 8, left + 125, top + 62, 0xFF888888);
            Gui.drawRect(left - 8, top - 7, left + 125, top + 62, 0xFFFFFFFF);
            Gui.drawRect(left - 8, top - 7, left + 124, top + 61, 0xFFB8B8B8);
            GlStateManager.color(1, 1, 1, 1);
            try (TextureBatch craft = new TextureBatch(CRAFT)) {
                craft.region(left, top, 36, 86, 54, 54);
                craft.region(left + 90, top + 14, 126, 100, 26, 26);
                // У стрелки непрозрачный фон. Берём только её силуэт, без светлого прямоугольника.
                craft.region(left + 61, top + 25, 97, 111, 14, 3);
                for (int i = 0; i < 8; i++) {
                    craft.region(left + 75 + i, top + 19 + i, 111 + i, 105 + i, 1, 15 - 2 * i);
                }
            }
        } else {
            Minecraft.getMinecraft().getTextureManager().bindTexture(processing ? PROCESSING : PATTERN);
            gui.drawTexturedModalRect(x + TerminalLayout.WORK_PANEL + 4, bottom - 97, 4, 72,
                edge - x - TerminalLayout.WORK_PANEL - 4, layout.reserve() - 2
            );
        }
        // Срезы текстуры AE2 содержат хвосты рамок крайних слотов. Закрываем их сплошной полосой.
        Gui.drawRect(x + 4, y + end + 1, edge - 4, bottom - 96, 0xFFC6C6C6);
        Gui.drawRect(x + 8, y + end, x + layout.status(), y + end + 1, 0xFFFFFFFF);
        Gui.drawRect(x + TerminalLayout.DIVIDER - 1, bottom - 94, x + TerminalLayout.DIVIDER, bottom - 6, 0xFF888888);
        Gui.drawRect(x + TerminalLayout.DIVIDER, bottom - 94, x + TerminalLayout.DIVIDER + 1, bottom - 6, 0xFFFFFFFF);
        // У широкой панели одна непрерывная рамка от строки поиска до хотбара.
        Gui.drawRect(edge - 6, y + 3, edge - 3, bottom - 3, 0xFFC6C6C6);
        Gui.drawRect(edge - 3, y + 3, edge - 1, bottom - 2, 0xFF555555);
        Gui.drawRect(edge - 1, y + 2, edge, bottom - 2, 0xFF000000);
        Gui.drawRect(x, bottom - 101, x + 1, bottom - 2, 0xFF000000);
        Gui.drawRect(x + 1, bottom - 101, x + 3, bottom - 3, 0xFFFFFFFF);
        Gui.drawRect(x + 1, bottom - 3, x + 3, bottom - 1, 0xFF555555);
        Gui.drawRect(x + 1, bottom - 2, x + 2, bottom - 1, 0xFF000000);
        Gui.drawRect(x + 4, bottom - 5, edge - 3, bottom - 3, 0xFFC6C6C6);
        Gui.drawRect(x + 3, bottom - 3, edge - 2, bottom - 1, 0xFF555555);
        Gui.drawRect(x + 2, bottom - 1, edge - 2, bottom, 0xFF000000);
        Gui.drawRect(edge - 2, bottom - 2, edge - 1, bottom - 1, 0xFF000000);
        GlStateManager.color(1, 1, 1, 1);
        Minecraft.getMinecraft().getTextureManager().bindTexture(UPGRADES);
        Gui.drawModalRectWithCustomSizedTexture(side + 1, y + 127, 0, 0, 32, 32, 32, 32);
        Minecraft.getMinecraft().getTextureManager().bindTexture(PANEL);
        gui.drawTexturedModalRect(side, y + (Loader.isModLoaded("jei") ? 24 : 0), 197, 0, 46, 128);
        if (search != null) {
            search.drawTextBox();
        }
    }

}
