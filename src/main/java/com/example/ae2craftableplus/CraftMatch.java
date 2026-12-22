/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.implementations.items.IAEItemPowerStorage;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.client.me.ItemRepo;
import appeng.container.implementations.ContainerPatternEncoder;
import appeng.helpers.ItemStackHelper;
import com.example.ae2craftableplus.recipes.RecipeTags;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Prefer a craftable recipe alternative while retaining the complete original input list. */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = CraftablePlus.MODID)
public final class CraftMatch {

    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);

    private static final boolean ENABLED = !"0".equals(System.getProperty("ae2craftableplus.craftmatch"));

    private static WeakReference<GuiContainer> terminal = new WeakReference<>(null);
    private static Field repoField;
    private static boolean reflectFailed;

    private CraftMatch() { }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGuiOpen(GuiOpenEvent event) {
        GuiScreen gui = event.getGui();
        if (gui == null || gui instanceof GuiContainer) {
            terminal = new WeakReference<>(gui instanceof GuiContainer c &&
                    c.inventorySlots instanceof ContainerPatternEncoder
                    ? c
                    : null
            );
        }
    }

    public static NBTTagCompound remap(NBTTagCompound recipe) {
        if (!ENABLED || recipe == null) {
            return recipe;
        }
        try {
            GuiContainer gui = terminal.get();
            Minecraft mc = Minecraft.getMinecraft();
            if (gui == null || mc.player == null || gui.inventorySlots != mc.player.openContainer) {
                return recipe;
            }
            Map<Item, List<ItemStack>> craftable = new HashMap<>();
            if (!indexNetwork(gui, craftable)) {
                return recipe;
            }
            NBTTagCompound result = recipe;
            for (String key : recipe.getKeySet()) {
                if (!key.startsWith("#") || recipe.getTagId(key) != 9) {
                    continue;
                }
                NBTTagList replaced = remapSlot(recipe.getTagList(key, 10), craftable);
                if (replaced != null) {
                    if (result == recipe) {
                        result = recipe.copy();
                    }
                    result.setTag(key, replaced);
                }
            }
            return result;
        } catch (RuntimeException e) {
            LOG.warn("CraftMatch: substitution skipped because of an error", e);
            return recipe;
        }
    }

    private static NBTTagList remapSlot(NBTTagList variants, Map<Item, List<ItemStack>> craftable) {
        ItemStack first = ItemStack.EMPTY;
        for (int i = 0; i < variants.tagCount(); i++) {
            ItemStack stack = ItemStackHelper.stackFromNBT(variants.getCompoundTagAt(i));
            if (stack.isEmpty()) {
                continue;
            }
            if (first.isEmpty()) {
                first = stack;
            }
            for (ItemStack candidate : craftable.getOrDefault(stack.getItem(), List.of())) {
                if (sameItemMetaNbt(candidate, stack)) {
                    return i == 0 ? null : RecipeTags.prefer(variants, i, variants.getCompoundTagAt(i));
                }
            }
        }
        if (first.isEmpty() || !first.hasTagCompound()) {
            return null;
        }

        if (!(first.getItem() instanceof IAEItemPowerStorage) && !first.hasCapability(CapabilityEnergy.ENERGY, null)) {
            return null;
        }
        ItemStack match = null;
        for (ItemStack candidate : craftable.getOrDefault(first.getItem(), List.of())) {
            if (candidate.getItemDamage() != first.getItemDamage() ||
                candidate.getMetadata() != first.getMetadata() ||
                !candidate.areCapsCompatible(first) ||
                !RecipeTags.chargeOnly(first.getTagCompound(), candidate.getTagCompound())) {
                continue;
            }
            if (match != null) {
                return null;
            }
            match = candidate;
        }
        if (match == null) {
            return null;
        }
        ItemStack replacement = match.copy();
        replacement.setCount(first.getCount());
        return RecipeTags.prefer(variants, -1, ItemStackHelper.stackToNBT(replacement));
    }

    private static boolean indexNetwork(GuiContainer gui, Map<Item, List<ItemStack>> craftable) {
        IItemList<IAEItemStack> list = networkList(gui);
        if (list == null) {
            return false;
        }
        for (IAEItemStack entry : list) {
            if (entry == null) {
                continue;
            }
            if (entry.isCraftable()) {
                put(craftable, entry.getDefinition());
            }
        }
        return true;
    }

    private static void put(Map<Item, List<ItemStack>> map, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        List<ItemStack> bucket = map.get(stack.getItem());
        if (bucket == null) {
            bucket = new ArrayList<ItemStack>();
            map.put(stack.getItem(), bucket);
        }
        bucket.add(stack);
    }

    private static IItemList<IAEItemStack> networkList(GuiContainer gui) {
        if (reflectFailed) {
            return null;
        }
        try {
            if (repoField == null || !repoField.getDeclaringClass().isInstance(gui)) {
                repoField = findFieldByType(gui.getClass(), ItemRepo.class);
                if (repoField == null) {
                    throw new NoSuchFieldException("ItemRepo в " + gui.getClass().getName());
                }
            }
            Object repo = repoField.get(gui);
            return repo == null ? null : ((ItemRepo) repo).getList();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            reflectFailed = true;
            LOG.warn("CraftMatch: could not read the network item list, substitution disabled", t);
            return null;
        }
    }

    private static Field findFieldByType(Class<?> start, Class<?> type) {
        for (Class<?> c = start; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (type.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    return f;
                }
            }
        }
        return null;
    }

    /** Тот же предмет, та же meta, тот же NBT. */
    private static boolean sameItemMetaNbt(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() &&
            a.getItemDamage() == b.getItemDamage() &&
            a.getMetadata() == b.getMetadata() &&
            ItemStack.areItemStackTagsEqual(a, b);
    }

}
