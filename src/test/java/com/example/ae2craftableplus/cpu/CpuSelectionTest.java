/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.cpu;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class CpuSelectionTest {

    @Test
    void resolvesAe2SelectionWithoutOptionalClientClasses() {
        assertThat(CpuSelection.available()).isTrue();
    }

    @Test
    void indexKeepsIdentityDuplicatesAndGaps() {
        Object a = new String("cpu");
        Object b = new String("cpu");
        var selection = new CpuSelection(Arrays.asList(a, null, b, a), Function.identity());
        assertThat(selection.indexOf(a)).isEqualTo(0);
        assertThat(selection.indexOf(b)).isEqualTo(2);
        assertThat(selection.indexOf(new String("cpu"))).isEqualTo(-1);
        assertThat(selection.size()).isEqualTo(4);
    }

}
