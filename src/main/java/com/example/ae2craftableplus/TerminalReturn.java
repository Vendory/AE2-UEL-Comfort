/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.container.AEBaseContainer;
import appeng.container.implementations.ContainerCraftAmount;
import appeng.container.implementations.ContainerCraftConfirm;
import appeng.container.implementations.ContainerCraftingStatus;
import appeng.container.interfaces.IInventorySlotAware;
import appeng.core.sync.GuiBridge;
import appeng.helpers.WirelessTerminalGuiObject;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.Map;
import java.util.WeakHashMap;

/** Запоминаем фактическое окно на сервере, включая слот аксессуара. */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID)
public final class TerminalReturn {

    private static final Map<EntityPlayer, Origin> ORIGINS = new WeakHashMap<>();

    private TerminalReturn() { }

    private static boolean orderWindow(Container c) {
        return c instanceof ContainerCraftAmount ||
            c instanceof ContainerCraftConfirm ||
            c instanceof ContainerCraftingStatus;
    }

    @SubscribeEvent
    public static void onOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntityPlayer() instanceof EntityPlayerMP player)) {
            return;
        }
        Container c = event.getContainer();
        if (orderWindow(c)) {
            return;
        }
        ORIGINS.remove(player);
        int tab = UniversalTerminalItem.tabOfContainer(c);
        if (tab >= 0 && c instanceof IInventorySlotAware aware) {
            int slot = aware.getInventorySlot();
            boolean bauble = aware.isBaubleSlot();
            if (TerminalSlots.stack(player, slot, bauble).getItem() instanceof UniversalTerminalItem) {
                ORIGINS.put(player, new Origin(slot, bauble, tab));
            }
        }
    }

    public static GuiBridge destination(EntityPlayer player, GuiBridge requested) {
        if (!(player.openContainer instanceof AEBaseContainer c) ||
            !orderWindow(c) ||
            !(c.getTarget() instanceof WirelessTerminalGuiObject host) ||
            !(host.getItemStack().getItem() instanceof UniversalTerminalItem)) {
            return requested;
        }
        if (requested != GuiBridge.GUI_WIRELESS_FLUID_TERMINAL &&
            requested != GuiBridge.GUI_WIRELESS_TERM &&
            requested != GuiBridge.GUI_WIRELESS_CRAFTING_TERMINAL &&
            requested != GuiBridge.GUI_WIRELESS_INTERFACE_TERMINAL &&
            requested != GuiBridge.GUI_WIRELESS_PATTERN_TERMINAL) {
            return requested;
        }
        ItemStack stack = TerminalSlots.stack(player, host.getInventorySlot(), host.isBaubleSlot());
        if (!(stack.getItem() instanceof UniversalTerminalItem item)) {
            return requested;
        }
        Origin source = ORIGINS.get(player);
        if (source != null && source.slot == host.getInventorySlot() && source.bauble == host.isBaubleSlot()) {
            return UniversalTerminalItem.guiForTab(source.tab);
        }
        return (GuiBridge) item.getGuiHandler(stack);
    }

    private record Origin(int slot, boolean bauble, int tab) { }

}
