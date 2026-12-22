/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort;

import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.util.AEPartLocation;
import appeng.container.implementations.ContainerPatternEncoder;
import appeng.parts.AEBasePart;
import appeng.parts.reporting.AbstractPartEncoder;
import com.example.ae2uelcomfort.client.stats.RateDisplay;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Mouse;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static com.example.ae2uelcomfort.compat.HeiAccess.NO_METHOD;
import static com.example.ae2uelcomfort.compat.HeiAccess.call;
import static com.example.ae2uelcomfort.compat.HeiAccess.field;

/**
 * Мини-кнопка «Терминал шаблонов» у КАЖДОГО рецепта на экране HEI, сразу справа от «+»: открывает последний
 * использованный терминал шаблонов (обычный или расширенный; в UEL это ЧАСТИ кабеля) правым кликом по его
 * части и возвращает тот же рецепт, но уже поверх терминала, чтобы HEI показал штатный «+».
 *
 * <p>Как это устроено (сверено по исходникам AE2-UEL и HEI):
 * <ul>
 *   <li>Запоминание: в {@link GuiOpenEvent} у контейнера {@link ContainerPatternEncoder} клиентский
 *       {@code getTarget()} - это часть ({@link AEBasePart}); берём позицию тайла, сторону и измерение.
 *       Беспроводной терминал (цель не часть кабеля) не запоминается.</li>
 *   <li>Клик: сервер выбирает часть по точке попадания ({@code CableBusContainer.selectPart}), поэтому целимся
 *       в центр плиты части: центр блока плюс (0.5 - 1/32) в сторону части. Шлёт
 *       {@code playerController.processRightClickBlock} с главной рукой, камеру не трогаем.</li>
 *   <li>Положение: кнопка «+» каждого рецепта ({@code RecipeLayout.getRecipeTransferButton()}, список раскладок -
 *       приватное поле {@code RecipesGui.recipeLayouts}); наша кнопка того же размера (13x13) стоит правее на 2 px.
 *       Рисуем и ловим клики сами, а не кладём в {@code buttonList}: HEI делает {@code buttonList.clear()} при
 *       каждой смене страницы или категории. Клик ловится в {@code MouseInputEvent.Pre}.</li>
 *   <li>Возврат рецепта: состояние (фокус, категория, страница) живёт в синглтоне RecipesGui и не сбрасывается,
 *       пока не вызван {@code close()}. Когда терминал открылся, вызываем приватный {@code RecipesGui.open()}:
 *       он ставит родителем текущий экран (терминал) и показывает экран рецептов.</li>
 * </ul>
 * Ссылок на {@code mezz.*} здесь нет (HEI опционален): экран ищется по имени класса, обращения - рефлексией.
 * Выключатель: -Dae2uelcomfort.encoderopen=0
 */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = AE2UELComfort.MODID)
public final class EncoderOpener {

    private static final Logger LOG = LogManager.getLogger(AE2UELComfort.MODID);

    private static final boolean ENABLED = !"0".equals(System.getProperty("ae2uelcomfort.encoderopen"));

    private static final String RECIPES_GUI = "mezz.jei.gui.recipes.RecipesGui";
    private static final String K = "ae2uelcomfort.encoder.";

    /** Размер кнопок рецепта в HEI (RecipeLayout.RECIPE_BUTTON_SIZE) и зазор до «+». */
    private static final int GAP = 2;
    /** Тиков после появления терминала до возврата рецепта: чтобы содержимое контейнера успело прийти. */
    private static final int REOPEN_DELAY = 3;
    /** Если терминал не открылся за столько тиков, возврат рецепта отменяется. */
    private static final int REOPEN_TIMEOUT = 100;

    private static volatile Target target;

    /** Экран рецептов, который надо вернуть после открытия терминала. */
    private static WeakReference<GuiScreen> pending;
    private static int pendingAge;
    private static int pendingSettled;

    // рефлексия по HEI

    private static Method mHelpers;
    private static Method mGuiHelper;
    private static Method mButtonForState;
    private static Method mDraw;
    private static boolean backgroundBroken;

    private EncoderOpener() { }

    // запоминание терминала

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGuiOpen(GuiOpenEvent event) {
        if (!ENABLED || event.isCanceled()) {
            return;
        }
        GuiScreen gui = event.getGui();
        if (!(gui instanceof GuiContainer) ||
            !(((GuiContainer) gui).inventorySlots instanceof ContainerPatternEncoder)) {
            return;
        }
        Object t = ((ContainerPatternEncoder) ((GuiContainer) gui).inventorySlots).getTarget();
        if (!(t instanceof AEBasePart)) {
            return; // беспроводной терминал: позиции нет
        }
        AEBasePart part = (AEBasePart) t;
        IPartHost host = part.getHost();
        TileEntity tile = host == null ? null : host.getTile();
        if (tile == null || tile.getWorld() == null || part.getSide() == null) {
            return;
        }
        target = new Target(tile.getWorld().provider.getDimension(), tile.getPos(), part.getSide());
        LOG.debug("EncoderOpener: remembered terminal {} {} dim {}", tile.getPos(), part.getSide(),
            tile.getWorld().provider.getDimension()
        );
    }

