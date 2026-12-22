/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.terminal;

import appeng.api.AEApi;
import appeng.api.features.IWirelessTermHandler;
import appeng.core.localization.PlayerMessages;
import appeng.helpers.WirelessTerminalGuiObject;
import baubles.api.BaublesApi;
import com.example.ae2craftableplus.UniversalTerminalItem;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Optional;
import net.minecraftforge.items.IItemHandler;

/** Один порядок выбора для клавиши, хотбара, пополнения и подбора блока. */
public final class TerminalSelector {

    private final EntityPlayerMP player;
    private final CounterConnection counter;

    private PlayerMessages failure;

    private TerminalSelector(EntityPlayerMP player, CounterConnection counter) {
        this.counter = counter;
        this.player = player;
    }

    public static Selection find(EntityPlayerMP player, boolean notify) {
        return find(player, notify, null);
    }

    public static Selection forCounter(EntityPlayerMP player, CounterConnection counter) {
        Selection result = find(player, false, counter);
        if (result == null) {
            counter.clear();
        }
        return result;
    }

    private static Selection find(EntityPlayerMP player, boolean notify, CounterConnection counter) {
        TerminalSelector search = new TerminalSelector(player, counter);
        for (int i = 0; i < player.inventory.mainInventory.size(); i++) {
            Selection choice = search.check(player.inventory.mainInventory.get(i), i, false);
            if (choice != null) {
                return choice;
            }
        }
        if (Loader.isModLoaded("baubles")) {
            Selection choice = search.baubles();
            if (choice != null) {
                return choice;
            }
        }
        if (notify && search.failure != null) {
            player.sendMessage(search.failure.get());
        }
        return null;
    }

    @Optional.Method(modid = "baubles")
    private Selection baubles() {
        IItemHandler items = BaublesApi.getBaublesHandler(player);
        for (int i = 0; i < items.getSlots(); i++) {
            Selection choice = check(items.getStackInSlot(i), i, true);
            if (choice != null) {
                return choice;
            }
        }
        return null;
    }

    private Selection check(ItemStack stack, int slot, boolean bauble) {
        if (stack.isEmpty() || !(stack.getItem() instanceof UniversalTerminalItem)) {
            return null;
        }
        IWirelessTermHandler handler = AEApi.instance().registries().wireless().getWirelessTerminalHandler(stack);
        if (handler == null) {
            return null;
        }
        if (handler.getEncryptionKey(stack).isEmpty()) {
            if (failure == null) {
                failure = PlayerMessages.DeviceNotLinked;
            }
            return null;
        }
        if (!handler.hasPower(player, 0.5, stack)) {
            failure = PlayerMessages.DeviceNotPowered;
            return null;
        }
        if (counter != null) {
            var previous = counter.reuse(player, handler, stack, slot, bauble);
            if (previous != null) {
                return new Selection(previous, handler);
            }
        }
        WirelessTerminalGuiObject host = new WirelessTerminalGuiObject(handler, stack, player, player.world, slot,
            bauble ? 1 : 0, 0
        );
        if (!host.rangeCheck()) {
            failure = PlayerMessages.StationCanNotBeLocated;
            return null;
        }
        if (counter != null) {
            counter.remember(player, handler, host);
        }
        return new Selection(host, handler);
    }

    public record Selection(WirelessTerminalGuiObject host, IWirelessTermHandler handler) { }

}
