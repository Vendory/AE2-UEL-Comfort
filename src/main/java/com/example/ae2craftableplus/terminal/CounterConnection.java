/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.terminal;

import appeng.api.AEApi;
import appeng.api.features.IWirelessTermHandler;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.helpers.WirelessTerminalGuiObject;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** Read-only hotbar connection. Never reuse it for opening a GUI or transferring items. */
public final class CounterConnection {

    private EntityPlayerMP owner;
    private World world;
    private String network;
    private int created;
    private WirelessTerminalGuiObject host;

    WirelessTerminalGuiObject reuse(EntityPlayerMP player, IWirelessTermHandler handler, ItemStack stack, int slot,
        boolean bauble
    ) {
        if (host == null ||
            owner != player ||
            world != player.world ||
            host.getItemStack() != stack ||
            host.getInventorySlot() != slot ||
            host.isBaubleSlot() != bauble ||
            player.ticksExisted - created >= 100 ||
            !network.equals(handler.getEncryptionKey(stack))) {
            return null;
        }
        // A security station can be moved to another grid without changing its link key.
        try {
            var station = AEApi.instance().registries().locatable().getLocatableBy(Long.parseLong(network));
            if (!(station instanceof IActionHost target)) {
                return null;
            }
            var node = target.getActionableNode();
            if (node == null || node.getGrid() == null) {
                return null;
            }
            IStorageGrid storage = node.getGrid().getCache(IStorageGrid.class);
            var channel = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class);
            if (storage != null && storage.getInventory(channel) == host.getInventory(channel) && host.rangeCheck()) {
                return host;
            }
        } catch (RuntimeException stale) {
            clear();
        }
        // Also rescan for another access point if the previous one went out of range.
        return null;
    }

    void remember(EntityPlayerMP player, IWirelessTermHandler handler, WirelessTerminalGuiObject selected) {
        owner = player;
        world = player.world;
        network = handler.getEncryptionKey(selected.getItemStack());
        created = player.ticksExisted;
        host = selected;
    }

    public void clear() {
        owner = null;
        world = null;
        network = null;
        host = null;
    }

}
