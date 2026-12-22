/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.terminal;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/** Ключи AE2-UEL. Данные сетки шаблонов никогда не становятся реальным инвентарём. */
public final class TerminalData {

    public static final String PATTERN_GRID = "craftingGrid";
    public static final String REAL_GRID = "ae2cp_realCraftingGrid";
    private static final String ENERGY = "internalCurrentPower";

    private TerminalData() { }

    public static String gridKey(boolean universal, String original) {
        return universal ? REAL_GRID : original;
    }

    /** null означает, что без потерь объединить терминалы нельзя. Исходные теги не изменяются. */
    static NBTTagCompound combine(NBTTagCompound storage, NBTTagCompound pattern, double capacity) {
        if (storage.hasKey(REAL_GRID) || pattern.hasKey(REAL_GRID) || storage.hasKey(PATTERN_GRID)) {
            return null;
        }
        double a = storage.getDouble(ENERGY);
        double b = pattern.getDouble(ENERGY);
        if (a < 0 || b < 0 || !Double.isFinite(a + b) || a + b > capacity) {
            return null;
        }
        NBTTagCompound result = pattern.copy();
        for (String key : storage.getKeySet()) {
            switch (key) {
                case ENERGY, "viewCell", "upgrades" -> {
                }
                case "encryptionKey", "name" -> {
                    String value = storage.getString(key);
                    if (value.isEmpty()) {
                        continue;
                    }
                    if (!result.getString(key).isEmpty() && !value.equals(result.getString(key))) {
                        return null;
                    }
                    result.setString(key, value);
                }
                default -> {
                    if (result.hasKey(key) && !result.getTag(key).equals(storage.getTag(key))) {
                        return null;
                    }
                    result.setTag(key, storage.getTag(key).copy());
                }
            }
        }
        if (a + b > 0) {
            result.setDouble(ENERGY, a + b);
        }
        // AE2 хранит два слота upgrades, но открывает игроку только первый.
        if (!mergeSlots(result, storage, "upgrades", 1) || !mergeSlots(result, storage, "viewCell", 5)) {
            return null;
        }
        return result;
    }

    private static boolean mergeSlots(NBTTagCompound result, NBTTagCompound source, String key, int capacity) {
        if (!source.hasKey(key) && !result.hasKey(key)) {
            return true;
        }
        NBTTagCompound merged = new NBTTagCompound();
        NBTTagList items = new NBTTagList();
        boolean[] used = new boolean[capacity];
        for (NBTTagCompound input : new NBTTagCompound[] { result, source }) {
            if (!input.hasKey(key)) {
                continue;
            }
            NBTTagCompound inventory = input.getCompoundTag(key);
            if (!inventory.hasKey("Items", 9)) {
                return false;
            }
            NBTTagList entries = inventory.getTagList("Items", 10);
            if (entries.tagCount() != ((NBTTagList) inventory.getTag("Items")).tagCount()) {
                return false;
            }
            for (int i = 0; i < entries.tagCount(); i++) {
                NBTTagCompound item = entries.getCompoundTagAt(i).copy();
                int slot = item.getInteger("Slot");
                if (slot < 0 || slot >= capacity || used[slot]) {
                    slot = 0;
                    while (slot < capacity && used[slot]) {
                        slot++;
                    }
                    if (slot == capacity) {
                        return false;
                    }
                }
                used[slot] = true;
                item.setInteger("Slot", slot);
                items.appendTag(item);
            }
        }
        merged.setInteger("Size", key.equals("upgrades") ? 2 : capacity);
        merged.setTag("Items", items);
        result.setTag(key, merged);
        return true;
    }

}
