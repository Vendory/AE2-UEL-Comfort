/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import com.example.ae2craftableplus.client.SettingsWriter;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * Клиент: переключатель «пополнять стак из МЭ». Значение хранится в config/ae2craftableplus-restock.txt (1 или 0),
 * серверу его сообщает {@link PacketSettings}: при переключении и при входе в мир.
 */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID, value = Side.CLIENT)
public final class RestockClient {

    private static boolean enabled;
    private static boolean show;
    private static boolean pick;
    private static boolean order;
    private static boolean blankPatterns = true;
    private static boolean loaded;

    private RestockClient() { }

    private static File file() {
        return new File(Loader.instance().getConfigDir(), "ae2craftableplus-restock.txt");
    }

    static boolean isEnabled() {
        if (!loaded) {
            loaded = true;
            try {
                File f = file();
                if (f.isFile()) {
                    List<String> lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
                    enabled = !lines.isEmpty() && "1".equals(lines.get(0).trim());
                    show = lines.size() > 1 && "1".equals(lines.get(1).trim());
                    pick = lines.size() > 2 && "1".equals(lines.get(2).trim());
                    order = lines.size() > 3 && "1".equals(lines.get(3).trim());
                    blankPatterns = lines.size() < 5 || "1".equals(lines.get(4).trim());
                }
            } catch (java.io.IOException | SecurityException t) {
                org.apache
                    .logging
                    .log4j
                    .LogManager
                    .getLogger(CraftablePlus.MODID)
                    .warn("Could not read restock settings, using defaults", t);
            }
        }
        return enabled;
    }

    /** Показывать ли на хотбаре количество из МЭ. */
    static boolean isShow() {
        isEnabled(); // дочитать файл
        return show;
    }

    static void toggle() {
        enabled = !isEnabled();
        save();
        send();
    }

    static void toggleShow() {
        show = !isShow();
        HotbarCountsClient.clear(); // старые числа не показываем, сервер пришлёт свежие
        save();
        send();
    }

    static boolean pickEnabled() {
        isEnabled();
        return pick;
    }

    static boolean orderEnabled() {
        isEnabled();
        return order;
    }

    static void togglePick(boolean changeOrder) {
        isEnabled();
        if (changeOrder) {
            order = !order;
        } else {
            pick = !pick;
        }
        save();
    }

    static boolean blankPatternsEnabled() {
        isEnabled();
        return blankPatterns;
    }

    static void toggleBlankPatterns() {
        blankPatterns = !blankPatternsEnabled();
        save();
        send();
    }

    private static void save() {
        String text = String.join("\n", enabled ? "1" : "0", show ? "1" : "0", pick ? "1" : "0", order ? "1" : "0",
                blankPatterns ? "1" : "0"
            ) +
            "\n";
        SettingsWriter.write(file().toPath(), text);
    }

    /**
     * Перехватываем только нажатие кнопки выбора блока в мире.
     *
     * @param event ввод мыши в игровом мире
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPick(MouseEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!event.isButtonstate() ||
            event.getButton() < 0 ||
            mc.currentScreen != null ||
            mc.player == null ||
            !mc.inGameHasFocus ||
            mc.player.isCreative() ||
            mc.player.isSpectator() ||
            !mc.gameSettings.keyBindPickBlock.isActiveAndMatches(event.getButton() - 100) ||
            !pickEnabled() ||
            CpuSync.net == null) {
            return;
        }
        RayTraceResult hit = mc.objectMouseOver;
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK) {
            return;
        }
        net.minecraft.block.state.IBlockState state = mc.world.getBlockState(hit.getBlockPos());
        ItemStack picked = state.getBlock().getPickBlock(state, hit, mc.world, hit.getBlockPos(), mc.player);
        if (!Restock.restockable(picked)) {
            return;
        }
        int slot = mc.player.inventory.getSlotFor(picked);
        if (slot >= 0) {
            // В среде разработки патч СКМ AE2 обращается к необработанному имени поля Minecraft.
            if (!net.minecraftforge.fml.relauncher.FMLLaunchHandler.isDeobfuscatedEnvironment()) {
                return;
            }
            if (slot < 9) {
                mc.player.inventory.currentItem = slot;
            } else {
                mc.playerController.pickItem(slot);
            }
        } else {
            CpuSync.net.sendToServer(new PacketPickBlock(hit.hitVec, orderEnabled()));
        }
        event.setCanceled(true);
    }

    static void send() {
        if (CpuSync.net != null && Minecraft.getMinecraft().getConnection() != null) {
            CpuSync.net.sendToServer(new PacketSettings((isEnabled() ? PacketSettings.FLAG_RESTOCK : 0) |
                    (isShow() ? PacketSettings.FLAG_SHOW : 0) |
                    (blankPatternsEnabled() ? PacketSettings.FLAG_BLANK_PATTERNS : 0)
            ));
        }
    }

    /**
     * При входе в мир говорим серверу, включено ли пополнение (сервер это в файл не пишет).
     *
     * @param e событие появления сущности в мире
     */
    @SubscribeEvent
    public static void onJoin(EntityJoinWorldEvent e) {
        if (e.getWorld().isRemote && e.getEntity() == Minecraft.getMinecraft().player) {
            send();
        }
    }

}
