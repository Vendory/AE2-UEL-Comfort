/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.hotbar;

public final class RefillEstimate {

    private RefillEstimate() { }

    public static int requested(int limit, int planned, int current, boolean matches) {
        if (!matches || planned != current || current < 0 || current >= limit) {
            return 0;
        }
        return limit - current;
    }

    public static long remaining(long stock, long requested) {
        return stock <= requested ? 0 : stock - requested;
    }

}
