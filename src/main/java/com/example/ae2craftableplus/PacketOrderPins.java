/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import io.netty.buffer.ByteBuf;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Отправляем только готовые заказы, без списка выполняющихся заданий. */
public final class PacketOrderPins implements IMessage {

    private NBTTagCompound payload = new NBTTagCompound();

    public PacketOrderPins() { }

    PacketOrderPins(int window, NBTTagList recent) {
        payload.setInteger("window", window);
        payload.setTag("recent", recent.copy());
    }

    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeTag(buf, payload);
    }

    public void fromBytes(ByteBuf buf) {
        payload = ByteBufUtils.readTag(buf);
    }

    public static final class Handler implements IMessageHandler<PacketOrderPins, IMessage> {

        public IMessage onMessage(PacketOrderPins msg, MessageContext ctx) {
            if (msg.payload != null) {
                FMLCommonHandler.instance()
                    .getWorldThread(ctx.netHandler)
                    .addScheduledTask(() -> TerminalGrid.setPins(msg.payload.getInteger("window"),
                        msg.payload.getTagList("recent", 10)
                    ));
            }
            return null;
        }

    }

}
