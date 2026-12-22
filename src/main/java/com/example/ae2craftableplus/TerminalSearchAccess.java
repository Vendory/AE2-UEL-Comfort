/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.client.me.FluidRepo;
import appeng.client.me.ItemRepo;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

import java.awt.Rectangle;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Доступ к строке поиска ME-терминала через рефлексию (на GuiMEMonitorable ссылаться напрямую нельзя:
 * он тянет интерфейс Mouse Tweaks). Поле поиска и репозиторий ищем по имени/типу.
 */
final class TerminalSearchAccess {

    private static final String MONITORABLE = "guimemonitorable";

    final String type;
    private final Object gui;
    private final GuiTextField input;
    private final Object repo;
    private final Method search;
    private final Method update;
    private final Method scroll;

    private TerminalSearchAccess(String type, Object gui, GuiTextField input, Object repo, Method search, Method update,
        Method scroll
    ) {
        this.type = type;
        this.gui = gui;
        this.input = input;
        this.repo = repo;
        this.search = search;
        this.update = update;
        this.scroll = scroll;
    }

    /** null, если это не терминал или поле поиска не нашлось. */
    static TerminalSearchAccess bind(GuiScreen gui) throws ReflectiveOperationException {
        String type = terminalType(gui.getClass());
        if (type == null) {
            return null;
        }
        Field textField = byName(gui.getClass(), "searchField");
        if (textField == null || !GuiTextField.class.isAssignableFrom(textField.getType())) {
            textField = byType(gui.getClass(), GuiTextField.class);
        }
        if (textField == null) {
            return null;
        }
        Object text = textField.get(gui);
        if (!(text instanceof GuiTextField)) {
            return null;
        }
        Field repoField = byType(gui.getClass(), "fluids".equals(type) ? FluidRepo.class : ItemRepo.class);
        Object repo = repoField == null ? null : repoField.get(gui);
        if (repo == null) {
            return null;
        }
        Method search = repo.getClass().getMethod("setSearchString", String.class);
        Method update = repo.getClass().getMethod("updateView");
        return new TerminalSearchAccess(type, gui, (GuiTextField) text, repo, search, update,
            method(gui.getClass(), "setScrollBar")
        );
    }

    static String terminalType(Class<?> gui) {
        StringBuilder sb = new StringBuilder();
        for (Class<?> c = gui; c != null; c = c.getSuperclass()) {
            sb.append(c.getName().toLowerCase(Locale.ROOT)).append('\n');
        }
        String names = sb.toString();
        if (names.contains("guimeportablefluidcell") ||
            names.contains("guifluidterminal") ||
            names.contains("guiwirelessfluidterminal")) {
            return "fluids";
        }
        if (!names.contains(MONITORABLE)) {
            return null;
        }
        if (names.contains("patternterm")) {
            return "patterns";
        }
        if (names.contains("craftingterm")) {
            return "crafting";
        }
        return names.contains("fluidterm") ? "fluids" : "items";
    }

    private static Field byName(Class<?> start, String name) {
        for (Class<?> c = start; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // идём к родителю
            }
        }
        return null;
    }

    private static Field byType(Class<?> start, Class<?> type) {
        for (Class<?> c = start; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (type.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    return f;
                }
            }
        }
        return null;
    }

    private static Method method(Class<?> start, String name) {
        for (Class<?> c = start; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                // идём к родителю
            }
        }
        return null;
    }

    String get() {
        String s = input.getText();
        return s == null ? "" : s;
    }

    void set(String text) throws ReflectiveOperationException {
        if (text.equals(get())) {
            return;
        }
        input.setText(text);
        search.invoke(repo, get());
        update.invoke(repo);
        if (scroll != null) {
            scroll.invoke(gui);
        }
    }

    /** Рамка строки поиска в координатах экрана (с запасом в 2 пикселя). */
    Rectangle area() {
        return new Rectangle(input.x - 2, input.y - 2, input.width + 4, input.height + 4);
    }

    void focus() {
        input.setFocused(true);
    }

}
