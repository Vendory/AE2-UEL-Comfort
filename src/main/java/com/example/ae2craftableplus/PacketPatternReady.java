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

/** Enqueued after the server's open-window packet. Ordinary tab switches never acknowledge a transfer. */
public final class PacketPatternReady implements IMessage {

    private long request;
    private int window;

    public PacketPatternReady() { }

    PacketPatternReady(long request, int window) {
        this.request = request;
        this.window = window;
    }

    public void fromBytes(ByteBuf buf) {
        request = buf.readLong();
        window = buf.readInt();
    }

    public void toBytes(ByteBuf buf) {
        buf.writeLong(request).writeInt(window);
    }

    public static final class Handler implements IMessageHandler<PacketPatternReady, IMessage> {

        public IMessage onMessage(PacketPatternReady msg, MessageContext ctx) {
            FMLCommonHandler.instance()
                .getWorldThread(ctx.netHandler)
                .addScheduledTask(() -> PatternTransfer.ready(msg.request, msg.window));
            return null;
        }

    }

}
