/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.container.implementations.ContainerWirelessPatternTerminal;
import appeng.container.slot.SlotRestrictedInput;
import appeng.helpers.WirelessTerminalGuiObject;
import appeng.util.Platform;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Небольшой запас не даёт слоту мигать при кодировании и оставляет место для ручной вставки. */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID)
public final class BlankPatternRestock {

    private static final int LOW = 3;
    private static final int TARGET = 8;
    private static final Set<UUID> ENABLED = new HashSet<>();

    private BlankPatternRestock() { }

    static void setEnabled(EntityPlayerMP player, boolean enabled) {
        if (enabled) {
            ENABLED.add(player.getUniqueID());
        } else {
            ENABLED.remove(player.getUniqueID());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ENABLED.remove(event.player.getUniqueID());
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END ||
            !(event.player instanceof EntityPlayerMP player) ||
            !(player.openContainer instanceof ContainerWirelessPatternTerminal terminal) ||
            player.ticksExisted % 5 != 0 ||
            !ENABLED.contains(player.getUniqueID()) ||
            !player.isEntityAlive() ||
            player.isSpectator() ||
            !player.inventory.getItemStack().isEmpty() ||
            !terminal.isValidContainer() ||
            !(terminal.getTarget() instanceof WirelessTerminalGuiObject host) ||
            !(host.getItemStack().getItem() instanceof UniversalTerminalItem)) {
            return;
        }
        // Ищем слот по назначению в AE2, независимо от порядка слотов и установленных улучшений.
        for (Slot slot : terminal.inventorySlots) {
            if (slot instanceof SlotRestrictedInput input &&
                input.getPlaceableItemType() == SlotRestrictedInput.PlacableItemType.BLANK_PATTERN) {
                if (input.getStack().getCount() <= LOW && host.rangeCheck()) {
                    fill(player, terminal, host, input);
                }
                return;
            }
        }
    }

    private static void fill(EntityPlayerMP player, ContainerWirelessPatternTerminal terminal,
        WirelessTerminalGuiObject host, SlotRestrictedInput input
    ) {
        int need = TARGET - input.getStack().getCount();
        ItemStack blank = AEApi.instance()
            .definitions()
            .materials()
            .blankPattern()
            .maybeStack(need)
            .orElse(ItemStack.EMPTY);
        if (blank.isEmpty() || !input.isItemValid(blank)) {
            return;
        }
        var target = input.getItemHandler();
        int index = input.getSlotIndex();
        if (!target.insertItem(index, blank, true).isEmpty()) {
            return;
        }
        IItemStorageChannel channel = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class);
        var network = host.getInventory(channel);
        IAEItemStack request = channel.createStack(blank);
        if (request == null || network == null) {
            return;
        }
        var source = terminal.getActionSource();
        IAEItemStack taken = Platform.poweredExtraction(host, network, request, source);
        if (taken == null || taken.getStackSize() <= 0) {
            return;
        }
        // Вставка через обработчик AE2 сохраняет заготовку в данных терминала.
        ItemStack rest = taken.createItemStack();
        if (player.openContainer == terminal && terminal.isValidContainer()) {
            rest = target.insertItem(index, rest, false);
        }
        if (rest.isEmpty()) {
            return;
        }
        // При частичной вставке возвращаем только то, что не вошло.
        IAEItemStack left = network.injectItems(taken.copy().setStackSize(rest.getCount()), Actionable.MODULATE, source
        );
        if (left != null && left.getStackSize() > 0) {
            player.entityDropItem(left.createItemStack(), 0.0F);
        }
    }

}
