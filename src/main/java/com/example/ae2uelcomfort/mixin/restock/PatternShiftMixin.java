/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.restock;

import appeng.api.AEApi;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.container.implementations.ContainerPatternEncoder;
import appeng.container.implementations.ContainerWirelessPatternTerminal;
import appeng.container.slot.SlotPlayerHotBar;
import appeng.container.slot.SlotPlayerInv;
import appeng.helpers.WirelessTerminalGuiObject;
import appeng.util.Platform;
import com.example.ae2uelcomfort.UniversalTerminalItem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** У беспроводного терминала нет части блока, которую AE2 запрашивает при Shift-клике. */
@Mixin(value = ContainerPatternEncoder.class, remap = false)
public abstract class PatternShiftMixin {

    @Inject(method = { "transferStackInSlot", "func_82846_b" }, at = @At("HEAD"), cancellable = true, remap = false)
    private void ae2uelcomfort$insertBlank(EntityPlayer player, int index, CallbackInfoReturnable<ItemStack> ci) {
        if (!((Object) this instanceof ContainerWirelessPatternTerminal terminal) ||
            !(terminal.getTarget() instanceof WirelessTerminalGuiObject host) ||
            !(host.getItemStack().getItem() instanceof UniversalTerminalItem) ||
            index < 0 ||
            index >= terminal.inventorySlots.size()) {
            return;
        }
        Slot from = terminal.inventorySlots.get(index);
        if (!(from instanceof SlotPlayerInv || from instanceof SlotPlayerHotBar) ||
            !AEApi.instance().definitions().materials().blankPattern().isSameAs(from.getStack())) {
            return;
        }
        // Обходим обращение к отсутствующей части блока и не отправляем остаток в слот кодирования.
        ci.setReturnValue(ItemStack.EMPTY);
        if (player.world.isRemote || !terminal.isValidContainer() || !from.canTakeStack(player)) {
            return;
        }
        var power = terminal.getPowerSource();
        var network = terminal.getCellInventory();
        if (power == null || network == null || !host.rangeCheck()) {
            return;
        }
        // Как в AEBaseContainer.shiftStoreItem: сеть возвращает непринятую часть стака.
        ItemStack original = from.getStack();
        var stack = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class).createStack(original);
        if (stack == null) {
            return;
        }
        var rest = Platform.poweredInsert(power, network, stack, terminal.getActionSource());
        if (rest == null || rest.getStackSize() < original.getCount()) {
            from.putStack(rest == null ? ItemStack.EMPTY : rest.createItemStack());
            terminal.detectAndSendChanges();
        }
    }

}
