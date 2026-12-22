/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.storage.data.IAEItemStack;
import appeng.client.gui.implementations.GuiCraftAmount;
import appeng.client.gui.implementations.GuiCraftConfirm;
import appeng.client.me.ItemRepo;
import appeng.core.localization.GuiText;
import com.example.ae2craftableplus.tree.IngredientKeys;
import com.example.ae2craftableplus.tree.StockBudget;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Shift + «Cancel» в окне подтверждения крафта (GuiCraftConfirm): всё недостающее плана и то, чего не хватает
 * под ним по рецептам HEI, ложится в закладки HEI одной группой; затем Cancel отрабатывает как обычно.
 * Без Shift ничего не меняется. Логика дерева: {@link CraftTree}; добавление: {@link HeiBookmarks};
 * рецепты: {@link HeiRecipes}.
 *
 * <p>Данные:
 * <ul>
 *   <li>план: приватные поля {@code missing} (нехватка), {@code storage} («из хранилища»), {@code pending}
 *       (будет крафтиться) окна GuiCraftConfirm, читаются рефлексией;</li>
 *   <li>остатки ME: снимок списка {@link ItemRepo} терминала в момент, когда терминал закрывается ради окна
 *       количества/плана (GuiOpenEvent). Снимок, а не ссылка: ItemRepo держит сам экран (sortSrc = this), а между
 *       терминалом и планом открывается ещё и GuiCraftAmount. На GuiMEMonitorable ссылаться напрямую нельзя
 *       (Mouse Tweaks), поле ItemRepo ищется рефлексией по типу.</li>
 * </ul>
 * Остаток после плана для предмета: ME минус «из хранилища».
 */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = CraftablePlus.MODID)
