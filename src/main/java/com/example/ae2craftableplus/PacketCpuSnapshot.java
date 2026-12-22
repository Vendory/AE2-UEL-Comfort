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

import java.io.IOException;

/** Сервер -> клиент: список всех CPU сети для таблицы в окне плана крафта, см. {@link CpuSync}. */
public final class PacketCpuSnapshot implements IMessage {

    /** Отправка: уже сериализованный снимок. */
    private byte[] payload;
    /** Приём: разобранный снимок (null, если пакет повреждён). */
    private CpuData.Snap snap;

    /** Нужен FML для создания пакета на приёмной стороне. */
    public PacketCpuSnapshot() { }

    PacketCpuSnapshot(byte[] payload) {
        this.payload = payload;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            snap = CpuData.Snap.read(buf);
        } catch (IOException | RuntimeException e) {
            snap = null;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeBytes(payload);
    }

    public static final class Handler implements IMessageHandler<PacketCpuSnapshot, IMessage> {

        @Override
        public IMessage onMessage(PacketCpuSnapshot msg, MessageContext ctx) {
            final CpuData.Snap s = msg.snap;
            if (s != null) {
                // в клиентском потоке; CpuTable загрузится только на клиенте, когда это выполнится
                FMLCommonHandler.instance().getWorldThread(ctx.netHandler).addScheduledTask(new Runnable() {

                    @Override
                    public void run() {
                        CpuTable.receive(s);
                    }

                });
            }
            return null;
        }

    }

}
