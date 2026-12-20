package com.os4.musiccover.pixel;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.lang.ref.WeakReference;

/** Read the actual scene assigned to this window. Never change the system's lock state. */
final class SceneLock {
    static final String SOURCE="com.android.systemui.scene.shared.model.SceneDataSourceDelegator";
    private final Object lockscreen;
    private final WeakReference<Object> source;
    private final Method transition;
    private final Field scene, overlays;

    SceneLock(ClassLoader loader,Object source) throws ReflectiveOperationException {
        this.source=new WeakReference<>(source);
        transition=loader.loadClass(SOURCE).getDeclaredMethod("getTransitionState");
        transition.setAccessible(true);
        Class<?> idle=loader.loadClass("com.android.compose.animation.scene.content.state.TransitionState$Idle");
        scene=field(idle,"currentScene");
        overlays=field(idle,"currentOverlays");
        lockscreen=field(loader.loadClass("com.android.systemui.scene.shared.model.Scenes"),"Lockscreen").get(null);
    }

    private static Field field(Class<?> type,String name) throws ReflectiveOperationException {
        Field f=type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    String snapshot() {
        try {
            Object bound=source.get();
            if (bound==null) return "unavailable";
            Object state=transition.invoke(bound);
            if (state==null) return "unavailable";
            if (!scene.getDeclaringClass().isInstance(state)) return "transition";
            if (lockscreen==null) return "unavailable";
            if (!lockscreen.equals(scene.get(state))) return "other";
            Object layers=overlays.get(state);
            if (!(layers instanceof Collection<?> set)) return "unavailable";
            return set.isEmpty() ? "lock" : "overlay";
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            return "unavailable";
        }
    }
}
