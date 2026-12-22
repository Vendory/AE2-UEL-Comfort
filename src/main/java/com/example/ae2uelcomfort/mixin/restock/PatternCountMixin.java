/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.restock;

import appeng.client.gui.AEBaseGui;
import com.example.ae2uelcomfort.BlankPatternCount;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;

@Mixin(value = AEBaseGui.class, remap = false)
public abstract class PatternCountMixin {

    // Только участок после получения отображаемого предмета обычного слота AE2.
    @ModifyArgs(method = { "drawSlot", "func_146977_a" }, remap = false,
        slice = @Slice(from = @At(value = "INVOKE",
                target = "Lappeng/container/slot/AppEngSlot;getDisplayStack()Lnet/minecraft/item/ItemStack;"
            )
        ),
        at = @At(value = "INVOKE",
            target = "Lappeng/client/render/StackSizeRenderer;renderStackSize(Lnet/minecraft/client/gui/FontRenderer;Lappeng/api/storage/data/IAEItemStack;II)V"
        )
    )
    private void ae2uelcomfort$displayTotal(Args args, Slot slot) {
        var original = args.<appeng.api.storage.data.IAEItemStack>get(1);
        var display = BlankPatternCount.display((GuiContainer) (Object) this, slot, original);
        if (display != original) {
            args.set(1, display);
        }
    }

}
