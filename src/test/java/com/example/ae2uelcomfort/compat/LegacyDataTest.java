/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.compat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class LegacyDataTest {

    @Test
    void copiesSettingsWithoutOverwritingNewPreferences(@TempDir Path config) throws IOException {
        Path old = config.resolve(LegacyData.OLD_ID + "-style.txt");
        Path current = config.resolve("ae2uelcomfort-style.txt");
        Files.writeString(old, "2");
        LegacyData.copySettings(config);
        assertThat(Files.readString(current)).isEqualTo("2");
        Files.writeString(current, "3");
        LegacyData.copySettings(config);
        assertThat(Files.readString(current)).isEqualTo("3");
        assertThat(Files.readString(old)).isEqualTo("2");
    }

}
