package com.os4.musiccover.pixel;

import com.os4.musiccover.SystemColors;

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

    enum Icon { NONE, LOCK, FINGERPRINT, UNLOCK }

    static boolean keepColor(int mask,Icon icon) {
        int part=switch (icon) {
            case LOCK -> SystemColors.LOCK;
            case UNLOCK -> SystemColors.UNLOCK;
            case FINGERPRINT -> SystemColors.FINGERPRINT;
            // Avoid a flash of color between drawable states.
            case NONE -> SystemColors.LOCK|SystemColors.UNLOCK|SystemColors.FINGERPRINT;
        };
        return (mask&part)!=0;
    }

    // DeviceEntryIconView encodes the glyph and AOD independently. During
    // wake the ambient flag can outlive the transition to the live album.
    static Icon icon(int[] states,boolean liveAlbum) {
        Icon icon=Icon.NONE;
        for (int attr:states) {
            if (attr==android.R.attr.state_single && !liveAlbum) return Icon.NONE;
            Icon next=switch (attr) {
                case android.R.attr.state_first -> Icon.LOCK;
                case android.R.attr.state_middle -> Icon.FINGERPRINT;
                case android.R.attr.state_last -> Icon.UNLOCK;
                default -> Icon.NONE;
            };
            if (next==Icon.NONE) continue;
            if (icon!=Icon.NONE && icon!=next) return Icon.NONE;
            icon=next;
        }
        return icon;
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

    static int resolve(String layers,int selected,boolean expanded,boolean knownIcon) {
        return expanded && knownIcon && "stock".equals(layers) && (selected==1 || selected==2)
                ? selected : 0;
    }

    // Half-screen notifications restore the stock layers, but the album still
    // owns their colors. Check the applied mode, not the saved preference.
    static boolean canTintIcon(String layers,int appliedMode,Icon icon) {
        return appliedMode!=2 && icon!=Icon.NONE && "stock".equals(layers);
    }

    static boolean tintBackground(String layers,int appliedMode,boolean albumTint) {
        return albumTint && appliedMode==0 && "stock".equals(layers);
    }
}
