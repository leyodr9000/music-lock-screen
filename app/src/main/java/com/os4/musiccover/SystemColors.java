package com.os4.musiccover;

/** Stable settings bits shared by the app and both SystemUI layouts. */
public final class SystemColors {
    private SystemColors() {}

    public static final String KEY="keep_system_colors";
    public static final String SPLIT="separate_pill_colors";
    public static final int PILL=1, LOCK=2, UNLOCK=4, FINGERPRINT=8, LEFT=16, RIGHT=32,
            SHELF=64, CLOCK=128, PLAYER=256, SWITCH=512, NOTIFICATION=1024;
    public static final int SHORTCUTS=LEFT|RIGHT;
    public static final int ALL=PILL|LOCK|UNLOCK|FINGERPRINT|SHORTCUTS|SHELF|CLOCK|PLAYER|SWITCH|NOTIFICATION;

    public static int valid(int mask) { return mask<0 ? 0 : mask&ALL; }

    // The original PILL bit covered both the folded player and the expanded notification button.
    public static int fromSaved(int mask,boolean split) {
        int clean=valid(mask);
        if (split) return clean;
        return (clean&~NOTIFICATION) | ((clean&PILL)!=0 ? NOTIFICATION : 0);
    }

    // Use physical window coordinates for both layouts, including RTL.
    // An unmeasured shortcut retains its native appearance.
    public static boolean keepShortcut(int mask,float x,float middle) {
        int sides=mask&SHORTCUTS;
        if (sides==0) return false;
        if (!(middle>0 && x>0 && x<middle*2) || x==middle) return true;
        return (sides&(x<middle ? LEFT : RIGHT))!=0;
    }
}
