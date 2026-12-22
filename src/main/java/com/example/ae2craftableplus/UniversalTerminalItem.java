/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.container.implementations.ContainerWirelessCraftingTerminal;
import appeng.container.implementations.ContainerWirelessInterfaceTerminal;
import appeng.container.implementations.ContainerWirelessPatternTerminal;
import appeng.container.implementations.ContainerWirelessTerm;
import appeng.core.CreativeTab;
import appeng.core.sync.GuiBridge;
import appeng.fluids.container.ContainerWirelessFluidTerminal;
import appeng.items.tools.powered.ToolWirelessTerminal;
import appeng.util.Platform;

import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.network.IGuiHandler;

/**
 * Универсальный беспроводной терминал. Это обычный беспроводной терминал AE2 (привязка к сети, энергия, улучшения,
 * магнит - всё от AE2), у которого окно выбирается по вкладке, записанной в NBT предмета.
 * Вкладки: 1 = «Шаблоны» (терминал шаблонов), 2 = «Интерфейсы» (терминал интерфейсов),
 * 3 = «Крафт» (крафтовый терминал, он же основное окно с предметами), 4 = «Жидкости» (жидкостный терминал). Значение 0 (старое «Хранение»)
 * тоже открывает «Крафт»: отдельной кнопки хранения нет, обычное окно хранения не открывается.
 */
public class UniversalTerminalItem extends ToolWirelessTerminal {

    static final String TAB_KEY = "ae2cp_tab";
    static final int TAB_STORAGE = 0;
    static final int TAB_PATTERNS = 1;
    static final int TAB_INTERFACES = 2;
    static final int TAB_CRAFTING = 3;
    static final int TAB_FLUID = 4;
    static final int TAB_COUNT = 5;

    public UniversalTerminalItem() {
        super();
        this.setRegistryName(CraftablePlus.MODID, UniversalTerminal.NAME);
        this.setTranslationKey(CraftablePlus.MODID + "." + UniversalTerminal.NAME);
        if (CreativeTab.instance != null) {
            this.setCreativeTab(CreativeTab.instance);
        }
    }

    /** Какой вкладке соответствует окно (контейнер) AE2. -1, если это не одно из наших четырёх окон. */
    static int tabOfContainer(Container c) {
        if (c == null) {
            return -1;
        }
        Class<?> k = c.getClass();
        if (k == ContainerWirelessTerm.class) {
            return TAB_STORAGE;
        }
        if (k == ContainerWirelessPatternTerminal.class) {
            return TAB_PATTERNS;
        }
        if (k == ContainerWirelessInterfaceTerminal.class) {
            return TAB_INTERFACES;
        }
        if (k == ContainerWirelessCraftingTerminal.class) {
            return TAB_CRAFTING;
        }
        if (k == ContainerWirelessFluidTerminal.class) {
            return TAB_FLUID;
        }
        return -1;
    }

    static GuiBridge guiForTab(int tab) {
        switch (tab) {
            case TAB_PATTERNS -> {
                return GuiBridge.GUI_WIRELESS_PATTERN_TERMINAL;
            }
            case TAB_INTERFACES -> {
                return GuiBridge.GUI_WIRELESS_INTERFACE_TERMINAL;
            }
            case TAB_FLUID -> {
                return GuiBridge.GUI_WIRELESS_FLUID_TERMINAL;
            }
            default -> {
                // 0 (старое «Хранение»), 3 и всё незнакомое: крафтовый терминал, в нём есть та же сетка предметов
                return GuiBridge.GUI_WIRELESS_CRAFTING_TERMINAL;
            }
        }
    }

    /** Без этого AE2 не узнает наш предмет как беспроводной терминал (у родителя проверка на обычный терминал AE2). */
    @Override
    public boolean canHandle(final ItemStack is) {
        return is != null && is.getItem() == this;
    }

    @Override
    public IGuiHandler getGuiHandler(final ItemStack is) {
        return guiForTab(Platform.openNbtData(is).getInteger(TAB_KEY));
    }

}
