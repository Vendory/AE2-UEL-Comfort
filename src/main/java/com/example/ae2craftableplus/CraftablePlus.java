/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import org.apache.logging.log4j.LogManager;

import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.network.NetworkCheckHandler;
import net.minecraftforge.fml.relauncher.Side;

import java.util.Map;

/**
 * Главный класс мода. Клиентских классов здесь быть не должно: он грузится и на выделенном сервере.
 * Клиентская часть: {@link PlusOverlay} (плюс на слотах), {@link CpuTable}, остальные Side.CLIENT-классы.
 * Серверная часть: {@link CpuSync}. Мод необязателен на любой из сторон.
 */
@Mod(modid = CraftablePlus.MODID, name = "@{MOD_NAME}", version = CraftablePlus.VERSION,
    acceptedMinecraftVersions = "[1.12.2]", dependencies = "required-after:appliedenergistics2;after:chromatictooltips"
)
public class CraftablePlus {

    public static final String MODID = "ae2craftableplus";
    public static final String VERSION = "@{MOD_VERSION}";

    // Optional on either side. A different build number alone does not imply a protocol change.
    @NetworkCheckHandler
    public boolean checkVersions(Map<String, String> remote, Side side) {
        String version = remote.get(MODID);
        if (version != null && !VERSION.equals(version)) {
            LogManager.getLogger(MODID)
                .warn("AE2 Comfort version mismatch: local {}, remote {} {}. Network features may differ.", VERSION,
                    side, version
                );
        }
        return true;
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        CpuSync.init();
        if (event.getSide().isClient()) {
            UniversalTerminalKey.init();
        }
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        UniversalTerminal.registerHandler();
        // ChromaticTooltips необязателен; ChromaticCompat не трогает клиентские классы напрямую
        if (event.getSide().isClient() && Loader.isModLoaded("chromatictooltips")) {
            ChromaticCompat.init();
        }
    }

}
