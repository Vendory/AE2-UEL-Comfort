/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Mouse;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Клиент: маленькая кнопка «в терминал шаблонов» в окне рецептов JEI/HEI, справа от штатной кнопки «+».
 * Штатная «+» работает как раньше; наша всегда отправляет рецепт в терминал шаблонов и открывает его,
 * если он ещё не открыт. Видна, только когда окно рецептов открыто из окна нашего универсального терминала
 * (кроме самих «Шаблонов»: там штатная «+» и так кладёт рецепт в шаблоны).
 *
 * Кнопка не лежит в списке кнопок окна рецептов (оно перестраивает его): мы сами рисуем её поверх и сами
 * ловим клик. Список рецептов и положение штатной «+» берём рефлексией, чтобы не зависеть от классов JEI/HEI при загрузке.
 */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID, value = Side.CLIENT)
public final class JeiPatternButton {

    private static final String RECIPES_GUI = "mezz.jei.gui.recipes.RecipesGui";
    /** Масштаб значка внутри кнопки (16 px * 0.6 ~ 10 px при кнопке 13 px). */
    private static final float ICON_SCALE = 0.6F;

    private static Field layoutsField;
    private static Method transferButtonGetter;
    private static boolean failed;
    /** Обычная кнопка Minecraft, используем только для отрисовки (тот же вид, что у кнопок JEI). */
    private static GuiButton look;

    private JeiPatternButton() { }

    private static boolean shown(GuiScreen gui) {
        if (failed || gui == null || !gui.getClass().getName().equals(RECIPES_GUI)) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) {
            return false;
        }
        int tab = UniversalTerminalItem.tabOfContainer(mc.player.openContainer);
        return tab >= 0 &&
            tab != UniversalTerminalItem.TAB_PATTERNS &&
            PatternTransfer.isSource(mc.player.openContainer, mc.player);
    }

    /** Кнопки для всех рецептов на странице. */
    private static List<Spot> spots(GuiScreen gui) {
        try {
            if (layoutsField == null) {
                Field f = gui.getClass().getDeclaredField("recipeLayouts");
                f.setAccessible(true);
                layoutsField = f;
            }
            Object list = layoutsField.get(gui);
            if (!(list instanceof List)) {
                return Collections.<Spot>emptyList();
            }
            List<Spot> out = new ArrayList<Spot>();
            for (Object layout : (List<?>) list) {
                if (transferButtonGetter == null) {
                    transferButtonGetter = layout.getClass().getMethod("getRecipeTransferButton");
                }
                Object b = transferButtonGetter.invoke(layout);
                if (!(b instanceof GuiButton) || !UniversalTerminalJei.canSend(layout)) {
                    continue;
                }
                GuiButton plus = (GuiButton) b;
                // сразу справа от штатной «+», такого же размера
                out.add(new Spot(layout, plus.x + plus.width + 2, plus.y, plus.width));
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            failed = true;
            org.apache
                .logging
                .log4j
                .LogManager
                .getLogger(CraftablePlus.MODID)
                .warn("Unable to read JEI recipe buttons, disabling pattern shortcut", t);
            return Collections.<Spot>emptyList();
        }
    }

    @SubscribeEvent
    public static void onDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        GuiScreen gui = event.getGui();
        if (!shown(gui)) {
            return;
        }
        List<Spot> list = spots(gui);
        if (list.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int mx = event.getMouseX();
        int my = event.getMouseY();
        if (look == null) {
            look = new GuiButton(0, 0, 0, 13, 13, "");
        }
        ItemStack icon = UniversalTerminalTabs.iconOf(UniversalTerminalItem.TAB_PATTERNS);
        boolean hovered = false;

        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 300.0F);
        for (Spot s : list) {
            look.x = s.x;
            look.y = s.y;
            look.width = s.size;
            look.height = s.size;
            look.drawButton(mc, mx, my, event.getRenderPartialTicks());
            if (!icon.isEmpty()) {
                float off = (s.size - 16 * ICON_SCALE) / 2.0F;
                GlStateManager.pushMatrix();
                GlStateManager.translate(s.x + off, s.y + off, 0.0F);
                GlStateManager.scale(ICON_SCALE, ICON_SCALE, 1.0F);
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                RenderHelper.enableGUIStandardItemLighting();
                mc.getRenderItem().renderItemIntoGUI(icon, 0, 0);
                RenderHelper.disableStandardItemLighting();
                GlStateManager.disableLighting();
                GlStateManager.popMatrix();
            }
            if (s.contains(mx, my)) {
                hovered = true;
            }
        }
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        if (hovered) {
            List<String> tip = new ArrayList<String>();
            tip.add(I18n.format("ae2craftableplus.jei.to_patterns"));
            GuiUtils.drawHoveringText(tip, mx, my, gui.width, gui.height, 200, mc.fontRenderer);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    /**
     * Клик левой кнопкой: забираем себе (раньше JEI), отправляем рецепт в шаблоны.
     *
     * @param event ввод мыши до обработки экраном рецептов
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMouse(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (!Mouse.getEventButtonState() || Mouse.getEventButton() != 0) {
            return;
        }
        GuiScreen gui = event.getGui();
        if (!shown(gui)) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        // тот же пересчёт координат, что в GuiScreen.handleMouseInput
        int mx = Mouse.getEventX() * gui.width / mc.displayWidth;
        int my = gui.height - Mouse.getEventY() * gui.height / mc.displayHeight - 1;
        for (Spot s : spots(gui)) {
            if (s.contains(mx, my)) {
                event.setCanceled(true);
                mc.getSoundHandler()
                    .playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                Container c = mc.player.openContainer;
                UniversalTerminalJei.send(s.layout, c, mc.player);
                return;
            }
        }
    }

    /** Одна наша кнопка: рецепт и её положение. */
    private static final class Spot {

        final Object layout;
        final int x;
        final int y;
        final int size;

        Spot(Object layout, int x, int y, int size) {
            this.layout = layout;
            this.x = x;
            this.y = y;
            this.size = size;
        }

        boolean contains(int mx, int my) {
            return mx >= x && my >= y && mx < x + size && my < y + size;
        }

    }

}
