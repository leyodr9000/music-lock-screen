package com.os4.musiccover.pixel;

import android.animation.ValueAnimator;
import android.view.animation.LinearInterpolator;

/** Main-thread animation clock, with Android duration scaling and no idle callbacks. */
final class SpringDriver {
    interface Frame { void apply(float value); }
    private final MotionSpring spring=new MotionSpring();
    private final ValueAnimator clock=ValueAnimator.ofFloat(0,800);
    private final Frame frame;

    SpringDriver(Frame callback) {
        frame=callback;
        clock.setDuration(800);
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(a -> {
            boolean done=spring.sample((float)a.getAnimatedValue());
            if (done && a.getAnimatedFraction()<1) clock.cancel();
            frame.apply(spring.value);
        });
    }
    boolean running() { return clock.isStarted(); }
    void cancel() { clock.cancel(); }

    void to(float from,float goal,MotionSpring.Spec spec) {
        move(from,goal,spec,true,0,0);
    }
    void press(float from,boolean down) {
        // A tap shorter than a single frame still gets a small compression.
        float boost=!down && running() ? Math.max(0,30*(1-from)-spring.velocity) : 0;
        move(from,down?1:0,down?MotionSpring.EFFECT:MotionSpring.POP,false,0,boost);
    }
    void move(float from,float goal,MotionSpring.Spec spec,boolean bounded,long delay,float impulse) {
        float speed=running() ? spring.velocity : 0;
        clock.cancel();
        speed+=impulse;
        if (!ValueAnimator.areAnimatorsEnabled() || from==goal && speed==0) {
            frame.apply(goal);
            return;
        }
        spring.start(from,speed,goal,spec,bounded);
        clock.setStartDelay(delay);
        clock.start();
    }
}
