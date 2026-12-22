/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.mixin;

import appeng.container.implementations.ContainerCraftConfirm;
import com.example.ae2craftableplus.CpuSync;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.inventory.Container;

/**
 * Серверный хук окна плана крафта: сразу после обновления окна AE2 отдаёт его в {@link CpuSync}, который шлёт
 * игроку список всех CPU. Включается в config/ae2craftableplus.cfg (serverMixin); без него CpuSync берёт
 * данные из тика игрока.
 *
 * <p>Имя метода указано в двух видах (MCP и SRG) при remap = false, чтобы миксин находил его и в dev-среде,
 * и в собранной игре без refmap. Если цель не найдена, миксин тихо не применяется (require = 0).
 */
@Mixin(value = ContainerCraftConfirm.class, remap = false)
public abstract class ContainerCraftConfirmMixin {

    @Inject(method = { "detectAndSendChanges", "func_75142_b" }, at = @At("TAIL"), remap = false, require = 0)
    private void ae2craftableplus$afterSync(CallbackInfo ci) {
        CpuSync.onContainerUpdate((Container) (Object) this);
    }

}
