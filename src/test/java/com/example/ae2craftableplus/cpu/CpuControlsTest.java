/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.cpu;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CpuControlsTest {

    @Test
    void shortestPathIncludesAutomaticAndPrefersForwardOnTies() {
        for (int count = 1; count <= 32; count++) {
            for (int current = -1; current < count; current++) {
                for (int target = 0; target < count; target++) {
                    CpuRoute route = CpuRoute.between(current, target, count);
                    int delta = route.next() ? route.steps() : -route.steps();
                    int actual = Math.floorMod(current + 1 + delta, count + 1) - 1;
                    assertThat(actual).isEqualTo(target);
                    assertThat(route.steps()).isBetween(0, (count + 1) / 2);
                    if (route.steps() * 2 == count + 1) {
                        assertThat(route.next()).isTrue();
                    }
                }
            }
        }
        assertThat(CpuRoute.between(20, 2, 3)).isEqualTo(new CpuRoute(false, 1));
        assertThat(CpuRoute.between(1, -1, 3).steps()).isZero();
        assertThat(CpuRoute.between(-1, 0, 0).steps()).isZero();
    }

    @Test
    void displaysBinaryStorageDecimalAmountsAndClampedProgress() {
        assertThat(CpuDisplay.compact(9999)).isEqualTo("9999");
        assertThat(CpuDisplay.compact(12500)).isEqualTo("12.5k");
        assertThat(CpuDisplay.storage(8192)).isEqualTo("8k");
        assertThat(CpuDisplay.progress(0, 0)).isZero();
        assertThat(CpuDisplay.progress(4, 3)).isEqualTo(0.25);
        assertThat(CpuDisplay.progress(4, 5)).isZero();
        assertThat(CpuDisplay.progress(4, -1)).isEqualTo(1);
    }

}
