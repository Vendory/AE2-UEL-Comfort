/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.tree;

import java.util.HashMap;
import java.util.Map;

/** {@code @*} pools only metadata variants with identical NBT. Exact requirements have priority. */
public final class StockBudget {

    private final Map<String, Long> totals = new HashMap<>();

    public StockBudget(Map<String, Long> stock, Map<String, Long> reserved) {
        stock.forEach((key, count) -> {
            long left = Math.max(0, count - reserved.getOrDefault(key, 0L));
            totals.put(key, left);
            if (!key.endsWith("@*") && key.contains("@")) {
                totals.merge(pool(key), left, StockBudget::sum);
            }
        });
    }

    public static String pool(String key) {
        int at = key.lastIndexOf('@');
        return at < 0 ? key : key.substring(0, at) + "@*";
    }

    private static long sum(long a, long b) {
        return Long.MAX_VALUE - a < b ? Long.MAX_VALUE : a + b;
    }

    public long available(String key) {
        return totals.getOrDefault(key, 0L);
    }

    /** A fresh ledger per graph evaluation, including after each batch of lookups. */
    public static final class Usage {

        private final Map<String, Long> consumed = new HashMap<>();

        public long take(String key, long requested, long available) {
            if (key.endsWith("@*")) {
                available -= consumed.getOrDefault(key, 0L);
            }
            long used = Math.min(requested, Math.max(0, available));
            if (used > 0) {
                consumed.merge(pool(key), used, StockBudget::sum);
            }
            return used;
        }

    }

}
