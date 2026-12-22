/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.orders;

import appeng.core.sync.packets.PacketSwitchGuis;
import com.example.ae2uelcomfort.TerminalReturn;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = PacketSwitchGuis.class, remap = false)
public abstract class TerminalReturnMixin {

    // Меняем только назначение возврата. Проверки AE2 и выбор слота остаются штатными.
    @ModifyArgs(method = "serverPacketData", remap = false,
        at = @At(value = "INVOKE",
            target = "Lappeng/util/Platform;openGUI(Lnet/minecraft/entity/player/EntityPlayer;ILappeng/core/sync/GuiBridge;Z)V"
        )
    )
    private void ae2uelcomfort$returnToTab(Args args) {
        args.set(2, TerminalReturn.destination(args.get(0), args.get(2)));
    }

}
