/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.tree;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

import java.util.HashMap;
import java.util.Map;

/** Shared only by one terminal snapshot, its plan and its HEI lookups. */
public final class IngredientKeys {

    private final Map<NBTTagCompound, Integer> tags = new HashMap<>();

    public String variant(String id, NBTTagCompound tag) {
        if (tag == null) {
            return id;
        }
        Integer index = tags.get(tag);
        if (index == null) {
            index = tags.size();
            tags.put(tag.copy(), index);
        }
        return id + "#" + index;
    }

    public String item(ItemStack stack) {
        if (stack == null || stack.isEmpty() || stack.getItem().getRegistryName() == null) {
            return null;
        }
        String id = variant(stack.getItem().getRegistryName().toString(), stack.getTagCompound());
        int meta = stack.getMetadata();
        if (meta == OreDictionary.WILDCARD_VALUE) {
            return id + "@*";
        }
        int damage = stack.getItemDamage();
        return id + "@" + meta + (damage == meta ? "" : "/" + damage);
    }

    public String fluid(FluidStack fluid) {
        return variant("fluid:" + fluid.getFluid().getName(), fluid.tag);
    }

}
