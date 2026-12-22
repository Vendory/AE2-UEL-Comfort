/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.mixin.orders;

import appeng.client.gui.AEBaseGui;
import appeng.client.gui.widgets.GuiScrollbar;
import appeng.client.me.InternalSlotME;
import com.example.ae2uelcomfort.TerminalGrid;
import com.example.ae2uelcomfort.compat.GridEvents;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Container;

import java.util.List;

@Mixin(value = AEBaseGui.class, remap = false)
public abstract class TerminalGridMixin extends GuiContainer implements GridEvents.Host {

    @Unique private TerminalGrid ae2uelcomfort$layout;

    protected TerminalGridMixin(Container container) {
        super(container);
    }

    @Shadow
    protected abstract List<InternalSlotME> getMeSlots();

    @Shadow
    protected abstract GuiScrollbar getScrollBar();

    // До расчёта guiLeft и создания SlotME. Так и AE2, и JEI получают окончательную ширину.
    @Inject(method = { "initGui", "func_73866_w_" }, at = @At("HEAD"), remap = false)
    private void ae2uelcomfort$prepare(CallbackInfo ci) {
        ae2uelcomfort$layout = TerminalGrid.prepare(this, getMeSlots(), getScrollBar());
        if (ae2uelcomfort$layout != null) {
            xSize = ae2uelcomfort$layout.width();
        }
    }

    @Inject(method = { "drawGuiContainerBackgroundLayer", "func_146976_a" }, at = @At("RETURN"), remap = false)
    private void ae2uelcomfort$background(float ticks, int mouseX, int mouseY, CallbackInfo ci) {
        if (ae2uelcomfort$layout != null) {
            ae2uelcomfort$layout.background(this);
        }
    }

    @Override
    public TerminalGrid ae2uelcomfort$grid() {
        return ae2uelcomfort$layout;
    }

    @Override
    public List<GuiButton> ae2uelcomfort$buttons() {
        return buttonList;
    }

    @Inject(method = { "drawScreen", "func_73863_a" }, at = @At("HEAD"), remap = false)
    private void ae2uelcomfort$arrange(int mouseX, int mouseY, float ticks, CallbackInfo ci) {
        if (ae2uelcomfort$layout != null) {
            ae2uelcomfort$layout.arrange(this, buttonList, getMeSlots());
        }
    }

    @Inject(method = { "mouseClicked", "func_73864_a" }, at = @At("HEAD"), cancellable = true, remap = false)
    private void ae2uelcomfort$takePin(int mx, int my, int button, CallbackInfo ci) {
        if (ae2uelcomfort$layout != null && ae2uelcomfort$layout.click(this, mx, my, button)) {
            ci.cancel();
        }
    }

}
