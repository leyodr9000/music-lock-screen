package com.os4.musiccover.lyrics;

/** At most one refresh per binding, with a cross-track cooldown for rapid skips. */
final class BridgeRetry {
    private boolean used;
    private long next;
    void resetTrack() { used=false; }
    boolean claim(long now,boolean playing,boolean mismatch) {
        if (!playing || !mismatch || used || now<next) return false;
        used=true;
        next=now+60000;
        return true;
    }
}
