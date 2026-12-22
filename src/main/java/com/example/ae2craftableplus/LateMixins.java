/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import zone.rong.mixinbooter.ILateMixinLoader;

import java.util.ArrayList;
import java.util.List;

/**
 * Регистрирует конфиги миксинов аддона. Нужен, потому что запись MixinConfigs в манифесте jar не читается,
 * когда мод запущен из папки с классами (runClient); так конфиг подхватывается и там, и в собранном jar.
 * Класс лежит вне пакета mixin намеренно: классы из пакета миксинов нельзя загружать напрямую.
 * MixinBooter находит его по интерфейсу и создаёт сам.
 *
 * <p>Изоляция сеток обязательна и не зависит от настроек интеграций.
 */
public class LateMixins implements ILateMixinLoader {

    @Override
    public List<String> getMixinConfigs() {
        List<String> configs = new ArrayList<String>();
        configs.add("mixins.ae2craftableplus.grid.json");
        configs.add("mixins.ae2craftableplus.restock.json");
        configs.add("mixins.ae2craftableplus.orders.json");
        if (Cfg.jeiRecipeMixin()) {
            configs.add("mixins.ae2craftableplus.json");
        }
        if (Cfg.serverMixin()) {
            configs.add("mixins.ae2craftableplus.container.json");
        }
        return configs;
    }

}
