/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/** Запоминает строку поиска ME-терминала (отдельно по типам) и подставляет её при следующем открытии. */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = CraftablePlus.MODID)
public final class TerminalSearchMemory {

    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);
    private static final Set<Class<?>> WARNED = new HashSet<Class<?>>();

    private static TerminalSearchHistory history;
    private static GuiScreen screen;
    private static TerminalSearchAccess active;
    private static long saveAfter;

    private TerminalSearchMemory() { }

    private static TerminalSearchHistory history() {
        if (history == null) {
            history = new TerminalSearchHistory(new File(Loader.instance().getConfigDir(),
                    "ae2craftableplus-terminal-search.properties"
                ).toPath()
            );
        }
        return history;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOpen(GuiOpenEvent event) {
        // событие приходит до закрытия старого экрана: успеваем снять его текст
        leave();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void beforeInit(GuiScreenEvent.InitGuiEvent.Pre event) {
        if (event.getGui() == screen) {
            leave(); // ресайз окна или возврат из другого экрана: текст сохраняем и подставим заново
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterInit(GuiScreenEvent.InitGuiEvent.Post event) {
        if (event.getGui() == Minecraft.getMinecraft().currentScreen) {
            observe(event.getGui());
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        observe(Minecraft.getMinecraft().currentScreen);
        if (saveAfter != 0 && System.currentTimeMillis() >= saveAfter) {
            flush();
        }
    }

    private static void observe(GuiScreen next) {
        if (screen == next) {
            capture();
            return;
        }
        leave();
        screen = next;
        if (next == null) {
            return;
        }
        try {
            TerminalSearchAccess binding = TerminalSearchAccess.bind(next);
            if (binding == null) {
                return;
            }
            binding.set(history().get(binding.type));
            active = binding;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            warn(next.getClass(), t);
        }
    }

    private static void capture() {
        if (active == null) {
            return;
        }
        try {
            if (history().remember(active.type, active.get())) {
                saveAfter = System.currentTimeMillis() + 500;
            }
        } catch (RuntimeException | LinkageError t) {
            warn(screen.getClass(), t);
            active = null;
        }
    }

    private static void leave() {
        capture();
        active = null;
        screen = null;
        flush();
    }

    private static void flush() {
        if (history == null) {
            return;
        }
        try {
            history.save().exceptionally(error -> {
                Minecraft.getMinecraft().addScheduledTask(() -> {
                    history.retry();
                    saveAfter = System.currentTimeMillis() + 5000;
                });
                return null;
            });
            saveAfter = 0;
        } catch (IOException e) {
            saveAfter = System.currentTimeMillis() + 5000;
            LOG.warn("Could not save the search memory: {}", e.getClass().getSimpleName());
        }
    }

    private static void warn(Class<?> gui, Throwable t) {
        if (WARNED.add(gui)) {
            LOG.warn("Search memory unavailable for " + gui.getName(), t);
        }
    }

}
