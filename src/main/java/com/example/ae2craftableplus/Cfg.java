/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import com.example.ae2craftableplus.compat.MixinFeature;

import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.common.config.Configuration;

import java.io.File;
import java.util.EnumSet;

/**
 * Выключатели мода: config/ae2craftableplus.cfg, категория general. Читаются один раз при первом обращении
 * (в том числе из LateMixins, до инициализации модов), поэтому здесь нет ничего, что тянет клиентские классы.
 * Системные свойства -Dae2craftableplus.cputable=0, .servermixin=0, .jeimixin=0 перекрывают файл.
 */
public final class Cfg {

    private static final EnumSet<MixinFeature> features = EnumSet.allOf(MixinFeature.class);

    private static boolean cpuTable = true;
    private static boolean serverMixin = true;
    private static boolean jeiRecipeMixin = true;

    static {
        try {
            File home = Launch.minecraftHome != null ? Launch.minecraftHome : new File(".");
            Configuration c = new Configuration(new File(new File(home, "config"), "ae2craftableplus.cfg"));
            cpuTable = c.getBoolean("cpuTable", "general", true,
                "CPU table next to the crafting plan window (needs the mod on the server too)"
            );
            serverMixin = c.getBoolean("serverMixin", "general", true,
                "Take CPU data from a mixin in AE2's ContainerCraftConfirm. false: use a player tick handler instead (no AE2 class is patched). Needs a restart"
            );
            jeiRecipeMixin = c.getBoolean("jeiRecipeMixin", "general", true,
                "Mixin into AE2's PacketJEIRecipe that swaps JEI/HEI recipe inputs for craftable ones (client only). Needs a restart"
            );
            for (MixinFeature feature : MixinFeature.values()) {
                if (!c.getBoolean(feature.key, "compatibility", true, feature.description + " Needs a restart.")) {
                    features.remove(feature);
                }
            }
            if (c.hasChanged()) {
                c.save();
            }
        } catch (RuntimeException ex) {
            org.apache
                .logging
                .log4j
                .LogManager
                .getLogger("ae2craftableplus")
                .warn("Cannot read or save configuration", ex);
        }
        cpuTable = prop("ae2craftableplus.cputable", cpuTable);
        serverMixin = prop("ae2craftableplus.servermixin", serverMixin);
        jeiRecipeMixin = prop("ae2craftableplus.jeimixin", jeiRecipeMixin);
    }

    private Cfg() { }

    private static boolean prop(String key, boolean def) {
        String v = System.getProperty(key);
        if (v == null) {
            return def;
        }
        return !"0".equals(v) && !"false".equalsIgnoreCase(v);
    }

    public static boolean enabled(MixinFeature feature) {
        return features.contains(feature);
    }

    public static boolean cpuTable() {
        return cpuTable;
    }

    public static boolean serverMixin() {
        return serverMixin;
    }

    public static boolean jeiRecipeMixin() {
        return jeiRecipeMixin;
    }

}
