package com.os4.musiccover.pixel;

/** Bounded waits for the native media binding and the lyrics-only layout. */
final class TrackChange {
    static final int WAIT_MS=3200;
    static final int STOP_GRACE_MS=220;
    private long stopDeadline;
    private long deadline, directionUntil;
    private int direction;
    private boolean showedLyrics;
    private long lyricDeadline;

    // A replacement token is only a continuation if the old session disappeared.
    // Two sessions from one package may be separate carousel pages.
    static boolean continuesPlayer(boolean sameToken,boolean oldListed,String oldPackage,String candidate) {
        return sameToken || !oldListed && oldPackage!=null && !oldPackage.isEmpty()
                && oldPackage.equals(candidate);
    }

    static boolean ownsCard(String player,String owner,boolean hasToken,boolean tokenMatches) {
        if (tokenMatches) return true;
        return owner.isEmpty() ? !hasToken : owner.equals(player);
    }

    // Missing artwork isn't a missing track. Only hold real art during a
    // transient metadata gap for the same song, never on a newly bound title.
    static boolean waitForArt(boolean sameTrack,boolean hadRealArt,boolean gotArt) {
        return sameTrack && hadRealArt && !gotArt;
    }

    static boolean useTile(boolean bound,boolean titled,boolean gotArt) {
        return bound && titled && !gotArt;
    }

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

    // An untitled STOPPED/ERROR can be followed by the next BUFFERING snapshot.
    // Bound that interruption independently, without renewing the title deadline.
    boolean confirmingStop() { return stopDeadline!=0; }

    boolean waitForResume(long now) {
        if (!confirmingStop()) stopDeadline=now+STOP_GRACE_MS;
        return now<stopDeadline;
    }

    void resumed() { stopDeadline=0; }

    void ready() { deadline=0; resumed(); }

    // The native title can settle before the new lyric lookup even starts.
    // Keep only the layout, never the old lines, for one uninterrupted gap.
    // Return true only when the host should schedule a timeout redraw.
    boolean updateLyricLayout(boolean eligible,boolean words,boolean loading,long now) {
        if (!eligible || words || !loading) {
            showedLyrics=eligible && words;
            lyricDeadline=0;
        } else if (showedLyrics) {
            showedLyrics=false;
            lyricDeadline=now+WAIT_MS;
            return true;
        } else if (now>=lyricDeadline) {
            lyricDeadline=0;
        }
        return false;
    }

    boolean holdingLyricLayout() { return lyricDeadline!=0; }

    // allowed() checks the native title before this frame's updateLyricLayout().
    boolean hadLyricLayout() { return showedLyrics || holdingLyricLayout(); }

    void reset() {
        ready();
        direction=0;
        showedLyrics=false;
        lyricDeadline=0;
    }
}
