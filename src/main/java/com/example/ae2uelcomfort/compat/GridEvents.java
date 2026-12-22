/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.compat;

import com.example.ae2uelcomfort.AE2UELComfort;
import com.example.ae2uelcomfort.TerminalGrid;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraftforge.client.event.GuiContainerEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Arrays;
import java.util.List;

/** Клиентские события Forge. Состояние живёт только в экземпляре открытого окна. */
@Mod.EventBusSubscriber(modid = AE2UELComfort.MODID, value = Side.CLIENT)
public final class GridEvents {

    private GridEvents() { }

    public static TerminalGrid layout(Object screen) {
        return screen instanceof Host host ? host.ae2uelcomfort$grid() : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void foreground(GuiContainerEvent.DrawForeground event) {
        GuiContainer gui = event.getGuiContainer();
        TerminalGrid grid = layout(gui);
        if (grid == null) {
            return;
        }
        grid.inventoryTitle(gui);
        grid.controls(gui, ((Host) gui).ae2uelcomfort$buttons(), event.getMouseX(), event.getMouseY());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void afterDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.getGui() instanceof GuiContainer gui)) {
            return;
        }
        TerminalGrid grid = layout(gui);
        if (grid == null) {
            return;
        }
        int x = event.getMouseX();
        int y = event.getMouseY();
        grid.updatePalette(gui, x, y);
        String tip = grid.tooltip(gui, x, y);
        if (tip != null) {
            GuiUtils.drawHoveringText(Arrays.asList(tip.split("\n")), x, y, gui.width, gui.height, -1,
                Minecraft.getMinecraft().fontRenderer
            );
        }
    }

    public interface Host {

        TerminalGrid ae2uelcomfort$grid();

        List<GuiButton> ae2uelcomfort$buttons();

    }

}
