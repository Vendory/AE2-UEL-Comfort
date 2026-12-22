/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.networking.crafting.ICraftingGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.storage.data.IAEItemStack;
import appeng.container.implementations.ContainerCraftConfirm;
import com.example.ae2craftableplus.CpuData.Entry;
import com.example.ae2craftableplus.CpuData.Snap;
import com.example.ae2craftableplus.cpu.CpuSelection;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Серверная половина таблицы CPU: пока у игрока открыто окно плана крафта (AE2, WCT или WPT), собирает
 * список ВСЕХ CPU его сети (AE2 присылает в это окно только свободные) и шлёт его этому игроку пакетом
 * {@link PacketCpuSnapshot}. Пакет уходит при открытии окна, при любом изменении и повтором раз в секунду.
 *
 * <p>Откуда берётся вызов (переключается в config/ae2craftableplus.cfg, serverMixin):
 * <ul>
 *   <li>serverMixin=true: миксин в ContainerCraftConfirm#detectAndSendChanges зовёт
 *       {@link #onContainerUpdate} сразу после того, как AE2 обновил окно. Если миксин по какой-то причине не
 *       применился, ни разу не вызванный, работает запасной путь ниже.</li>
 *   <li>serverMixin=false (или миксин не применился): обработчик тика игрока. Классы AE2 не патчатся,
 *       данные приходят на тик позже.</li>
 * </ul>
 * Свои пакеты ходят только игроку с открытым окном и только про его же сеть.
 */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID)
