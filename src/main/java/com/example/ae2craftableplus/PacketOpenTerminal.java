/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.core.sync.GuiBridge;
import appeng.util.Platform;
import com.example.ae2craftableplus.terminal.TerminalSelector;
import io.netty.buffer.ByteBuf;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * Клиент -> сервер: открыть универсальный терминал по клавише. Ищет предмет сначала в инвентаре, потом в слотах
 * Baubles. Проверки (привязка, сеть, энергия) те же, что у AE2 в PacketTerminalUse.
 */
public final class PacketOpenTerminal implements IMessage {

    /** Нужен FML для создания пакета на приёмной стороне. */
    public PacketOpenTerminal() { }

    static void open(EntityPlayerMP player) {
        var selected = TerminalSelector.find(player, true);
        if (selected == null) {
            return;
        }
        var host = selected.host();
        Platform.openGUI(player, host.getInventorySlot(),
            (GuiBridge) selected.handler().getGuiHandler(host.getItemStack()), host.isBaubleSlot()
        );
    }

    @Override
    public void fromBytes(ByteBuf buf) { }

    @Override
    public void toBytes(ByteBuf buf) { }

    public static final class Handler implements IMessageHandler<PacketOpenTerminal, IMessage> {

        @Override
        public IMessage onMessage(PacketOpenTerminal msg, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(new Runnable() {

                @Override
                public void run() {
                    open(player);
                }

            });
            return null;
        }

    }

}
