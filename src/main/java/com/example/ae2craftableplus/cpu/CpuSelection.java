/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.cpu;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.container.implementations.ContainerCraftConfirm;
import org.apache.logging.log4j.LogManager;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** The index sent back to AE2 is the position in its original list, including any gaps. */
public final class CpuSelection {

    private static final VarHandle RECORDS = records();
    private static final ClassValue<Optional<Method>> GETTERS = new ClassValue<>() {

        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            try {
                Method method = type.getDeclaredMethod("getCpu");
                method.setAccessible(true);
                return Optional.of(method);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                warn(error);
                return Optional.empty();
            }
        }

    };

    private static boolean warned;

    private final Map<Object, Integer> indices = new IdentityHashMap<>();
    private final int size;

    CpuSelection(List<?> rows, Function<Object, Object> getter) {
        size = rows.size();
        int index = 0;
        for (Object row : rows) {
            Object cpu = row == null ? null : getter.apply(row);
            if (cpu != null) {
                indices.putIfAbsent(cpu, index);
            }
            index++;
        }
    }

    public static CpuSelection read(ContainerCraftConfirm container) {
        try {
            if (RECORDS != null && RECORDS.get(container) instanceof List<?> rows) {
                return new CpuSelection(rows, CpuSelection::cpu);
            }
        } catch (RuntimeException | LinkageError error) {
            warn(error);
        }
        return new CpuSelection(List.of(), Function.identity());
    }

    static boolean available() {
        return RECORDS != null;
    }

    private static VarHandle records() {
        // Looking up every declared field also resolves the optional client GUI on a server.
        try {
            Class<?> type = ContainerCraftConfirm.class;
            var access = MethodHandles.privateLookupIn(type, MethodHandles.lookup());
            try {
                return access.findVarHandle(type, "cpus", ArrayList.class);
            } catch (NoSuchFieldException alternate) {
                return access.findVarHandle(type, "cpus", List.class);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            warn(error);
            return null;
        }
    }

    private static ICraftingCPU cpu(Object record) {
        Method method = GETTERS.get(record.getClass()).orElse(null);
        if (method == null) {
            return null;
        }
        try {
            return method.invoke(record) instanceof ICraftingCPU cpu ? cpu : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            warn(error);
            return null;
        }
    }

    private static void warn(Throwable error) {
        if (warned) {
            return;
        }
        warned = true;
        LogManager.getLogger("ae2craftableplus")
            .warn("Cannot read AE2 CPU selection, keeping unavailable rows disabled", error);
    }

    public int size() {
        return size;
    }

    public int indexOf(Object cpu) {
        return indices.getOrDefault(cpu, -1);
    }

}
