/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.hotbar;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.helpers.WirelessTerminalGuiObject;
import appeng.me.helpers.PlayerSource;
import com.example.ae2craftableplus.CraftablePlus;
import com.example.ae2craftableplus.terminal.TerminalSelector;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

public final class RestockTransfer {

    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger(CraftablePlus.MODID
    );
    /** Сколько энергии AE стоит один предмет, и минимум за одно пополнение. */
    private static final double POWER_PER_ITEM = 0.1D;
    private static final double POWER_MIN = 0.5D;

    private RestockTransfer() { }

    // Подробности нужны только при проверке через runClient.
    public static void trace(String message, Object... args) {
        if (Boolean.getBoolean("ae2cp.debugRestock")) {
            LOG.info("Restock: " + message, args);
        }
    }

    public static void refill(EntityPlayerMP p, int slot, ItemStack snapshot, int need) {
        trace("проверка сети, слот {}, нужно {}", slot, need);
        if (need <= 0) {
            return;
        }

        var selected = TerminalSelector.find(p, false);
        if (selected != null) {
            transfer(p, slot, snapshot, need, selected.host());
        }
    }

    /**
     * И пополнение, и захват блока используют одну проверку энергии и возврата остатка.
     *
     * @param p игрок, от имени которого запрашиваются предметы
     * @param slot индекс целевого слота в инвентаре игрока
     * @param snapshot образец предмета до расходования
     * @param need максимальное количество для извлечения
     * @param obj терминал, предоставляющий доступ к сети и энергии
     */
    public static void transfer(EntityPlayerMP p, int slot, ItemStack snapshot, int need, WirelessTerminalGuiObject obj
    ) {
        int max = snapshot.getMaxStackSize();
        IItemStorageChannel ch = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class);
        ItemStack ask = snapshot.copy();
        ask.setCount(need);
        IAEItemStack req = ch.createStack(ask);
        if (req == null) {
            return;
        }
        PlayerSource src = new PlayerSource(p, obj);
        // 1) проверка: сколько сеть может отдать
        IAEItemStack sim = obj.getInventory(ch).extractItems(req.copy(), Actionable.SIMULATE, src);
        if (sim == null || sim.getStackSize() <= 0) {
            trace("сеть не разрешила извлечение или нет предмета {}", ask);
            return;
        }
        long can = Math.min(sim.getStackSize(), need);
        // 2) энергия терминала
        double cost = Math.max(POWER_MIN, can * POWER_PER_ITEM);
        if (obj.extractAEPower(cost, Actionable.SIMULATE, PowerMultiplier.CONFIG) < cost) {
            trace("не хватает заряда терминала, нужно {}", cost);
            return;
        }
        // 3) настоящее извлечение ровно can штук
        IAEItemStack want = req.copy();
        want.setStackSize(can);
        IAEItemStack got = obj.getInventory(ch).extractItems(want, Actionable.MODULATE, src);
        if (got == null || got.getStackSize() <= 0) {
            return;
        }
        obj.extractAEPower(cost, Actionable.MODULATE, PowerMultiplier.CONFIG);
        ItemStack out = got.createItemStack();

        // 4) кладём ровно в свободное место слота, остаток отдаём обратно в сеть
        ItemStack now = p.inventory.getStackInSlot(slot);
        if (now.isEmpty()) {
            int put = Math.min(out.getCount(), max);
            ItemStack placed = out.copy();
            placed.setCount(put);
            p.inventory.setInventorySlotContents(slot, placed);
            out.shrink(put);
        } else if (sameStack(now, out)) {
            int put = Math.min(out.getCount(), now.getMaxStackSize() - now.getCount());
            if (put > 0) {
                now.grow(put);
                out.shrink(put);
            }
        }
        if (!out.isEmpty()) {
            IAEItemStack rest = got.copy();
            rest.setStackSize(out.getCount());
            IAEItemStack left = obj.getInventory(ch).injectItems(rest, Actionable.MODULATE, src);
            if (left != null && left.getStackSize() > 0) {
                // Это возврат из сети, а не нажатие Q. Не вызываем ItemTossEvent во время обхода планов.
                p.entityDropItem(left.createItemStack(), 0.0F);
            }
        }
        p.inventory.markDirty();
        trace("после пополнения в слоте {} лежит {}", slot, p.inventory.getStackInSlot(slot));
        // Окно -2 обновляет инвентарь без анимации подбора. Обычная синхронизация увидит уже тот же размер.
        if (slot < 9) {
            p.connection.sendPacket(new net.minecraft.network.play.server.SPacketSetSlot(-2, slot,
                p.inventory.getStackInSlot(slot)
            ));
        }
        p.inventoryContainer.detectAndSendChanges();
    }

    public static boolean sameStack(ItemStack a, ItemStack b) {
        return ItemStack.areItemsEqual(a, b) && ItemStack.areItemStackTagsEqual(a, b);
    }

}
