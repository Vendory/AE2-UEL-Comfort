/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client;

import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Only immutable snapshots cross threads. One short-lived worker preserves click order. */
public final class SettingsWriter {

    private static final ThreadPoolExecutor WRITER = new ThreadPoolExecutor(0, 1, 1, TimeUnit.SECONDS,
        new LinkedBlockingQueue<>(),
        task -> {
            Thread thread = new Thread(task, "AE2 Craftable Plus settings");
            thread.setDaemon(false);
            return thread;
        }
    );

    private SettingsWriter() { }

    public static CompletableFuture<Void> write(Path file, String text) {
        return CompletableFuture.runAsync(() -> {
                try {
                    Path parent = file.toAbsolutePath().getParent();
                    Files.createDirectories(parent);
                    Path temp = Files.createTempFile(parent, "ae2cp-", ".tmp");
                    try {
                        Files.writeString(temp, text, StandardCharsets.UTF_8);
                        try {
                            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                        } catch (AtomicMoveNotSupportedException e) {
                            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                        }
                    } finally {
                        Files.deleteIfExists(temp);
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            },
            WRITER
        ).whenComplete((ignored, error) -> {
            if (error != null) {
                LogManager.getLogger("ae2craftableplus").warn("Could not save " + file, error);
            }
        });
    }

}
