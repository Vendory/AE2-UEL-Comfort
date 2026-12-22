/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.mixin;

import appeng.core.sync.packets.PacketJEIRecipe;
import com.example.ae2craftableplus.CraftMatch;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.nbt.NBTTagCompound;

/**
 * Клиентский конструктор пакета рецепта JEI/HEI (его зовёт обработчик переноса AE2). Перед сборкой пакета
 * подменяет входы на craftable-варианты из сети, см. {@link CraftMatch}. Серверный конструктор (из ByteBuf)
 * не затрагивается.
 */
@Mixin(value = PacketJEIRecipe.class, remap = false)
public abstract class PacketJeiRecipeMixin {

    @ModifyVariable(method = "<init>(Lnet/minecraft/nbt/NBTTagCompound;)V", at = @At("HEAD"), argsOnly = true,
        remap = false
    )
    private static NBTTagCompound ae2craftableplus$remapRecipe(NBTTagCompound recipe) {
        return CraftMatch.remap(recipe);
    }

}
