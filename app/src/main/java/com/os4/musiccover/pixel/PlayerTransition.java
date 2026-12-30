package com.os4.musiccover.pixel;

/** Logical progress stays in [0,1]. Only the presentation may rebound. */
final class PlayerTransition {
    float amount=1;
    private final MotionSpring spring=new MotionSpring(),spatial=new MotionSpring();
    private float flex,fromFlex;
    private long start;
    private boolean running;

    void snap(float value) {
        amount=value;
        flex=0;
        running=false;
    }

    // A re-grab freezes even a partially completed spring. Discard its clock
    // and velocity so the next landing starts at exactly the displayed height.
    boolean frame(boolean sliding,boolean music,long now,float scale) {
        if (sliding) { running=false; return false; }
        float target=music ? 1 : 0;
        if (scale<=0 || amount==target) { snap(target); return false; }
        if (!running || spring.goal!=target) {
            // Mirror opening the notification list on exit, closing it on return.
            spring.start(amount,0,target,music ? MotionSpring.SHELF : MotionSpring.CARD,true);
            spatial.start(amount,0,target,MotionSpring.ROWS,false);
            fromFlex=flex;
            start=now;
            running=true;
        }
        float ms=(now-start)/scale;
        running=!spring.sample(ms);
        amount=spring.value;
        spatial.sample(ms);
        // Positive flex lifts a row. Preserve the visible transform on re-grab
        // and taper the tail before releasing the stock card to SystemUI.
        float blend=ShadeMotion.curve(ms,65,165);
        flex=running ? (fromFlex*(1-blend)+ShadeMotion.rowFlex(amount,spatial.value)*blend)
                *(1-ShadeMotion.curve(ms,300,370)) : 0;
        return running;
    }

    // Keep the type layout stable. Reveal the foreground after the native
    // player has moved down and show native rows only as it nears home.
    float travel() { return ShadeMotion.curve(amount,.14f,.86f); }
    float rowFlex() { return flex; }
    float foreground() { return ShadeMotion.curve(amount,.40f,.96f); }
    float rows() { return 1-ShadeMotion.curve(amount,.01f,.30f); }
    float pill() { return ShadeMotion.curve(amount,.28f,.92f); }
}
