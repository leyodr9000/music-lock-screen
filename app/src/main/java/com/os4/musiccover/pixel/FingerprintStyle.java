package com.os4.musiccover.pixel;

/** Keep the system's temporary View fades out of the user-style decision. */
final class FingerprintStyle {
    private FingerprintStyle() {}

    // A Scene holder can animate the pair as a unit. Elevation by itself has no effect
    // on either layer's appearance. Keep independent scale and nonuniform changes protected.
    static boolean customScale(boolean scene,float bx,float by,float fx,float fy) {
        if (scene && bx>0 && Math.abs(bx-by)<.001f && Math.abs(bx-fx)<.001f && Math.abs(by-fy)<.001f)
            return false;
        return Math.abs(bx-1)>.01f || Math.abs(by-1)>.01f || Math.abs(fx-1)>.01f || Math.abs(fy-1)>.01f;
    }

    static String classify(int backgroundAlpha,int iconAlpha,boolean transformed,boolean resized,
                           boolean ready,boolean nativeDrawables) {
        if (backgroundAlpha!=255 || iconAlpha!=255) return "alpha";
        if (transformed) return "transform";
        if (resized) return "size";
        if (!ready) return "unknown";
        return nativeDrawables ? "stock" : "drawable";
    }

    // SystemUI can deliver the AOD drawable bit after the interactive page is up.
    static boolean fingerprint(boolean middle,boolean single,boolean liveAlbum) {
        return middle && (!single || liveAlbum);
    }

    // On View, the sensor fades with the drag and the player is still over it.
    // Keep its style until the stage is handed to SystemUI in either direction.
    static boolean onAlbum(boolean wallpaper,boolean rows,boolean view,float pull) {
        return !wallpaper && !rows && (view ? pull<ShadeMotion.HANDOFF : pull==0);
    }

    // Decide on the first guarded frame, before the dock resets its notification
    // state. A later frame must not turn a half-screen notification into an album.
    static boolean carryCredential(boolean transition,boolean wasVisible,boolean wasAlbum,
                                   boolean carried,int selected) {
        return transition && (selected==1 || selected==2) && (wasVisible ? wasAlbum : carried);
    }

    static int resolve(String layers,int selected,boolean expanded,boolean fingerprint) {
        return expanded && fingerprint && "stock".equals(layers) && (selected==1 || selected==2)
                ? selected : 0;
    }
}
