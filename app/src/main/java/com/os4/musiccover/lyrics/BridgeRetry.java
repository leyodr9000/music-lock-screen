package com.os4.musiccover.lyrics;

/** A stale owner needs a re-subscription. A missing service needs a fresh register only. */
final class BridgeRetry {
    private boolean used;
    private long next;
    private long nextService;
    private int serviceAttempts;
    void resetTrack() { used=false; serviceAttempts=0; }

    // Schedule only after the SDK has exhausted its own registration retries.
    // A phone without a service must not wake SystemUI indefinitely.
    long serviceDelay(long now) {
        if (serviceAttempts>=2) return -1;
        return Math.max(serviceAttempts==0 ? 1800L : 15000L,nextService-now);
    }
    boolean claimService(long now,boolean playing,boolean missing) {
        if (!playing || !missing || serviceAttempts>=2 || now<nextService) return false;
        nextService=now+(++serviceAttempts==1 ? 15000 : 60000);
        return true;
    }
    boolean claim(long now,boolean playing,boolean mismatch) {
        if (!playing || !mismatch || used || now<next) return false;
        used=true;
        next=now+60000;
        return true;
    }
}
