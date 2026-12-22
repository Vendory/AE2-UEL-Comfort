/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import io.netty.buffer.ByteBuf;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Номера показанных пинов или один номер для выдачи. Клиент не передаёт тип и количество предметов. */
public final class PacketPinAction implements IMessage {

    static final int SEEN = 0;
    static final int STACK = 1;
    static final int HALF = 2;
    static final int INVENTORY = 3;
    static final int SINGLE = 4;

    private int window;
    private int action;
    private long[] ids;

    public PacketPinAction() { }

    PacketPinAction(int window, int action, long... ids) {
        this.window = window;
        this.action = action;
        this.ids = ids;
    }

    public void toBytes(ByteBuf buf) {
        buf.writeInt(window).writeByte(action).writeByte(ids.length);
        for (long id : ids) {
            buf.writeLong(id);
        }
    }

    public void fromBytes(ByteBuf buf) {
        window = buf.readInt();
        action = buf.readUnsignedByte();
        int size = buf.readUnsignedByte();
        if (size < 1 ||
            size > TerminalOrders.LIMIT ||
            action > SINGLE ||
            (action != SEEN && size != 1) ||
            buf.readableBytes() != size * 8) {
            return;
        }
        ids = new long[size];
        for (int i = 0; i < size; i++) {
            ids[i] = buf.readLong();
        }
    }

    public static final class Handler implements IMessageHandler<PacketPinAction, IMessage> {

        public IMessage onMessage(PacketPinAction msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            if (msg.ids != null) {
                player.getServerWorld()
                    .addScheduledTask(() -> TerminalOrders.handle(player, msg.window, msg.ids, msg.action));
            }
            return null;
        }

    }

}
