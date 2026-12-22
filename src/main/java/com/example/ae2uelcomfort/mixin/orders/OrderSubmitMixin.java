/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.orders;

import appeng.api.networking.crafting.ICraftingJob;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.container.implementations.ContainerCraftConfirm;
import com.example.ae2uelcomfort.TerminalOrders;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ContainerCraftConfirm.class, remap = false)
public abstract class OrderSubmitMixin {

    @Shadow private ICraftingJob result;

    // Только подтверждение в окне игрока. Карты создания обращаются к сети напрямую.
    @ModifyExpressionValue(method = "startJob()V", remap = false,
        at = @At(value = "INVOKE",
            target = "Lappeng/api/networking/crafting/ICraftingGrid;submitJob(" +
                "Lappeng/api/networking/crafting/ICraftingJob;Lappeng/api/networking/crafting/ICraftingRequester;" +
                "Lappeng/api/networking/crafting/ICraftingCPU;ZLappeng/api/networking/security/IActionSource;)" +
                "Lappeng/api/networking/crafting/ICraftingLink;"
        )
    )
    private ICraftingLink ae2uelcomfort$remember(ICraftingLink link) {
        if (link != null && result != null) {
            ContainerCraftConfirm screen = (ContainerCraftConfirm) (Object) this;
            TerminalOrders.submitted(screen, link, result.getOutput());
        }
        return link;
    }

}
