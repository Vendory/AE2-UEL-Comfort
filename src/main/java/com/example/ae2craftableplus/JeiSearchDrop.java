/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.gui.IGhostIngredientHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.FluidStack;

import java.awt.Rectangle;
import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Перетаскивание предмета из JEI/HEI в строку поиска ME-терминала: в поиск подставляется его название.
 *
 * <p>Обработчик AE2 (слоты шаблонов и т.п.) висит на AEBaseGui, и HEI берёт для экрана один обработчик из карты
 * «класс и обработчик» в порядке обхода карты. Чтобы результат не зависел от порядка, наш обработчик отдаёт цели и
 * AE2 (делегат), и свои, а запись AEBaseGui подменяется на него, когда HEI уже запущен.
 */
@JEIPlugin
public class JeiSearchDrop implements IModPlugin {

    private static final Logger LOG = LogManager.getLogger(CraftablePlus.MODID);
    private static final String MONITORABLE = "appeng.client.gui.implementations.GuiMEMonitorable";
    private static final String AE_BASE_GUI = "appeng.client.gui.AEBaseGui";
    private static final String GUI_PACKAGE = "appeng/client/gui/";

    /** Родной обработчик AE2 с AEBaseGui; null, пока не найден. */
    private static volatile IGhostIngredientHandler<?> delegate;

