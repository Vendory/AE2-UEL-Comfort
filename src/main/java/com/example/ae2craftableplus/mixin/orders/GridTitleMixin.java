/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.mixin.orders;

import appeng.client.gui.implementations.GuiPatternTerm;
import appeng.client.gui.implementations.GuiWirelessCraftingTerminal;
import appeng.core.localization.GuiText;
import com.example.ae2craftableplus.TerminalGrid;
import com.example.ae2craftableplus.client.layout.TerminalLayout;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import net.minecraft.client.gui.inventory.GuiContainer;

/** Сохраняем перевод AE2 и меняем только координаты заголовка рабочей панели. */
@Mixin(value = { GuiPatternTerm.class, GuiWirelessCraftingTerminal.class }, remap = false)
public abstract class GridTitleMixin {

    @ModifyArgs(method = "drawFG", remap = false,
        at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/client/gui/FontRenderer;drawString(Ljava/lang/String;III)I"
        )
    )
    private void ae2cp$positionTitle(Args args) {
        GuiContainer gui = (GuiContainer) (Object) this;
        if (!TerminalGrid.wide(gui)) {
            return;
        }
        GuiText title = gui instanceof GuiPatternTerm ? GuiText.PatternTerminal : GuiText.CraftingTerminal;
        if (title.getLocal().equals(args.get(0))) {
            args.set(1, TerminalLayout.WORK_PANEL + 8);
            args.set(2, gui.getYSize() - TerminalLayout.TITLE_FROM_BOTTOM);
            if (TerminalGrid.graphite(gui)) {
                args.set(3, 0xDCE4EF);
            }
        }
    }

}
