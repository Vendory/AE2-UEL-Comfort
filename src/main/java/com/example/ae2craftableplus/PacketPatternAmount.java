/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.container.implementations.ContainerWirelessPatternTerminal;
import appeng.container.slot.SlotFakeCraftingMatrix;
import appeng.container.slot.SlotPatternOutputs;
import appeng.helpers.WirelessTerminalGuiObject;
import io.netty.buffer.ByteBuf;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

public final class PacketPatternAmount implements IMessage {

    private int window;
    private int index;
    private int previous;
    private int amount;

    public PacketPatternAmount() { }

    PacketPatternAmount(int window, Slot slot, int amount) {
        this.window = window;
        this.index = slot.slotNumber;
        this.previous = slot.getStack().getCount();
        this.amount = amount;
    }

    static boolean editable(Slot slot) {
        return (slot instanceof SlotFakeCraftingMatrix || slot instanceof SlotPatternOutputs) &&
            !slot.getStack().isEmpty();
    }

    public void toBytes(ByteBuf buf) {
        buf.writeInt(window).writeInt(index).writeInt(previous).writeInt(amount);
    }

    public void fromBytes(ByteBuf buf) {
        window = buf.readInt();
        index = buf.readInt();
        previous = buf.readInt();
        amount = buf.readInt();
    }

    private void apply(EntityPlayerMP player) {
        if (!(player.openContainer instanceof ContainerWirelessPatternTerminal terminal) ||
            terminal.windowId != window ||
            !terminal.isValidContainer() ||
            terminal.isCraftingMode() ||
            !(terminal.getTarget() instanceof WirelessTerminalGuiObject host) ||
            !(host.getItemStack().getItem() instanceof UniversalTerminalItem) ||
            !player.isEntityAlive() ||
            player.isSpectator() ||
            !host.rangeCheck() ||
            amount < 1 ||
            index < 0 ||
            index >= terminal.inventorySlots.size()) {
            return;
        }
        Slot slot = terminal.getSlot(index);
        if (!editable(slot) || slot.getStack().getCount() != previous) {
            return;
        }
        // Меняем только образец рецепта. Тип предмета и NBT остаются серверными.
        ItemStack copy = slot.getStack().copy();
        copy.setCount(amount);
        slot.putStack(copy);
        terminal.detectAndSendChanges();
    }

    public static final class Handler implements IMessageHandler<PacketPatternAmount, IMessage> {

        public IMessage onMessage(PacketPatternAmount msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> msg.apply(player));
            return null;
        }

    }

}