public final class CpuSync {

    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);

    /** Как часто собираем снимок, в тиках. */
    private static final int REFRESH_TICKS = 5;
    /** Столько тиков после открытия окна пересобираем каждый тик (список выбора в контейнере заполняется не мгновенно). */
    private static final int WARMUP_TICKS = 5;
    /** Неизменившийся снимок всё равно повторяем так часто, в тиках: клиент считает старый снимок устаревшим. */
    private static final int HEARTBEAT_TICKS = 20;

    private static final Map<EntityPlayerMP, Sent> SENT = new WeakHashMap<EntityPlayerMP, Sent>();

    /** Нумерации по сетям, чтобы во второй сети номера тоже шли с 1 (только серверный поток). */
    private static final Map<IGrid, Numbering> NUMBERS = new WeakHashMap<IGrid, Numbering>();

    static SimpleNetworkWrapper net;

    /** Миксин хоть раз отработал для окна плана: запасной путь через тик игрока отключается. */
    private static volatile boolean mixinHit;

    private static boolean warnedBuild;
    private static boolean loggedFirstSnap;

    private CpuSync() { }

    static void init() {
        net = NetworkRegistry.INSTANCE.newSimpleChannel(CraftablePlus.MODID);
        net.registerMessage(PacketCpuSnapshot.Handler.class, PacketCpuSnapshot.class, 0, Side.CLIENT);
        net.registerMessage(PacketSwitchTab.Handler.class, PacketSwitchTab.class, 1, Side.SERVER);
        net.registerMessage(PacketOpenTerminal.Handler.class, PacketOpenTerminal.class, 2, Side.SERVER);
        net.registerMessage(PacketSettings.Handler.class, PacketSettings.class, 3, Side.SERVER);
        net.registerMessage(PacketHotbarCounts.Handler.class, PacketHotbarCounts.class, 4, Side.CLIENT);
        net.registerMessage(PacketPickBlock.Handler.class, PacketPickBlock.class, 5, Side.SERVER);
        net.registerMessage(PacketOrderPins.Handler.class, PacketOrderPins.class, 6, Side.CLIENT);
        net.registerMessage(PacketPinAction.Handler.class, PacketPinAction.class, 7, Side.SERVER);
        net.registerMessage(PacketPatternAmount.Handler.class, PacketPatternAmount.class, 8, Side.SERVER);
        net.registerMessage(PacketPatternReady.Handler.class, PacketPatternReady.class, 9, Side.CLIENT);
        LOG.info("CpuSync: CPU snapshot source: {} (config/ae2craftableplus.cfg, serverMixin)",
            Cfg.serverMixin() ? "ContainerCraftConfirm mixin, fallback: player tick" : "player tick"
        );
    }

    // вызовы

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (net == null ||
            !Cfg.cpuTable() ||
            event.phase != TickEvent.Phase.END ||
            event.side != Side.SERVER ||
            !(event.player instanceof EntityPlayerMP)) {
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) event.player;
        Container c = player.openContainer;
        if (c instanceof ContainerCraftConfirm) {
            if (!mixinHit) {
                process(player, c);
            }
        } else {
            Sent st = SENT.get(player);
            if (st != null) {
                st.windowId = -1;
            }
        }
    }

    /**
     * Зовётся из миксина после ContainerCraftConfirm#detectAndSendChanges.
     *
     * @param c контейнер, для которого завершилось обновление
     */
    public static void onContainerUpdate(Container c) {
        try {
            if (net == null || !Cfg.cpuTable() || !(c instanceof ContainerCraftConfirm)) {
                return;
            }
            if (((ContainerCraftConfirm) c).getInventoryPlayer().player instanceof EntityPlayerMP player &&
                player.openContainer == c) {
                if (!mixinHit) {
                    LOG.info("CpuSync: ContainerCraftConfirm mixin is active");
                }
                mixinHit = true;
                process(player, c);
            }
        } catch (RuntimeException | LinkageError t) {
            if (!warnedBuild) {
                warnedBuild = true;
                LOG.warn("CpuSync: crafting plan window hook failed", t);
            }
        }
    }

    // сбор и отправка

    private static void process(EntityPlayerMP player, Container c) {
        try {
            Sent st = SENT.get(player);
            if (st == null) {
                st = new Sent();
                SENT.put(player, st);
            }
            if (st.windowId != c.windowId) {
                st.windowId = c.windowId;
                st.last = null;
                st.openTicks = 0;
            }
            if (st.openTicks++ >= WARMUP_TICKS && player.ticksExisted % REFRESH_TICKS != 0) {
                return;
            }
            Snap snap = build(c);
            if (snap == null) {
                return;
            }
            byte[] bytes = encode(snap);
            if (st.last != null &&
                Arrays.equals(bytes, st.last) &&
                player.ticksExisted - st.lastTick < HEARTBEAT_TICKS) {
                return;
            }
            st.last = bytes;
            st.lastTick = player.ticksExisted;
            net.sendTo(new PacketCpuSnapshot(bytes), player);
        } catch (RuntimeException | LinkageError t) {
            if (!warnedBuild) {
                warnedBuild = true;
                LOG.warn("CpuSync: failed to collect or send the CPU list, the table will not be shown", t);
            }
        }
    }

    private static byte[] encode(Snap snap) {
        ByteBuf buf = Unpooled.buffer();
        try {
            snap.write(buf);
            byte[] bytes = new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return bytes;
        } finally {
            buf.release();
        }
    }

    private static Snap build(Container container) {
        if (!(container instanceof ContainerCraftConfirm)) {
            return null;
        }
        Object target = ((ContainerCraftConfirm) container).getTarget();
        if (!(target instanceof IActionHost)) {
            return null;
        }
        IGridNode node = ((IActionHost) target).getActionableNode();
        IGrid grid = node == null ? null : node.getGrid();
        if (grid == null) {
            return null;
        }
        ICraftingGrid cc = grid.getCache(ICraftingGrid.class);
        CpuSelection selectable = CpuSelection.read((ContainerCraftConfirm) container);
        Numbering numbering = NUMBERS.get(grid);
        if (numbering == null) {
            numbering = new Numbering();
            NUMBERS.put(grid, numbering);
        }

        List<Entry> list = new ArrayList<Entry>();
        for (ICraftingCPU cpu : cc.getCpus()) {
            try {
                list.add(entry(cpu, selectable.indexOf(cpu), numbering));
            } catch (RuntimeException | LinkageError t) {
                if (!warnedBuild) {
                    warnedBuild = true;
                    LOG.warn("CpuSync: could not read one of the CPUs, skipping it", t);
                }
            }
        }
        Collections.sort(list, new java.util.Comparator<Entry>() {

            @Override
            public int compare(Entry a, Entry b) {
                return Integer.compare(a.number, b.number);
            }

        });
        if (!loggedFirstSnap) {
            loggedFirstSnap = true;
            LOG.info("CpuSync: first snapshot built, CPUs in network: {}, selectable for this plan: {}", list.size(),
                selectable.size()
            );
        }
        return new Snap(container.windowId, System.currentTimeMillis(), selectable.size(),
            Collections.unmodifiableList(list)
        );
    }

    private static Entry entry(ICraftingCPU cpu, int selectIndex, Numbering numbering) {
        int num = numbering.of(cpu);
        String name = cpu.getName();
        boolean busy = cpu.isBusy();
        ItemStack icon = ItemStack.EMPTY;
        long amount = 0;
        long total = 0;
        long remaining = 0;
        if (busy) {
            IAEItemStack out = cpu.getFinalOutput();
            if (out != null) {
                icon = out.createItemStack();
                if (!icon.isEmpty()) {
                    icon.setCount(1);
                }
                amount = out.getStackSize();
            }
            total = cpu.getStartItemCount();
            remaining = cpu.getRemainingItemCount();
        }
        return new Entry(num, name == null ? "" : name, busy, cpu.getAvailableStorage(), cpu.getCoProcessors(), icon,
            amount, total, remaining, selectIndex
        );
    }

    /** Что уже отправлено конкретному игроку (только серверный поток). */
    private static final class Sent {

        int windowId = -1;
        byte[] last;
        int lastTick;
        int openTicks;

    }

    /** Нумерация CPU одной сети: «CPU #N» по порядку первого появления в этой сети. */
    private static final class Numbering {

        final Map<ICraftingCPU, Integer> numbers = new WeakHashMap<ICraftingCPU, Integer>();

        int next = 1;

        int of(ICraftingCPU cpu) {
            Integer num = numbers.get(cpu);
            if (num == null) {
                num = next++;
                numbers.put(cpu, num);
            }
            return num;
        }

    }

}
