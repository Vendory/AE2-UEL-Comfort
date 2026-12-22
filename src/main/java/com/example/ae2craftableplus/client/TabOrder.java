/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client;

import java.util.Arrays;
import java.util.stream.Collectors;

public final class TabOrder {

    private TabOrder() { }

    // Do not partially apply a corrupt order or one from a different set of tabs.
    public static boolean load(String line, int[] order) {
        String[] parts = line.trim().split(",");
        if (parts.length != order.length) {
            return false;
        }
        int[] parsed = new int[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) {
                parsed[i] = Integer.parseInt(parts[i].trim());
            }
        } catch (NumberFormatException invalid) {
            return false;
        }
        if (!Arrays.equals(Arrays.stream(parsed).sorted().toArray(), Arrays.stream(order).sorted().toArray())) {
            return false;
        }
        System.arraycopy(parsed, 0, order, 0, parsed.length);
        return true;
    }

    public static String encode(int[] order) {
        return Arrays.stream(order).mapToObj(Integer::toString).collect(Collectors.joining(","));
    }

}
