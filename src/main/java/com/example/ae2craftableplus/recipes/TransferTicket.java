/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.recipes;

/** A reply is usable once, and only for the requested terminal and the window the server opened. */
public record TransferTicket(long request, long started, int slot, boolean bauble, String network) {

    public boolean fresh(long now) {
        long elapsed = now - started;
        return elapsed >= 0 && elapsed < 10_000_000_000L;
    }

    public boolean matches(long reply, int targetWindow, int currentWindow, int currentSlot, boolean currentBauble,
        String currentNetwork, long now
    ) {
        return request == reply &&
            targetWindow == currentWindow &&
            slot == currentSlot &&
            bauble == currentBauble &&
            network.equals(currentNetwork) &&
            fresh(now);
    }

}
