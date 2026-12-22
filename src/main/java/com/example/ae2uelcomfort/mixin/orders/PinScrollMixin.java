/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.orders;

import appeng.api.storage.data.IAEItemStack;
import appeng.client.gui.implementations.GuiMEMonitorable;
import com.example.ae2uelcomfort.RateTooltip;
import com.example.ae2uelcomfort.compat.GridEvents;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = GuiMEMonitorable.class, remap = false)
public abstract class PinScrollMixin {

    // Optional on other AE2 versions. RateTooltip falls back to sampling the repository.
    @Inject(method = "postUpdate(Ljava/util/List;)V", at = @At("RETURN"), require = 0, remap = false)
    private void ae2uelcomfort$stockChanges(List<IAEItemStack> updates, CallbackInfo ci) {
        RateTooltip.updated(this, updates);
    }

    // Только пересчёт AE2 после обновления списка. Полосы других окон не затрагиваем.
    @ModifyArg(method = "setScrollBar()V", index = 1, remap = false,
        at = @At(value = "INVOKE", target = "Lappeng/client/gui/widgets/GuiScrollbar;setRange(III)V")
    )
    private int ae2uelcomfort$keepLastRow(int max) {
        var grid = GridEvents.layout(this);
        return grid == null ? max : max + grid.scrollCorrection();
    }

}
