/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.orders;

import appeng.client.gui.implementations.GuiInterfaceTerminal;
import com.example.ae2uelcomfort.UniversalTerminalTabs;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = GuiInterfaceTerminal.class, remap = false)
public abstract class InterfaceEdgeMixin {

    // От строки 158 до конца текстуры остаётся 98 строк. Следующая повторяет верхнюю рамку.
    @ModifyArgs(method = "drawBG(IIII)V", remap = false,
        at = @At(value = "INVOKE", remap = true,
            target = "Lappeng/client/gui/implementations/GuiInterfaceTerminal;drawTexturedModalRect(IIIIII)V"
        )
    )
    private void ae2uelcomfort$trimBottom(Args args) {
        // Только нижняя полоса newinterfaceterminal.png.
        if (args.<Integer>get(2) == 0 &&
            args.<Integer>get(3) == 158 &&
            args.<Integer>get(5) == 99 &&
            UniversalTerminalTabs.tabOf(this) >= 0) {
            args.set(5, 98);
        }
    }

}
