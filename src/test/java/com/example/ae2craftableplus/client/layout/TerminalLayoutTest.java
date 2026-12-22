/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client.layout;

import org.junit.jupiter.api.Test;

import static com.example.ae2craftableplus.client.layout.TerminalLayout.Panel.CRAFTING;
import static com.example.ae2craftableplus.client.layout.TerminalLayout.Panel.PATTERNS;
import static com.example.ae2craftableplus.client.layout.TerminalLayout.Panel.STORAGE;
import static org.assertj.core.api.Assertions.assertThat;

class TerminalLayoutTest {

    @Test
    void widePanelsRequireSpaceOnBothSides() {
        assertThat(TerminalLayout.fit(STORAGE, 5, 1200, true).wide()).isFalse();
        assertThat(TerminalLayout.fit(CRAFTING, 5, 577, true).wide()).isFalse();
        assertThat(TerminalLayout.fit(PATTERNS, 5, 578, true).wide()).isTrue();
        assertThat(TerminalLayout.fit(CRAFTING, 5, 498, false).wide()).isTrue();
        assertThat(TerminalLayout.fit(CRAFTING, 5, 497, false).frameWidth()).isEqualTo(194);
    }

    @Test
    void wideSlotsAndBackgroundKeepTheirAe2OffsetsAcrossThemes() {
        var craft = TerminalLayout.fit(CRAFTING, 5, 900, true);
        var pattern = TerminalLayout.fit(PATTERNS, 5, 900, true);
        assertThat(craft.workX()).isEqualTo(176);
        assertThat(pattern.workX()).isEqualTo(183);
        assertThat(craft.slotOriginY(300)).isEqualTo(302);
        assertThat(pattern.slotOriginY(300)).isEqualTo(300);
        assertThat(craft.craftingTop(300)).isEqualTo(229);
        assertThat(craft.frameWidth()).isEqualTo(357);
        assertThat(pattern.frameWidth()).isEqualTo(craft.frameWidth());
        assertThat(pattern.side() - pattern.frameWidth()).isEqualTo(2);
    }

    @Test
    void pinRowPreservesBottomAndChangesScrollByOne() {
        for (boolean wide : new boolean[] { true, false }) {
            var grid = TerminalLayout.fit(CRAFTING, 5, wide ? 800 : 450, true);
            assertThat(grid.firstRow(true) + grid.lines(true) * 18).isEqualTo(grid.firstRow(false) +
                    grid.lines(false) * 18
            );
            assertThat(grid.scrollCorrection(true)).isEqualTo(grid.scrollCorrection(false) + 1);
            assertThat(grid.columns()).isEqualTo(wide ? 18 : 9);
            assertThat(grid.lines(false)).isEqualTo(wide ? 10 : 6);
        }
    }

}
