/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Keyboard;

/** Клиент: клавиша «Открыть универсальный терминал» (по умолчанию Shift+U, меняется в настройках управления). */
public final class UniversalTerminalKey {

    private static KeyBinding key;

    private UniversalTerminalKey() { }

    /** Вызывается из preInit главного класса только на клиенте. */
    static void init() {
        key = new KeyBinding("key.ae2craftableplus.open_universal", KeyConflictContext.IN_GAME, KeyModifier.SHIFT,
            Keyboard.KEY_U, "key.categories.ae2craftableplus"
        );
        ClientRegistry.registerKeyBinding(key);
        MinecraftForge.EVENT_BUS.register(new UniversalTerminalKey());
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        while (key.isPressed()) {
            if (CpuSync.net != null) {
                CpuSync.net.sendToServer(new PacketOpenTerminal());
            }
        }
    }

}
