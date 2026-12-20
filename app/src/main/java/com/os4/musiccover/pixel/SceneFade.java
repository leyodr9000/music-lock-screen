package com.os4.musiccover.pixel;

/** The Scene controller may carry the previous unlock's fade across screen-off.
 * Never change the system flag, and never excuse a new fade that starts while awake. */
final class SceneFade {
    private boolean carried;

    void wake(boolean locked,boolean fading) { carried=locked && fading; }
    void clear() { carried=false; }
    boolean carried() { return carried; }

    String block(boolean showing,boolean going,boolean fading,String scene) {
        if (!showing || going || !fading) clear();
        if (!showing) return "not-showing";
        if (going) return "going-away";
        if (fading && !(carried && "lock".equals(scene))) return "fading-away";
        return null;
    }
}
