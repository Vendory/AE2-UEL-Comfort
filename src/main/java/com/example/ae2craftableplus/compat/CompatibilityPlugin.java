/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.compat;

import com.example.ae2craftableplus.Cfg;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Не загружает классы AE2, Minecraft или клиента во время выбора миксинов. */
public final class CompatibilityPlugin implements IMixinConfigPlugin {

    private static final Logger LOG = LogManager.getLogger("ae2craftableplus");

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        MixinFeature feature = MixinFeature.forMixin(mixin);
        if (feature == null || Cfg.enabled(feature)) {
            return true;
        }
        LOG.info("Skipping {} for {} (compatibility.{}=false)", mixin, target, feature.key);
        return false;
    }

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
        LOG.info("Applied {} to {}", info.getName(), target);
    }

    @Override
    public void onLoad(String pkg) { }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> own, Set<String> others) { }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) { }

}
