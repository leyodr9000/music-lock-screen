package com.os4.musiccover.pixel;

import android.content.Context;
import android.os.Handler;
import android.util.AtomicFile;
import com.os4.musiccover.BuildConfig;
import com.os4.musiccover.Gen;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.concurrent.ExecutorService;

/** Compact main-thread timeline. Pass only fixed event codes, counts and geometry.
 * Never store titles, lyrics, package names, tokens, notification text or exception messages. */
final class PlaybackJournal {
    private static final int LIMIT=192, MAX_BYTES=16384;
    private final ArrayDeque<String> events=new ArrayDeque<>();
    private final long epoch;
    private String last="", incident="", previous="";
    private long lastAt, detailedUntil, lostAt=-1;
    private int dropped, repeats, losses;
    private boolean onScreen;
    private Handler main;
    private ExecutorService io;
    private AtomicFile file;
    private boolean queued, writing, dirty;
    private String storage="memory";
    private final MediaCheck check=new MediaCheck();
    private ExecutorService mediaWorker;

    // Sample only at a changed gate, or on an explicit report. One outstanding
    // query at most, isolated from both pre-draw and the checkpoint writer.
    static final class MediaCheck {
        private long next;
        private boolean busy;
        boolean begin(long now,String reason,int bound) {
            if (busy || now<next) return false;
            if (!"report".equals(reason) && !"native-card/no-scroller".equals(reason)
                    && !"native-card/session".equals(reason)
                    && !(bound==0 && "bar-state-0".equals(reason))) return false;
            busy=true;
            next=now+5000;
            return true;
        }
        void done() { busy=false; }
    }

    void checkMedia(Context context,String reason,int bound) {
        long started=android.os.SystemClock.elapsedRealtime();
        if (main==null || !check.begin(started,reason,bound)) return;
        try {
            Context app=context.getApplicationContext();
            if (mediaWorker==null) mediaWorker=Gen.executor("HMC-MediaCheck",1,Thread.MIN_PRIORITY,true);
            mediaWorker.execute(() -> {
                String audio="unknown",count="unknown";
                try {
                    audio=Boolean.toString(app.getSystemService(android.media.AudioManager.class).isMusicActive());
                } catch (RuntimeException ignored) {}
                try {
                    count=Integer.toString(app.getSystemService(android.media.session.MediaSessionManager.class)
                            .getActiveSessions(null).size());
                } catch (RuntimeException ignored) {}
                String data="media-check "+reason+" boundAtStart="+bound+" systemSessions="+count
                        +" musicActive="+audio+" queryMs="+(android.os.SystemClock.elapsedRealtime()-started);
                boolean mismatch="true".equals(audio) && bound==0 || !count.equals("unknown") && !count.equals(Integer.toString(bound));
                main.post(() -> {
                    check.done();
                    long now=android.os.SystemClock.elapsedRealtime();
                    if (mismatch) expand(now);
                    event(now,data,mismatch && !"report".equals(reason));
                });
            });
        } catch (RuntimeException unavailable) { check.done(); }
    }

    PlaybackJournal(long epoch) { this.epoch=epoch; }

    void attach(Context context) {
        try {
            main=Gen.handler();
            io=Gen.executor("HMC-PlaybackLog",1,Thread.MIN_PRIORITY,true);
            io.execute(() -> {
                try {
                    File dir=context.createDeviceProtectedStorageContext().getCacheDir();
                    if (dir==null) return;
                    AtomicFile dest=new AtomicFile(new File(dir,"music-lock-last-v1.txt"));
                    String old=read(dest,System.currentTimeMillis());
                    main.post(() -> {
                        file=dest;
                        previous=old;
                        storage="ready";
                        if (dirty) schedule();
                    });
                } catch (Exception ignored) { main.post(() -> storage="unavailable"); }
            });
        } catch (RuntimeException ignored) { storage="unavailable"; }
    }

    private static String read(AtomicFile dest,long now) {
        try (var stream=dest.openRead()) {
            if (now-dest.getBaseFile().lastModified()>86400000L) return "";
            byte[] bytes=stream.readNBytes(MAX_BYTES+1);
            if (bytes.length>MAX_BYTES) return "";
            String value=new String(bytes,StandardCharsets.UTF_8);
            return value.startsWith("MLS1 ") ? value : "";
        } catch (Exception ignored) { return ""; }
    }

    private static boolean save(AtomicFile dest,String snapshot) {
        FileOutputStream stream=null;
        try {
            byte[] bytes=snapshot.getBytes(StandardCharsets.UTF_8);
            if (bytes.length>MAX_BYTES) return false;
            stream=dest.startWrite();
            stream.write(bytes);
            dest.finishWrite(stream);
            return true;
        } catch (Exception ignored) {
            if (stream!=null) dest.failWrite(stream);
            return false;
        }
    }

    // Only checkpoint on meaningful changes. Coalesce bursts, never enqueue
    // another write while storage is busy and never touch disk on pre-draw.
    private void schedule() {
        dirty=true;
        if (file==null || queued || writing) return;
        queued=true;
        main.postDelayed(() -> {
            queued=false;
            dirty=false;
            String snapshot="MLS1 "+BuildConfig.VERSION_NAME+" savedMs="+System.currentTimeMillis()
                    +" elapsedMs="+android.os.SystemClock.elapsedRealtime()+"\n"+summary(4800);
            writing=true;
            try {
                io.execute(() -> {
                    boolean ok=save(file,snapshot);
                    main.post(() -> {
                        writing=false;
                        storage=ok?"saved":"write-failed";
                        if (dirty) schedule();
                    });
                });
            } catch (RuntimeException ignored) { writing=false; storage="unavailable"; }
        },1200);
    }

    void event(long now,String detail,boolean checkpoint) {
        if (detail.equals(last) && now-lastAt<500) { repeats++; return; }
        last=detail;
        lastAt=now;
        if (events.size()>=LIMIT) { events.removeLast(); dropped++; }
        events.addFirst("+"+(now-epoch)+"ms "+detail);
        if (checkpoint) schedule();
    }

    void expand(long now) { detailedUntil=now+5000; }
    boolean detailed(long now) { return now<detailedUntil; }

    void frame(long now,boolean presented,boolean lost,String detail) {
        boolean edge=onScreen!=presented;
        boolean start=onScreen && lost && !presented;
        if (start) {
            lostAt=now;
            losses++;
            expand(now);
        }
        onScreen=presented;
        String recovery="";
        if (lostAt>=0 && presented) recovery=" recoveredMs="+(now-lostAt);
        event(now,"frame "+detail+recovery,edge);
        if (start) incident=recent(1800);
        // A callback storm during the gap must not displace its starting state.
        if (!recovery.isEmpty()) incident=events.getFirst()+"\n"+incident;
        if (!recovery.isEmpty() || !presented && !lost) lostAt=-1;
    }

    private String recent(int limit) {
        StringBuilder out=new StringBuilder();
        for (String line:events) {
            if (out.length()+line.length()+1>limit) break;
            out.append(line).append('\n');
        }
        return out.toString();
    }
    String summary(int limit) {
        return "cardLosses="+losses+" dropped="+dropped+" duplicates="+repeats
                +(incident.isEmpty()?"":"\nlast card loss (newest first)\n"+incident)
                +"\nplayback (newest first)\n"+recent(limit);
    }
    String report() {
        return "checkpoint="+storage+" "+summary(16000)
                +(previous.isEmpty()?"":"\nprevious SystemUI checkpoint (separate timeline)\n"+previous);
    }
}
