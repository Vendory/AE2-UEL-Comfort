/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.hotbar;

import com.example.ae2uelcomfort.HotbarCountsClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.client.gui.GuiIngame;
import net.minecraft.item.ItemStack;

@Mixin(GuiIngame.class)
public abstract class HotbarOverlayMixin {

    @ModifyArg(method = "renderHotbarItem", index = 1, require = 0,
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderItem;renderItemOverlays(Lnet/minecraft/client/gui/FontRenderer;Lnet/minecraft/item/ItemStack;II)V"
        )
    )
    private ItemStack ae2uelcomfort$overlayStack(ItemStack stack) {
        return HotbarCountsClient.overlayStack(stack);
    }

}
