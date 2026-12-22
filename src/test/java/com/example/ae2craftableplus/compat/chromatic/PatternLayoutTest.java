/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.compat.chromatic;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PatternLayoutTest {

    @Test
    void craftingDoesNotMoveIngredientsOrFillEmptySlots() {
        var grid = PatternLayout.create(true, new String[] { null, "a", null, "b", null, "b" }, new String[] { "out" });
        assertThat(grid.cells()).hasSize(10);
        assertThat(grid.cells().get(1)).isEqualTo(new PatternLayout.Cell<>(20, 0, false, "a"));
        assertThat(grid.cells().get(5)).isEqualTo(new PatternLayout.Cell<>(40, 20, false, "b"));
        assertThat(grid.cells().get(8).value()).isNull();
        assertThat(grid.cells().get(9)).isEqualTo(new PatternLayout.Cell<>(84, 20, true, "out"));
    }

    @Test
    void processingCompactsEmptySlotsAndKeepsLargeCounts() {
        var grid = PatternLayout.create(false, new Long[] { null, 100000L, null, 2L }, new Long[] { 500L, null, 300L });
        assertThat(grid.cells()).extracting(PatternLayout.Cell::value).containsExactly(100000L, 2L, 500L, 300L);
        assertThat(grid.height()).isEqualTo(20);
        assertThat(grid.width()).isEqualTo(104);
    }

    @Test
    void allExpandedProcessingSizesFitWithoutOverlap() {
        for (int n = 1; n <= 16; n++) {
            for (int m = 1; m <= 6; m++) {
                Integer[] inputs = new Integer[n];
                Integer[] outputs = new Integer[m];
                java.util.Arrays.fill(inputs, 1);
                java.util.Arrays.fill(outputs, 2);
                var grid = PatternLayout.create(false, inputs, outputs);
                assertThat(grid.cells()).hasSize(n + m);
                for (var cell : grid.cells()) {
                    assertThat(cell.x()).isBetween(0, grid.width() - 20);
                    assertThat(cell.y()).isBetween(0, grid.height() - 20);
                    if (cell.output()) {
                        assertThat(cell.x()).isGreaterThanOrEqualTo(grid.arrowX() + 24);
                    } else {
                        assertThat(cell.x() + 20).isLessThanOrEqualTo(grid.arrowX());
                    }
                    for (var other : grid.cells()) {
                        if (cell != other) {
                            assertThat(Math.max(Math.abs(cell.x() - other.x()), Math.abs(cell.y() - other.y())
                            )).isGreaterThanOrEqualTo(20);
                        }
                    }
                }
            }
        }
    }

    @Test
    void incompleteOrOversizeRecipesDoNotShowPartialResults() {
        assertThat(PatternLayout.create(true, new Integer[9], new Integer[] { 1 })).isNull();
        assertThat(PatternLayout.create(true, new Integer[] { 1 }, new Integer[] { 1, 2 })).isNull();
        assertThat(PatternLayout.create(false, new Integer[] { 1 }, null)).isNull();
        assertThat(PatternLayout.create(false, new Integer[] { 1 }, new Integer[] { null })).isNull();
        assertThat(PatternLayout.create(false, new Integer[17], new Integer[] { 1 })).isNull();
    }

}
