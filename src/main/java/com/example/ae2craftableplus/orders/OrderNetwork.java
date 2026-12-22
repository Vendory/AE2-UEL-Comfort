/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.orders;

import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.helpers.WirelessTerminalGuiObject;
import appeng.tile.misc.TileSecurityStation;
import com.example.ae2craftableplus.UniversalTerminalItem;

/** Серийный номер станции AE2 сохраняется при перезапуске и доступен с обеих сторон сети. */
public final class OrderNetwork {

    private OrderNetwork() { }

    public static String of(Object target) {
        if (!(target instanceof IActionHost host)) {
            return null;
        }
        if (target instanceof WirelessTerminalGuiObject wireless &&
            wireless.getItemStack().getItem() instanceof UniversalTerminalItem item) {
            String key = item.getEncryptionKey(wireless.getItemStack());
            return key.isEmpty() ? null : key;
        }
        IGridNode origin = host.getActionableNode();
        if (origin == null || origin.getGrid() == null) {
            return null;
        }
        String key = null;
        for (IGridNode node : origin.getGrid().getMachines(TileSecurityStation.class)) {
            if (node.getMachine() instanceof TileSecurityStation station) {
                if (key != null) {
                    return null;
                }
                key = Long.toString(station.getLocatableSerial());
            }
        }
        return key;
    }

}
