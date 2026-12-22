package com.os4.musiccover.lyrics;

import java.util.ArrayDeque;
import java.util.Iterator;

/** Bounded main-thread history. Only pass state labels and counts, never payloads. */
final class LyricTrace {
    static final int TRACKS=32, EVENTS=256;
    private final java.util.function.LongSupplier clock;
    LyricTrace() {
        long start=System.nanoTime();
        clock=()->(System.nanoTime()-start)/1000000L;
    }
    LyricTrace(long epoch) { clock=()->android.os.SystemClock.elapsedRealtime()-epoch; }
    private final ArrayDeque<Entry> recent=new ArrayDeque<>();
    private final ArrayDeque<String> timeline=new ArrayDeque<>();
    private int serial,discarded;
    private Entry active,neri;
    private String lastPath="none";
    private int stale;
    int number() { return active==null ? 0 : active.number; }
    void beforeSwitch(java.util.function.Supplier<String> signals) {
        if (active!=null && active==neri) active.signals=signals.get();
    }
    void metadata(String summary,boolean isNeri) {
        if (active==null || summary.equals(active.fields)) return;
        active.fields=summary;
        if (isNeri) neri=active;
        event("metadata "+summary);
    }
    void path(int number,boolean expired,String path) {
        if (expired || number!=number()) {
            stale++;
            event("discarded lookup from=#"+number);
            return;
        }
        lastPath=path;
        if (active!=null) active.path=path;
        event("sources "+path);
    }
    String digest() {
        StringBuilder out=new StringBuilder("lyricsProbe now=+").append(now()).append("ms discarded=").append(stale);
        if (active!=null) out.append("\ncurrent #").append(active.number).append(" page=").append(active.page)
            .append(' ').append(active.fields).append("\npath ").append(active.path);
        else out.append(" unbound lastPath=").append(lastPath);
        if (neri!=null && neri!=active) out.append("\nlastNeri #").append(neri.number)
            .append(" bound=+").append(neri.when).append("ms page=").append(neri.page)
            .append(' ').append(neri.fields).append(' ').append(neri.status).append("\nNeriPath ").append(neri.path).append(neri.signals);
        return out.toString();
    }
    private static final class Entry {
        int number, attempts;
        long when;
        String fields="pending",path="pending",signals="",before,status="pending",page="not-opened";
    }

    static String player(String pkg) {
        if (pkg==null || pkg.isEmpty()) return "none";
        if (pkg.startsWith("moe.ouom.neriplayer.")) return "Neri-variant";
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
    long now() { return clock.getAsLong(); }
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
