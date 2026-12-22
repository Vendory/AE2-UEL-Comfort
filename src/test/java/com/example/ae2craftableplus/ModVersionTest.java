/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import org.junit.jupiter.api.Test;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ModVersionTest {

    @Test
    void annotationUsesGradleVersion() {
        Mod mod = CraftablePlus.class.getAnnotation(Mod.class);
        assertThat(mod.version()).isNotBlank().doesNotContain("@{");
        assertThat(mod.version()).isEqualTo(CraftablePlus.VERSION);
    }

    @Test
    void remainsOptionalOnBothSides() {
        CraftablePlus mod = new CraftablePlus();
        for (Side side : Side.values()) {
            assertThat(mod.checkVersions(Map.of(), side)).isTrue();
            assertThat(mod.checkVersions(Map.of(CraftablePlus.MODID, CraftablePlus.VERSION), side)).isTrue();
            assertThat(mod.checkVersions(Map.of(CraftablePlus.MODID, "other"), side)).isTrue();
        }
    }

}
