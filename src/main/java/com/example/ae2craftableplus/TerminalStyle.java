/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import com.example.ae2craftableplus.client.SettingsWriter;
import com.example.ae2craftableplus.client.layout.TerminalLayout;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.common.Loader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Оформление рисуется до предметов, кнопок и подсказок. Координаты слотов не меняются. */
final class TerminalStyle extends Gui {

    private static final Path FILE = Loader.instance().getConfigDir().toPath().resolve("ae2craftableplus-style.txt");
    private static final TerminalStyle FRAME = new TerminalStyle();
    private static final ChromaticPalette PALETTE = new ChromaticPalette();

    private static int mode = load();

    static void hover(net.minecraft.item.ItemStack stack) {
        PALETTE.sample(stack);
    }

    private static int load() {
        try {
            if (Files.isRegularFile(FILE)) {
                int saved = Integer.parseInt(Files.readString(FILE).trim());
                if (saved >= 0 && saved < 4) {
                    return saved;
                }
            }
        } catch (IOException | NumberFormatException ignored) {
            // Повреждённая настройка не должна мешать открытию терминала.
        }
        return 0;
    }

    static void next() {
        mode = (mode + 1) % 4;
        SettingsWriter.write(FILE, Integer.toString(mode));
    }

    static String label() {
        return I18n.format("ae2craftableplus.style." + mode);
    }

    static boolean graphite() {
        return mode >= 2;
    }

    // Яркость зависит от расстояния до блика вдоль замкнутого контура.
    private static void edge(net.minecraft.client.renderer.BufferBuilder buf, int x, int y, int dx, int dy, int length,
        int offset, int perimeter, double phase
    ) {
        for (int p = 0;; p = Math.min(p + 6, length)) {
            double distance = Math.abs((offset + p) / (double) perimeter - phase);
            double nearest = Math.min(distance, 1 - distance);
            if (mode == 2) {
                nearest = Math.min(nearest, 0.5 - nearest);
            }
            double light = Math.max(0, 1 - nearest * 9);
            int v = 92 + (int) (143 * light * light);
            int px = x + dx * p;
            int py = y + dy * p;
            int rgb = PALETTE.color(distance, v);
            int r = rgb >> 16;
            int g = (rgb >> 8) & 255;
            int b = rgb & 255;
            buf.pos(px, py, 0).color(r, g, b, 255).endVertex();
            buf.pos(px - dy, py + dx, 0).color(r, g, b, 255).endVertex();
            if (p == length) {
                break;
            }
        }
    }

    private static void bevel(int x, int y, int r, int b, boolean header) {
        int black = 0xFF000000;
        int white = 0xFFFFFFFF;
        int shade = 0xFF555555;
        // Закрываем фон предыдущей панели снаружи ступенчатого контура.
        for (int left : new int[] { x, r - 2 }) {
            if (!header) {
                drawRect(left, y, left + 2, y + 2, 0xFF191B21);
            }
            drawRect(left, b - 2, left + 2, b, 0xFF191B21);
        }
        if (!header) {
            drawRect(x + 2, y, r - 2, y + 1, black);
        }
        drawRect(x, y + 2, x + 1, b - 2, black);
        drawRect(r - 1, y + 2, r, b - 2, black);
        drawRect(x + 2, b - 1, r - 2, b, black);
        if (!header) {
            drawRect(x + 1, y + 1, r - 1, y + 3, white);
        }
        drawRect(x + 1, y + 3, x + 3, b - 2, white);
        drawRect(r - 3, y + 2, r - 1, b - 1, shade);
        drawRect(x + 2, b - 3, r - 3, b - 1, shade);
        if (!header) {
            drawRect(x + 1, y + 1, x + 2, y + 2, black);
        }
        if (!header) {
            drawRect(r - 2, y + 1, r - 1, y + 2, black);
        }
        drawRect(x + 1, b - 2, x + 2, b - 1, black);
        drawRect(r - 2, b - 2, r - 1, b - 1, black);
    }

