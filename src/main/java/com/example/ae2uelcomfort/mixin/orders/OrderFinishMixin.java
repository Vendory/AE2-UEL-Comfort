/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.orders;

import appeng.crafting.CraftingLink;
import com.example.ae2uelcomfort.TerminalOrders;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CraftingLink.class, remap = false)
public abstract class OrderFinishMixin {

    // Для ручных заказов AE2 вызывает markDone, но у одиночной связи нет обработчика isDone.
    @Inject(method = "markDone", at = @At("RETURN"), remap = false)
    private void ae2uelcomfort$completed(CallbackInfo ci) {
        TerminalOrders.finish((CraftingLink) (Object) this, true);
    }

    @Inject(method = "cancel", at = @At("HEAD"), remap = false)
    private void ae2uelcomfort$cancelled(CallbackInfo ci) {
        TerminalOrders.finish((CraftingLink) (Object) this, false);
    }

}
