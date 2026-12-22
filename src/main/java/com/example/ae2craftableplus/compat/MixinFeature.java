/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.compat;

/** Только необязательные интеграции. Зависимые вмешательства включаются одной группой. */
public enum MixinFeature {

    LAYOUT("terminalLayout",
        "Wide universal terminal, styles and order pins (client). Disable for the native AE2 layout."
    ),
    INTERFACE_EDGE("interfaceEdge", "Trim the universal interface terminal's bottom border (client)."),
    PATTERN_COUNT("patternCount", "Include ME stock in the blank pattern slot counter (client)."),
    RETURN_TAB("returnToTab", "Return to the original universal terminal tab after ordering (server)."),
    ORDERS("orderTracking", "Track submitted, completed and cancelled orders for the pins (server).");

    public final String key;
    public final String description;

    MixinFeature(String key, String description) {
        this.key = key;
        this.description = description;
    }

    static MixinFeature forMixin(String name) {
        return switch (name.substring(name.lastIndexOf('.') + 1)) {
            case "TerminalGridMixin", "GridTitleMixin", "PinScrollMixin" -> LAYOUT;
            case "InterfaceEdgeMixin" -> INTERFACE_EDGE;
            case "PatternCountMixin" -> PATTERN_COUNT;
            case "TerminalReturnMixin" -> RETURN_TAB;
            case "OrderSubmitMixin", "OrderFinishMixin" -> ORDERS;
            default -> null;
        };
    }

}
