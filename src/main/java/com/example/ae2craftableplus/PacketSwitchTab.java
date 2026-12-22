/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.container.interfaces.IInventorySlotAware;
import appeng.core.sync.GuiBridge;
import appeng.util.Platform;
import io.netty.buffer.ByteBuf;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Клиент -> сервер: переключить вкладку универсального терминала (0 = Хранение, 1 = Шаблоны, 2 = Интерфейсы, 3 = Крафт). */
public final class PacketSwitchTab implements IMessage {

    private int tab;
    private int sourceWindow;
    private long request;

    PacketSwitchTab(int sourceWindow, long request) {
        this(UniversalTerminalItem.TAB_PATTERNS);
        this.sourceWindow = sourceWindow;
        this.request = request;
    }

    /** Нужен FML для создания пакета на приёмной стороне. */
    public PacketSwitchTab() { }

    PacketSwitchTab(int tab) {
        this.tab = tab;
    }

    /** Меняет вкладку в NBT предмета и открывает другое окно. Работает только из четырёх окон нашего предмета. */
    static void switchTab(EntityPlayerMP player, int tab) {
        Container c = player.openContainer;
        if (UniversalTerminalItem.tabOfContainer(c) < 0) {
            return;
        }
        IInventorySlotAware aware = (IInventorySlotAware) c;
        boolean bauble = aware.isBaubleSlot();
        int slot = aware.getInventorySlot();
        ItemStack stack = TerminalSlots.stack(player, slot, bauble);
        if (stack.isEmpty() || !(stack.getItem() instanceof UniversalTerminalItem)) {
            return;
        }
        Platform.openNbtData(stack).setInteger(UniversalTerminalItem.TAB_KEY, tab);
        UniversalTerminalItem item = (UniversalTerminalItem) stack.getItem();
        Platform.openGUI(player, slot, (GuiBridge) item.getGuiHandler(stack), bauble);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        tab = buf.readByte();
        if (buf.isReadable()) {
            sourceWindow = buf.readInt();
            request = buf.readLong();
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(tab);
        if (request != 0) {
            buf.writeInt(sourceWindow).writeLong(request);
        }
    }

    public static final class Handler implements IMessageHandler<PacketSwitchTab, IMessage> {

        @Override
        public IMessage onMessage(final PacketSwitchTab msg, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(new Runnable() {

                @Override
                public void run() {
                    // Чужие значения от клиента не принимаем: только 0..3
                    if (msg.tab >= 0 && msg.tab < UniversalTerminalItem.TAB_COUNT) {
                        Container source = player.openContainer;
                        if (msg.request != 0 && (msg.tab != UniversalTerminalItem.TAB_PATTERNS || source.windowId != msg.sourceWindow)) {
                            return;
                        }
                        switchTab(player, msg.tab);
                        Container target = player.openContainer;
                        if (msg.request != 0 && target != source && UniversalTerminalItem.tabOfContainer(target) == UniversalTerminalItem.TAB_PATTERNS) {
                            CpuSync.net.sendTo(new PacketPatternReady(msg.request, target.windowId), player);
                        }
                    }
                }

            });
            return null;
        }

    }

}
