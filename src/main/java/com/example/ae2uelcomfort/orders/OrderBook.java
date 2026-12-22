/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.orders;

import com.example.ae2uelcomfort.compat.LegacyData;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

import java.util.UUID;

/** Один журнал на сохранение, включая игроков вне сети и другие измерения. */
public final class OrderBook extends WorldSavedData {

    public static final int LIMIT = 18;
    private static final String NAME = "ae2uelcomfort_orders";

    private NBTTagCompound pending = new NBTTagCompound();
    private NBTTagCompound ready = new NBTTagCompound();
    private long sequence;

    public OrderBook(String name) {
        super(name);
    }

    public static OrderBook get(MinecraftServer server) {
        MapStorage storage = server.getWorld(0).getPerWorldStorage();
        OrderBook book = (OrderBook) storage.getOrLoadData(OrderBook.class, NAME);
        if (book == null) {
            book = new OrderBook(NAME);
            OrderBook old = (OrderBook) storage.getOrLoadData(OrderBook.class, LegacyData.OLD_ID + "_orders");
            if (old != null) {
                book.readFromNBT(old.writeToNBT(new NBTTagCompound()).copy());
                book.markDirty();
            }
            storage.setData(NAME, book);
        }
        return book;
    }

    private static String key(UUID owner, String network) {
        return owner + "/" + network;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        pending = tag.getCompoundTag("pending");
        ready = tag.getCompoundTag("ready");
        sequence = tag.getLong("sequence");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setTag("pending", pending);
        tag.setTag("ready", ready);
        tag.setLong("sequence", sequence);
        return tag;
    }

    public void submit(String id, UUID owner, String network, NBTTagCompound item, long amount) {
        if (network == null || network.isEmpty() || amount <= 0 || pending.hasKey(id)) {
            return;
        }
        NBTTagCompound job = new NBTTagCompound();
        job.setUniqueId("owner", owner);
        job.setString("network", network);
        job.setTag("item", item.copy());
        job.setLong("amount", amount);
        pending.setTag(id, job);
        markDirty();
    }

    /**
     * Сначала забираем задание из очереди. Повторный callback ничего не создаёт.
     *
     * @param id идентификатор задания крафта
     * @param completed признак успешного завершения задания
     */
    public UUID finish(String id, boolean completed) {
        if (!pending.hasKey(id, 10)) {
            return null;
        }
        NBTTagCompound job = pending.getCompoundTag(id);
        pending.removeTag(id);
        markDirty();
        if (!completed) {
            return null;
        }
        UUID owner = job.getUniqueId("owner");
        String key = key(owner, job.getString("network"));
        NBTTagList list = ready.getTagList(key, 10);
        while (list.tagCount() >= LIMIT) {
            list.removeTag(0);
        }
        NBTTagCompound pin = new NBTTagCompound();
        pin.setTag("item", job.getCompoundTag("item"));
        pin.setLong("amount", job.getLong("amount"));
        pin.setLong("pinId", ++sequence);
        list.appendTag(pin);
        ready.setTag(key, list);
        return owner;
    }

    public NBTTagList recent(UUID owner, String network) {
        return ready.getTagList(key(owner, network), 10);
    }

    public void opened(UUID owner, String network) {
        NBTTagList list = recent(owner, network);
        for (int i = list.tagCount() - 1; i >= 0; i--) {
            if (list.getCompoundTagAt(i).getBoolean("seen")) {
                list.removeTag(i);
                markDirty();
            }
        }
        if (list.isEmpty()) {
            ready.removeTag(key(owner, network));
        }
    }

}
