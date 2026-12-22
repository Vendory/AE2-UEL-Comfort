/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort;

import org.junit.jupiter.api.Test;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ModVersionTest {

    @Test
    void annotationUsesGradleVersion() {
        Mod mod = AE2UELComfort.class.getAnnotation(Mod.class);
        assertThat(mod.modid()).isEqualTo("ae2uelcomfort");
        assertThat(mod.name()).isEqualTo("AE2 UEL Comfort");
        assertThat(mod.version()).isNotBlank().doesNotContain("@{");
        assertThat(mod.version()).isEqualTo(AE2UELComfort.VERSION);
    }

    @Test
    void remainsOptionalOnBothSides() {
        AE2UELComfort mod = new AE2UELComfort();
        for (Side side : Side.values()) {
            assertThat(mod.checkVersions(Map.of(), side)).isTrue();
            assertThat(mod.checkVersions(Map.of(AE2UELComfort.MODID, AE2UELComfort.VERSION), side)).isTrue();
            assertThat(mod.checkVersions(Map.of(AE2UELComfort.MODID, "other"), side)).isTrue();
        }
    }

}
