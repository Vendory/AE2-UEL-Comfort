/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.recipes;

import com.example.ae2craftableplus.tree.IngredientKeys;
import org.junit.jupiter.api.Test;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import static org.assertj.core.api.Assertions.assertThat;

class RecipeTest {

    @Test
    void metadataAndFluidKeysDoNotRelyOnNbtHashCodes() {
        IngredientKeys keys = new IngredientKeys();
        var a = new NBTTagCompound();
        var b = new NBTTagCompound();
        a.setString("type", "Aa");
        b.setString("type", "BB");
        assertThat(b.hashCode()).isEqualTo(a.hashCode());
        String original = keys.variant("fluid:steam", a);
        assertThat(keys.variant("fluid:steam", b)).isNotEqualTo(original);
        assertThat(keys.variant("fluid:steam", a.copy())).isEqualTo(original);
        a.setString("type", "BB");
        assertThat(keys.variant("fluid:steam", a)).isEqualTo(keys.variant("fluid:steam", b));
    }

    @Test
    void energyFallbackPreservesOtherTags() {
        var charged = new NBTTagCompound();
        charged.setDouble("internalCurrentPower", 12);
        assertThat(RecipeTags.chargeOnly(charged, null)).isTrue();
        charged.setString("mode", "a");
        var empty = new NBTTagCompound();
        assertThat(RecipeTags.chargeOnly(charged, empty)).isFalse();
        empty.setString("mode", "a");
        assertThat(RecipeTags.chargeOnly(charged, empty)).isTrue();
        empty.setDouble("internalCurrentPower", 8);
        assertThat(RecipeTags.chargeOnly(charged, empty)).isFalse();
        assertThat(charged.getDouble("internalCurrentPower")).isEqualTo(12);
    }

    @Test
    void promotionRetainsAmountsAndDoesNotMutateSource() {
        var variants = new NBTTagList();
        for (int n : new int[] { 10, 500, 300 }) {
            var tag = new NBTTagCompound();
            tag.setInteger("stackSize", n);
            variants.appendTag(tag);
        }
        var result = RecipeTags.prefer(variants, 1, variants.getCompoundTagAt(1));
        assertThat(result.tagCount()).isEqualTo(3);
        assertThat(result.getCompoundTagAt(0).getInteger("stackSize")).isEqualTo(500);
        assertThat(result.getCompoundTagAt(1).getInteger("stackSize")).isEqualTo(10);
        assertThat(result.getCompoundTagAt(2).getInteger("stackSize")).isEqualTo(300);
        result.getCompoundTagAt(0).setInteger("stackSize", 1);
        assertThat(variants.getCompoundTagAt(1).getInteger("stackSize")).isEqualTo(500);
        assertThat(RecipeTags.prefer(variants, -1, new NBTTagCompound()).tagCount()).isEqualTo(4);
    }

    @Test
    void rejectsIncompleteOrOversizeTemplates() {
        assertThat(PatternRecipe.fits(true, 9, 2, 1, false)).isTrue();
        assertThat(PatternRecipe.fits(false, 9, 9, 3, false)).isTrue();
        assertThat(PatternRecipe.fits(true, 9, 0, 1, false)).isFalse();
        assertThat(PatternRecipe.fits(true, 9, 1, 2, false)).isFalse();
        assertThat(PatternRecipe.fits(false, 10, 10, 1, false)).isFalse();
        assertThat(PatternRecipe.fits(false, 2, 2, 4, false)).isFalse();
        assertThat(PatternRecipe.fits(false, 1, 1, 0, false)).isFalse();
        assertThat(PatternRecipe.fits(false, 1, 1, 1, true)).isFalse();
    }

}
