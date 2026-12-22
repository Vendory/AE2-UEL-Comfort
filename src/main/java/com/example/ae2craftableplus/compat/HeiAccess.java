/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.compat;

import org.apache.logging.log4j.LogManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

// HEI screens and addons can declare members with the same name on unrelated classes.
// All accesses are on the client GUI thread.
public final class HeiAccess {

    public static final Object NO_METHOD = new Object();
    private static final ClassValue<HeiAccess> ACCESS = new ClassValue<>() {

        @Override
        protected HeiAccess computeValue(Class<?> type) {
            return new HeiAccess();
        }

    };

    private final Map<String, Field> fields = new HashMap<>();
    private final Map<String, Method> methods = new HashMap<>();
    private final Set<String> warned = new HashSet<>();

    private HeiAccess() { }

    public static Object field(Object target, String name) {
        HeiAccess access = ACCESS.get(target.getClass());
        try {
            Field field = access.fields.get(name);
            if (field == null) {
                field = findField(target.getClass(), name);
                field.setAccessible(true);
                access.fields.put(name, field);
            }
            return field.get(target);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            access.warn(target, name, error);
            return null;
        }
    }

    // A successful void method returns null and must not trigger the fallback.
    public static Object call(Object target, String name) {
        HeiAccess access = ACCESS.get(target.getClass());
        try {
            Method method = access.methods.get(name);
            if (method == null) {
                method = findMethod(target.getClass(), name);
                method.setAccessible(true);
                access.methods.put(name, method);
            }
            return method.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            access.warn(target, name, error);
            return NO_METHOD;
        }
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
            try {
                return owner.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // Check the superclass.
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Method findMethod(Class<?> type, String name) throws NoSuchMethodException {
        for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
            try {
                return owner.getDeclaredMethod(name);
            } catch (NoSuchMethodException ignored) {
                // Check the superclass.
            }
        }
        throw new NoSuchMethodException(name);
    }

    private void warn(Object target, String name, Throwable error) {
        if (warned.add(name)) {
            LogManager.getLogger("ae2craftableplus")
                .warn("HEI: cannot access {}.{}", target.getClass().getName(), name, error);
        }
    }

}
