/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Loader;

import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.Supplier;

/** Необязательная связь с ChromaticTooltips. Без мода остаётся серебристая рамка. */
final class ChromaticPalette {

    private static final String ROOT = "com.slprime.chromatictooltips.";

    private static boolean enabled = Loader.isModLoaded("chromatictooltips");
    private static Method target;
    private static Method source;
    private static Field hue;
    private static Field saturation;
    private static Field secondHue;
    private static Field secondSaturation;

    private ItemStack last = ItemStack.EMPTY;
    private Supplier<?> palette;
    private long nextSample;
    private int first;
    private int second;
    private long previousFrame;

    private final double[] tones = new double[6];

    private double tint;

    // Смешиваем палитры один раз за кадр. При быстром движении начинаем с текущего оттенка.
    void advance(long now) {
        double step = previousFrame == 0 ? 1 : 1 - Math.exp(-(now - previousFrame) / 95_000_000.0);
        previousFrame = now;
        boolean colored = enabled && first != 0;
        if (colored) {
            for (int i = 0; i < tones.length; i++) {
                int target = ((i < 3 ? first : second) >>> (i % 3 * 8)) & 255;
                tones[i] += (target - tones[i]) * (tint < 0.001 ? 1 : step);
            }
        }
        tint += ((colored ? 1 : 0) - tint) * step;
    }

    private static void connect() throws ReflectiveOperationException {
        Class<?> type = Class.forName(ROOT + "api.TooltipTarget");
        target = type.getMethod("ofItem", ItemStack.class);
        source = Class.forName(ROOT + "util.color.ItemColorExtractor").getMethod("getSource", type);
        Class<?> colors = Class.forName(ROOT + "util.color.TooltipPalette");
        hue = colors.getField("primaryH");
        saturation = colors.getField("primaryS");
        secondHue = colors.getField("secondaryH");
        secondSaturation = colors.getField("secondaryS");
    }

    void sample(ItemStack stack) {
        if (!enabled || stack.isEmpty()) {
            last = ItemStack.EMPTY;
            palette = null;
            first = second = 0;
            return;
        }
        try {
            long now = System.nanoTime();
            if (!ItemStack.areItemsEqual(last, stack) || !ItemStack.areItemStackTagsEqual(last, stack)) {
                if (source == null) {
                    connect();
                }
                last = stack.copy();
                palette = (Supplier<?>) source.invoke(null, target.invoke(null, last));
                first = second = 0;
            } else if (now < nextSample) {
                return;
            }
            // Обновляем цвет анимированных предметов не чаще 20 раз в секунду.
            nextSample = now + 50_000_000L;
            Object colors = palette == null ? null : palette.get();
            if (colors != null) {
                first = Color.HSBtoRGB(hue.getFloat(colors) / 360F, saturation.getFloat(colors) * 0.8F, 1F);
                second = Color.HSBtoRGB(secondHue.getFloat(colors) / 360F, secondSaturation.getFloat(colors) * 0.8F, 1F
                );
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
            enabled = false;
            first = second = 0;
            org.apache
                .logging
                .log4j
                .LogManager
                .getLogger(CraftablePlus.MODID)
                .warn("Палитра ChromaticTooltips недоступна, оставлена серебристая рамка", ex);
        }
    }

    int color(double distance, int brightness) {
        if (tint < 0.001) {
            return brightness << 16 | (brightness + 8) << 8 | (brightness + 19);
        }
        double t = Math.min(distance, 1 - distance) * 2;
        int rgb = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int i = shift / 8;
            double color = (tones[i] + (tones[i + 3] - tones[i]) * t) * (brightness + 18) / 255;
            int silver = brightness + (i == 0 ? 19 : i == 1 ? 8 : 0);
            rgb |= (int) Math.round(silver + (color - silver) * tint) << shift;
        }
        return rgb;
    }

}
