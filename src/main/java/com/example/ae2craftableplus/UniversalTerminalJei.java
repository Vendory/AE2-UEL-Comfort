/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.container.implementations.ContainerWirelessCraftingTerminal;
import appeng.container.implementations.ContainerWirelessTerm;
import appeng.container.interfaces.IInventorySlotAware;
import com.example.ae2craftableplus.recipes.PatternRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.config.Constants;
import mezz.jei.transfer.RecipeTransferErrorInternal;
import mezz.jei.transfer.RecipeTransferErrorTooltip;

import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * «Плюсик» JEI во вкладке «Хранение» универсального терминала: запоминает рецепт и просит сервер открыть
 * вкладку «Шаблоны», дальше работает {@link PatternTransfer}. Обычные беспроводные терминалы AE2 не затрагиваются.
 */
@JEIPlugin
public class UniversalTerminalJei implements IModPlugin {

    /**
     * Общая логика «+» для обработчика выше: запомнить рецепт и переключить на «Шаблоны».
     * Возвращает null, если «+» доступен или выполнен, иначе ошибку для JEI.
     *
     * @param container открытый контейнер терминала
     * @param layout раскладка выбранного рецепта JEI
     * @param player игрок, выбравший рецепт
     * @param doTransfer при false выполняется только проверка доступности
     * @param expected класс контейнера, для которого зарегистрирован обработчик
     */
    public static IRecipeTransferError transfer(Container container, IRecipeLayout layout, EntityPlayer player,
        boolean doTransfer, Class<?> expected
    ) {
        String type = layout.getRecipeCategory().getUid();
        if (container.getClass() != expected ||
            !(container instanceof IInventorySlotAware) ||
            type.equals(VanillaRecipeCategoryUid.INFORMATION) ||
            type.equals(VanillaRecipeCategoryUid.FUEL)) {
            return RecipeTransferErrorInternal.INSTANCE;
        }
        ItemStack st = TerminalSlots.stack(player, ((IInventorySlotAware) container).getInventorySlot(),
            ((IInventorySlotAware) container).isBaubleSlot()
        );
        if (!(st.getItem() instanceof UniversalTerminalItem)) {
            return RecipeTransferErrorInternal.INSTANCE; // не наш терминал
        }
        if (doTransfer
            ? !PatternTransfer.start(container, player, PatternRecipe.capture(layout))
            : !PatternRecipe.supported(layout)) {
            return new RecipeTransferErrorTooltip(I18n.format("ae2craftableplus.jei.unsupported"));
        }
        return null;
    }

    static boolean canSend(Object layout) {
        return PatternRecipe.supported((IRecipeLayout) layout);
    }

    static void send(Object layout, Container container, EntityPlayer player) {
        PatternTransfer.start(container, player, PatternRecipe.capture((IRecipeLayout) layout));
    }

    @Override
    public void register(IModRegistry registry) {
        // Окно хранения (на всякий случай) и крафтовый терминал. В крафтовом обычные рецепты крафта
        // по-прежнему кладёт в сетку сам AE2 (его обработчик ищется раньше), а остальные рецепты идут сюда.
        registry.getRecipeTransferRegistry()
            .addRecipeTransferHandler(new StorageHandler<ContainerWirelessTerm>(ContainerWirelessTerm.class),
                Constants.UNIVERSAL_RECIPE_TRANSFER_UID
            );
        registry.getRecipeTransferRegistry()
            .addRecipeTransferHandler(new StorageHandler<
                    ContainerWirelessCraftingTerminal>(ContainerWirelessCraftingTerminal.class),
                Constants.UNIVERSAL_RECIPE_TRANSFER_UID
            );
    }

    private static final class StorageHandler<T extends Container & IInventorySlotAware> implements IRecipeTransferHandler<
            T> {

        private final Class<T> cls;

        StorageHandler(Class<T> cls) {
            this.cls = cls;
        }

        @Override
        public Class<T> getContainerClass() {
            return cls;
        }

        @Nullable
        @Override
        public IRecipeTransferError transferRecipe(@Nonnull T container, IRecipeLayout layout,
            @Nonnull EntityPlayer player, boolean maxTransfer, boolean doTransfer
        ) {
            return transfer(container, layout, player, doTransfer, cls);
        }

    }

}
