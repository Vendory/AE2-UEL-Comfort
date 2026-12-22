/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.client.me.ItemRepo;
import appeng.client.me.SlotME;
import com.example.ae2craftableplus.client.stats.RateDisplay;
import com.example.ae2craftableplus.client.stats.RateHistory;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Periodic samples use AE2 changes, with a full baseline on open and a fallback for other GUIs. */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = CraftablePlus.MODID)
public final class RateTooltip {

    private static final long RECONCILE_MS = 30_000L;
    private static final long CHECK_FAST_MS = 250L; // опрос списка, пока он докачивается
    private static final long SAMPLE_MS = 1000L; // период замера после того, как список устоялся
    private static final long SETTLE_QUIET_MS = 500L; // список не менялся по размеру: считаем загруженным
    private static final long SETTLE_MAX_MS = 3000L; // но не ждём дольше

    private static final long STALE_MS = 600000L; // история старше 10 минут после закрытия не хранится

    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);
    private static final RateHistory<Key> HISTORY = new RateHistory<>(60);
    private static final Map<Key, Long> CUR = new HashMap<>();
    private static final Map<Key, Long> changes = new HashMap<>();

    private static WeakReference<Object> source = new WeakReference<>(null);
    private static GuiScreen screen;
    private static long lastFull;
    private static long closedAt;

    private static boolean active; // открыт терминал
    private static boolean settled; // список загружен, замеры идут
    private static long openedAt;
    private static long lastCheck;
    private static long lastChange;
    private static int lastSize;

    private static Field repoField;
    private static boolean reflectFailed;

    private RateTooltip() { }

    /**
     * AE2 has already merged this packet into the repository. Never retain its mutable stacks.
     *
     * @param gui terminal that received the packet
     * @param updates changed network stacks
     */
    public static void updated(Object gui, List<IAEItemStack> updates) {
        if (Minecraft.getMinecraft().currentScreen != gui) {
            return;
        }
        if (source.get() != gui) {
            source = new WeakReference<>(gui);
        }
        if (screen != gui || lastFull == 0) {
            return;
        }
        try {
            for (IAEItemStack item : updates) {
                if (item == null) {
                    continue;
                }
                Key key = key(item.getDefinition(), true);
                if (key != null) {
                    changes.put(key, item.isMeaningful() ? item.getStackSize() : null);
                }
            }
        } catch (RuntimeException error) {
            lastFull = 0;
            changes.clear();
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        GuiScreen cur = Minecraft.getMinecraft().currentScreen;
        long now = System.currentTimeMillis();
        if (screen != cur && screen != null) {
            active = settled = false;
            CUR.clear();
            changes.clear();
            screen = null;
            closedAt = now;
        }
        if (!isMonitorable(cur)) {
            if (closedAt != 0 && now - closedAt > STALE_MS) {
                HISTORY.clear();
                closedAt = 0;
            }
            return;
        }
        if (!active) {
            active = true;
            screen = cur;
            openedAt = lastChange = now;
            lastSize = -1;
            lastFull = lastCheck = 0;
        }
        if (now - lastCheck < (settled ? SAMPLE_MS : CHECK_FAST_MS)) {
            return;
        }
        lastCheck = now;
        boolean full = lastFull == 0 || source.get() != cur || reflectFailed || now - lastFull >= RECONCILE_MS;
        if (full) {
            if (!refresh(cur)) {
                return;
            }
            lastFull = now;
        } else {
            changes.forEach((key, count) -> {
                if (count == null) {
                    CUR.remove(key);
                } else {
                    CUR.put(key, count);
                }
            });
        }
        if (!settled) {
            if (CUR.size() != lastSize) {
                lastSize = CUR.size();
                lastChange = now;
            }
            if ((CUR.isEmpty() || now - lastChange < SETTLE_QUIET_MS) && now - openedAt < SETTLE_MAX_MS) {
                changes.clear();
                return;
            }
            settled = true;
            if (now - closedAt > STALE_MS || !HISTORY.similar(CUR)) {
                HISTORY.clear();
            }
            full = true;
        }
        if (full) {
            HISTORY.reconcile(CUR, now);
        } else {
            HISTORY.sample(changes, now);
        }
        changes.clear();
    }

    private static boolean isMonitorable(GuiScreen screen) {
        return TerminalGui.is(screen);
    }

    private static boolean refresh(GuiScreen gui) {
        Map<Key, Long> snapshot = new HashMap<>();
        try {
            for (IAEItemStack item : items(gui)) {
                if (item == null || !item.isMeaningful()) {
                    continue;
                }
                Key key = key(item.getDefinition(), true);
                if (key != null) {
                    snapshot.put(key, item.getStackSize());
                }
            }
        } catch (RuntimeException e) {
            return false;
        }
        CUR.clear();
        CUR.putAll(snapshot);
        return true;
    }

    static IItemList<IAEItemStack> networkItems(GuiScreen gui) {
        if (!reflectFailed) {
            try {
                // поле кэшируем, но только пока оно подходит к классу экрана: у AE2-терминала и у
                // беспроводного (GuiWCT/GuiWPT) поле repo объявлено в разных классах
                if (repoField == null || !repoField.getDeclaringClass().isInstance(gui)) {
                    repoField = find(gui.getClass(), ItemRepo.class);
                }
                ItemRepo repo = (ItemRepo) repoField.get(gui);
                return repo == null ? null : repo.getList();
            } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
                reflectFailed = true;
                LOG.warn("RateTooltip: reflection failed, using visible slots only", t);
            }
        }
        return null;
    }

    private static Iterable<IAEItemStack> items(GuiScreen gui) {
        IItemList<IAEItemStack> all = networkItems(gui);
        if (all != null) {
            return all;
        }
        // запасной путь: только предметы, видимые в слотах терминала
        List<IAEItemStack> out = new ArrayList<IAEItemStack>();
        for (Slot slot : ((GuiContainer) gui).inventorySlots.inventorySlots) {
            if (slot instanceof SlotME) {
                IAEItemStack a = ((SlotME) slot).getAEStack();
                if (a != null) {
                    out.add(a);
                }
            }
        }
        return out;
    }

    private static Field find(Class<?> start, Class<?> type) throws NoSuchFieldException {
        for (Class<?> c = start; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (type.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    return f;
                }
            }
        }
        throw new NoSuchFieldException(type.getName());
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (!active || !isMonitorable(Minecraft.getMinecraft().currentScreen)) {
            return;
        }
        List<String> tip = event.getToolTip();
        RateDisplay.recolorStored(tip);
        if (ChromaticCompat.registered) {
            return; // с ChromaticTooltips блок выводится отдельной секцией (ChromaticCompat)
        }
        List<String> block = blockLines(event.getItemStack());
        if (block.isEmpty()) {
            return;
        }
        tip.add(RateDisplay.header(I18n.format("ae2craftableplus.tooltip.header")));
        tip.addAll(block);
    }

    /** Строки блока «Сеть МЭ» для предмета: количество и скорость. Пустой список, если показывать нечего. */
    static List<String> blockLines(ItemStack stack) {
        List<String> block = new ArrayList<String>(2);
        if (!active || !isMonitorable(Minecraft.getMinecraft().currentScreen)) {
            return block;
        }
        Key k = key(stack, false);
        if (k == null) {
            return block;
        }
        // «в МЭ: N» сразу из последнего опроса; «0» для отсутствующих — только когда список загружен
        Long count = CUR.get(k);
        if (count != null || (settled && !reflectFailed)) {
            long c = count == null ? 0L : count;
            block.add(TextFormatting.GOLD + I18n.format("ae2craftableplus.tooltip.stored") + ": " +
                    RateDisplay.countColor(c) + String.format(Locale.US, "%,d", c).replace(',', ' ')
            );
        }
        String rate = RateDisplay.rateLine(HISTORY.read(k), settled);
        if (rate != null) {
            block.add(rate);
        }
        return block;
    }

    private static Key key(ItemStack s, boolean snapshot) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        ResourceLocation rn = s.getItem().getRegistryName();
        if (rn == null) {
            return null;
        }
        NBTTagCompound tag = s.getTagCompound();
        return new Key(rn, s.getMetadata(), s.getItemDamage(), snapshot && tag != null ? tag.copy() : tag);
    }

    private record Key(ResourceLocation id, int meta, int damage, NBTTagCompound tag) { }

}
