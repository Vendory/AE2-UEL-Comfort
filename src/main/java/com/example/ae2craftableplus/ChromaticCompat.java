/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import com.example.ae2craftableplus.compat.chromatic.PatternPreview;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Function;

/**
 * Подключение к ChromaticTooltips без зависимости на этапе компиляции: его интерфейс ITooltipEnricher
 * реализуется через java.lang.reflect.Proxy, а TooltipLines собирается рефлексией. Блок «Сеть МЭ» получает
 * свою секцию тултипа (с заголовком и разделителями мода) вместо обычных строк ItemTooltipEvent.
 * Вызывается только на клиенте и только если ChromaticTooltips загружен.
 */
final class ChromaticCompat {

    private static final String API = "com.slprime.chromatictooltips.api.";
    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);

    /** true, если секция зарегистрирована: тогда RateTooltip не дублирует строки в ItemTooltipEvent. */
    static boolean registered;

    private static boolean warnedBuild;
    private static boolean warnedPreview;

    private ChromaticCompat() { }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    static void init() {
        try {
            final Class<?> enricherCls = Class.forName(API + "ITooltipEnricher");
            final Class<?> placeCls = Class.forName(API + "EnricherPlace");
            final Class<?> modifierCls = Class.forName(API + "TooltipModifier");
            final Class<?> linesCls = Class.forName(API + "TooltipLines");
            final Class<?> contextCls = Class.forName(API + "TooltipContext");
            final Class<?> registryCls = Class.forName("com.slprime.chromatictooltips.TooltipRegistry");

            final Object place = Enum.valueOf((Class<Enum>) placeCls, "BODY");
            final EnumSet<?> mode = EnumSet.of(Enum.valueOf((Class<Enum>) modifierCls, "NONE"));
            final Method getItem = contextCls.getMethod("getItem");
            final Method header = linesCls.getMethod("header", String.class);
            final Method line = linesCls.getMethod("line", String.class);

            Method add = registryCls.getMethod("addEnricherAfter", String.class, enricherCls);
            Object network = enricher(enricherCls, place, mode, "ae2craftableplus:me",
                context -> build(context, getItem, linesCls, header, line)
            );
            add.invoke(null, "oreDictionary", network);
            registered = true;
            LOG.info("ChromaticTooltips found: ME block registered as a tooltip section");

            // An incompatible component API must not disable the existing network section.
            try {
                PatternPreview preview = new PatternPreview(linesCls);
                Object patterns = enricher(enricherCls, place, mode.clone(), "ae2craftableplus:pattern", context -> {
                    try {
                        return preview.build((ItemStack) getItem.invoke(context));
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                        if (!warnedPreview) {
                            warnedPreview = true;
                            LOG.warn("ChromaticTooltips: cannot read the hovered pattern", error);
                        }
                        return null;
                    }
                });
                add.invoke(null, "ae2craftableplus:me", patterns);
                LOG.info("ChromaticTooltips: AE2 pattern preview registered");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                LOG.warn("ChromaticTooltips: pattern preview unavailable, keeping AE2's tooltip", error);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            registered = false;
            LOG.warn("ChromaticTooltips integration failed, using plain tooltip lines", t);
        }
    }

    private static Object enricher(Class<?> type, Object place, EnumSet<?> mode, String id,
        Function<Object, Object> build
    ) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
            (proxy, method, args) -> switch (method.getName()) {
                case "sectionId", "toString" -> id;
                case "place" -> place;
                case "mode" -> mode;
                case "build" -> build.apply(args[0]);
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> null;
            }
        );
    }

    private static Object build(Object context, Method getItem, Class<?> linesCls, Method header, Method line) {
        try {
            ItemStack stack = (ItemStack) getItem.invoke(context);
            List<String> block = RateTooltip.blockLines(stack);
            if (block.isEmpty()) {
                return null;
            }
            Object lines = linesCls.getConstructor().newInstance();
            header.invoke(lines, TextFormatting.AQUA + I18n.format("ae2craftableplus.tooltip.header"));
            for (String s : block) {
                line.invoke(lines, s);
            }
            return lines;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            if (!warnedBuild) {
                warnedBuild = true;
                LOG.warn("ChromaticTooltips: cannot build the ME tooltip section", t);
            }
            return null;
        }
    }

}
