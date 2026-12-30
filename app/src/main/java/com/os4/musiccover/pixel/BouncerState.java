package com.os4.musiccover.pixel;

import java.lang.reflect.Field;

/** Verify the entire state source before installing any lock-screen overlays. */
final class BouncerState {
    private final Field monitor, showing, fullyShown;

    private static Field get(Class<?> type, String name) throws ReflectiveOperationException {
        Field f=type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
    private static Field flag(Class<?> type,String name) throws ReflectiveOperationException {
        Field f=get(type,name);
        if (f.getType()!=boolean.class) throw new NoSuchFieldException(name);
        return f;
    }
    static BouncerState resolve(Class<?> type) throws ReflectiveOperationException {
        try {
            return new BouncerState(null,flag(type,"mPrimaryBouncerShowing"),null);
        } catch (NoSuchFieldException stock) {
            Field monitor=get(type,"mKeyguardUpdateMonitor");
            return new BouncerState(monitor,flag(monitor.getType(),"mPrimaryBouncerIsOrWillBeShowing"),
                    flag(monitor.getType(),"mPrimaryBouncerFullyShown"));
        }
    }
    static BouncerState resolveOptional(Class<?> type) throws ReflectiveOperationException {
        try {
            return resolve(type);
        } catch (NoSuchFieldException absent) {
            return null;
        }
    }
    private BouncerState(Field monitor,Field showing,Field fullyShown) {
        this.monitor=monitor;
        this.showing=showing;
        this.fullyShown=fullyShown;
    }
    boolean active(Object controller) throws IllegalAccessException {
        if (controller==null) return true;
        Object target=monitor==null ? controller : monitor.get(controller);
        return target==null || showing.getBoolean(target) || fullyShown!=null && fullyShown.getBoolean(target);
    }
}
