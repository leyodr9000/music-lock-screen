package com.os4.musiccover.pixel;

/** Continuous keyguard-to-shade handoff, driven by the actual panel height. */
final class ShadeMotion {
    static final float HANDOFF=.42f;

    private ShadeMotion() {}

    static float curve(float x,float a,float b) {
        float t=Math.min(1,Math.max(0,(x-a)/(b-a)));
        return t*t*(3-2*t);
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
