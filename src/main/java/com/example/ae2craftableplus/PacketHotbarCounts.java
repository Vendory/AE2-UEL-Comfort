/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import io.netty.buffer.ByteBuf;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

import java.util.List;

/**
 * Сервер -> клиент: изменившиеся числа «сколько в МЭ» для хотбара (слоты 0..8) и второй руки (9).
 * Запись: слот, число (-1 = не показывать), номер предмета и мета (чтобы не показать число на другом предмете).
 */
public final class PacketHotbarCounts implements IMessage {

    private int[] slot = new int[0];
    private int[] itemId = new int[0];
    private int[] meta = new int[0];
    private long[] count = new long[0];

    /** Нужен FML для создания пакета на приёмной стороне. */
    public PacketHotbarCounts() { }

    PacketHotbarCounts(List<int[]> ids, List<Long> counts) {
        int n = ids.size();
        slot = new int[n];
        itemId = new int[n];
        meta = new int[n];
        count = new long[n];
        for (int i = 0; i < n; i++) {
            slot[i] = ids.get(i)[0];
            itemId[i] = ids.get(i)[1];
            meta[i] = ids.get(i)[2];
            count[i] = counts.get(i);
        }
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int n = buf.readUnsignedByte();
        slot = new int[n];
        itemId = new int[n];
        meta = new int[n];
        count = new long[n];
        for (int i = 0; i < n; i++) {
            slot[i] = buf.readUnsignedByte();
            count[i] = buf.readLong();
            itemId[i] = buf.readInt();
            meta[i] = buf.readInt();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(slot.length);
        for (int i = 0; i < slot.length; i++) {
            buf.writeByte(slot[i]);
            buf.writeLong(count[i]);
            buf.writeInt(itemId[i]);
            buf.writeInt(meta[i]);
        }
    }

    public static final class Handler implements IMessageHandler<PacketHotbarCounts, IMessage> {

        @Override
        public IMessage onMessage(final PacketHotbarCounts msg, MessageContext ctx) {
            FMLCommonHandler.instance().getWorldThread(ctx.netHandler).addScheduledTask(new Runnable() {

                @Override
                public void run() {
                    // HotbarCountsClient загрузится только на клиенте, когда это выполнится
                    for (int i = 0; i < msg.slot.length; i++) {
                        HotbarCountsClient.set(msg.slot[i], msg.count[i], msg.itemId[i], msg.meta[i]);
                    }
                }

            });
            return null;
        }

    }

}