    @SubscribeEvent
    public static void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        target = null;
        pending = null;
    }

    // проверка и клик

    /** null, если открыть можно; иначе ключ lang с причиной. */
    private static String problem(Minecraft mc) {
        Target t = target;
        EntityPlayerSP p = mc.player;
        WorldClient w = mc.world;
        if (t == null || p == null || w == null) {
            return K + "none";
        }
        if (w.provider.getDimension() != t.dim) {
            return K + "other_dim";
        }
        if (p.isSneaking()) {
            return K + "sneaking"; // с зажатым Shift ПКМ не откроет окно части
        }
        if (!w.isBlockLoaded(t.pos)) {
            return K + "far";
        }
        TileEntity te = w.getTileEntity(t.pos);
        if (!(te instanceof IPartHost)) {
            return K + "gone";
        }
        IPart part = ((IPartHost) te).getPart(t.side);
        if (!(part instanceof AbstractPartEncoder)) {
            return K + "gone";
        }
        if (mc.playerController == null ||
            p.getPositionEyes(1.0F).distanceTo(hitPoint(t)) > mc.playerController.getBlockReachDistance()) {
            return K + "far";
        }
        return null;
    }

    /** Центр плиты части: бокс терминала занимает 14..16/16 по оси стороны и 2..14/16 по двум другим. */
    private static Vec3d hitPoint(Target t) {
        double d = 0.5 - 1.0 / 32.0;
        return new Vec3d(t.pos.getX() + 0.5 + t.side.xOffset * d, t.pos.getY() + 0.5 + t.side.yOffset * d,
            t.pos.getZ() + 0.5 + t.side.zOffset * d
        );
    }

    private static void open(Minecraft mc, GuiScreen recipes) {
        Target t = target;
        if (t == null || problem(mc) != null) {
            return;
        }
        EnumActionResult r = mc.playerController.processRightClickBlock(mc.player, mc.world, t.pos, t.side.getFacing(),
            hitPoint(t), EnumHand.MAIN_HAND
        );
        if (r == EnumActionResult.SUCCESS) {
            mc.player.swingArm(EnumHand.MAIN_HAND);
            pending = new WeakReference<GuiScreen>(recipes);
            pendingAge = 0;
            pendingSettled = 0;
        } else {
            mc.player.sendStatusMessage(new TextComponentString(I18n.format(K + "failed")), true);
        }
    }

    // мини-кнопки у рецептов

    private static boolean isRecipesGui(GuiScreen s) {
        return s != null && RECIPES_GUI.equals(s.getClass().getName());
    }

    private static boolean isEncoderGui(GuiScreen s) {
        return s instanceof GuiContainer && ((GuiContainer) s).inventorySlots instanceof ContainerPatternEncoder;
    }

    /** Мини-кнопки всех рецептов на экране. Пусто - показывать нечего (терминал не запомнен или уже под окном). */
    private static List<Slot> slots(GuiScreen gui) {
        List<Slot> result = new ArrayList<Slot>();
        if (target == null) {
            return result;
        }
        // В универсальном терминале это место и клик принадлежат JeiPatternButton.
        // На вкладке шаблонов достаточно штатного «+». Позицию блока сохраняем для других окон.
        EntityPlayerSP player = Minecraft.getMinecraft().player;
        if (player != null && PatternTransfer.isSource(player.openContainer, player)) {
            return result;
        }
        Object parent = call(gui, "getParentScreen");
        if (isEncoderGui(parent instanceof GuiScreen ? (GuiScreen) parent : null)) {
            return result; // терминал уже под окном рецептов: «+» и так работает
        }
        Object layouts = field(gui, "recipeLayouts");
        if (!(layouts instanceof List)) {
            return result;
        }
        for (Object layout : (List<?>) layouts) {
            Object transfer = layout == null ? null : call(layout, "getRecipeTransferButton");
            if (transfer instanceof GuiButton) {
                GuiButton b = (GuiButton) transfer;
                result.add(new Slot(b.x + b.width + GAP, b.y, b.width));
            }
        }
        return result;
    }

    @SubscribeEvent
    public static void onDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        GuiScreen gui = event.getGui();
        if (!ENABLED || !isRecipesGui(gui)) {
            return;
        }
        List<Slot> slots = slots(gui);
        if (slots.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        String problem = problem(mc);
        boolean hovered = false;
        for (Slot sl : slots) {
            boolean over = sl.contains(event.getMouseX(), event.getMouseY());
            hovered |= over;
            drawMini(mc, sl, problem == null ? (over ? 2 : 1) : 0);
        }
        if (hovered) {
            List<String> tip = new ArrayList<String>();
            tip.add("\u00a7b\u00a7l" + I18n.format(K + "button"));
            tip.add(RateDisplay.divider());
            if (problem == null) {
                BlockPos p = target.pos;
                final String y = "\u00a7e";
                final String g = "\u00a77";
                tip.add(g + I18n.format(K + "tip", y + p.getX() + g, y + p.getY() + g, y + p.getZ() + g));
            } else {
                tip.add("\u00a7c" + I18n.format(problem));
            }
            GuiUtils.drawHoveringText(tip, event.getMouseX(), event.getMouseY(), gui.width, gui.height, 200,
                mc.fontRenderer
            );
        }
    }

    /** state: 0 - недоступна, 1 - обычная, 2 - под курсором (как GuiButton.getHoverState). */
    private static void drawMini(Minecraft mc, Slot sl, int state) {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        if (!drawHeiBackground(mc, sl, state)) {
            int fill = state == 0 ? 0xFF555555 : (state == 2 ? 0xFF7080C0 : 0xFF8B8B8B);
            Gui.drawRect(sl.x, sl.y, sl.x + sl.size, sl.y + sl.size, 0xFF000000);
            Gui.drawRect(sl.x + 1, sl.y + 1, sl.x + sl.size - 1, sl.y + sl.size - 1, fill);
        }
        // значок: сетка 3x3 из квадратиков 2x2 с зазором 1 px (как сетка крафта), 8x8 по центру
        int color = state == 0 ? 0xFFA0A0A0 : (state == 2 ? 0xFFFFFFA0 : 0xFFE0E0E0);
        int ox = sl.x + (sl.size - 8 + 1) / 2;
        int oy = sl.y + (sl.size - 8 + 1) / 2;
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                int cx = ox + i * 3;
                int cy = oy + j * 3;
                Gui.drawRect(cx, cy, cx + 2, cy + 2, color);
            }
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Фон кнопки тем же 9-slice, что у кнопок HEI: Internal.getHelpers().getGuiHelper().getButtonForState(s).draw(...). */
    private static boolean drawHeiBackground(Minecraft mc, Slot sl, int state) {
        if (backgroundBroken) {
            return false;
        }
        try {
            if (mHelpers == null) {
                mHelpers = Class.forName("mezz.jei.Internal").getMethod("getHelpers");
            }
            Object helpers = mHelpers.invoke(null);
            if (mGuiHelper == null) {
                mGuiHelper = helpers.getClass().getMethod("getGuiHelper");
            }
            Object guiHelper = mGuiHelper.invoke(helpers);
            if (mButtonForState == null) {
                mButtonForState = guiHelper.getClass().getMethod("getButtonForState", int.class);
            }
            Object texture = mButtonForState.invoke(guiHelper, state);
            if (mDraw == null) {
                mDraw = texture.getClass()
                    .getMethod("draw", Minecraft.class, int.class, int.class, int.class, int.class);
            }
            mDraw.invoke(texture, mc, sl.x, sl.y, sl.size, sl.size);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            backgroundBroken = true;
            LOG.warn("EncoderOpener: HEI button background unavailable, drawing a flat one (different HEI version?)", t
            );
            return false;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        GuiScreen gui = event.getGui();
        if (!ENABLED || !isRecipesGui(gui) || !Mouse.getEventButtonState() || Mouse.getEventButton() != 0) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int mx = Mouse.getEventX() * gui.width / mc.displayWidth;
        int my = gui.height - Mouse.getEventY() * gui.height / mc.displayHeight - 1;
        for (Slot sl : slots(gui)) {
            if (sl.contains(mx, my)) {
                event.setCanceled(true); // клик по нашей кнопке не должен дойти до HEI
                if (problem(mc) == null) {
                    mc.getSoundHandler()
                        .playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    open(mc, gui);
                }
                return;
            }
        }
    }

    // возврат рецепта поверх терминала

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || pending == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (++pendingAge > REOPEN_TIMEOUT) {
            pending = null;
            return;
        }
        if (!isEncoderGui(mc.currentScreen) || ++pendingSettled < REOPEN_DELAY) {
            return;
        }
        GuiScreen recipes = pending.get();
        pending = null;
        if (recipes == null) {
            return;
        }
        // open() у RecipesGui приватный: ставит parentScreen = текущий экран (терминал) и показывает рецепты
        if (call(recipes, "open") == NO_METHOD) {
            LOG.warn("EncoderOpener: RecipesGui.open() not found, recipe not returned (different HEI version?)");
        }
    }

    private static final class Target {

        final int dim;
        final BlockPos pos;
        final AEPartLocation side;

        Target(int dim, BlockPos pos, AEPartLocation side) {
            this.dim = dim;
            this.pos = pos;
            this.side = side;
        }

    }

    /** Левый верхний угол и размер мини-кнопки одного рецепта. */
    private static final class Slot {

        final int x;
        final int y;
        final int size;

        Slot(int x, int y, int size) {
            this.x = x;
            this.y = y;
            this.size = size;
        }

        boolean contains(int mx, int my) {
            return mx >= x && my >= y && mx < x + size && my < y + size;
        }

    }

    /** Значение (в том числе приватного) поля по имени; null, если его нет. */
}
