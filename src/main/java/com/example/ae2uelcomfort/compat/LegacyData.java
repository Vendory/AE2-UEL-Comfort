/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.compat;

import com.example.ae2uelcomfort.AE2UELComfort;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Read the original 0.1 namespace only when migrating existing installations. */
public final class LegacyData {

    public static final String OLD_ID = "ae2craftableplus";

    private LegacyData() { }

    public static void copySettings(Path config) {
        for (String suffix : List.of(".cfg", "-restock.txt", "-style.txt", "-tab-order.txt",
            "-terminal-search.properties"
        )) {
            Path source = config.resolve(OLD_ID + suffix);
            Path target = config.resolve(AE2UELComfort.MODID + suffix);
            if (Files.isRegularFile(source) && Files.notExists(target)) {
                try {
                    Files.copy(source, target);
                } catch (IOException e) {
                    LogManager.getLogger(AE2UELComfort.MODID).warn("Cannot migrate " + source, e);
                }
            }
        }
    }

}
