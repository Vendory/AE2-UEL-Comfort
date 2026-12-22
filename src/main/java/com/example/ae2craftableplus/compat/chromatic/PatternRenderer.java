/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.compat.chromatic;

import com.example.ae2craftableplus.CraftablePlus;
import com.example.ae2craftableplus.compat.chromatic.PatternPreview.Icon;
import com.example.ae2craftableplus.cpu.CpuDisplay;
import org.apache.logging.log4j.LogManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

final class PatternRenderer {

    private final Class<?> componentType;
    private final Method drawItem;
    private final Method drawFluid;

    private boolean warned;

    PatternRenderer(Class<?> componentType) throws ReflectiveOperationException {
        this.componentType = componentType;
        Class<?> utils = Class.forName("com.slprime.chromatictooltips.util.TooltipRenderUtils");
        drawItem = utils.getMethod("drawItemStack", ItemStack.class, long.class, boolean.class);
        drawFluid = utils.getMethod("drawFluidStack", FluidStack.class, long.class);
    }

    private static void arrow(int x, int y) {
        int color = 0xFF83E4DB;
        Gui.drawRect(x, y - 1, x + 10, y + 1, color);
        for (int i = 0; i < 5; i++) {
            Gui.drawRect(x + 10 + i, y - 5 + i, x + 11 + i, y + 5 - i, color);
        }
    }

    // Chromatic's full-size number overlay is wider than a recipe cell for multi-digit counts.
    private static void drawCount(String label) {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        int width = font.getStringWidth(label);
        float scale = Math.min(0.5F, 16F / Math.max(1, width + 1));
        boolean depth = GL11.glGetBoolean(GL11.GL_DEPTH_TEST);
        GlStateManager.disableDepth();
        try {
            GlStateManager.translate(16 - width * scale, 16 - font.FONT_HEIGHT * scale, 0);
            GlStateManager.scale(scale, scale, 1);
            Gui.drawRect(-1, -1, width + 1, font.FONT_HEIGHT, 0xA0000000);
            font.drawStringWithShadow(label, 0, 0, 0xFFFFFFFF);
        } finally {
            if (depth) {
                GlStateManager.enableDepth();
            }
        }
    }

    Object component(PatternLayout<Icon> layout) {
        return Proxy.newProxyInstance(componentType.getClassLoader(), new Class<?>[] { componentType },
            (proxy, method, args) -> switch (method.getName()) {
                case "getWidth" -> layout.width();
                case "getHeight" -> layout.height();
                case "getSpacing" -> 4;
                case "draw" -> {
                    draw(layout, (int) args[0], (int) args[1]);
                    yield null;
                }
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> "AE2 pattern preview";
                default -> method.isDefault() ? InvocationHandler.invokeDefault(proxy, method, args) : null;
            }
        );
    }

    private void draw(PatternLayout<Icon> layout, int x, int y) {
        boolean blend = GL11.glGetBoolean(GL11.GL_BLEND);
        try {
            for (var cell : layout.cells()) {
                int left = x + cell.x();
                int top = y + cell.y();
                int edge = cell.output() ? 0xFF539894 : 0xFF52566E;
                Gui.drawRect(left, top, left + 19, top + 19, edge);
                Gui.drawRect(left + 1, top + 1, left + 18, top + 18, cell.output() ? 0xFF153535 : 0xFF1E2030);
            }
            arrow(x + layout.arrowX() + 4, y + layout.height() / 2);
            GlStateManager.color(1, 1, 1, 1);
            for (var cell : layout.cells()) {
                if (cell.value() != null) {
                    icon(cell.value(), x + cell.x() + 2, y + cell.y() + 2);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            if (!warned) {
                warned = true;
                LogManager.getLogger(CraftablePlus.MODID).warn("Cannot draw the AE2 pattern preview", error);
            }
        } finally {
            GlStateManager.color(1, 1, 1, 1);
            if (blend) {
                GlStateManager.enableBlend();
            } else {
                GlStateManager.disableBlend();
            }
        }
    }

    private void icon(Icon icon, int x, int y) throws ReflectiveOperationException {
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x, y, 0);
            if (icon.fluid() != null) {
                drawFluid.invoke(null, icon.fluid(), 0L);
            } else {
                drawItem.invoke(null, icon.item(), 0L, false);
            }
            if (icon.fluid() != null || icon.count() > 1) {
                String label = icon.fluid() == null
                    ? CpuDisplay.compact(icon.count())
                    : CpuDisplay.compact(icon.fluid().amount) + "mB";
                drawCount(label);
            }
        } finally {
            GlStateManager.popMatrix();
        }
    }

}
