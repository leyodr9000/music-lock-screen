package com.os4.musiccover.pixel;

/** A single bounded grace period for a track's metadata, artwork and native label. */
final class TrackChange {
    static final int WAIT_MS=3200;
    private long deadline, directionUntil;
    private int direction;

    void tap(int value,long now) {
        direction=value;
        directionUntil=now+WAIT_MS;
    }

    int takeDirection(long now) {
        int value=now<directionUntil ? direction : 0;
        direction=0;
        return value;
    }

    boolean pending() { return deadline!=0; }

    boolean hold(long now) {
        if (!pending()) deadline=now+WAIT_MS;
        return now<deadline;
    }

    void ready() { deadline=0; }

    void reset() {
        ready();
        direction=0;
    }
}
