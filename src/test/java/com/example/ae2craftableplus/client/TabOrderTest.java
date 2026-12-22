/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TabOrderTest {

    @Test
    void keepsCurrentOrderOnInvalidInput() {
        int[] order = { 3, 4, 1, 2 };
        for (String bad : new String[] { "", "4,1,2", "3,3,1,2", "4,3,1,0", "4,3,x,1", "3,1,4,2,0" }) {
            assertThat(TabOrder.load(bad, order)).isFalse();
            assertThat(order).containsExactly(3, 4, 1, 2);
        }
    }

    @Test
    void readsAndWritesExistingFormat() {
        int[] order = { 3, 4, 1, 2 };
        assertThat(TabOrder.load(" 1, 4,2, 3 ", order)).isTrue();
        assertThat(TabOrder.encode(order)).isEqualTo("1,4,2,3");
    }

}
