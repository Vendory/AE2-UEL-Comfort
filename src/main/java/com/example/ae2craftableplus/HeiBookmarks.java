/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Добавление закладок в HEI. Публичный {@code IBookmarkOverlay} только читает, поэтому всё идёт рефлексией
 * через {@code mezz.jei.Internal.getBookmarkList()}. Ссылок на классы mezz.* здесь нет: класс грузится и без HEI.
 *
 * <p>Путь A (HEI с группами закладок, сверено с исходниками HEI 13da414): все позиции плана кладутся в ОДНУ
 * новую {@code BookmarkGroup}, затем {@code BookmarkList.add(group, toFront)}. Так сделано намеренно:
 * {@code BookmarkList.add(BookmarkItem)} нормализует элемент через {@code BookmarkItem.copy()}, а копия не
 * переносит количество, и число, выставленное до {@code add}, терялось бы. {@code BookmarkGroup.addItem(item)}
 * кладёт элемент как есть (так же поступает сам HEI в {@code RecipeLayout.addToBookmarks}).
 *
 * <p>Путь B (старый HEI/JEI без BookmarkItem): устаревший {@code BookmarkList.add(Object)}, количество
 * задать нельзя ({@link Added#amountKept} = false).
 */
final class HeiBookmarks {

    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);

    private HeiBookmarks() { }

    /** ingredients: ItemStack или FluidStack; amounts: сколько надо (для жидкости в mB). Бросает при сбое. */
    static Added addGroup(List<Object> ingredients, List<Long> amounts) throws ReflectiveOperationException {
        Class<?> internal = Class.forName("mezz.jei.Internal");
        Object list = internal.getMethod("getBookmarkList").invoke(null);
        Added result = new Added();
        Class<?> itemClass;
        try {
            itemClass = Class.forName("mezz.jei.bookmarks.BookmarkItem");
        } catch (ClassNotFoundException old) {
            return addOld(list, ingredients, result);
        }
        Class<?> groupClass = Class.forName("mezz.jei.bookmarks.BookmarkGroup");
        Object group = groupClass.getConstructor(int.class)
            .newInstance(list.getClass().getMethod("nextId").invoke(list));
        Constructor<?> itemCtor = itemClass.getConstructor(Object.class);
        Method changeAmount = itemClass.getMethod("changeAmount", long.class);
        Method addItem = groupClass.getMethod("addItem", itemClass);
        for (int i = 0; i < ingredients.size(); i++) {
            try {
                Object item = itemCtor.newInstance(ingredients.get(i));
                long amount = amounts.get(i).longValue();
                // changeAmount(delta) на свежем элементе (amount = 0) даёт ровно delta.
                if (amount > 0) {
                    changeAmount.invoke(item, amount);
                }
                addItem.invoke(group, item);
                result.items++;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
                LOG.warn("CraftTree: bookmark not created: {}", ingredients.get(i), t);
            }
        }
        if (result.items == 0) {
            return result;
        }
        Method add = list.getClass().getMethod("add", groupClass, boolean.class);
        add.invoke(list, group, toFront());
        enableOverlay();
        return result;
    }

    private static Added addOld(Object list, List<Object> ingredients, Added result)
        throws ReflectiveOperationException {
        Method add = list.getClass().getMethod("add", Object.class);
        result.amountKept = false;
        for (Object ingredient : ingredients) {
            try {
                add.invoke(list, ingredient);
                result.items++;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
                LOG.warn("CraftTree: bookmark (legacy path) not created: {}", ingredient, t);
            }
        }
        if (result.items > 0) {
            enableOverlay();
        }
        return result;
    }

    /**
     * Если оверлей закладок выключен, включаем его, как это делает сам HEI после добавления закладки
     * (RecipeBookmarkButton.mousePressed): иначе добавленные закладки не видны, пока их не включат вручную.
     * Переключаем только когда HEI в целом включён ({@code isOverlayEnabled}) и выключен именно флаг закладок:
     * {@code toggleBookmarkEnabled} инвертирует флаг, и при выключенном всём оверлее инверсия выключила бы закладки.
     */
    private static void enableOverlay() {
        try {
            Class<?> config = Class.forName("mezz.jei.config.Config");
            boolean hei = Boolean.TRUE.equals(config.getMethod("isOverlayEnabled").invoke(null));
            boolean bookmarks = Boolean.TRUE.equals(config.getMethod("isBookmarkOverlayEnabled").invoke(null));
            if (hei && !bookmarks) {
                config.getMethod("toggleBookmarkEnabled").invoke(null);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            LOG.debug("CraftTree: bookmark overlay not enabled (different HEI version?)", t);
        }
    }

    /** Настройка HEI «добавлять закладки в начало»; не нашли: в конец. */
    private static boolean toFront() {
        try {
            Object v = Class.forName("mezz.jei.config.Config").getMethod("isAddingBookmarksToFront").invoke(null);
            return Boolean.TRUE.equals(v);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            LOG.debug("HEI bookmark ordering unavailable, appending items", t);
            return false;
        }
    }

    static final class Added {

        int items;
        boolean amountKept = true;

    }

}