public final class CraftTreeHook {

    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);

    /** Выключатель: -Dae2craftableplus.crafttree=0. */
    private static final boolean ENABLED = !"0".equals(System.getProperty("ae2craftableplus.crafttree"));

    private static volatile Stock stock;
    private static volatile Run active;
    private static Field repoField;
    private static Field cancelField;
    private static boolean cancelFieldMissing;

    private CraftTreeHook() { }

    /**
     * Класс окна плана, в котором объявлены поля missing/storage/pending/cancel, или null.
     */
    private static Class<?> planClass(GuiScreen screen) {
        return screen instanceof GuiCraftConfirm ? GuiCraftConfirm.class : null;
    }

    private static boolean isAmount(GuiScreen screen) {
        return screen instanceof GuiCraftAmount;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGuiOpen(GuiOpenEvent event) {
        if (!ENABLED || event.isCanceled()) {
            return;
        }
        GuiScreen next = event.getGui();
        GuiScreen current = Minecraft.getMinecraft().currentScreen;
        Stock previous = stock;
        stock = null;
        if (!isAmount(next) && planClass(next) == null) {
            return;
        }
        if (isAmount(current) && planClass(next) != null && previous != null && previous.valid(current)) {
            previous.owner = next;
            stock = previous;
            return;
        }
        if (!(current instanceof GuiContainer gui)) {
            return;
        }
        try {
            Stock captured = readStock(gui);
            if (captured != null) {
                captured.owner = next;
                stock = captured;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            LOG.warn("CraftTree: could not read the ME snapshot", t);
        }
    }

    private static Stock readStock(GuiContainer gui) throws ReflectiveOperationException {
        Field f = repoField;
        if (f == null || !f.getDeclaringClass().isInstance(gui)) {
            f = findFieldByType(gui.getClass(), ItemRepo.class);
            if (f == null) {
                return null; // не терминал
            }
            repoField = f;
        }
        Object repo = f.get(gui);
        if (repo == null) {
            return null;
        }
        Stock s = new Stock();
        for (IAEItemStack entry : ((ItemRepo) repo).getList()) {
            if (entry == null) {
                continue;
            }
            ItemStack def = entry.getDefinition();
            String key = s.keys.item(def);
            if (key == null) {
                continue;
            }
            String reg = StockBudget.pool(key);
            long n = entry.getStackSize();
            if (n > 0) {
                CraftPlan.add(s.amount, key, n);
            }
            if (entry.isCraftable()) {
                s.craftable.add(key);
                s.craftableAny.add(reg);
            }
            s.records++;
        }
        return s;
    }

    // триггер

    @SubscribeEvent
    public static void onAction(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (!ENABLED || planClass(event.getGui()) == null || !GuiScreen.isShiftKeyDown()) {
            return;
        }
        GuiContainer gui = (GuiContainer) event.getGui();
        if (!isCancel(gui, event.getButton())) {
            return;
        }
        // Cancel не отменяем: он должен отработать как обычно, что бы тут ни случилось.
        try {
            run(gui);
        } catch (RuntimeException | LinkageError t) {
            LOG.warn("CraftTree: failure", t);
            say(I18n.format("ae2craftableplus.bookmarks.error"));
        }
    }

    private static boolean isCancel(GuiContainer gui, GuiButton button) {
        if (button == null) {
            return false;
        }
        try {
            if ((cancelField == null || !cancelField.getDeclaringClass().isInstance(gui)) && !cancelFieldMissing) {
                cancelField = planClass(gui).getDeclaredField("cancel");
                cancelField.setAccessible(true);
            }
            if (cancelField != null) {
                return cancelField.get(gui) == button;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            cancelFieldMissing = true;
            LOG.warn("CraftTree: GuiCraftConfirm has no cancel field, matching the button by text", t);
        }
        return button.displayString != null && button.displayString.equals(GuiText.Cancel.getLocal());
    }

    private static void run(GuiContainer gui) {
        Stock s = stock;
        if (s != null && !s.valid(gui)) {
            s = null;
        }
        CraftPlan plan = CraftPlan.read(gui, s == null ? new IngredientKeys() : s.keys);
        if (plan == null || plan.roots.isEmpty()) {
            return; // нечего добавлять (план без нехватки)
        }
        if (!Loader.isModLoaded("jei")) {
            say(I18n.format("ae2craftableplus.bookmarks.no_hei"));
            return;
        }
        if (s != null) {
            s.owner = null;
        }
        stock = null;
        active = new Run(plan, s);
    }

    @SubscribeEvent
    public static void disconnected(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        stock = null;
        active = null;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        Stock captured = stock;
        if (captured != null && !captured.valid(mc.currentScreen)) {
            stock = null;
        }
        Run run = active;
        if (run == null) {
            return;
        }
        if (mc.world != run.world || mc.player != run.player) {
            active = null;
            return;
        }
        try {
            CraftTree.Result result = run.job.tick();
            if (result != null && active == run) {
                active = null;
                finish(run, result);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            active = null;
            LOG.warn("CraftTree: failure", error);
            say(I18n.format("ae2craftableplus.bookmarks.error"));
        }
    }

    private static void finish(Run run, CraftTree.Result res) throws ReflectiveOperationException {
        Stock s = run.stock;

        List<Object> ingredients = new ArrayList<Object>();
        List<Long> amounts = new ArrayList<Long>();
        int unresolved = 0;
        for (CraftTree.Node n : res.bookmarks()) {
            Object ingredient = bookmarkIngredient(run, n.key);
            if (ingredient == null) {
                unresolved++;
                continue;
            }
            ingredients.add(ingredient);
            amounts.add(Long.valueOf(n.need));
            LOG.debug("CraftTree: {} x{} ({}){}", run.name(n.key), n.need, n.root ? "root" : "tree",
                n.stop == null ? "" : ", stop: " + n.stopReason
            );
        }
        HeiBookmarks.Added added = HeiBookmarks.addGroup(ingredients, amounts);
        int failed = unresolved + ingredients.size() - added.items;

        StringBuilder msg = new StringBuilder(I18n.format("ae2craftableplus.bookmarks.done", res.roots, res.tree,
            res.choose
        ));
        if (failed > 0) {
            msg.append(I18n.format("ae2craftableplus.bookmarks.failed", failed));
        }
        if (run.job.truncated) {
            msg.append(I18n.format("ae2craftableplus.bookmarks.truncated"));
        }
        if (!added.amountKept) {
            msg.append(I18n.format("ae2craftableplus.bookmarks.no_amounts"));
        }
        say(msg.toString());
        LOG.info("CraftTree: {} (ME leftovers: {}, {} ms)", msg, s == null ? "not read" : s.records + " records",
            System.currentTimeMillis() - run.started
        );
    }

    /** Что класть в закладки: образец предмета (для «любого варианта» meta 0) или жидкость. */
    private static Object bookmarkIngredient(Run run, String key) {
        Object proto = run.proto(key);
        if (proto instanceof ItemStack) {
            ItemStack stack = ((ItemStack) proto).copy();
            stack.setCount(1);
            if (key.endsWith("@*")) {
                stack.setItemDamage(0);
            }
            return stack;
        }
        if (proto instanceof FluidStack) {
            return ((FluidStack) proto).copy();
        }
        return null;
    }

    private static void say(String text) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player != null) {
            mc.player.sendMessage(new TextComponentString(text));
        }
    }

    private static Field findFieldByType(Class<?> start, Class<?> type) {
        for (Class<?> c = start; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (type.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    return f;
                }
            }
        }
        return null;
    }

    // снимок ME

    /** Остатки ME и «крафтится» по ключам; для «любого варианта» (meta *) суммы по registry-имени. */
    private static final class Stock {

        final Map<String, Long> amount = new HashMap<String, Long>();
        final IngredientKeys keys = new IngredientKeys();
        final net.minecraft.world.World world = Minecraft.getMinecraft().world;
        final Set<String> craftable = new HashSet<String>();
        final Set<String> craftableAny = new HashSet<String>();
        final long at = System.nanoTime();

        GuiScreen owner;
        int records;

        boolean valid(GuiScreen screen) {
            return owner == screen &&
                world == Minecraft.getMinecraft().world &&
                System.nanoTime() - at < 60_000_000_000L;
        }

    }

    // прогон

    static final class Run implements CraftTreeJob.Source {

        final CraftPlan plan;
        final IngredientKeys keys;
        final StockBudget budget;
        final Stock stock;
        final Map<String, Object> protos = new HashMap<>();
        // Demand can change when a shared dependency is discovered. The recipe choice cannot.
        final Map<String, CraftTree.Choice> choices = new HashMap<>();
        final long started = System.currentTimeMillis();
        final net.minecraft.world.World world = Minecraft.getMinecraft().world;
        final net.minecraft.entity.player.EntityPlayer player = Minecraft.getMinecraft().player;
        final CraftTreeJob job;

        Run(CraftPlan plan, Stock stock) {
            this.plan = plan;
            this.stock = stock;
            keys = plan.keys;
            budget = new StockBudget(stock == null ? Map.of() : stock.amount, plan.extract);
            job = new CraftTreeJob(plan.roots, this);
        }

        @Override
        public long available(String key) {
            return budget.available(key);
        }

        @Override
        public boolean craftable(String key) {
            return plan.crafts.contains(key) ||
                stock != null &&
                    (key.endsWith("@*") ? stock.craftableAny.contains(key) : stock.craftable.contains(key));
        }

        @Override
        public CraftTree.Choice choice(String key) {
            return choices.get(key);
        }

        @Override
        public String name(String key) {
            Object sample = proto(key);
            if (sample instanceof ItemStack item) {
                return item.getDisplayName();
            }
            if (sample instanceof FluidStack fluid) {
                return fluid.getLocalizedName();
            }
            return key;
        }

        Object proto(String key) {
            ItemStack stack = plan.stacks.get(key);
            return stack == null ? protos.get(key) : stack;
        }

        @Override
        public void resolved(String key, CraftTree.Lookup result) {
            choices.put(key, CraftTree.choose(key, result));
        }

        @Override
        public Supplier<CraftTree.Lookup> begin(String key) {
            if (key.endsWith("@*")) {
                return () -> CraftTree.Lookup.stop("любой вариант предмета");
            }
            Object sample = proto(key);
            if (sample instanceof FluidStack) {
                return () -> CraftTree.Lookup.stop("жидкость");
            }
            if (!(sample instanceof ItemStack stack)) {
                return () -> CraftTree.Lookup.failed("нет образца предмета");
            }
            return HeiRecipes.lookup(stack, key, this);
        }

    }

}
