package com.os4.musiccover.pixel;

/** API 36 ships Compose media helpers even when the lock screen uses the View carousel. */
enum PixelPlatform {
    VIEW_ONLY, AUTO, UNSUPPORTED;

    static PixelPlatform forSdk(int sdk) {
        return switch (sdk) {
            case 36 -> VIEW_ONLY;
            case 37 -> AUTO;
            default -> UNSUPPORTED;
        };
    }

    Class<?> viewRoot(ClassLoader loader) throws ReflectiveOperationException {
        if (this==UNSUPPORTED) throw new ClassNotFoundException("Unsupported Android version");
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
