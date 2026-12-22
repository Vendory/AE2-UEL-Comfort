/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2uelcomfort.bootstrap;

import zone.rong.mixinbooter.IEarlyMixinLoader;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

import java.util.List;

@IFMLLoadingPlugin.Name("AE2UELComfortHotbar")
@IFMLLoadingPlugin.MCVersion("1.12.2")
public final class HotbarLoader implements IFMLLoadingPlugin, IEarlyMixinLoader {

    @Override
    public List<String> getMixinConfigs() {
        return List.of("mixins.ae2uelcomfort.hotbar.json");
    }

}
