/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.cpu;

import java.util.Locale;

public final class CpuDisplay {

    private CpuDisplay() { }

    public static double progress(long total, long remaining) {
        if (total <= 0) {
            return 0;
        }
        long done = Math.max(0, total - Math.max(0, remaining));
        return Math.min(1.0, (double) done / (double) total);
    }

    public static String compact(long v) {
        if (v >= 1_000_000_000_000L) {
            return trim(v / 1.0E12) + "T";
        }
        if (v >= 1_000_000_000L) {
            return trim(v / 1.0E9) + "G";
        }
        if (v >= 1_000_000L) {
            return trim(v / 1.0E6) + "M";
        }
        if (v >= 10_000L) {
            return trim(v / 1.0E3) + "k";
        }
        return Long.toString(v);
    }

    private static String trim(double d) {
        String s = String.format(Locale.ROOT, "%.1f", d);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    /**
     * Объём памяти так же, как у AE2 (CraftingCPUStatus#formatStorage).
     *
     * @param val объём памяти процессора в байтах
     */
    public static String storage(long val) {
        if (val > 4_000_000_000_000_000_000L) {
            // около Long.MAX_VALUE (8 EiB) считаем «безлимитом»: округляем, а не режем (7.99 -> 8)
            return Math.round(val / 1152921504606846976.0) + "E";
        } else if (val > 4_000_000_000_000_000L) {
            return (val / 1024 / 1024 / 1024 / 1024 / 1024) + "P";
        } else if (val > 4_000_000_000_000L) {
            return (val / 1024 / 1024 / 1024 / 1024) + "T";
        } else if (val > 4_000_000_000L) {
            return (val / 1024 / 1024 / 1024) + "G";
        } else if (val > 4_000_000L) {
            return (val / 1024 / 1024) + "M";
        } else if (val > 4_000L) {
            return (val / 1024) + "k";
        }
        return Long.toString(val);
    }

}
