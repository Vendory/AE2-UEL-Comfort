/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client.layout;

/** Pixel coordinates are relative to the GUI origin, except offsets explicitly measured from the bottom. */
public record TerminalLayout(Panel panel, int rows, boolean wide) {

    public static final int SLOT = 18;
    public static final int WORK_PANEL = 183;
    public static final int DIVIDER = 179;
    public static final int INVENTORY_HEIGHT = 96;
    public static final int TITLE_FROM_BOTTOM = INVENTORY_HEIGHT - 3;
    public static final int SIDE = 197;
    public static final int STATUS = 170;
    public static final int EXTRA_ROWS = 4;
    private static final int BASE_WIDTH = 232;
    private static final int EXTRA_WIDTH = 9 * SLOT;

    public static TerminalLayout fit(Panel panel, int baseRows, int screenWidth, boolean jei) {
        int margin = jei ? 92 : 52;
        boolean wide = panel != Panel.STORAGE && screenWidth >= BASE_WIDTH + EXTRA_WIDTH + margin * 2;
        return new TerminalLayout(panel, baseRows + (wide ? EXTRA_ROWS : 0), wide);
    }

    public int columns() {
        return wide ? 18 : 9;
    }

    public int extra() {
        return wide ? EXTRA_WIDTH : 0;
    }

    public int width() {
        return BASE_WIDTH + extra();
    }

    public int side() {
        return SIDE + extra();
    }

    public int status() {
        return STATUS + extra();
    }

    // terminal.png has two transparent columns immediately before the upgrades panel.
    public int frameWidth() {
        return wide ? side() - 2 : 194;
    }

    public int reserve() {
        return panel.reserve;
    }

    public int workX() {
        return WORK_PANEL + panel.dx;
    }

    public int workY() {
        return reserve() + panel.dy;
    }

    public int slotOriginY(int height) {
        return height + panel.dy - (panel == Panel.CRAFTING ? 10 : 0);
    }

    public int craftingTop(int bottom) {
        return bottom - INVENTORY_HEIGHT - 1 + panel.dy + 14;
    }

    public int gridEnd() {
        return 35 + rows * SLOT;
    }

    public int lines(boolean pins) {
        return rows + (pins ? 0 : 1);
    }

    public int firstRow(boolean pins) {
        return pins ? 2 * SLOT : SLOT;
    }

    public int scrollCorrection(boolean pins) {
        return (pins ? 1 : 0) - (wide ? EXTRA_ROWS : 0);
    }

    public enum Panel {

        STORAGE(73, 0, 0),
        CRAFTING(73, -7, 12),
        PATTERNS(81, 0, 0);

        private final int reserve;
        private final int dx;
        private final int dy;

        Panel(int reserve, int dx, int dy) {
            this.reserve = reserve;
            this.dx = dx;
            this.dy = dy;
        }

    }

}
