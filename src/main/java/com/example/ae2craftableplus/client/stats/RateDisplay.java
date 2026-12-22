/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client.stats;

import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.Loader;

import java.util.List;
import java.util.Locale;

public final class RateDisplay {

    private static final long MIN_SPAN_MS = 3000L; // минимум данных для показа скорости

    private RateDisplay() { }

    /** Тонкий разделитель: у ChromaticTooltips «§8---» становится линией, без него рисуем зачёркнутыми пробелами. */
    public static String divider() {
        if (Loader.isModLoaded("chromatictooltips")) {
            return TextFormatting.DARK_GRAY + "---";
        }
        return TextFormatting.DARK_GRAY.toString() + TextFormatting.STRIKETHROUGH + "                    " +
            TextFormatting.RESET;
    }

    /**
     * Цвет количества по порядку величины: пусто, мало, обычно, много.
     *
     * @param c количество предметов в сети
     */
    public static TextFormatting countColor(long c) {
        return c == 0
            ? TextFormatting.RED
            : c < 64 ? TextFormatting.YELLOW : c < 10000 ? TextFormatting.AQUA : TextFormatting.LIGHT_PURPLE;
    }

    /**
     * Штатную строку AE2 «Items Stored: N» красим в ту же схему (если ключа или строки нет — ничего не происходит).
     *
     * @param tip строки подсказки, которые можно изменить на месте
     */
    public static void recolorStored(List<String> tip) {
        String label = I18n.format("gui.appliedenergistics2.StoredItems");
        for (int i = 0; i < tip.size(); i++) {
            String plain = TextFormatting.getTextWithoutFormattingCodes(tip.get(i));
            if (plain == null || !plain.startsWith(label + ":")) {
                continue;
            }
            String num = plain.substring(label.length() + 1).trim();
            long v = 0;
            try {
                v = Long.parseLong(num.replaceAll("[^0-9]", ""));
            } catch (NumberFormatException e) {
                return;
            }
            tip.set(i, TextFormatting.GOLD + label + ": " + countColor(v) + num);
            return;
        }
    }

    public static String rateLine(RateHistory.Reading reading, boolean settled) {
        if (!settled || reading == null) {
            return null;
        }
        long dt = reading.elapsed();
        String label = TextFormatting.GOLD + I18n.format("ae2craftableplus.tooltip.rate") + ": ";
        if (dt < MIN_SPAN_MS) {
            return label + TextFormatting.YELLOW + TextFormatting.ITALIC +
                I18n.format("ae2craftableplus.tooltip.counting");
        }
        long delta = reading.delta();
        double perMin = delta * 60000.0 / dt;

        TextFormatting color = perMin > 0
            ? TextFormatting.GREEN
            : perMin < 0 ? TextFormatting.RED : TextFormatting.GRAY;
        String arrow = perMin > 0 ? "\u25B2 " : perMin < 0 ? "\u25BC " : "\u25AC ";
        return label + color + (Math.abs(perMin) >= 1000 ? TextFormatting.BOLD : "") + arrow + fmt(perMin) +
            I18n.format("ae2craftableplus.tooltip.per_min") + TextFormatting.RESET + TextFormatting.GRAY + " " +
            I18n.format("ae2craftableplus.tooltip.over", span(dt));
    }

    /**
     * Заголовок блока. С ChromaticTooltips строка вида «§3-- Текст §3--» превращается в настоящий
     * разделитель с подписью (его DividerTextConverter). Без него рисуем то же зачёркнутыми пробелами.
     *
     * @param title локализованное название раздела
     */
    public static String header(String title) {
        if (Loader.isModLoaded("chromatictooltips")) {
            return TextFormatting.DARK_AQUA + "-- " + title + " " + TextFormatting.DARK_AQUA + "--" +
                TextFormatting.RESET;
        }
        String bar = TextFormatting.DARK_GRAY.toString() + TextFormatting.STRIKETHROUGH + "     " +
            TextFormatting.RESET;
        return bar + " " + TextFormatting.DARK_AQUA + title + TextFormatting.RESET + " " + bar;
    }

    private static String span(long ms) {
        long sec = ms / 1000L;
        return sec < 120
            ? I18n.format("ae2craftableplus.tooltip.sec", sec)
            : I18n.format("ae2craftableplus.tooltip.min", sec / 60L);
    }

    public static String fmt(double v) {
        double a = Math.abs(v);
        String sign = v > 0 ? "+" : v < 0 ? "-" : "";
        String num;
        if (a >= 1_000_000) {
            num = String.format(Locale.ROOT, "%.1fM", a / 1_000_000);
        } else if (a >= 1_000) {
            num = String.format(Locale.ROOT, "%.1fK", a / 1_000);
        } else if (a >= 10) {
            num = String.format(Locale.ROOT, "%.0f", a);
        } else {
            num = String.format(Locale.ROOT, "%.1f", a);
        }
        if (num.equals("0.0")) {
            return "±0";
        }
        return sign + num;
    }

}
