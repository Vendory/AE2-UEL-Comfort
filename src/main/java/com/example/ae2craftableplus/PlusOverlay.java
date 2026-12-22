/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.storage.data.IAEItemStack;
import appeng.client.me.SlotME;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.inventory.Slot;
import net.minecraftforge.client.event.GuiContainerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Рисует "+" в правом верхнем углу слота ME-терминала, если у предмета есть паттерн
 * (IAEItemStack#isCraftable), независимо от того, есть ли предмет в системе.
 */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = CraftablePlus.MODID)
public final class PlusOverlay {

    private static final String PLUS = "+";
    private static final int COLOR = 0x55FF55;
    private static final float SCALE = 0.8F;

    private PlusOverlay() { }

    @SubscribeEvent
    public static void onDrawForeground(GuiContainerEvent.DrawForeground event) {
        GuiContainer gui = event.getGuiContainer();
        FontRenderer fr = Minecraft.getMinecraft().fontRenderer;

        boolean started = false;

        for (Slot slot : gui.inventorySlots.inventorySlots) {
            if (!(slot instanceof SlotME)) {
                continue;
            }

            IAEItemStack stack = ((SlotME) slot).getAEStack();
            if (stack == null || !stack.isCraftable()) {
                continue;
            }

            if (!started) {
                GlStateManager.pushMatrix();
                GlStateManager.disableLighting();
                GlStateManager.disableDepth();
                started = true;
            }

            float width = fr.getStringWidth(PLUS) * SCALE;

            GlStateManager.pushMatrix();
            // слот 16x16, координаты уже относительно левого верхнего угла GUI
            GlStateManager.translate(slot.xPos + 17 - width, slot.yPos - 1, 0);
            GlStateManager.scale(SCALE, SCALE, 1F);
            fr.drawStringWithShadow(PLUS, 0, 0, COLOR);
            GlStateManager.popMatrix();
        }

        if (started) {
            GlStateManager.enableDepth();
            GlStateManager.color(1F, 1F, 1F, 1F);
            GlStateManager.popMatrix();
        }
    }

}
