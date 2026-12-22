/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class TerminalSearchTest {

    @TempDir Path temp;

    @Test
    void recognizesBothAe2Hierarchies() {
        assertThat(TerminalSearchAccess.terminalType(GuiWirelessPatternTerminal.class)).isEqualTo("patterns");
        assertThat(TerminalSearchAccess.terminalType(GuiWirelessCraftingTerminal.class)).isEqualTo("crafting");
        assertThat(TerminalSearchAccess.terminalType(GuiMEMonitorable.class)).isEqualTo("items");
        assertThat(TerminalSearchAccess.terminalType(GuiWirelessFluidTerminal.class)).isEqualTo("fluids");
        assertThat(TerminalSearchAccess.terminalType(GuiMEPortableFluidCell.class)).isEqualTo("fluids");
        assertThat(TerminalSearchAccess.terminalType(String.class)).isNull();
    }

    @Test
    void legacySharedSearchIsCopiedOnceAndEmptySearchSurvivesRestart() throws Exception {
        Path path = temp.resolve("history.properties");
        Files.writeString(path, "crafting=медь\nitems=iron\n");
        TerminalSearchHistory history = new TerminalSearchHistory(path);
        assertThat(history.get("patterns")).isEqualTo("медь");
        history.remember("crafting", "стекло");
        history.remember("patterns", "");
        history.remember("fluids", "вода");
        history.save().join();
        var restored = new TerminalSearchHistory(path);
        assertThat(restored.get("patterns")).isEqualTo("");
        assertThat(restored.get("crafting")).isEqualTo("стекло");
        assertThat(restored.get("items")).isEqualTo("iron");
        assertThat(restored.get("fluids")).isEqualTo("вода");
    }

    @Test
    void freshInstallNeverSharesAndQueuedWritesKeepNewestValue() throws Exception {
        Path path = temp.resolve("search.properties");
        var history = new TerminalSearchHistory(path);
        history.remember("crafting", "first");
        history.save();
        history.remember("crafting", "last");
        history.save().join();
        var restored = new TerminalSearchHistory(path);
        assertThat(restored.get("patterns")).isEqualTo("");
        assertThat(restored.get("crafting")).isEqualTo("last");
    }

    static class GuiMEMonitorable { }

    static class GuiPatternTerm extends GuiMEMonitorable { }

    static class GuiWirelessPatternTerminal extends GuiPatternTerm { }

    static class GuiWirelessCraftingTerminal extends GuiMEMonitorable { }

    static class GuiMEPortableFluidCell { }

    static class GuiWirelessFluidTerminal extends GuiMEPortableFluidCell { }

}
