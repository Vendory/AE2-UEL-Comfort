/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.AEApi;

import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Регистрация универсального терминала (общая часть: предмет и связь с беспроводным реестром AE2). */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID)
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

    /** Вызывается из postInit главного класса: AE2 начинает считать наш предмет беспроводным терминалом. */
    static void registerHandler() {
        if (item != null) {
            AEApi.instance().registries().wireless().registerWirelessHandler(item);
        }
    }

}
