/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import baubles.api.BaublesApi;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.items.IItemHandler;

/** Достаёт предмет из слота игрока: обычный инвентарь или слот Baubles (Baubles необязателен). */
final class TerminalSlots {

    private TerminalSlots() { }

    static ItemStack stack(EntityPlayer player, int slot, boolean bauble) {
        if (slot < 0) {
            return ItemStack.EMPTY;
        }
        if (!bauble) {
            return slot < player.inventory.mainInventory.size()
                ? player.inventory.getStackInSlot(slot)
                : ItemStack.EMPTY;
        }
        return Loader.isModLoaded("baubles") ? baubleStack(player, slot) : ItemStack.EMPTY;
    }

    /** Без Baubles Forge убирает этот метод целиком, до него дело не доходит. */
    @Optional.Method(modid = "baubles")
    static ItemStack baubleStack(EntityPlayer player, int slot) {
        IItemHandler h = BaublesApi.getBaublesHandler(player);
        return slot < h.getSlots() ? h.getStackInSlot(slot) : ItemStack.EMPTY;
    }

}
