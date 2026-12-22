/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort;

import appeng.api.AEApi;
import com.example.ae2uelcomfort.compat.LegacyData;

import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Регистрация универсального терминала (общая часть: предмет и связь с беспроводным реестром AE2). */
@Mod.EventBusSubscriber(modid = AE2UELComfort.MODID)
public final class UniversalTerminal {

    public static final String NAME = "universal_terminal";

    /** Создаётся в событии регистрации, когда AE2 уже настроен (конструктор родителя читает конфиг AE2). */
    static UniversalTerminalItem item;

    private UniversalTerminal() { }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        item = new UniversalTerminalItem();
        event.getRegistry().register(item);
    }

    @SubscribeEvent
    public static void remapTerminal(RegistryEvent.MissingMappings<Item> event) {
        for (var mapping : event.getAllMappings()) {
            if (LegacyData.OLD_ID.equals(mapping.key.getNamespace()) && NAME.equals(mapping.key.getPath())) {
                mapping.remap(item);
            }
        }
    }

    /** Вызывается из postInit главного класса: AE2 начинает считать наш предмет беспроводным терминалом. */
    static void registerHandler() {
        if (item != null) {
            AEApi.instance().registries().wireless().registerWirelessHandler(item);
        }
    }

}
