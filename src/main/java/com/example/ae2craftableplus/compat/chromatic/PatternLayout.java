/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.compat.chromatic;

import java.util.ArrayList;
import java.util.List;

// Keep crafting positions, including holes. Processing recipes only need the occupied slots.
record PatternLayout<T>(int width, int height, int arrowX, List<Cell<T>> cells) {

    static final int SLOT = 20;
    static final int GAP = 24;

    static <T> PatternLayout<T> create(boolean crafting, T[] inputs, T[] outputs) {
        if (inputs == null || outputs == null || inputs.length > (crafting ? 9 : 16) || outputs.length > 6) {
            return null;
        }
        List<T> left = new ArrayList<>();
        List<T> right = new ArrayList<>();
        boolean hasInput = false;
        for (T value : inputs) {
            if (value != null) {
                hasInput = true;
            }
            if (crafting || value != null) {
                left.add(value);
            }
        }
        for (T value : outputs) {
            if (value != null) {
                right.add(value);
            }
        }
        if (!hasInput || right.isEmpty() || (crafting && right.size() != 1)) {
            return null;
        }
        if (crafting) {
            while (left.size() < 9) {
                left.add(null);
            }
        }
        int columns = left.size() > 9 ? 4 : Math.min(3, left.size());
        int outColumns = Math.min(3, right.size());
        int height = SLOT * Math.max(Math.ceilDiv(left.size(), columns), Math.ceilDiv(right.size(), outColumns));
        int arrow = columns * SLOT;
        List<Cell<T>> cells = new ArrayList<>();
        append(cells, left, columns, 0, height, false);
        append(cells, right, outColumns, arrow + GAP, height, true);
        return new PatternLayout<>(arrow + GAP + outColumns * SLOT, height, arrow, List.copyOf(cells));
    }

    private static <T> void append(List<Cell<T>> cells, List<T> items, int columns, int x, int height, boolean output) {
        int y = (height - Math.ceilDiv(items.size(), columns) * SLOT) / 2;
        for (int i = 0; i < items.size(); i++) {
            cells.add(new Cell<>(x + i % columns * SLOT, y + i / columns * SLOT, output, items.get(i)));
        }
    }

    record Cell<T>(int x, int y, boolean output, T value) { }

}
