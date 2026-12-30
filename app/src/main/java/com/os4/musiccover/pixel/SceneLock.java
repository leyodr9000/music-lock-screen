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
    private final Method transition, sceneGetter, overlaysGetter;
    private final Field scene, overlays;

    SceneLock(ClassLoader loader,Object source) throws ReflectiveOperationException {
        this.source=new WeakReference<>(source);
        transition=PixelReflect.method(loader.loadClass(SOURCE),"getTransitionState");
        Class<?> idle=loader.loadClass("com.android.compose.animation.scene.content.state.TransitionState$Idle");
        scene=PixelReflect.optionalField(idle,"currentScene");
        sceneGetter=scene==null ? PixelReflect.method(idle,"getCurrentScene") : null;
        overlays=PixelReflect.optionalField(idle,"currentOverlays");
        overlaysGetter=overlays==null ? PixelReflect.method(idle,"getCurrentOverlays") : null;
        Class<?> scenes=loader.loadClass("com.android.systemui.scene.shared.model.Scenes");
        Field lockField=PixelReflect.optionalField(scenes,"Lockscreen");
        if (lockField!=null) {
            lockscreen=lockField.get(null);
        } else {
            Object instance=PixelReflect.field(scenes,"INSTANCE").get(null);
            lockscreen=PixelReflect.method(scenes,"getLockscreen").invoke(instance);
        }
    }

    private Class<?> idleType() {
        return scene!=null ? scene.getDeclaringClass() : sceneGetter.getDeclaringClass();
    }

    String snapshot() {
        try {
            Object bound=source.get();
            if (bound==null) return "unavailable";
            Object state=transition.invoke(bound);
            if (state==null) return "unavailable";
            if (!idleType().isInstance(state)) return "transition";
            if (lockscreen==null) return "unavailable";
            Object current=scene!=null ? scene.get(state) : sceneGetter.invoke(state);
            if (!lockscreen.equals(current)) return "other";
            Object layers=overlays!=null ? overlays.get(state) : overlaysGetter.invoke(state);
            if (!(layers instanceof Collection<?> set)) return "unavailable";
            return set.isEmpty() ? "lock" : "overlay";
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            return "unavailable";
        }
    }
}
