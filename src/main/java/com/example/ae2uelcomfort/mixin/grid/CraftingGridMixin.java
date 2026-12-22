/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.grid;

import appeng.container.implementations.ContainerMEPortableTerminal;
import appeng.container.implementations.ContainerWirelessCraftingTerminal;
import appeng.helpers.WirelessTerminalGuiObject;
import com.example.ae2uelcomfort.UniversalTerminalItem;
import com.example.ae2uelcomfort.terminal.TerminalData;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import net.minecraft.entity.player.InventoryPlayer;

@Mixin(value = ContainerWirelessCraftingTerminal.class, remap = false)
public abstract class CraftingGridMixin extends ContainerMEPortableTerminal {

    protected CraftingGridMixin(InventoryPlayer player, WirelessTerminalGuiObject host, boolean bindInventory) {
        super(player, host, bindInventory);
    }

    // Старый craftingGrid может содержать произвольные образцы. Никогда не загружаем его в реальные слоты.
    @ModifyConstant(method = { "loadFromNBT()V", "saveChanges()V" },
        constant = @Constant(stringValue = TerminalData.PATTERN_GRID), require = 2, allow = 2, remap = false
    )
    private String ae2uelcomfort$realGridKey(String original) {
        return TerminalData.gridKey(wirelessTerminalGUIObject.getItemStack().getItem() instanceof UniversalTerminalItem,
            original
        );
    }

}
