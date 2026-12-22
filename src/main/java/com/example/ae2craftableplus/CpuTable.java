/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.container.implementations.ContainerCraftConfirm;
import appeng.core.sync.network.NetworkHandler;
import appeng.core.sync.packets.PacketValueConfig;
import com.example.ae2craftableplus.CpuData.Entry;
import com.example.ae2craftableplus.CpuData.Snap;
import com.example.ae2craftableplus.client.stats.RateDisplay;
import com.example.ae2craftableplus.cpu.CpuDisplay;
import com.example.ae2craftableplus.cpu.CpuRoute;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Mouse;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * Таблица крафтовых процессоров слева от окна плана крафта (AE2, WCT, WPT), как в AE2 GTNH:
 * все CPU сети, занятые подсвечены красным, у занятых видно, что крафтится, и полоску прогресса;
 * клик по свободному CPU выбирает его вместо кнопки «Crafting CPU» (кнопка остаётся: через неё
 * выбирается «Automatic»).
 *
 * <p>Как это устроено:
 * <ul>
 *   <li>Сервер AE2 присылает в окно плана только свободные CPU, поэтому полный список собирает серверная
 *       часть мода ({@link CpuSync}) и шлёт его игроку своим пакетом. Работает и в одиночной игре, и на
 *       выделенном сервере, если мод стоит на сервере; без серверной части таблицы нет, окно остаётся как было.</li>
 *   <li>Клиент рисует таблицу событием DrawScreenEvent.Post и ловит клики событием MouseInputEvent.Pre.</li>
 *   <li>Выбор CPU: штатный пакет «Terminal.Cpu» Next/Prev (тот же, что шлёт кнопка AE2), нужное число раз.</li>
 * </ul>
 * Выключатель: config/ae2craftableplus.cfg (cpuTable) или -Dae2craftableplus.cputable=0
 */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = CraftablePlus.MODID)
