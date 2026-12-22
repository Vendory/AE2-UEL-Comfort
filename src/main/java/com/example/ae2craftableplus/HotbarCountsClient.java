/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHandSide;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Arrays;

/**
 * Клиент: рисует на хотбаре число «сколько этого предмета в МЭ» вместо обычного числа стака (белым, там же).
 * Реальный стак остаётся как есть: ванильное число скрывается только на время отрисовки хотбара. Число показывается,
 * только если в МЭ есть такой же предмет и включён показ в настройках. Данные присылает сервер ({@link PacketHotbarCounts}).
 */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID, value = Side.CLIENT)
public final class HotbarCountsClient {

    private static final long[] ME = new long[HotbarCounts.SLOTS];
    private static final int[] ID = new int[HotbarCounts.SLOTS];
    private static final int[] META = new int[HotbarCounts.SLOTS];

    static {
        Arrays.fill(ME, -1L);
    }

    private HotbarCountsClient() { }

    static void set(int slot, long count, int itemId, int meta) {
        if (slot >= 0 && slot < HotbarCounts.SLOTS) {
            ME[slot] = count;
            ID[slot] = itemId;
            META[slot] = meta;
        }
    }

    static void clear() {
        Arrays.fill(ME, -1L);
    }

    /**
     * Новый мир: старые числа не нужны.
     *
     * @param e событие появления сущности в мире
     */
    @SubscribeEvent
    public static void onJoin(EntityJoinWorldEvent e) {
        if (e.getWorld().isRemote && e.getEntity() == Minecraft.getMinecraft().player) {
            Arrays.fill(ME, -1L);
        }
    }

    /** 1234 -> 1.2k, 1500000 -> 1.5M. */
    static String format(long n) {
        if (n < 1000L) {
            return Long.toString(n);
        }
        String[] suffix = { "k", "M", "G" };
        double v = n;
        int i = -1;
        while (v >= 1000.0D && i < suffix.length - 1) {
            v /= 1000.0D;
            i++;
        }
        long tenths = (long) (v * 10.0D);
        return (v >= 100.0D || tenths % 10L == 0L
                ? Long.toString(tenths / 10L)
                : (tenths / 10L) + "." + (tenths % 10L)) +
            suffix[i];
    }

    private static final boolean[] custom = new boolean[HotbarCounts.SLOTS];

    private static int slotX(Minecraft mc, int cx, int i) {
        if (i < 9) {
            return cx - 90 + i * 20 + 2; // как в GuiIngame.renderHotbar
        }
        return mc.player.getPrimaryHand().opposite() == EnumHandSide.LEFT ? cx - 91 - 26 : cx + 91 + 10;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHotbarPre(RenderGameOverlayEvent.Pre event) {
        if (event.getType() == RenderGameOverlayEvent.ElementType.HOTBAR) {
            Arrays.fill(custom, false);
        }
    }

    /**
     * Only the overlay sees this copy. The renderer and inventory keep the original stack.
     *
     * @param stack original stack in the hotbar
     */
    public static ItemStack overlayStack(ItemStack stack) {
        var player = Minecraft.getMinecraft().player;
        if (!RestockClient.isShow() || player == null || player.isSpectator() || stack.isEmpty()) {
            return stack;
        }
        for (int i = 0; i < HotbarCounts.SLOTS; i++) {
            if (ME[i] <= 0 ||
                stack != (i < 9 ? player.inventory.getStackInSlot(i) : player.getHeldItemOffhand()) ||
                Item.getIdFromItem(stack.getItem()) != ID[i] ||
                stack.getMetadata() != META[i]) {
                continue;
            }
            custom[i] = true;
            if (stack.getCount() == 1) {
                return stack;
            }
            ItemStack display = stack.copy();
            display.setCount(1);
            return display;
        }
        return stack;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHotbarPost(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.HOTBAR) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        boolean any = false;
        for (int i = 0; i < HotbarCounts.SLOTS; i++) {
            any |= custom[i];
        }
        if (!any || mc.player == null) {
            return;
        }
        ScaledResolution res = event.getResolution();
        int cx = res.getScaledWidth() / 2;
        int y = res.getScaledHeight() - 16 - 3;
        FontRenderer fr = mc.fontRenderer;
        GlStateManager.pushMatrix();
        GlStateManager.disableDepth();
        GlStateManager.disableLighting();
        for (int i = 0; i < HotbarCounts.SLOTS; i++) {
            if (!custom[i]) {
                continue;
            }
            String text = format(ME[i]);
            int w = fr.getStringWidth(text);
            float scale = w > 17 ? 17.0F / w : 1.0F; // длинное число ужимаем, чтобы влезло в слот
            GlStateManager.pushMatrix();
            // правый нижний угол, как у ванильного числа: x + 19 - 2 - ширина, y + 6 + 3
            GlStateManager.translate(slotX(mc, cx, i) + 17.0F - w * scale, y + 9.0F + (1.0F - scale) * 8.0F, 0.0F);
            GlStateManager.scale(scale, scale, 1.0F);
            fr.drawStringWithShadow(text, 0, 0, 0xFFFFFFFF);
            GlStateManager.popMatrix();
        }
        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

}
