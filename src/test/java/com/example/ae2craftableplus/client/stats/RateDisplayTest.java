/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client.stats;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RateDisplayTest {

    @Test
    void formatsPositiveNegativeAndRoundedRates() {
        assertThat(RateDisplay.fmt(0.001)).isEqualTo("±0");
        assertThat(RateDisplay.fmt(-2.5)).isEqualTo("-2.5");
        assertThat(RateDisplay.fmt(1500)).isEqualTo("+1.5K");
        assertThat(RateDisplay.fmt(-2000000)).isEqualTo("-2.0M");
    }

}
