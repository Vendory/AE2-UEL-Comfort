/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.container.implementations.ContainerWirelessPatternTerminal;
import appeng.container.slot.SlotRestrictedInput;
import appeng.helpers.WirelessTerminalGuiObject;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;

/** Подменяем только копию для штатного счётчика AE2. Реальный стак остаётся в слоте. */
public final class BlankPatternCount {

    private BlankPatternCount() { }

    public static IAEItemStack display(GuiContainer gui, Slot slot, IAEItemStack shown) {
        if (shown == null ||
            !(slot instanceof SlotRestrictedInput input) ||
            input.getPlaceableItemType() != SlotRestrictedInput.PlacableItemType.BLANK_PATTERN ||
            !(gui.inventorySlots instanceof ContainerWirelessPatternTerminal terminal) ||
            !(terminal.getTarget() instanceof WirelessTerminalGuiObject host) ||
            !(host.getItemStack().getItem() instanceof UniversalTerminalItem) ||
            !RestockClient.blankPatternsEnabled() ||
            shown.getStackSize() != slot.getStack().getCount()) {
            return shown;
        }
        IItemList<IAEItemStack> items = RateTooltip.networkItems(gui);
        IAEItemStack stored = items == null ? null : items.findPrecise(shown);
        if (stored == null || stored.getStackSize() <= 0) {
            return shown;
        }
        long local = shown.getStackSize();
        return shown.copy().setStackSize(local + Math.min(stored.getStackSize(), Long.MAX_VALUE - local));
    }

}
