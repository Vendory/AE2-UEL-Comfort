/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.AEApi;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import com.example.ae2craftableplus.hotbar.RefillEstimate;
import com.example.ae2craftableplus.terminal.CounterConnection;
import com.example.ae2craftableplus.terminal.TerminalSelector;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Сервер: при расходе и раз в секунду пересчитывает остаток МЭ с учётом ожидающего пополнения и шлёт клиенту
 * ТОЛЬКО изменившиеся числа ({@link PacketHotbarCounts}). Работает только для игроков, у которых включён показ.
 * Индексы: 0..8 = хотбар, 9 = вторая рука. Число -1 = «ничего не показывать» (нет сети, нет терминала, предмет не подходит).
 * Энергия терминала на показ не тратится: это только чтение списка предметов сети.
 */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID)
public final class HotbarCounts {

    static final int SLOTS = 10;
    private static final int PERIOD_TICKS = 20;

    private static final Set<UUID> SHOW = new HashSet<UUID>();
    private static final Set<UUID> DIRTY = new HashSet<>();

    private static final Map<UUID, State> LAST = new HashMap<>();

    private static boolean warnedUpdate;

    private HotbarCounts() { }

    static void requestUpdate(UUID id) {
        if (SHOW.contains(id)) {
            DIRTY.add(id);
        }
    }

    static void setShow(EntityPlayerMP player, boolean on) {
        UUID id = player.getUniqueID();
        LAST.remove(id); // после переключения отправим всё заново
        if (on) {
            SHOW.add(id);
            DIRTY.add(id);
        } else {
            SHOW.remove(id);
            DIRTY.remove(id);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        SHOW.remove(e.player.getUniqueID());
        DIRTY.remove(e.player.getUniqueID());
        LAST.remove(e.player.getUniqueID());
    }

    private static ItemStack slotStack(EntityPlayerMP p, int i) {
        return p.inventory.getStackInSlot(i < 9 ? i : 40);
    }

    static void tick(MinecraftServer server) {
        if (server == null || SHOW.isEmpty()) {
            return;
        }
        if (server.getTickCounter() % PERIOD_TICKS == 0) {
            DIRTY.addAll(SHOW);
        }
        if (DIRTY.isEmpty()) {
            return;
        }
        for (UUID id : new ArrayList<UUID>(DIRTY)) {
            DIRTY.remove(id);
            EntityPlayerMP p = server.getPlayerList().getPlayerByUUID(id);
            if (p == null || p.isDead) {
                continue;
            }
            try {
                update(p, LAST.computeIfAbsent(id, ignored -> new State()));
            } catch (RuntimeException | LinkageError t) {
                LAST.remove(id);
                if (!warnedUpdate) {
                    warnedUpdate = true;
                    org.apache
                        .logging
                        .log4j
                        .LogManager
                        .getLogger(CraftablePlus.MODID)
                        .warn("Hotbar counts unavailable, retrying on next update", t);
                }
            }
        }
    }

    private static void update(EntityPlayerMP player, State last) {
        IItemList<IAEItemStack> list = null;
        IItemStorageChannel channel = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class);
        boolean checked = false;
        List<int[]> changes = new ArrayList<>();
        List<Long> counts = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) {
            ItemStack stack = slotStack(player, i);
            long count = -1;
            if (Restock.restockable(stack)) {
                if (!checked) {
                    var terminal = TerminalSelector.forCounter(player, last.connection);
                    if (terminal != null) {
                        list = terminal.host().getStorageList();
                    }
                    checked = true;
                }
                if (list != null) {
                    var query = channel.createStack(stack);
                    var found = query == null ? null : list.findPrecise(query);
                    count = found == null
                        ? 0
                        : RefillEstimate.remaining(found.getStackSize(), Restock.pendingUse(player, stack));
                }
            }
            int id = count < 0 ? 0 : Item.getIdFromItem(stack.getItem());
            int meta = count < 0 ? 0 : stack.getMetadata();
            if (last.counts[i] == count && last.ids[i] == id && last.meta[i] == meta) {
                continue;
            }
            changes.add(new int[] { i, id, meta });
            counts.add(count);
        }
        if (!checked) {
            last.connection.clear();
        }
        if (changes.isEmpty() || CpuSync.net == null) {
            return;
        }
        CpuSync.net.sendTo(new PacketHotbarCounts(changes, counts), player);
        for (int i = 0; i < changes.size(); i++) {
            int[] change = changes.get(i);
            last.ids[change[0]] = change[1];
            last.meta[change[0]] = change[2];
            last.counts[change[0]] = counts.get(i);
        }
    }

    private static final class State {

        final CounterConnection connection = new CounterConnection();
        final long[] counts = new long[SLOTS];
        final int[] ids = new int[SLOTS];
        final int[] meta = new int[SLOTS];

        State() {
            java.util.Arrays.fill(counts, -1L);
        }

    }

}
