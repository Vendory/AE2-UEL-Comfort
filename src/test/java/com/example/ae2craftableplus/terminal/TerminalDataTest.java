/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.terminal;

import org.junit.jupiter.api.Test;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TerminalDataTest {

    private static NBTTagCompound slots(int size, int count) {
        NBTTagCompound data = new NBTTagCompound();
        NBTTagList items = new NBTTagList();
        for (int i = 0; i < count; i++) {
            NBTTagCompound item = new NBTTagCompound();
            item.setInteger("Slot", i);
            item.setString("id", "test:item_" + i);
            items.appendTag(item);
        }
        data.setInteger("Size", size);
        data.setTag("Items", items);
        return data;
    }

    @Test
    void combinePreservesInputsAndCopiesInventories() {
        var a = new NBTTagCompound();
        var b = new NBTTagCompound();
        a.setString("encryptionKey", "42");
        a.setDouble("internalCurrentPower", 30);
        b.setDouble("internalCurrentPower", 70);
        a.setTag("upgrades", slots(2, 1));
        a.setTag("viewCell", slots(5, 3));
        b.setTag("viewCell", slots(5, 2));
        b.setTag("patterns", slots(2, 2));
        b.setTag("output", slots(3, 1));
        b.setTag("craftingGrid", slots(9, 3));
        var inputA = a.copy();
        var inputB = b.copy();
        var merged = TerminalData.combine(a, b, 100);
        assertThat(merged).isNotNull();
        assertThat(merged.getDouble("internalCurrentPower")).isEqualTo(100.0);
        assertThat(merged.getString("encryptionKey")).isEqualTo("42");
        assertThat(merged.getTag("upgrades")).isEqualTo(a.getTag("upgrades"));
        for (String key : Set.of("patterns", "output", "craftingGrid")) {
            assertThat(merged.getTag(key)).isEqualTo(b.getTag(key));
            assertThat(merged.getTag(key)).isNotSameAs(b.getTag(key));
        }
        var cells = merged.getCompoundTag("viewCell").getTagList("Items", 10);
        Set<Integer> occupied = new HashSet<>();
        for (int i = 0; i < cells.tagCount(); i++) {
            occupied.add(cells.getCompoundTagAt(i).getInteger("Slot"));
        }
        assertThat(occupied).isEqualTo(Set.of(0, 1, 2, 3, 4));
        assertThat(merged.hasKey(TerminalData.REAL_GRID)).isFalse();
        assertThat(a).isEqualTo(inputA);
        assertThat(b).isEqualTo(inputB);
    }

    @Test
    void refusesLossyCombinations() {
        var a = new NBTTagCompound();
        var b = new NBTTagCompound();
        a.setString("encryptionKey", "1");
        b.setString("encryptionKey", "2");
        assertThat(TerminalData.combine(a, b, 100)).isNull();
        b.setString("encryptionKey", "1");
        assertThat(TerminalData.combine(a, b, 100)).isNotNull();
        a.setDouble("internalCurrentPower", 60);
        b.setDouble("internalCurrentPower", 41);
        assertThat(TerminalData.combine(a, b, 100)).isNull();
        b.setDouble("internalCurrentPower", 40);
        a.setTag("viewCell", slots(5, 3));
        b.setTag("viewCell", slots(5, 3));
        assertThat(TerminalData.combine(a, b, 100)).isNull();
        b.removeTag("viewCell");
        a.setTag("upgrades", slots(2, 1));
        b.setTag("upgrades", slots(2, 1));
        assertThat(TerminalData.combine(a, b, 100)).isNull();
    }

    @Test
    void legacyPatternsNeverBecomeRealItems() {
        var data = new NBTTagCompound();
        var pattern = slots(9, 1);
        pattern.getTagList("Items", 10).getCompoundTagAt(0).setInteger("Count", 100000);
        data.setTag("craftingGrid", pattern);
        String real = TerminalData.gridKey(true, "craftingGrid");
        assertThat(data.hasKey(real)).isFalse();
        data.setTag(real, slots(9, 2));
        var reloaded = data.copy();
        assertThat(reloaded.getTag("craftingGrid")).isEqualTo(pattern);
        assertThat(reloaded.getTag(real)).isEqualTo(slots(9, 2));
        assertThat(TerminalData.gridKey(false, "craftingGrid")).isEqualTo("craftingGrid");
    }

    @Test
    void ae2StillHasOneHookPerReadAndWrite() throws Exception {
        String path = "/appeng/container/implementations/ContainerWirelessCraftingTerminal.class";
        ClassNode node = new ClassNode();
        try (var stream = getClass().getResourceAsStream(path)) {
            assertThat(stream).isNotNull();
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG);
        }
        for (String name : Set.of("loadFromNBT", "saveChanges")) {
            var method = node.methods
                .stream()
                .filter(m -> m.name.equals(name) && m.desc.equals("()V"))
                .findFirst()
                .orElseThrow();
            int matches = 0;
            for (var instruction : method.instructions) {
                if (instruction instanceof LdcInsnNode ldc && TerminalData.PATTERN_GRID.equals(ldc.cst)) {
                    matches++;
                }
            }
            assertThat(matches).as(name).isEqualTo(1);
        }
    }

}
