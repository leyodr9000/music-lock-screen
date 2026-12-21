package com.os4.musiccover.pixel;

/** Analytic unit-mass spring. Velocity is measured in value units per second. */
final class MotionSpring {
    // Compose Material 3 Expressive spatial tokens. Keep native layout inside its
    // endpoints, but let small artwork and press accents follow the full spring.
    static final Spec FAST=new Spec(800,.6);
    static final Spec POP=new Spec(550,.38);
    // Display-only travel. These may cross the endpoint without reopening
    // a closed page or moving the physical fingerprint hit region.
    static final Spec ART=new Spec(210,.42);
    static final Spec ROWS=new Spec(185,.45);
    static final Spec LYRIC=new Spec(270,.58);
    static final Spec PAGE=new Spec(410,.68);
    static final Spec DEFAULT=new Spec(380,.8);
    static final Spec SLOW=new Spec(200,.8);
    static final Spec EFFECT=new Spec(1600,1);
    static final Spec FADE=new Spec(800,1);
    static final Spec SHELF=new Spec(210,.87);
    static final Spec CARD=new Spec(164,.88);

    static final class Spec {
        final double decay,frequency;
        Spec(double stiffness,double damping) {
            decay=Math.sqrt(stiffness)*damping;
            frequency=Math.sqrt(stiffness*(1-damping*damping));
        }
    }
    float value,velocity,goal;
    private float origin,initialSpeed;
    private Spec spec;
    private boolean bounded;

    void start(float from,float speed,float to,Spec spring,boolean limit) {
        value=origin=from;
        velocity=initialSpeed=speed;
        goal=to;
        spec=spring;
        bounded=limit;
    }

    // Evaluate from the last retarget, not by frame count. A dropped frame or
    // a change of refresh rate cannot change the path.
    boolean sample(float millis) {
        double t=millis*.001, k=spec.decay, w=spec.frequency;
        double a=origin-goal, b=initialSpeed+k*a;
        double envelope=Math.exp(-k*t);
        double cos=w==0 ? 1 : Math.cos(w*t);
        double sin=w==0 ? t : Math.sin(w*t)/w;
        double distance=(a*cos+b*sin)*envelope;
        value=(float)(goal+distance);
        velocity=(float)((b*cos-a*w*w*sin)*envelope-k*distance);
        if (bounded) {
            value=Math.max(0,Math.min(1,value));
            if (value==goal && millis>0) return finish();
        }
        if (millis>=800 || Math.abs(distance)<.0005 && Math.abs(velocity)<.012) return finish();
        return false;
    }

    private boolean finish() {
        value=goal;
        velocity=0;
        return true;
    }

    // Critically damped progress for artwork and palette sharing one start time.
    static float blend(long elapsed,float scale) {
        if (scale<=0) return 1;
        if (elapsed<=0) return 0;
        double t=elapsed*.001*FADE.decay/scale;
        return t>=10 ? 1 : (float)(1-(1+t)*Math.exp(-t));
    }
}
