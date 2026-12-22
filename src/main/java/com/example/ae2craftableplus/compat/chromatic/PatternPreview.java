/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.compat.chromatic;

import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.storage.data.IAEItemStack;
import appeng.fluids.items.FluidDummyItem;
import com.example.ae2craftableplus.CraftablePlus;
import org.apache.logging.log4j.LogManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

public final class PatternPreview {

    private static final String PREFIX = "ae2craftableplus.tooltip.pattern.";

    private final Constructor<?> lines;
    private final Method header;
    private final Method append;
    private final PatternRenderer renderer;

    // Chromatic may ask for the same tooltip every frame. Keep just one decoded recipe.
    private WeakReference<World> world = new WeakReference<>(null);
    private ItemStack last = ItemStack.EMPTY;
    private Object component;
    private String title;
    private boolean warned;

    public PatternPreview(Class<?> linesType) throws ReflectiveOperationException {
        Class<?> type = Class.forName("com.slprime.chromatictooltips.api.ITooltipComponent");
        lines = linesType.getConstructor();
        header = linesType.getMethod("header", String.class);
        append = linesType.getMethod("line", type);
        renderer = new PatternRenderer(type);
    }

    private static Icon[] icons(IAEItemStack[] stacks, int limit) {
        if (stacks == null || stacks.length > limit) {
            return null;
        }
        Icon[] icons = new Icon[stacks.length];
        for (int i = 0; i < stacks.length; i++) {
            IAEItemStack entry = stacks[i];
            if (entry == null || entry.getStackSize() <= 0) {
                continue;
            }
            ItemStack item = entry.getDefinition().copy();
            if (item.isEmpty()) {
                return null;
            }
            item.setCount(1);
            FluidStack fluid = item.getItem() instanceof FluidDummyItem dummy ? dummy.getFluidStack(item) : null;
            icons[i] = new Icon(item, entry.getStackSize(), fluid);
        }
        return icons;
    }

    public Object build(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof ICraftingPatternItem pattern)) {
            return null;
        }
        World current = Minecraft.getMinecraft().world;
        if (current == null) {
            return null;
        }
        try {
            if (world.get() != current ||
                !ItemStack.areItemsEqual(last, stack) ||
                !ItemStack.areItemStackTagsEqual(last, stack)) {
                component = null;
                world = new WeakReference<>(current);
                last = stack.copy();
                var details = pattern.getPatternForItem(last.copy(), current);
                if (details == null) {
                    return null;
                }
                boolean crafting = details.isCraftable();
                var layout = PatternLayout.create(crafting, icons(details.getInputs(), crafting ? 9 : 16),
                    icons(details.getOutputs(), 6)
                );
                if (layout == null) {
                    return null;
                }
                title = PREFIX + (crafting ? "crafting" : "processing");
                component = renderer.component(layout);
            }
            if (component == null) {
                return null;
            }
            Object result = lines.newInstance();
            header.invoke(result, TextFormatting.AQUA + I18n.format(title));
            append.invoke(result, component);
            return result;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            if (!warned) {
                warned = true;
                LogManager.getLogger(CraftablePlus.MODID).warn("Cannot preview this AE2 pattern", error);
            }
            return null;
        }
    }

    record Icon(ItemStack item, long count, FluidStack fluid) { }

}
