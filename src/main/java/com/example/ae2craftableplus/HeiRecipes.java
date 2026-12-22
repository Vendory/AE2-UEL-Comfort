/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IRecipeRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeWrapper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Рецепты из HEI для дерева закладок: плагин берёт {@link IRecipeRegistry}, {@link #lookup} ищет рецепты
 * предмета по выходу. Категории information/description/fuel пропускаются.
 *
 * <p>Нужен конкретный {@link IIngredients}: его даёт внутренний класс HEI {@code mezz.jei.ingredients.Ingredients}.
 * Создаётся рефлексией, чтобы не зависеть от того, есть ли внутренние классы на classpath сборки.
 *
 * <p>Слот рецепта с несколькими вариантами (словарь руд): берётся вариант, который сеть крафтит, иначе тот,
 * что есть в ME, иначе первый. Выход проверяется с учётом NBT.
 */
@JEIPlugin
public class HeiRecipes implements IModPlugin {

    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);

    private static final Set<String> SKIP_CATEGORIES = new HashSet<String>(Arrays.asList("jei.information",
        "jei.description", "minecraft.fuel"
    ));

    private static volatile IRecipeRegistry registry;
    private static Constructor<?> ingredientsCtor;

    @SuppressWarnings({ "unchecked", "rawtypes" })
    static Supplier<CraftTree.Lookup> lookup(ItemStack target, String targetKey, CraftTreeHook.Run world) {
        IRecipeRegistry reg = registry;
        if (reg == null) {
            return () -> CraftTree.Lookup.failed("HEI ещё не готов");
        }
        ItemStack focusStack = target.copy();
        focusStack.setCount(1);
        IFocus focus = reg.createFocus(IFocus.Mode.OUTPUT, focusStack);
        List<IRecipeCategory> categories = reg.getRecipeCategories(focus);
        return new Supplier<>() {

            final CraftTree.Lookup out = new CraftTree.Lookup();
            final Iterator<IRecipeCategory> remaining = categories.iterator();

            Iterator<IRecipeWrapper> wrappers = java.util.Collections.emptyIterator();
            String label;

            @Override
            public CraftTree.Lookup get() {
                if (wrappers.hasNext()) {
                    out.card(recipeOf(wrappers.next(), label, targetKey, world));
                    return null;
                }
                if (!remaining.hasNext()) {
                    return out;
                }
                IRecipeCategory category = remaining.next();
                String uid = category.getUid();
                if (uid != null && !SKIP_CATEGORIES.contains(uid)) {
                    String title = category.getTitle();
                    label = title == null || title.isEmpty() ? uid : title;
                    wrappers = reg.getRecipeWrappers(category, focus).iterator();
                }
                return null;
            }

        };
    }

    private static CraftTree.Recipe recipeOf(IRecipeWrapper wrapper, String label, String targetKey,
        CraftTreeHook.Run world
    ) {
        try {
            IIngredients ingredients = newIngredients();
            wrapper.getIngredients(ingredients);
            CraftTree.Recipe recipe = new CraftTree.Recipe(label);
            for (List<ItemStack> slot : ingredients.getInputs(VanillaTypes.ITEM)) {
                ItemStack pick = pickVariant(slot, world);
                if (pick == null) {
                    continue;
                }
                String key = world.keys.item(pick);
                if (key == null) {
                    continue;
                }
                world.protos.computeIfAbsent(key, k -> pick.copy());
                recipe.in(key, pick.getCount());
            }
            for (List<FluidStack> slot : ingredients.getInputs(VanillaTypes.FLUID)) {
                FluidStack fluid = firstFluid(slot);
                if (fluid == null) {
                    continue;
                }
                String key = world.keys.fluid(fluid);
                world.protos.computeIfAbsent(key, k -> fluid.copy());
                recipe.in(key, fluid.amount);
            }
            for (List<ItemStack> slot : ingredients.getOutputs(VanillaTypes.ITEM)) {
                ItemStack stack = firstStack(slot);
                for (ItemStack alternative : slot) {
                    if (targetKey.equals(world.keys.item(alternative))) {
                        stack = alternative;
                        break;
                    }
                }
                if (stack != null) {
                    recipe.out(world.keys.item(stack), stack.getCount());
                }
            }
            for (List<FluidStack> slot : ingredients.getOutputs(VanillaTypes.FLUID)) {
                FluidStack fluid = firstFluid(slot);
                if (fluid != null) {
                    recipe.out(world.keys.fluid(fluid), fluid.amount);
                }
            }
            return recipe;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            LOG.debug("CraftTree: cannot read recipe {}", label, t);
            return CraftTree.Recipe.unreadable(label);
        }
    }

    private static IIngredients newIngredients() throws ReflectiveOperationException {
        if (ingredientsCtor == null) {
            ingredientsCtor = Class.forName("mezz.jei.ingredients.Ingredients").getConstructor();
        }
        return (IIngredients) ingredientsCtor.newInstance();
    }

    private static ItemStack pickVariant(List<ItemStack> slot, CraftTreeHook.Run world) {
        ItemStack best = null;
        int bestScore = -1;
        for (ItemStack stack : slot) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            String key = world.keys.item(stack);
            if (key == null) {
                continue;
            }
            int score = world.craftable(key) ? 2 : world.available(key) > 0 ? 1 : 0;
            if (score > bestScore) {
                best = stack;
                bestScore = score;
            }
        }
        return best;
    }

    private static ItemStack firstStack(List<ItemStack> slot) {
        for (ItemStack stack : slot) {
            if (stack != null && !stack.isEmpty()) {
                return stack;
            }
        }
        return null;
    }

    private static FluidStack firstFluid(List<FluidStack> slot) {
        for (FluidStack fluid : slot) {
            if (fluid != null && fluid.getFluid() != null && fluid.amount > 0) {
                return fluid;
            }
        }
        return null;
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        registry = jeiRuntime.getRecipeRegistry();
    }

}
