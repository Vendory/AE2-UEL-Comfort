/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.restock;

import com.example.ae2uelcomfort.Restock;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.play.client.CPacketClickWindow;
import net.minecraft.network.play.client.CPacketPlayerDigging;

@Mixin(NetHandlerPlayServer.class)
public abstract class WindowClickMixin {

    // Только в пакете можно отличить Ctrl+Q от Q, когда в руке один предмет.
    @Inject(method = "processPlayerDigging", at = @At("RETURN"))
    private void ae2uelcomfort$afterDrop(CPacketPlayerDigging packet, CallbackInfo ci) {
        if (packet.getAction() == CPacketPlayerDigging.Action.DROP_ALL_ITEMS) {
            Restock.cancelForInventory(((NetHandlerPlayServer) (Object) this).player);
        }
    }

    // После обработки пакета мы уже на серверном потоке.
    @Inject(method = "processClickWindow", at = @At("RETURN"))
    private void ae2uelcomfort$afterClick(CPacketClickWindow packet, CallbackInfo ci) {
        Restock.cancelForInventory(((NetHandlerPlayServer) (Object) this).player);
    }

}
