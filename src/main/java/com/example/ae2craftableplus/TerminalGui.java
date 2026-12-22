/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;

import java.util.HashMap;
import java.util.Map;

/**
 * Определяет, что экран - ME-терминал со списком предметов сети.
 * Это потомок AE2 GuiMEMonitorable. Ссылаться на него напрямую нельзя (Mouse Tweaks), поэтому по имени.
 */
final class TerminalGui {

    static final String MONITORABLE = "appeng.client.gui.implementations.GuiMEMonitorable";

    private static final Map<Class<?>, Boolean> CACHE = new HashMap<Class<?>, Boolean>();

    private TerminalGui() { }

    static boolean is(GuiScreen screen) {
        if (!(screen instanceof GuiContainer)) {
            return false;
        }
        Class<?> cls = screen.getClass();
        Boolean known = CACHE.get(cls);
        if (known == null) {
            known = Boolean.valueOf(check(cls));
            CACHE.put(cls, known);
        }
        return known.booleanValue();
    }

    private static boolean check(Class<?> cls) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            String n = c.getName();
            if (n.equals(MONITORABLE)) {
                return true;
            }
        }
        return false;
    }

}
