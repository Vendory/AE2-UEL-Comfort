/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.hotbar;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RefillEstimateTest {

    @Test
    void countsFullRefillsForBothHandsWithoutGoingNegative() {
        int main = RefillEstimate.requested(64, 9, 9, true);
        int offhand = RefillEstimate.requested(64, 0, 0, true);
        assertThat(main).isEqualTo(55);
        assertThat(offhand).isEqualTo(64);
        assertThat(RefillEstimate.remaining(200, main + offhand)).isEqualTo(81);
        assertThat(RefillEstimate.remaining(40, main)).isEqualTo(0);
    }

    @Test
    void changedOrFullSlotHasNoPendingCost() {
        assertThat(RefillEstimate.requested(64, 9, 8, true)).isEqualTo(0);
        assertThat(RefillEstimate.requested(64, 9, 9, false)).isEqualTo(0);
        assertThat(RefillEstimate.requested(16, 16, 16, true)).isEqualTo(0);
    }

}
