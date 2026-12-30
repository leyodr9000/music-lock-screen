package com.os4.musiccover.pixel;

/** API 36 ships Compose media helpers even when the lock screen uses the View carousel. */
enum PixelPlatform {
    VIEW_ONLY, AUTO, SCENE_ONLY, UNSUPPORTED;

    static PixelPlatform forSdk(int sdk) {
        return switch (sdk) {
            case 36 -> VIEW_ONLY;
            case 37 -> AUTO;
            case 38 -> SCENE_ONLY;
            default -> UNSUPPORTED;
        };
    }

    static Boolean sceneEnabled(ClassLoader loader) {
        try {
            Class<?> flags = loader.loadClass("com.android.systemui.Flags");
            java.lang.reflect.Method m = flags.getMethod("sceneContainer");
            if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.getReturnType() == boolean.class) {
                boolean enabled = Boolean.TRUE.equals(m.invoke(null));
                if (!enabled) return Boolean.FALSE;
                try {
                    Class<?> wrapper = loader.loadClass("com.android.systemui.scene.shared.flag.SceneContainerFlag");
                    java.lang.reflect.Field variant = PixelReflect.optionalField(wrapper, "isEnabledOnVariant");
                    if (variant != null && java.lang.reflect.Modifier.isStatic(variant.getModifiers())
                            && variant.getType() == boolean.class && !variant.getBoolean(null)) {
                        return Boolean.FALSE;
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {}
                return Boolean.TRUE;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
        try {
            Class<?> wrapper = loader.loadClass("com.android.systemui.scene.shared.flag.SceneContainerFlag");
            java.lang.reflect.Method m = wrapper.getMethod("isEnabled");
            if (java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.getReturnType() == boolean.class) {
                return Boolean.TRUE.equals(m.invoke(null));
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
        return null;
    }

    static boolean shouldTryScene(PixelPlatform platform, Boolean sceneFlag) {
        return (platform==AUTO || platform==SCENE_ONLY) && !Boolean.FALSE.equals(sceneFlag);
    }

    Class<?> viewRoot(ClassLoader loader) throws ReflectiveOperationException {
        if (this!=VIEW_ONLY && this!=AUTO) throw new ClassNotFoundException("Unsupported View host");
        Class<?> root=loader.loadClass("com.android.systemui.shade.NotificationShadeWindowView");
        if (this==VIEW_ONLY) {
            // Reject incompatible Android 16 layouts before registering any callbacks.
            loader.loadClass("com.android.systemui.statusbar.notification.stack.MediaContainerView");
            loader.loadClass("com.android.systemui.media.controls.ui.view.MediaScrollView");
            root.getDeclaredMethod("onAttachedToWindow");
        }
        return root;
    }
}
