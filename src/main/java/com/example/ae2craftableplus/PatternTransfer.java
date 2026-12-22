/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.container.interfaces.IInventorySlotAware;
import appeng.container.slot.SlotFakeCraftingMatrix;
import appeng.container.slot.SlotPatternOutputs;
import appeng.core.AELog;
import appeng.core.sync.network.NetworkHandler;
import appeng.core.sync.packets.PacketJEIRecipe;
import appeng.core.sync.packets.PacketValueConfig;
import com.example.ae2craftableplus.recipes.PatternRecipe;
import com.example.ae2craftableplus.recipes.TransferTicket;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.io.IOException;
import java.util.BitSet;

@Mod.EventBusSubscriber(modid = CraftablePlus.MODID, value = Side.CLIENT)
public final class PatternTransfer {

    private static long nextRequest;
    private static volatile Pending pending;

    private PatternTransfer() { }

    static boolean isSource(Container c, EntityPlayer player) {
        if (player == null ||
            player.openContainer != c ||
            UniversalTerminalItem.tabOfContainer(c) < 0 ||
            !(c instanceof IInventorySlotAware aware)) {
            return false;
        }
        return TerminalSlots.stack(player, aware.getInventorySlot(), aware.isBaubleSlot()).getItem() instanceof
            UniversalTerminalItem;
    }

    static boolean start(Container c, EntityPlayer player, PatternRecipe recipe) {
        if (recipe == null || CpuSync.net == null || !isSource(c, player)) {
            return false;
        }
        IInventorySlotAware aware = (IInventorySlotAware) c;
        int slot = aware.getInventorySlot();
        boolean bauble = aware.isBaubleSlot();
        ItemStack stack = TerminalSlots.stack(player, slot, bauble);
        String key = ((UniversalTerminalItem) stack.getItem()).getEncryptionKey(stack);
        TransferTicket ticket = new TransferTicket(++nextRequest, System.nanoTime(), slot, bauble, key);
        pending = new Pending(ticket, player, player.world, c, recipe);
        CpuSync.net.sendToServer(new PacketSwitchTab(c.windowId, nextRequest));
        return true;
    }

    @SubscribeEvent
    public static void disconnected(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        pending = null;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Pending p = pending;
        if (p == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (!p.valid(mc) ||
            (p.player.openContainer != p.source &&
                UniversalTerminalItem.tabOfContainer(p.player.openContainer) != UniversalTerminalItem.TAB_PATTERNS)) {
            pending = null;
        }
    }

    static void ready(long request, int window) {
        Pending p = pending;
        if (p == null || p.ticket.request() != request) {
            return;
        }
        pending = null;
        Minecraft mc = Minecraft.getMinecraft();
        if (!p.valid(mc) || !(mc.currentScreen instanceof GuiContainer gui)) {
            return;
        }
        Container c = gui.inventorySlots;
        if (c == p.source ||
            !isSource(c, p.player) ||
            UniversalTerminalItem.tabOfContainer(c) != UniversalTerminalItem.TAB_PATTERNS) {
            return;
        }
        IInventorySlotAware aware = (IInventorySlotAware) c;
        int slot = aware.getInventorySlot();
        boolean bauble = aware.isBaubleSlot();
        ItemStack stack = TerminalSlots.stack(p.player, slot, bauble);
        String network = ((UniversalTerminalItem) stack.getItem()).getEncryptionKey(stack);
        if (p.ticket.matches(request, window, c.windowId, slot, bauble, network, System.nanoTime())) {
            deliver(c, p.recipe);
        }
    }

    private static void deliver(Container c, PatternRecipe recipe) {
        BitSet inputs = new BitSet();
        BitSet outputs = new BitSet();
        for (Slot slot : c.inventorySlots) {
            if (slot instanceof SlotFakeCraftingMatrix) {
                inputs.set(slot.getSlotIndex());
            }
            if (slot instanceof SlotPatternOutputs) {
                outputs.set(slot.getSlotIndex());
            }
        }
        if (inputs.nextClearBit(0) < recipe.inputs() || outputs.nextClearBit(0) < recipe.outputs()) {
            return;
        }
        try {
            var mode = new PacketValueConfig("PatternTerminal.CraftMode", recipe.crafting() ? "1" : "0");
            var contents = new PacketJEIRecipe(recipe.data());
            NetworkHandler.instance().sendToServer(mode);
            NetworkHandler.instance().sendToServer(contents);
        } catch (IOException e) {
            AELog.debug(e);
        }
    }

    private record Pending(TransferTicket ticket,
        EntityPlayer player,
        World world,
        Container source,
        PatternRecipe recipe
    ) {

        boolean valid(Minecraft mc) {
            return mc.player == player && mc.world == world && ticket.fresh(System.nanoTime());
        }

    }

}
