/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.recipes;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

public final class RecipeTags {

    private RecipeTags() { }

    // Only the stored charge may differ. Never drop upgrades, modes or other item data.
    public static boolean chargeOnly(NBTTagCompound shown, NBTTagCompound candidate) {
        if (shown == null) {
            return false;
        }
        for (String key : new String[] { "internalCurrentPower", "Energy", "Charge", "charge" }) {
            if (!shown.hasKey(key, 99) || shown.getDouble(key) <= 0) {
                continue;
            }
            if (candidate != null &&
                candidate.hasKey(key) &&
                (!candidate.hasKey(key, 99) || candidate.getDouble(key) != 0)) {
                continue;
            }
            NBTTagCompound a = shown.copy();
            NBTTagCompound b = candidate == null ? new NBTTagCompound() : candidate.copy();
            a.removeTag(key);
            b.removeTag(key);
            if (a.equals(b)) {
                return true;
            }
        }
        return false;
    }

    public static NBTTagList prefer(NBTTagList variants, int index, NBTTagCompound preferred) {
        NBTTagList ordered = new NBTTagList();
        ordered.appendTag(preferred.copy());
        for (int i = 0; i < variants.tagCount(); i++) {
            if (i != index) {
                ordered.appendTag(variants.getCompoundTagAt(i).copy());
            }
        }
        return ordered;
    }

}
