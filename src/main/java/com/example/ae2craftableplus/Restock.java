/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import com.example.ae2craftableplus.hotbar.RefillEstimate;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.example.ae2craftableplus.hotbar.RestockTransfer.refill;
import static com.example.ae2craftableplus.hotbar.RestockTransfer.sameStack;
import static com.example.ae2craftableplus.hotbar.RestockTransfer.trace;

/**
 * Сервер: пополнение стака в руке из МЭ-сети через универсальный терминал.
 *
 * Как защищаемся от дюпов (создания предметов из ничего):
 *  1. Пополняем только если игрок ТОЛЬКО ЧТО ИСПОЛЬЗОВАЛ предмет: поставил блок, бросил, съел, применил на существе.
 *     Эти события ставят «отметку» со снимком стака (какой предмет и сколько было). Выброс (Ctrl+Q), перекладывание
 *     в окнах и шифт-клик отметку не ставят, поэтому такой предмет не пополняется.
 *  2. Отметка живёт один тик. В конце тика сервера сравниваем слот со снимком: пополняем, только если слот пуст
 *     или в нём тот же предмет, но меньше, чем было.
 *  3. Предметы берутся из сети по-настоящему (сначала проверка, потом извлечение) и кладутся ровно в свободное
 *     место стака; всё, что не влезло, возвращается в сеть.
 *  4. Если в тот же тик игрок выбросил предмет (ItemTossEvent) или у него открыто окно, отметка снимается.
 */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID)
public final class Restock {

    private static final org.apache.logging.log4j.Logger LOG = org.apache.logging.log4j.LogManager.getLogger(CraftablePlus.MODID
    );

    /** Номер слота второй руки в InventoryPlayer.getStackInSlot (36 основных + 4 брони). */
    private static final int OFFHAND_SLOT = 40;

    /** Через сколько тиков после использования приходит пополнение (20 тиков = 1 секунда). */
    private static final int DELAY_TICKS = 8;

    /** Игроки, у которых включено пополнение (значение присылает клиент). */
    private static final Set<UUID> ENABLED = new HashSet<UUID>();

    /** Что игрок использовал в этом тике. Обычно пусто, поэтому конец тика почти ничего не стоит. */
    private static final Map<UUID, List<Mark>> MARKS = new HashMap<UUID, List<Mark>>();

    private static final Map<UUID, List<Pending>> PENDING = new HashMap<UUID, List<Pending>>();

    private Restock() { }

    /** Predict the same full-stack request that refill will make if the slot stays unchanged. */
    static long pendingUse(EntityPlayerMP player, ItemStack stack) {
        if (!tracked(player) || player.openContainer != player.inventoryContainer) {
            return 0;
        }
        List<Pending> plans = PENDING.get(player.getUniqueID());
        if (plans == null) {
            return 0;
        }
        long requested = 0;
        for (Pending plan : plans) {
            if (!sameStack(plan.snapshot, stack)) {
                continue;
            }
            ItemStack current = player.inventory.getStackInSlot(plan.slot);
            boolean matches = plan.wasEmpty ? current.isEmpty() : sameStack(current, plan.snapshot);
            requested += RefillEstimate.requested(plan.snapshot.getMaxStackSize(), plan.countAtPlan,
                current.isEmpty() ? 0 : current.getCount(), matches
            );
        }
        return requested;
    }

    static void setEnabled(EntityPlayerMP player, boolean on) {
        trace("включено={}, творческий режим={}, наблюдатель={}", on, player.isCreative(), player.isSpectator());
        if (on) {
            ENABLED.add(player.getUniqueID());
        } else {
            ENABLED.remove(player.getUniqueID());
            MARKS.remove(player.getUniqueID());
            PENDING.remove(player.getUniqueID());
        }
    }

    // ---------- события: «игрок использовал предмет» ----------

    private static boolean tracked(EntityPlayer p) {
        return p instanceof EntityPlayerMP &&
            !p.world.isRemote &&
            ENABLED.contains(p.getUniqueID()) &&
            !p.isCreative() &&
            !p.isSpectator();
    }

    /** Слот руки: основная = выбранный слот хотбара, вторая = слот 40. */
    private static int slotOf(EntityPlayer p, EnumHand hand) {
        return hand == EnumHand.MAIN_HAND ? p.inventory.currentItem : OFFHAND_SLOT;
    }

