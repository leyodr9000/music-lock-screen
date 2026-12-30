package com.os4.musiccover.pixel;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;

/** Reflection helpers that tolerate R8 merging/renaming differences across AOSP builds. */
final class PixelReflect {
    private PixelReflect() {}

    static Method method(Class<?> type, String name, Class<?>... params)
            throws NoSuchMethodException {
        try {
            Method m = type.getMethod(name, params);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException ignored) {}
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {}
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }

    static Method methodStartingWith(Class<?> type, String prefix, Class<?> returnType,
                                     Class<?>... params) throws NoSuchMethodException {
        try {
            Method exact = method(type, prefix, params);
            if (exact.getReturnType() == returnType) return exact;
        } catch (NoSuchMethodException ignored) {}
        try {
            Method renamed = method(type, prefix + "$1", params);
            if (renamed.getReturnType() == returnType) return renamed;
        } catch (NoSuchMethodException ignored) {}
        Method bridgeMatch = null;
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            Method found = findPrefixed(c.getDeclaredMethods(), prefix, returnType, params, false);
            if (found != null) return found;
            if (bridgeMatch == null) {
                bridgeMatch = findPrefixed(c.getDeclaredMethods(), prefix, returnType, params, true);
            }
        }
        Method pub = findPrefixed(type.getMethods(), prefix, returnType, params, false);
        if (pub != null) return pub;
        if (bridgeMatch == null) {
            bridgeMatch = findPrefixed(type.getMethods(), prefix, returnType, params, true);
        }
        if (bridgeMatch != null) return bridgeMatch;
        throw new NoSuchMethodException(type.getName() + "." + prefix + "*");
    }

    private static Method findPrefixed(Method[] methods, String prefix, Class<?> returnType,
                                       Class<?>[] params, boolean allowSyntheticOrBridge) {
        String dollar = prefix + "$";
        String dash = prefix + "-";
        for (Method m : methods) {
            if (!allowSyntheticOrBridge && (m.isSynthetic() || m.isBridge())) continue;
            if (m.getReturnType() != returnType) continue;
            if (!Arrays.equals(m.getParameterTypes(), params)) continue;
            String n = m.getName();
            if (n.equals(prefix) || n.startsWith(dollar) || n.startsWith(dash)) {
                m.setAccessible(true);
                return m;
            }
        }
        return null;
    }

    static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {}
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }

    static Field optionalField(Class<?> type, String name) {
        try { return field(type, name); }
        catch (NoSuchFieldException missing) { return null; }
    }

    static Method optionalMethod(Class<?> type, String name, Class<?>... params) {
        try { return method(type, name, params); }
        catch (NoSuchMethodException missing) { return null; }
    }

    static Constructor<?> constructorAccepting(Class<?> owner, Class<?> argType)
            throws NoSuchMethodException {
        try {
            Constructor<?> exact = owner.getDeclaredConstructor(argType);
            exact.setAccessible(true);
            return exact;
        } catch (NoSuchMethodException ignored) {}
        Constructor<?> match = null;
        for (Constructor<?> ctor : owner.getDeclaredConstructors()) {
            Class<?>[] p = ctor.getParameterTypes();
            if (p.length == 1 && p[0].isAssignableFrom(argType)) {
                if (match != null) {
                    throw new NoSuchMethodException("Ambiguous constructor on " + owner.getName());
                }
                match = ctor;
            }
        }
        if (match == null) {
            throw new NoSuchMethodException(owner.getName() + "(" + argType.getName() + ")");
        }
        match.setAccessible(true);
        return match;
    }
}
