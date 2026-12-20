package com.os4.musiccover.pixel;

import java.util.ArrayDeque;

/** A small, process-local history. No logcat, notification data, player names or song text. */
final class PixelReport {
    private static final int LIMIT=40;
    private final ArrayDeque<String> history=new ArrayDeque<>(LIMIT);
    private String lastReason="";
    private int lastCards, lastPage, lastSessions;
    private boolean lastArt, lastLyrics;
    private long start;

    PixelReport() { this(-1); }
    PixelReport(long start) { this.start=start; }

    synchronized String add(long now, String reason, int cards, int page, int sessions,
                            boolean art, boolean lyrics) {
        if (lastReason.equals(reason) && cards==lastCards && page==lastPage
                && sessions==lastSessions && art==lastArt && lyrics==lastLyrics) return null;
        lastReason=reason;
        lastCards=cards;
        lastPage=page;
        lastSessions=sessions;
        lastArt=art;
        lastLyrics=lyrics;
        String line=reason+" cards="+cards+" page="+page+" sessions="+sessions
                +" art="+art+" lyrics="+lyrics;
        if (start<0) start=now;
        if (history.size()>=LIMIT) history.removeFirst();
        history.addLast("+"+(now-start)+"ms "+line);
        return line;
    }

    synchronized String snapshot() { return String.join("\n",history); }
}
