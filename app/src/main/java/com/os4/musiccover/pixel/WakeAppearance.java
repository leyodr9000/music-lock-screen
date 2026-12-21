package com.os4.musiccover.pixel;

/** Bound a single interactive gap, even when the media row is replaced or never attaches. */
final class WakeAppearance {
    private long powerDeadline,visibleDeadline;

    boolean frame(boolean eligible,boolean interactive,boolean lockReady,long now) {
        if (!eligible || !interactive) {
            powerDeadline=visibleDeadline=0;
            return false;
        }
        // The interactive callback precedes panel power-on by up to several
        // hundred ms. Do not spend the visible handoff waiting for the panel and keyguard.
        if (powerDeadline==0) powerDeadline=now+1000;
        if (now>=powerDeadline) return false;
        if (lockReady && visibleDeadline==0) visibleDeadline=now+220;
        return visibleDeadline==0 || now<visibleDeadline;
    }
}