    /** Ставит отметку, если в руке стакуемый предмет. Снимок берётся ДО использования. */
    private static void mark(EntityPlayer p, EnumHand hand) {
        if (!tracked(p)) {
            return;
        }
        ItemStack held = p.getHeldItem(hand);
        if (!restockable(held)) {
            return;
        }
        int slot = slotOf(p, hand);
        List<Mark> list = MARKS.get(p.getUniqueID());
        if (list == null) {
            list = new ArrayList<Mark>(2);
            MARKS.put(p.getUniqueID(), list);
        }
        for (Mark m : list) {
            if (m.slot == slot) {
                return; // за этот тик уже есть снимок слота: берём самый ранний
            }
        }
        list.add(new Mark(slot, held.copy()));
        trace("использование, слот {}, до расхода {}", slot, held);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        mark(e.getEntityPlayer(), e.getHand());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem e) {
        mark(e.getEntityPlayer(), e.getHand());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract e) {
        mark(e.getEntityPlayer(), e.getHand());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific e) {
        mark(e.getEntityPlayer(), e.getHand());
    }

    /**
     * Forge передаёт копию стака до расхода, пока активная рука ещё известна.
     *
     * @param e событие завершения использования предмета
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUseFinish(LivingEntityUseItemEvent.Finish e) {
        if (!(e.getEntityLiving() instanceof EntityPlayerMP p) || !tracked(p) || !restockable(e.getItem())) {
            return;
        }
        MARKS.computeIfAbsent(p.getUniqueID(), id -> new ArrayList<>(2))
            .add(new Mark(slotOf(p, p.getActiveHand()), e.getItem().copy()));
    }

    /**
     * В личном инвентаре открытый контейнер совпадает с обычным, поэтому учитываем сам клик.
     *
     * @param p игрок, изменяющий содержимое инвентаря
     */
    public static void cancelForInventory(EntityPlayer p) {
        if (p instanceof EntityPlayerMP && !p.world.isRemote) {
            MARKS.remove(p.getUniqueID());
            if (PENDING.remove(p.getUniqueID()) != null) {
                HotbarCounts.requestUpdate(p.getUniqueID());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onToss(ItemTossEvent e) {
        if (e.getPlayer() instanceof EntityPlayerMP player && tracked(player)) {
            ItemStack tossed = e.getEntityItem().getItem();
            if (tossed.getCount() == 1) {
                onSingleDrop(player, tossed);
            } else {
                cancelForInventory(player);
            }
        }
    }

    /** После обработки пакета сервер отменяет отметку для Ctrl+Q и кликов в окнах. */
    private static void onSingleDrop(EntityPlayer p, ItemStack tossed) {
        trace("выброс, предмет {}", tossed);
        UUID id = p.getUniqueID();
        if (!tracked(p) || tossed.getCount() != 1 || !restockable(tossed)) {
            return;
        }
        int slot = p.inventory.currentItem;
        ItemStack held = p.inventory.getStackInSlot(slot);
        if (!held.isEmpty() && !sameStack(held, tossed)) {
            return; // выбросили не из руки (например, из окна инвентаря)
        }
        ItemStack snap = tossed.copy();
        snap.setCount(1 + held.getCount());
        List<Mark> list = MARKS.computeIfAbsent(id, key -> new ArrayList<>(2));
        for (Mark mark : list) {
            if (mark.slot == slot) {
                return;
            }
        }
        list.add(new Mark(slot, snap));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID id = e.player.getUniqueID();
        ENABLED.remove(id);
        MARKS.remove(id);
        PENDING.remove(id);
    }

    // ---------- конец тика: само пополнение ----------

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            MARKS.clear();
            PENDING.clear();
            return;
        }
        int now = server.getTickCounter();
        // 1) отметки этого тика: решаем, нужно ли планировать пополнение
        Iterator<Map.Entry<UUID, List<Mark>>> it = MARKS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, List<Mark>> en = it.next();
            it.remove(); // отметка живёт ровно один тик
            EntityPlayerMP p = server.getPlayerList().getPlayerByUUID(en.getKey());
            if (p == null || !tracked(p) || !p.isEntityAlive() || p.openContainer != p.inventoryContainer) {
                continue; // открыто окно: игрок мог перекладывать предметы, не трогаем
            }
            for (Mark m : en.getValue()) {
                ItemStack cur = p.inventory.getStackInSlot(m.slot);
                boolean empty = cur.isEmpty();
                if (!empty && !(sameStack(cur, m.snapshot) && cur.getCount() < m.snapshot.getCount())) {
                    continue; // другой предмет или количество не уменьшилось: ничего не использовали
                }
                List<Pending> list = PENDING.get(en.getKey());
                if (list == null) {
                    list = new ArrayList<Pending>(2);
                    PENDING.put(en.getKey(), list);
                }
                int due = now + DELAY_TICKS;
                ItemStack first = m.snapshot;
                for (Iterator<Pending> li = list.iterator(); li.hasNext();) {
                    Pending previous = li.next();
                    if (previous.slot == m.slot) {
                        // Непрерывная установка меняет остаток, но не отодвигает выдачу.
                        if (sameStack(previous.snapshot, m.snapshot) && previous.countAtPlan == m.snapshot.getCount()) {
                            due = previous.due;
                            first = previous.snapshot;
                        }
                        li.remove(); // новое использование заменяет старый план
                    }
                }
                list.add(new Pending(m.slot, first, empty, empty ? 0 : cur.getCount(), due));
                HotbarCounts.requestUpdate(en.getKey());
                trace("запланировано, слот {}, осталось {}", m.slot, cur.getCount());
            }
        }
        // 2) подошло время запланированных пополнений
        Iterator<Map.Entry<UUID, List<Pending>>> pit = PENDING.entrySet().iterator();
        while (pit.hasNext()) {
            Map.Entry<UUID, List<Pending>> en = pit.next();
            EntityPlayerMP p = server.getPlayerList().getPlayerByUUID(en.getKey());
            if (p == null || !tracked(p) || !p.isEntityAlive()) {
                pit.remove();
                continue;
            }
            Iterator<Pending> li = en.getValue().iterator();
            while (li.hasNext()) {
                Pending pd = li.next();
                if (pd.due > now) {
                    continue;
                }
                // Не меняем количество посреди следующего укуса. После него будет новый снимок.
                if (p.isHandActive() &&
                    slotOf(p, p.getActiveHand()) == pd.slot &&
                    p.openContainer == p.inventoryContainer) {
                    continue;
                }
                li.remove();
                HotbarCounts.requestUpdate(en.getKey());
                if (p.openContainer != p.inventoryContainer) {
                    continue; // открыто окно: не трогаем
                }
                ItemStack cur = p.inventory.getStackInSlot(pd.slot);
                // слот должен остаться ровно таким, каким был при планировании: иначе игрок что-то сделал сам
                boolean same = pd.wasEmpty
                    ? cur.isEmpty()
                    : (sameStack(cur, pd.snapshot) && cur.getCount() == pd.countAtPlan);
                if (!same) {
                    continue;
                }
                try {
                    refill(p, pd.slot, pd.snapshot, pd.snapshot.getMaxStackSize() - (pd.wasEmpty ? 0 : cur.getCount()));
                } catch (RuntimeException | LinkageError t) {
                    LOG.warn("Restock: ошибка пополнения слота " + pd.slot, t);
                }
            }
            if (en.getValue().isEmpty()) {
                pit.remove();
            }
        }
        // Сначала выдача, затем один общий пересчёт, чтобы не вычитать расход дважды.
        HotbarCounts.tick(server);
    }

    static boolean restockable(ItemStack s) {
        return !s.isEmpty() && s.getMaxStackSize() > 1 && !s.isItemStackDamageable();
    }

    /** Запланированное пополнение: ждёт DELAY_TICKS, потом ещё раз проверяет, что слот не тронут. */
    private static final class Pending {

        final int slot;
        final ItemStack snapshot;
        final boolean wasEmpty;
        final int countAtPlan;
        final int due;

        Pending(int slot, ItemStack snapshot, boolean wasEmpty, int countAtPlan, int due) {
            this.slot = slot;
            this.snapshot = snapshot;
            this.wasEmpty = wasEmpty;
            this.countAtPlan = countAtPlan;
            this.due = due;
        }

    }

    /** Отметка: в слоте slot был стак snapshot (копия). */
    private static final class Mark {

        final int slot;
        final ItemStack snapshot;

        Mark(int slot, ItemStack snapshot) {
            this.slot = slot;
            this.snapshot = snapshot;
        }

    }

}
