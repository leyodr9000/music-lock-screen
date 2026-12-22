package com.os4.musiccover.pixel;

/** Timeline for the canvas-drawn mini player, in dp. No persistent frame callback. */
final class TitleScroll {
    static final int HOLD_MS=1200;
    private long start=-1;
    float offset, stride;

    void reset() { start=-1; }

    // -1 stops scheduling, 0 requests the next frame, positive values delay the first frame.
    int frame(long now,float width,float available) {
        if (available<=0 || width<=available) {
            reset();
            return -1;
        }
        stride=width+available/3;
        offset=0;
        if (start<0) {
            start=now+HOLD_MS;
            return HOLD_MS;
        }
        if (now<start) return -1;
        offset=(now-start)*.030f;
        if (offset<stride) return 0;
        offset=0;
        start=now+HOLD_MS;
        return HOLD_MS;
    }
}
