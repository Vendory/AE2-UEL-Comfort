/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.terminal;

import appeng.items.tools.powered.ToolWirelessPatternTerminal;
import com.example.ae2craftableplus.UniversalTerminalItem;
import com.google.gson.JsonObject;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.IRecipeFactory;
import net.minecraftforge.common.crafting.JsonContext;

public final class UniversalRecipe extends ShapelessRecipes {

    private UniversalRecipe(IRecipe base) {
        super(base.getGroup(), base.getRecipeOutput(), base.getIngredients());
    }

    private static NBTTagCompound data(ItemStack stack) {
        return stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
    }

    @Override
    public boolean matches(InventoryCrafting grid, World world) {
        return super.matches(grid, world) && !getCraftingResult(grid).isEmpty();
    }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting grid) {
        ItemStack storage = ItemStack.EMPTY;
        ItemStack pattern = ItemStack.EMPTY;
        for (int i = 0; i < grid.getSizeInventory(); i++) {
            ItemStack stack = grid.getStackInSlot(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.getItem() instanceof ToolWirelessPatternTerminal) {
                pattern = stack;
            } else {
                storage = stack;
            }
        }
        if (storage.isEmpty() || pattern.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack output = getRecipeOutput().copy();
        double capacity = ((UniversalTerminalItem) output.getItem()).getAEMaxPower(output);
        NBTTagCompound tag = TerminalData.combine(data(storage), data(pattern), capacity);
        if (tag == null) {
            return ItemStack.EMPTY;
        }
        if (!tag.isEmpty()) {
            output.setTagCompound(tag);
        }
        return output;
    }

    public static final class Factory implements IRecipeFactory {

        @Override
        public IRecipe parse(JsonContext context, JsonObject json) {
            json.addProperty("type", "minecraft:crafting_shapeless");
            return new UniversalRecipe(CraftingHelper.getRecipe(json, context));
        }

    }

}
