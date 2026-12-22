/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.client.gui.implementations.GuiCraftConfirm;
import com.example.ae2craftableplus.tree.IngredientKeys;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.ItemStack;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

final class CraftPlan {

    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);

    final IngredientKeys keys;
    final LinkedHashMap<String, Long> roots = new LinkedHashMap<String, Long>();
    final Map<String, Long> extract = new HashMap<String, Long>();
    final Set<String> crafts = new HashSet<String>();
    final Map<String, ItemStack> stacks = new HashMap<String, ItemStack>();

    CraftPlan(IngredientKeys keys) {
        this.keys = keys;
    }

    @SuppressWarnings("unchecked")
    private static IItemList<IAEItemStack> list(GuiContainer gui, String name) {
        try {
            Field f = GuiCraftConfirm.class.getDeclaredField(name);
            f.setAccessible(true);
            return (IItemList<IAEItemStack>) f.get(gui);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            LOG.warn("CraftTree: could not read field {} of GuiCraftConfirm", name, t);
            return null;
        }
    }

    static CraftPlan read(GuiContainer gui, IngredientKeys keys) {
        IItemList<IAEItemStack> missing = list(gui, "missing");
        if (missing == null) {
            return null;
        }
        CraftPlan plan = new CraftPlan(keys);
        fill(missing, plan, plan.roots);
        fill(list(gui, "storage"), plan, plan.extract);
        IItemList<IAEItemStack> pending = list(gui, "pending");
        if (pending != null) {
            for (IAEItemStack s : pending) {
                if (s != null && s.getStackSize() > 0) {
                    String key = plan.keys.item(s.getDefinition());
                    if (key != null) {
                        plan.crafts.add(key);
                    }
                }
            }
        }
        return plan;
    }

    /** Записи списка с размером > 0 (сброшенные окном остаются в списке с нулём). */
    private static void fill(IItemList<IAEItemStack> src, CraftPlan plan, Map<String, Long> into) {
        if (src == null) {
            return;
        }
        for (IAEItemStack s : src) {
            if (s == null || s.getStackSize() <= 0) {
                continue;
            }
            ItemStack stack = s.createItemStack();
            String key = plan.keys.item(stack);
            if (key == null) {
                continue;
            }
            add(into, key, s.getStackSize());
            if (!plan.stacks.containsKey(key)) {
                ItemStack copy = stack.copy();
                copy.setCount(1);
                plan.stacks.put(key, copy);
            }
        }
    }

    private static long get(Map<String, Long> m, String key) {
        Long v = m.get(key);
        return v == null ? 0 : v.longValue();
    }

    static void add(Map<String, Long> m, String key, long n) {
        long sum = get(m, key) + n;
        m.put(key, sum < 0 ? Long.MAX_VALUE : sum);
    }

}
