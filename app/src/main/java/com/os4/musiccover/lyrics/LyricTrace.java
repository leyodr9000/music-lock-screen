package com.os4.musiccover.lyrics;

import java.util.ArrayDeque;
import java.util.Iterator;

/** Bounded main-thread history. Only pass state labels and counts, never payloads. */
final class LyricTrace {
    static final int TRACKS=32, EVENTS=256;
    private final long start=System.nanoTime();
    private final ArrayDeque<Entry> recent=new ArrayDeque<>();
    private final ArrayDeque<String> timeline=new ArrayDeque<>();
    private int serial,discarded;
    private Entry active;
    private static final class Entry {
        int number, attempts;
        long when;
        String before,status="pending",page="not-opened";
    }

    static String player(String pkg) {
        if (pkg==null || pkg.isEmpty()) return "none";
        return switch (pkg) {
            case "com.netease.cloudmusic" -> "NetEase";
            case "app.sona.music" -> "Sona";
            case "moe.ouom.neriplayer" -> "Neri";
            case "com.apple.android.music" -> "Apple";
            case "com.spotify.music" -> "Spotify";
            case "com.tencent.qqmusic" -> "QQ";
            default -> "other";
        };
    }
    static String idKind(String id) {
        if (id==null || id.isBlank()) return "absent";
        for (int i=0;i<id.length();i++) if (id.charAt(i)<'0' || id.charAt(i)>'9') return "mixed";
        return "numeric";
    }
    private long now() { return (System.nanoTime()-start)/1000000L; }
    void event(String label) {
        if (timeline.size()>=EVENTS) { timeline.removeFirst(); discarded++; }
        timeline.addLast("+"+now()+"ms #"+(active==null ? "-" : active.number)+" "+label);
    }
    void begin(String publications) {
        if (recent.size()>=TRACKS) recent.removeFirst();
        active=new Entry();
        active.number=++serial;
        active.when=now();
        active.before=publications;
        recent.addLast(active);
    }

    void unbind() { if (active!=null) event("unbind"); active=null; }
    void scheduled() { if (active!=null) active.attempts++; }
    void result(String status) { if (active!=null) active.status=status; }
    void frame(String page) {
        if (active==null || page.equals(active.page)) return;
        active.page=page;
        event("page="+page);
    }

    String snapshot() {
        StringBuilder out=new StringBuilder();
        out.append("\nlyrics uptime=").append(now()).append("ms tracks=").append(serial)
            .append(" evictedEvents=").append(discarded).append(" events=song/text/clear");
        for (Iterator<Entry> it=recent.descendingIterator();it.hasNext();) {
            Entry e=it.next();
            out.append("\ntrack#").append(e.number).append(" page=").append(e.page)
                .append(" attempts=").append(e.attempts).append(" before=").append(e.before)
                .append(' ').append(e.status).append(" bound=+").append(e.when).append("ms");
        }
        out.append("\nlyrics timeline (newest first)");
        for (Iterator<String> it=timeline.descendingIterator();it.hasNext();) out.append('\n').append(it.next());
        return out.toString();
    }
}