    static void draw(int x, int y, int bottom, TerminalLayout layout) {
        if (mode == 0) {
            return;
        }
        boolean wide = layout.wide();
        int right = x + layout.frameWidth();
        int inv = bottom - TerminalLayout.INVENTORY_HEIGHT;
        int mid = x + TerminalLayout.DIVIDER;
        int gridEnd = y + layout.gridEnd();
        long now = System.nanoTime();
        PALETTE.advance(now);
        double phase = Math.floorMod(now, 5_000_000_000L) / 5_000_000_000.0;
        int base = graphite() ? 0xFF30343B : 0xFFC6C6C6;
        if (graphite()) {
            // Тонируем только фон. Поиск и штатные заголовки AE2 оставляем контрастными.
            drawRect(x + 1, y + 1, x + 79, y + 17, 0xFFADB6C2);
            int end = x + layout.status();
            drawRect(x + 79, y + 1, end, y + 5, base);
            drawRect(x + 79, y + 15, end, y + 17, base);
            drawRect(x + 79, y + 4, x + 81, y + 16, base);
            drawRect(end - 1, y + 4, end, y + 16, base);
            drawRect(x + 81, y + 5, end - 1, y + 15, 0x64111A27);
            drawRect(end, y + 1, right - 1, y + 17, base);
            drawRect(x + 1, y + 17, right - 1, bottom - 1, 0xCE11151C);
            int side = x + layout.side();
            int start = y + (net.minecraftforge.fml.common.Loader.isModLoaded("jei") ? 24 : 0);
            drawRect(side + 3, start + 2, side + 31, start + 102, 0xAD10151D);
            drawRect(side + 3, y + 129, side + 31, y + 157, 0xAD10151D);
            drawRect(x + 4, inv + 1, wide ? mid - 5 : right - 4, inv + 12, base);
            if (wide) {
                drawRect(mid + 5, inv + 1, right - 4, inv + 12, base);
            } else if (gridEnd < inv - 16) {
                drawRect(x + 4, inv - layout.reserve(), right - 4, inv - layout.reserve() + 11, 0xFFADB6C2);
            }
        }
        if ((mode & 1) == 0) {
            FRAME.frame(x, y, right, bottom, phase);
            return;
        }
        // Узкое окно сохраняет расположение панелей друг под другом.
        int cut = Math.max(gridEnd + 1, inv - 3);
        if (gridEnd < cut - 1 && wide) {
            drawRect(x + 1, gridEnd, right - 1, cut - 1, base);
        }
        // Закрываем остатки старого скоса под новой нижней рамкой.
        drawRect(x + 1, bottom - 4, right - 1, bottom, base);
        drawRect(x, cut, right, inv, 0xFF191B21);
        if (wide && !graphite()) {
            bevel(x, y, right, cut, true);
        } else {
            FRAME.frame(x, y, right, cut, phase);
        }
        if (wide) {
            drawRect(mid - 2, inv, mid + 2, bottom, 0xFF191B21);
            FRAME.frame(x, inv, mid - 2, bottom, phase);
            FRAME.frame(mid + 2, inv, right, bottom, phase);
        } else {
            FRAME.frame(x, inv, right, bottom, phase);
        }
    }

    private void frame(int x, int y, int right, int bottom, double phase) {
        if (!graphite()) {
            bevel(x, y, right, bottom, false);
            return;
        }
        int w = right - x;
        int h = bottom - y;
        int perimeter = 2 * (w + h);
        var tess = net.minecraft.client.renderer.Tessellator.getInstance();
        var buf = tess.getBuffer();
        GlStateManager.disableTexture2D();
        GlStateManager.shadeModel(org.lwjgl.opengl.GL11.GL_SMOOTH);
        for (int side = 0; side < 4; side++) {
            buf.begin(org.lwjgl.opengl.GL11.GL_QUAD_STRIP,
                net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_COLOR
            );
            switch (side) {
                case 0 -> edge(buf, x, y, 1, 0, w, 0, perimeter, phase);
                case 1 -> edge(buf, right, y, 0, 1, h, w, perimeter, phase);
                case 2 -> edge(buf, right, bottom, -1, 0, w, w + h, perimeter, phase);
                default -> edge(buf, x, bottom, 0, -1, h, 2 * w + h, perimeter, phase);
            }
            tess.draw();
        }
        GlStateManager.shadeModel(org.lwjgl.opengl.GL11.GL_FLAT);
        GlStateManager.enableTexture2D();
    }

}