    /** GuiMEMonitorable и все его подклассы из того же jar. */
    private static List<Class<?>> terminalClasses(Class<?> base) {
        List<Class<?>> out = new ArrayList<Class<?>>();
        out.add(base);
        try {
            java.security.CodeSource source = base.getProtectionDomain().getCodeSource();
            if (source == null) {
                return out;
            }
            File file = new File(source.getLocation().toURI());
            if (!file.isFile()) {
                return out;
            }
            List<String> names = new ArrayList<String>();
            try (JarFile jar = new JarFile(file)) {
                for (Enumeration<JarEntry> e = jar.entries(); e.hasMoreElements();) {
                    String n = e.nextElement().getName();
                    if (n.startsWith(GUI_PACKAGE) && n.endsWith(".class") && n.indexOf('$') < 0) {
                        names.add(n.substring(0, n.length() - 6).replace('/', '.'));
                    }
                }
            }
            for (String n : names) {
                try {
                    Class<?> c = Class.forName(n, false, base.getClassLoader());
                    if (c != base && base.isAssignableFrom(c)) {
                        out.add(c);
                    }
                } catch (ClassNotFoundException | SecurityException | LinkageError t) {
                    LOG.debug("Skipping unavailable AE2 GUI {}", n, t);
                }
            }
        } catch (java.io.IOException | java.net.URISyntaxException | RuntimeException | LinkageError t) {
            LOG.warn("JeiSearchDrop: failed to enumerate terminal subclasses", t);
        }
        return out;
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        if (owner == null) {
            return null;
        }
        for (Class<?> c = owner.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(owner);
            } catch (NoSuchFieldException ignored) {
                // ищем у родителя
            }
        }
        return null;
    }

    private static String nameOf(Object ingredient) {
        String name = null;
        if (ingredient instanceof ItemStack && !((ItemStack) ingredient).isEmpty()) {
            name = ((ItemStack) ingredient).getDisplayName();
        } else if (ingredient instanceof FluidStack) {
            name = ((FluidStack) ingredient).getLocalizedName();
        }
        if (name == null) {
            return null;
        }
        name = TextFormatting.getTextWithoutFormattingCodes(name);
        return name == null || name.isEmpty() ? null : name;
    }

    @Override
    @SuppressWarnings({ "unchecked", "rawtypes" })
    public void register(IModRegistry registry) {
        try {
            // На GuiMEMonitorable нельзя ссылаться напрямую (Mouse Tweaks), поэтому класс берём по имени.
            Class<?> base = Class.forName(MONITORABLE, false, JeiSearchDrop.class.getClassLoader());
            List<String> done = new ArrayList<String>();
            for (Class<?> c : terminalClasses(base)) {
                try {
                    registry.addGhostIngredientHandler((Class) c, new Handler());
                    done.add(c.getSimpleName());
                } catch (RuntimeException | LinkageError t) {
                    LOG.warn("JeiSearchDrop: failed to register " + c.getName(), t);
                }
            }
            LOG.info("JeiSearchDrop: handler registered for {}", done);
        } catch (ClassNotFoundException | RuntimeException | LinkageError t) {
            LOG.warn("JeiSearchDrop: failed to register the handler", t);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        try {
            Object overlay = field(runtime, "ingredientListOverlay");
            Object helper = field(overlay, "guiScreenHelper");
            Object mapObj = field(helper, "ghostIngredientHandlers");
            if (!(mapObj instanceof Map)) {
                LOG.warn("JeiSearchDrop: HEI handler map not found, handler order is not pinned");
                return;
            }
            Map<Object, Object> map = (Map<Object, Object>) mapObj;
            Class<?> aeBase = Class.forName(AE_BASE_GUI, false, JeiSearchDrop.class.getClassLoader());
            Object current = map.get(aeBase);
            if (current instanceof Handler) {
                return; // уже подменено (повторный запуск среды выполнения)
            }
            if (current instanceof IGhostIngredientHandler) {
                delegate = (IGhostIngredientHandler<?>) current;
            }
            map.put(aeBase, new Handler());
            LOG.info("JeiSearchDrop: AEBaseGui entry replaced, AE2 delegate: {}",
                current == null ? "not found" : current.getClass().getName()
            );
        } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
            LOG.warn("JeiSearchDrop: failed to pin the handler on AEBaseGui", t);
        }
    }

    // ---- сам обработчик ----

    private static final class Handler implements IGhostIngredientHandler<GuiScreen> {

        private final Set<Class<?>> seen = new HashSet<Class<?>>();

        private boolean delegateFailed;
        private boolean searchFailed;

        @Override
        @SuppressWarnings({ "unchecked", "rawtypes" })
        public <I> List<IGhostIngredientHandler.Target<I>> getTargets(GuiScreen gui, I ingredient, boolean doStart) {
            List<IGhostIngredientHandler.Target<I>> out = new ArrayList<IGhostIngredientHandler.Target<I>>();
            IGhostIngredientHandler d = delegate;
            if (d != null && gui instanceof appeng.client.gui.AEBaseGui) {
                try {
                    List<IGhostIngredientHandler.Target<I>> other = d.getTargets(gui, ingredient, doStart);
                    if (other != null) {
                        out.addAll(other);
                    }
                } catch (RuntimeException | LinkageError t) {
                    if (!delegateFailed) {
                        delegateFailed = true;
                        LOG.warn("JeiSearchDrop: AE2 handler threw an error", t);
                    }
                }
            }
            IGhostIngredientHandler.Target<I> mine = searchTarget(gui, ingredient);
            if (mine != null) {
                out.add(mine);
            }
            if (seen.add(gui.getClass())) {
                LOG.info("JeiSearchDrop: targets for {}: AE2 {}, search {}", gui.getClass().getSimpleName(),
                    out.size() - (mine == null ? 0 : 1), mine != null
                );
            }
            return out;
        }

        @Override
        @SuppressWarnings({ "unchecked", "rawtypes" })
        public void onComplete() {
            IGhostIngredientHandler d = delegate;
            if (d != null) {
                try {
                    d.onComplete();
                } catch (RuntimeException | LinkageError t) {
                    if (!delegateFailed) {
                        delegateFailed = true;
                        LOG.warn("JeiSearchDrop: AE2 handler failed to finish", t);
                    }
                }
            }
        }

        private <I> IGhostIngredientHandler.Target<I> searchTarget(GuiScreen gui, I ingredient) {
            final String text = nameOf(ingredient);
            if (text == null) {
                return null;
            }
            final TerminalSearchAccess access;
            try {
                access = TerminalSearchAccess.bind(gui);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
                if (!searchFailed) {
                    searchFailed = true;
                    LOG.warn("JeiSearchDrop: cannot bind the terminal search field", t);
                }
                return null;
            }
            if (access == null) {
                return null; // не терминал (или поле поиска не найдено): остаётся только AE2
            }
            final Rectangle area = access.area();
            return new IGhostIngredientHandler.Target<I>() {

                @Override
                public Rectangle getArea() {
                    return area;
                }

                @Override
                public void accept(I dropped) {
                    try {
                        access.set(text);
                        access.focus();
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError t) {
                        LOG.warn("JeiSearchDrop: failed to apply the search", t);
                    }
                }

            };
        }

    }

}
