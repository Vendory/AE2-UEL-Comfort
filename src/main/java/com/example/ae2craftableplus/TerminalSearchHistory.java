/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import com.example.ae2craftableplus.client.SettingsWriter;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;

/** Локальная память поиска по типам терминалов; пустая строка тоже считается сохранённым поиском. */
final class TerminalSearchHistory {

    private final Path file;
    private final Properties searches = new Properties();

    private boolean dirty;

    TerminalSearchHistory(Path file) {
        this.file = file;
        if (!Files.isRegularFile(file)) {
            return;
        }
        Properties loaded = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            loaded.load(reader);
            searches.putAll(loaded);
            // Old installations stored both tabs under crafting. Seed the second tab only once.
            if (loaded.containsKey("crafting") && !loaded.containsKey("patterns")) {
                remember("patterns", loaded.getProperty("crafting"));
            }
        } catch (IOException | IllegalArgumentException e) {
            // Битый файл не должен мешать открыть терминал; содержимое поиска не логируем.
            LogManager.getLogger(CraftablePlus.MODID)
                .warn("Could not read the search memory: {}", e.getClass().getSimpleName());
        }
    }

    String get(String type) {
        return searches.getProperty(type, "");
    }

    boolean remember(String type, String text) {
        if (text == null) {
            text = "";
        }
        if (text.equals(searches.getProperty(type))) {
            return false;
        }
        if ("crafting".equals(type)) {
            searches.putIfAbsent("patterns", "");
        }
        searches.setProperty(type, text);
        dirty = true;
        return true;
    }

    CompletableFuture<Void> save() throws IOException {
        if (!dirty) {
            return CompletableFuture.completedFuture(null);
        }
        StringWriter snapshot = new StringWriter();
        searches.store(snapshot, "Last search by terminal type (local client only)");
        dirty = false;
        return SettingsWriter.write(file, snapshot.toString());
    }

    void retry() {
        dirty = true;
    }

}
