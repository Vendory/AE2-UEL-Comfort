/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Клиентская часть: модель предмета (файл models/item/universal_terminal.json). */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID, value = Side.CLIENT)
public final class UniversalTerminalClient {

    private UniversalTerminalClient() { }

    @SubscribeEvent
    public static void registerModels(ModelRegistryEvent event) {
        if (UniversalTerminal.item != null) {
            ModelLoader.setCustomModelResourceLocation(UniversalTerminal.item, 0,
                new ModelResourceLocation(CraftablePlus.MODID + ":" + UniversalTerminal.NAME, "inventory")
            );
        }
    }

}
