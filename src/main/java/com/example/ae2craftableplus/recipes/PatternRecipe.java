/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.recipes;

import appeng.helpers.ItemStackHelper;
import appeng.util.Platform;
import mezz.jei.api.gui.IGuiIngredient;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.recipe.VanillaRecipeCategoryUid;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Only the item-based AE2 pattern packet can be sent by this integration. */
public record PatternRecipe(boolean crafting, NBTTagCompound data, int inputs, int outputs) {

    public static boolean fits(boolean crafting, int slots, int ingredients, int outputs, boolean fluid) {
        return !fluid && ingredients > 0 && slots <= 9 && outputs > 0 && outputs <= (crafting ? 1 : 3);
    }

    private static boolean present(IGuiIngredient<ItemStack> slot) {
        ItemStack shown = slot.getDisplayedIngredient();
        if (shown != null && !shown.isEmpty()) {
            return true;
        }
        for (ItemStack stack : slot.getAllIngredients()) {
            if (stack != null && !stack.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public static boolean supported(IRecipeLayout layout) {
        String type = layout.getRecipeCategory().getUid();
        if (VanillaRecipeCategoryUid.INFORMATION.equals(type) || VanillaRecipeCategoryUid.FUEL.equals(type)) {
            return false;
        }
        boolean fluid = false;
        for (var slot : layout.getFluidStacks().getGuiIngredients().values()) {
            if (slot.getDisplayedIngredient() != null || slot.getAllIngredients().stream().anyMatch(f -> f != null)) {
                fluid = true;
                break;
            }
        }
        boolean crafting = VanillaRecipeCategoryUid.CRAFTING.equals(type);
        int slots = 0;
        int inputs = 0;
        int outputs = 0;
        for (var slot : layout.getItemStacks().getGuiIngredients().values()) {
            boolean filled = present(slot);
            if (slot.isInput()) {
                if (filled || crafting) {
                    slots++;
                }
                if (filled) {
                    inputs++;
                }
            } else if (filled) {
                outputs++;
            }
        }
        return fits(crafting, slots, inputs, outputs, fluid);
    }

    public static PatternRecipe capture(IRecipeLayout layout) {
        if (!supported(layout)) {
            return null;
        }
        boolean crafting = VanillaRecipeCategoryUid.CRAFTING.equals(layout.getRecipeCategory().getUid());
        NBTTagCompound data = new NBTTagCompound();
        NBTTagList outputs = new NBTTagList();
        int index = 0;
        for (var slot : new TreeMap<>(layout.getItemStacks().getGuiIngredients()).values()) {
            ItemStack shown = slot.getDisplayedIngredient();
            if (!slot.isInput()) {
                if (shown == null || shown.isEmpty()) {
                    if (present(slot)) {
                        return null;
                    }
                } else {
                    outputs.appendTag(ItemStackHelper.stackToNBT(shown));
                }
                continue;
            }
            List<ItemStack> preferred = new ArrayList<>();
            List<ItemStack> other = new ArrayList<>();
            for (ItemStack stack : slot.getAllIngredients()) {
                if (stack == null || stack.isEmpty() || (shown != null && ItemStack.areItemStacksEqual(stack, shown))) {
                    continue;
                }
                (Platform.isRecipePrioritized(stack) ? preferred : other).add(stack);
            }
            if (shown != null && !shown.isEmpty()) {
                preferred.add(shown);
            }
            preferred.addAll(other);
            if (!crafting && preferred.isEmpty()) {
                continue;
            }
            NBTTagList variants = new NBTTagList();
            for (ItemStack stack : preferred) {
                variants.appendTag(ItemStackHelper.stackToNBT(stack));
            }
            data.setTag("#" + index++, variants);
        }
        data.setTag("outputs", outputs);
        return new PatternRecipe(crafting, data.copy(), index, outputs.tagCount());
    }

}