public final class CpuTable {

    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);

    /** Выключатель: config/ae2craftableplus.cfg (cpuTable) или -Dae2craftableplus.cputable=0. */
    private static final boolean ENABLED = Cfg.cpuTable();

    static {
        LOG.info("CpuTable: CPU table in the crafting plan window is {} (switch: config/ae2craftableplus.cfg, cpuTable)",
            ENABLED ? "enabled" : "disabled"
        );
    }

    // размеры (те же, что у окна статуса AE2)

    private static final int PANEL_W = 94;
    private static final int PANEL_H = 164;
    private static final int SLOT_U = 100;
    private static final int SLOT_V = 0;
    private static final int SLOT_W = 67;
    private static final int SLOT_H = 23;
    private static final int ROW_X = 9;
    private static final int ROW_Y = 19;
    private static final int ROWS = 6;
    private static final int SB_X = PANEL_W - 16;
    private static final int SB_W = 12;
    private static final int SB_H = 137;

    /** Снимок старше этого (мс) считаем устаревшим и таблицу не рисуем (сервер шлёт повтор раз в секунду). */
    private static final long STALE_MS = 5000;
    /** Пауза между кликами выбора, мс: даём серверу применить прошлый выбор. */
    private static final long SELECT_COOLDOWN_MS = 250;

    private static final ResourceLocation TEX_CPU = new ResourceLocation("appliedenergistics2",
        "textures/guis/cpu_selector.png"
    );
    private static final ResourceLocation TEX_STATES = new ResourceLocation("appliedenergistics2",
        "textures/guis/states.png"
    );
    private static final ResourceLocation TEX_TABS = new ResourceLocation("minecraft",
        "textures/gui/container/creative_inventory/tabs.png"
    );

    /** Пустой Gui только ради drawTexturedModalRect. */
    private static final Gui DRAWER = new Gui() { };

    private CpuTable() { }

    // данные (снимок приходит пакетом с сервера)

    /** Последний снимок: пишет клиентский поток в {@link #receive}, он же читает. */
    private static volatile Snap snap;
    private static boolean loggedFirstSnap;
    private static boolean loggedFirstDraw;
    /** Если отрисовка упала, таблицу до конца сессии не показываем. */
    private static boolean broken;

    /** Вызывается из обработчика пакета {@link PacketCpuSnapshot} в клиентском потоке. */
    static void receive(Snap s) {
        snap = s;
        if (!loggedFirstSnap) {
            loggedFirstSnap = true;
            LOG.info("CpuTable: first snapshot received from the server, CPUs in network: {}", s.entries.size());
        }
    }

    /**
     * Любое новое окно начинает без снимка: прошлый относился к другому окну.
     *
     * @param event открытие или закрытие экрана
     */
    @SubscribeEvent
    public static void onGuiOpen(GuiOpenEvent event) {
        snap = null;
    }

    // клиент: когда таблица активна

    private static Snap active(GuiScreen screen) {
        if (!ENABLED || broken || !(screen instanceof GuiContainer)) {
            return null;
        }
        Snap s = snap;
        if (s == null || s.entries.isEmpty()) {
            return null;
        }
        GuiContainer gui = (GuiContainer) screen;
        if (!(gui.inventorySlots instanceof ContainerCraftConfirm) || gui.inventorySlots.windowId != s.windowId) {
            return null;
        }
        if (System.currentTimeMillis() - s.time > STALE_MS) {
            return null;
        }
        if (gui.getGuiLeft() - PANEL_W < 0) {
            return null; // слева не хватает места
        }
        return s;
    }

    // клиент: отрисовка

    private static int scroll;
    private static boolean dragging;
    private static long lastSelectMs;

    @SubscribeEvent
    public static void onDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        GuiScreen screen = event.getGui();
        Snap s = active(screen);
        if (s == null) {
            return;
        }
        try {
            draw((GuiContainer) screen, s, event.getMouseX(), event.getMouseY());
        } catch (RuntimeException | LinkageError t) {
            broken = true;
            LOG.warn("CpuTable: drawing failed, the table is hidden until the game restarts", t);
        } finally {
            // то же состояние, в котором GuiContainer.drawScreen заканчивает кадр
            GlStateManager.color(1F, 1F, 1F, 1F);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.enableDepth();
            RenderHelper.enableStandardItemLighting();
        }
    }

    private static void draw(GuiContainer gui, Snap s, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer font = mc.fontRenderer;
        int tx = gui.getGuiLeft() - PANEL_W;
        int ty = gui.getGuiTop();
        int n = s.entries.size();
        int range = Math.max(0, n - ROWS);
        scroll = clamp(scroll, 0, range);
        int selected = ((ContainerCraftConfirm) gui.inventorySlots).getSelectedCpu();

        int hoverIdx = rowAt(mouseX, mouseY, tx, ty, n);

        if (!loggedFirstDraw) {
            loggedFirstDraw = true;
            LOG.info("CpuTable: CPU table shown for the first time ({} CPUs)", n);
        }

        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        GlStateManager.color(1F, 1F, 1F, 1F);

        // фон панели
        mc.getTextureManager().bindTexture(TEX_CPU);
        DRAWER.drawTexturedModalRect(tx, ty, 0, 0, PANEL_W, PANEL_H);

        for (int i = 0; i < ROWS; i++) {
            int idx = scroll + i;
            if (idx >= n) {
                break;
            }
            Entry e = s.entries.get(idx);
            int x = tx + ROW_X;
            int y = ty + ROW_Y + i * SLOT_H;
            boolean isSel = e.selectIndex >= 0 && e.selectIndex == selected;
            boolean hovered = idx == hoverIdx;

            // всё, что может бросить исключение, считаем до работы с GL
            String name = e.name.isEmpty() ? I18n.format("ae2craftableplus.cpu.name", e.number) : e.name;
            if (name.length() > 12) {
                name = name.substring(0, 11) + "..";
            }
            String line2 = e.busy ? CpuDisplay.compact(e.amount) : CpuDisplay.storage(e.storage);
            String coproc = e.busy ? null : CpuDisplay.compact(e.coprocessors);

            // карточка: выбранный голубой, занятый красный, не подходящий по объёму сероватый
            mc.getTextureManager().bindTexture(TEX_CPU);
            if (isSel) {
                GlStateManager.color(0.0F, 0.8352F, 1.0F, 1.0F);
            } else if (e.busy) {
                if (hovered) {
                    GlStateManager.color(1.0F, 0.72F, 0.72F, 1.0F);
                } else {
                    GlStateManager.color(1.0F, 0.6F, 0.6F, 1.0F);
                }
            } else if (e.selectIndex < 0) {
                GlStateManager.color(0.75F, 0.75F, 0.75F, 1.0F);
            } else if (hovered && e.selectIndex >= 0) {
                GlStateManager.color(0.65F, 0.9F, 1.0F, 1.0F);
            } else {
                GlStateManager.color(1F, 1F, 1F, 1F);
            }
            DRAWER.drawTexturedModalRect(x, y, SLOT_U, SLOT_V, SLOT_W, SLOT_H);
            GlStateManager.color(1F, 1F, 1F, 1F);

            // имя
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 3, y + 3, 0);
            GlStateManager.scale(0.8F, 0.8F, 1F);
            font.drawString(name, 0, 0, 0x202020);
            GlStateManager.popMatrix();
            // FontRenderer оставляет в GL цвет текста: без сброса иконки ниже рисуются затемнёнными
            GlStateManager.color(1F, 1F, 1F, 1F);

            // значок «крафтит» или «память» и подпись
            int iconIndex = e.busy ? 16 * 11 + 2 : 16 * 4 + 3;
            int uvY = iconIndex / 16;
            int uvX = iconIndex - uvY * 16;
            mc.getTextureManager().bindTexture(TEX_STATES);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 3, y + 11, 0);
            GlStateManager.scale(0.5F, 0.5F, 1F);
            DRAWER.drawTexturedModalRect(0, 0, uvX * 16, uvY * 16, 16, 16);
            GlStateManager.popMatrix();
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 12, y + 12, 0);
            GlStateManager.scale(0.75F, 0.75F, 1F);
            font.drawString(line2, 0, 0, e.busy ? 0x009000 : 0x202020);
            GlStateManager.popMatrix();
            GlStateManager.color(1F, 1F, 1F, 1F);

            // число сопроцессоров справа на карточке свободного CPU (если не налезает на объём, не рисуем)
            if (coproc != null) {
                float cw = font.getStringWidth(coproc) * 0.75F;
                float sw = font.getStringWidth(line2) * 0.75F;
                float cx = x + SLOT_W - 3 - cw;
                if (cx > x + 12 + sw + 2) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(cx, y + 12, 0);
                    GlStateManager.scale(0.75F, 0.75F, 1F);
                    font.drawString(coproc, 0, 0, 0x7A2BBF);
                    GlStateManager.popMatrix();
                    GlStateManager.color(1F, 1F, 1F, 1F);
                }
            }

            if (e.busy) {
                // полоска прогресса под карточкой: сделано / всего
                Gui.drawRect(x + 3, y + 19, x + SLOT_W - 3, y + 21, 0xFF3A3A3A);
                int w = (int) ((SLOT_W - 6) * CpuDisplay.progress(e.total, e.remaining));
                if (w > 0) {
                    Gui.drawRect(x + 3, y + 19, x + 3 + w, y + 21, 0xFF00B000);
                }
                if (!e.icon.isEmpty()) {
                    drawItem(mc, e.icon, x + SLOT_W - 19, y + 3);
                }
            }
        }

        // ползунок прокрутки
        mc.getTextureManager().bindTexture(TEX_TABS);
        GlStateManager.color(1F, 1F, 1F, 1F);
        if (range == 0) {
            DRAWER.drawTexturedModalRect(tx + SB_X, ty + ROW_Y, 232 + SB_W, 0, SB_W, 15);
        } else {
            DRAWER.drawTexturedModalRect(tx + SB_X, ty + ROW_Y + scroll * (SB_H - 15) / range, 232, 0, SB_W, 15);
        }

        // подсказка при наведении
        if (hoverIdx >= 0) {
            List<String> tip = tooltip(s.entries.get(hoverIdx), selected);
            GlStateManager.color(1F, 1F, 1F, 1F);
            GuiUtils.drawHoveringText(tip, mouseX, mouseY, gui.width, gui.height, -1, font);
        }
    }

    private static void drawItem(Minecraft mc, ItemStack stack, int x, int y) {
        RenderItem ri = mc.getRenderItem();
        ri.zLevel = 100.0F;
        GlStateManager.color(1F, 1F, 1F, 1F);
        GlStateManager.enableRescaleNormal();
        RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.enableDepth();
        ri.renderItemAndEffectIntoGUI(stack, x, y);
        GlStateManager.disableDepth();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        ri.zLevel = 0.0F;
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    private static List<String> tooltip(Entry e, int selected) {
        NumberFormat nf = NumberFormat.getIntegerInstance();
        // Схема цветов: заголовок по состоянию (занят - золотой, свободен - зелёный), подписи золотые,
        // значения цветные, красный/жёлтый внизу - состояние и действие.
        final String g = TextFormatting.GOLD.toString();
        final String w = TextFormatting.WHITE.toString();
        List<String> tip = new ArrayList<String>();
        tip.add((e.busy ? TextFormatting.GOLD : TextFormatting.GREEN).toString() + TextFormatting.BOLD +
                (e.name.isEmpty() ? I18n.format("ae2craftableplus.cpu.name", e.number) : e.name)
        );
        tip.add(RateDisplay.divider());
        if (e.busy) {
            if (!e.icon.isEmpty()) {
                tip.add(g +
                        I18n.format("ae2craftableplus.cpu.crafting", TextFormatting.AQUA + nf.format(e.amount) + g,
                            w + e.icon.getDisplayName() + g
                        )
                );
            }
            if (e.total > 0) {
                long done = Math.max(0, e.total - Math.max(0, e.remaining));
                int pct = (int) Math.min(100, done * 100 / e.total);
                TextFormatting pc = pct >= 75 ? TextFormatting.GREEN : TextFormatting.YELLOW;
                tip.add(g +
                        I18n.format("ae2craftableplus.cpu.progress", pc + Integer.toString(pct) + "%" + g,
                            w + nf.format(done) + g, w + nf.format(e.total) + g
                        )
                );
            }
        }
        tip.add(g + I18n.format("ae2craftableplus.cpu.storage", TextFormatting.AQUA + CpuDisplay.storage(e.storage)));
        tip.add(g + I18n.format("ae2craftableplus.cpu.coproc", TextFormatting.LIGHT_PURPLE + nf.format(e.coprocessors))
        );
        if (e.busy) {
            tip.add(TextFormatting.RED + I18n.format("ae2craftableplus.cpu.busy_hint"));
        } else if (e.selectIndex < 0) {
            tip.add(TextFormatting.RED + I18n.format("ae2craftableplus.cpu.too_small"));
        } else if (e.selectIndex != selected) {
            tip.add(TextFormatting.YELLOW + I18n.format("ae2craftableplus.cpu.select"));
        }
        return tip;
    }

    // клиент: мышь

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        GuiScreen screen = event.getGui();
        Snap s = active(screen);
        if (s == null) {
            dragging = false;
            return;
        }
        try {
            GuiContainer gui = (GuiContainer) screen;
            Minecraft mc = Minecraft.getMinecraft();
            int mx = Mouse.getEventX() * gui.width / mc.displayWidth;
            int my = gui.height - Mouse.getEventY() * gui.height / mc.displayHeight - 1;
            int tx = gui.getGuiLeft() - PANEL_W;
            int ty = gui.getGuiTop();
            int n = s.entries.size();
            int range = Math.max(0, n - ROWS);

            if (dragging) {
                if (Mouse.isButtonDown(0)) {
                    scrollTo(my - (ty + ROW_Y), range);
                } else {
                    dragging = false;
                }
                event.setCanceled(true);
                return;
            }

            boolean inPanel = mx >= tx && mx < tx + PANEL_W && my >= ty && my < ty + PANEL_H;
            if (!inPanel) {
                return;
            }
            int wheel = Mouse.getEventDWheel();
            if (wheel != 0) {
                scroll = clamp(scroll + (wheel > 0 ? -1 : 1), 0, range);
                event.setCanceled(true);
                return;
            }
            int button = Mouse.getEventButton();
            if (button >= 0 && Mouse.getEventButtonState()) {
                event.setCanceled(true); // клик по панели не должен дойти до окна AE2
                if (button != 0) {
                    return;
                }
                if (range > 0 &&
                    mx >= tx + SB_X &&
                    mx < tx + SB_X + SB_W &&
                    my >= ty + ROW_Y &&
                    my < ty + ROW_Y + SB_H) {
                    dragging = true;
                    scrollTo(my - (ty + ROW_Y), range);
                    return;
                }
                int idx = rowAt(mx, my, tx, ty, n);
                if (idx >= 0) {
                    select(gui, s, s.entries.get(idx));
                }
            }
        } catch (RuntimeException | LinkageError t) {
            broken = true;
            LOG.warn("CpuTable: mouse handling failed, the table is hidden until the game restarts", t);
        }
    }

    /** Выбор CPU штатным пакетом «Terminal.Cpu» Next/Prev нужное число раз (по кругу: Automatic, 0, 1, ...). */
    private static void select(GuiContainer gui, Snap s, Entry e) {
        if (e.selectIndex < 0) {
            return; // занят или не хватает памяти для этого плана
        }
        long now = System.currentTimeMillis();
        if (now - lastSelectMs < SELECT_COOLDOWN_MS) {
            return;
        }
        int selected = ((ContainerCraftConfirm) gui.inventorySlots).getSelectedCpu();
        CpuRoute route = CpuRoute.between(selected, e.selectIndex, s.selectable);
        int steps = route.steps();
        boolean next = route.next();
        if (steps == 0) {
            return;
        }
        lastSelectMs = now;
        try {
            Minecraft.getMinecraft()
                .getSoundHandler()
                .playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            for (int i = 0; i < steps; i++) {
                NetworkHandler.instance().sendToServer(new PacketValueConfig("Terminal.Cpu", next ? "Next" : "Prev"));
            }
            LOG.info("CpuTable: selected CPU #{} (index {}, steps {}: {})", e.number, e.selectIndex, steps,
                next ? "forward" : "back"
            );
        } catch (java.io.IOException | RuntimeException | LinkageError t) {
            LOG.warn("CpuTable: failed to send the CPU selection", t);
        }
    }

    // вспомогательное

    private static int rowAt(int mx, int my, int tx, int ty, int n) {
        int rx = mx - (tx + ROW_X);
        int ry = my - (ty + ROW_Y);
        if (rx < 0 || rx >= SLOT_W || ry < 0 || ry >= ROWS * SLOT_H) {
            return -1;
        }
        int idx = scroll + ry / SLOT_H;
        return idx < n ? idx : -1;
    }

    /** Та же формула, что у GuiScrollbar AE2: положение курсора на дорожке в строку прокрутки. */
    private static void scrollTo(int trackY, int range) {
        if (range <= 0) {
            return;
        }
        int v = clamp(trackY, 0, SB_H);
        v = (v * 2 * range / SB_H + 1) >> 1;
        scroll = clamp(v, 0, range);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    /** Количество для карточки: 1.5k, 2M. */
}
