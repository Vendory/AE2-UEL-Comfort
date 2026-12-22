/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import io.netty.buffer.ByteBuf;

import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Снимок CPU сети: общие для сервера и клиента данные и их запись в пакет. Только простые значения. */
final class CpuData {

    private CpuData() { }

    /** Один CPU в снимке. */
    static final class Entry {

        final int number;
        final String name;
        final boolean busy;
        final long storage;
        final int coprocessors;
        final ItemStack icon;
        final long amount;
        final long total;
        final long remaining;
        /** Номер в списке «можно выбрать» окна плана (его selectedCpu), -1: выбрать нельзя. */
        final int selectIndex;

        Entry(int number, String name, boolean busy, long storage, int coprocessors, ItemStack icon, long amount,
            long total, long remaining, int selectIndex
        ) {
            this.number = number;
            this.name = name;
            this.busy = busy;
            this.storage = storage;
            this.coprocessors = coprocessors;
            this.icon = icon;
            this.amount = amount;
            this.total = total;
            this.remaining = remaining;
            this.selectIndex = selectIndex;
        }

    }

    static final class Snap {

        final int windowId;
        /** Когда снимок получен или собран, мс. На провод не пишется. */
        final long time;
        /** Сколько CPU сервер держит в списке выбора окна плана. */
        final int selectable;
        final List<Entry> entries;

        Snap(int windowId, long time, int selectable, List<Entry> entries) {
            this.windowId = windowId;
            this.time = time;
            this.selectable = selectable;
            this.entries = entries;
        }

        static Snap read(ByteBuf in) throws IOException {
            PacketBuffer buf = new PacketBuffer(in);
            int windowId = buf.readVarInt();
            int selectable = buf.readVarInt();
            int n = buf.readVarInt();
            if (n < 0 || n > 4096) {
                throw new IOException("CPU count out of range: " + n);
            }
            List<Entry> list = new ArrayList<Entry>(n);
            for (int i = 0; i < n; i++) {
                int number = buf.readVarInt();
                String name = buf.readString(256);
                boolean busy = buf.readBoolean();
                long storage = buf.readLong();
                int coprocessors = buf.readVarInt();
                ItemStack icon = buf.readItemStack();
                long amount = buf.readLong();
                long total = buf.readLong();
                long remaining = buf.readLong();
                int selectIndex = buf.readVarInt() - 1;
                list.add(new Entry(number, name, busy, storage, coprocessors, icon, amount, total, remaining,
                    selectIndex
                ));
            }
            return new Snap(windowId, System.currentTimeMillis(), selectable, Collections.unmodifiableList(list));
        }

        void write(ByteBuf out) {
            PacketBuffer buf = new PacketBuffer(out);
            buf.writeVarInt(windowId);
            buf.writeVarInt(selectable);
            buf.writeVarInt(entries.size());
            for (Entry e : entries) {
                buf.writeVarInt(e.number);
                buf.writeString(e.name);
                buf.writeBoolean(e.busy);
                buf.writeLong(e.storage);
                buf.writeVarInt(e.coprocessors);
                buf.writeItemStack(e.icon);
                buf.writeLong(e.amount);
                buf.writeLong(e.total);
                buf.writeLong(e.remaining);
                buf.writeVarInt(e.selectIndex + 1); // -1 -> 0, чтобы VarInt не раздувался
            }
        }

    }

}
