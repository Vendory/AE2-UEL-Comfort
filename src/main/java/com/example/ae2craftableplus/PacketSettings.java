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

/**
 * Клиент -> сервер: настройки игрока (биты флагов). Сейчас бит 0 = «пополнять хотбар из МЭ».
 * Клиент шлёт пакет при переключении и при входе в мир. Сервер хранит значение только в памяти
 * (в файле его хранит клиент), поэтому без пакета пополнение выключено.
 */
public final class PacketSettings implements IMessage {

    static final int FLAG_RESTOCK = 1;
    /** Бит 1 = «показывать на хотбаре, сколько предметов в МЭ». */
    static final int FLAG_SHOW = 2;
    static final int FLAG_BLANK_PATTERNS = 4;

    private int flags;

    /** Нужен FML для создания пакета на приёмной стороне. */
    public PacketSettings() { }

    PacketSettings(int flags) {
        this.flags = flags;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        flags = buf.readByte();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(flags);
    }

    public static final class Handler implements IMessageHandler<PacketSettings, IMessage> {

        @Override
        public IMessage onMessage(final PacketSettings msg, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(new Runnable() {

                @Override
                public void run() {
                    Restock.setEnabled(player, (msg.flags & FLAG_RESTOCK) != 0);
                    HotbarCounts.setShow(player, (msg.flags & FLAG_SHOW) != 0);
                    BlankPatternRestock.setEnabled(player, (msg.flags & FLAG_BLANK_PATTERNS) != 0);
                }

            });
            return null;
        }

    }

}
