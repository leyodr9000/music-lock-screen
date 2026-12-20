package com.os4.musiccover.pixel;

/** Continuous keyguard-to-shade handoff, driven by the actual panel height. */
final class ShadeMotion {
    static final float HANDOFF=.42f;

    private ShadeMotion() {}

    // SystemUI can stop drawing for an arbitrary time while the shade is
    // stationary. Only start the timeout as the lockscreen returns.
    static final class TintHandoff {
        private long returning=-1;

        boolean keep(boolean lockedShade,boolean locked,long now) {
            if (lockedShade) {
                returning=-1;
                return true;
            }
            if (!locked) return false;
            if (returning<0) returning=now;
            return now-returning<200;
        }

        void reset() { returning=-1; }
    }

    static float curve(float x,float a,float b) {
        float t=Math.min(1,Math.max(0,(x-a)/(b-a)));
        return t*t*(3-2*t);
    }

    // The credential scrim starts blurring a few frames after its visibility flag.
    static float exitWash(long elapsed) {
        return 1-curve(elapsed,40,185);
    }

    // Motion ends at either the stock card or the bottom capsule. A capsule
    // transition must never pass through the unfolded notification layout.
    static float dockProgress(boolean mini,float open) {
        return mini ? 1f : open;
    }
    static float playerAlpha(float open) { return curve(open,.28f,.95f); }
    static float capsuleAlpha(float open) { return 1-curve(open,0,.56f); }

    // On the wallpaper page the player starts hidden, so the shelf can follow
    // immediately instead of waiting for the cover player's long upward trip.
    static float miniPlayerAlpha(float reveal) { return curve(reveal,0f,.82f); }
    static float miniRowsAlpha(float reveal) { return curve(reveal,.16f,.96f); }
    static float miniOffsetDp(float reveal,boolean shelf) {
        return (1-reveal)*(shelf ? 98f : 76f);
    }

    static float cardTravel(float reveal) {
        // Follow the original fast-out travel, easing only the last 12% so
        // the card doesn't hit its stop while the rows are fading in.
        if (reveal<=.65f) return 1-reveal/.75f;
        float tail=Math.max(0,.85f-reveal);
        return tail*tail/.30f;
    }

    static float rowsAlpha(float reveal) {
        return curve(reveal,.74f,1f);
    }

    static float background(float pull) {
        return 1-curve(pull,.055f,.285f);
    }

    static float offset(int remaining,int height,float pull) {
        // The notification stack is moving down at the same time. Retract
        // only the residual distance, then let the native card continue.
        float residual=Math.max(0,remaining-height*.076f*curve(pull,.01f,.36f));
        return residual*(1-curve(pull,.32f,HANDOFF));
    }
}
