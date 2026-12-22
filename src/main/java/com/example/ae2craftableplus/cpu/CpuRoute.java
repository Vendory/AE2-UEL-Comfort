/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.cpu;

// AE2 cycles through Automatic (-1) and the selectable CPUs in plan order.
public record CpuRoute(boolean next, int steps) {

    public static CpuRoute between(int selected, int target, int selectable) {
        if (target < 0 || target >= selectable) {
            return new CpuRoute(true, 0);
        }
        int ring = selectable + 1;
        int from = selected >= 0 && selected < selectable ? selected : -1;
        int forward = Math.floorMod(target - from, ring);
        int backward = ring - forward;
        return new CpuRoute(forward <= backward, Math.min(forward, backward));
    }

}
