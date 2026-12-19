package com.os4.musiccover.pixel;

/** One deadline per reading session. Frames, lyric changes and temporary gaps do not extend it. */
final class LyricTimer {
    private long start=-1;
    private int seconds;

    void touch() { start=-1; }

    long update(long now,boolean reading,boolean playing,int duration) {
        if (!reading || duration!=seconds) {
            start=-1;
            seconds=duration;
        }
        if (!reading || !playing) return 0;
        if (start<0) start=now;
        if (seconds==0) return Long.MAX_VALUE;
        return Math.max(0,start+seconds*1000L-now);
    }
}
