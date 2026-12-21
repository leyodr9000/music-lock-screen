package com.os4.musiccover.lyrics;

import com.os4.musiccover.Gen;
import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.os.Handler;
import android.util.Log;
import com.os4.musiccover.Main;
import com.os4.musiccover.Settings;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** The Pixel media slot consumes the upstream resolver without installing the MIUI renderer. */
public final class PixelLyrics {
    private static final String TAG = "HMC-Pixel";
    private static volatile PixelLyrics attached;
    private final Handler main = Gen.handler();
    private final Runnable redraw;
    private final Runnable lookup = this::load;
    private MediaController current;
    private String track, payload;
    private int generation, sourceId;
    private TrackIdentity lookupTrack;
    private int lastState=-1;
    private final BridgeRetry retry=new BridgeRetry();
    private final Runnable checkOwner=this::checkOwner;

    static void note(String event) {
        PixelLyrics target=attached;
        if (target!=null) target.main.post(() -> {
            if (attached==target) target.trace.event(event);
        });
    }

    private void checkOwner() {
        if (current==null || attached!=this || !empty()) return;
        try {
            String pkg=current.getPackageName();
            android.media.session.PlaybackState state=current.getPlaybackState();
            if (retry.claim(android.os.SystemClock.elapsedRealtime(),
                    state!=null && state.getState()==android.media.session.PlaybackState.STATE_PLAYING,
                    LyriconSource.wrongPlayer(pkg))) {
                trace.event("refresh-subscription "+diagnostics());
                LyriconSource.refreshSubscription(pkg);
            }
        } catch (RuntimeException e) { trace.event("refresh-unavailable"); }
    }

    private void deferCheck() {
        if (current!=null && empty() && !main.hasCallbacks(checkOwner)
                && LyriconSource.wrongPlayer(current.getPackageName())) main.postDelayed(checkOwner,1800);
    }
    private final LyricTrace trace=new LyricTrace();
    public void frame(String state) { trace.frame(state); }
    public String history() { return trace.snapshot(); }
    private void recordResult() {
        try { trace.result(diagnostics()); }
        catch (Throwable ignored) { trace.result("unavailable"); }
    }
    public String diagnostics() {
        String player=current==null ? null : current.getPackageName();
        String src=usingLive() ? "live" : switch(sourceId) {
            case LyricSource.SRC_LYRICON -> "LyricProvider";
            case LyricSource.SRC_SUPERLYRIC -> "SuperLyric";
            case LyricSource.SRC_LYRIC_INFO -> "session";
            case LyricSource.SRC_NETEASE -> "NetEase";
            case LyricSource.SRC_LOCAL -> "local";
            case LyricSource.SRC_DATABASE -> "AMLL";
            case LyricSource.SRC_HUB -> "TTML";
            case LyricSource.SRC_LRCLIB -> "LRCLIB";
            case LyricSource.SRC_KUGOU -> "KuGou";
            case LyricSource.SRC_QQ -> "QQ";
            case LyricSource.SRC_KUWO -> "Kuwo";
            default -> loading ? "waiting" : "none";
        };
        return "lyrics="+src+" lines="+lines.size()+" duet="+duet.enabled()+" rightRows="+duet.rightCount+" online="+online+" bridge="+LyriconSource.status(player,lookupTrack)
                +" player="+LyricTrace.player(player)+" mediaId="+LyricTrace.idKind(lookupTrack==null ? null : lookupTrack.mediaId)
                +" sessionPayload="+(payload!=null && !payload.isBlank())+" liveLine="+(live.index()>=0);
    }
    private DuetTiming duet = DuetTiming.EMPTY;
    private List<LyricLine> lines = Collections.emptyList();
    private final LiveLyrics live=new LiveLyrics();
    private boolean loading, online, translate, translated;

    public PixelLyrics(Runnable redraw) { this.redraw = redraw; }

    public void attach(Context ctx) {
        attached = this;
        Main.sAppCtx = ctx.getApplicationContext();
        try { LyriconSource.attach(Main.sAppCtx); }
        catch (Throwable t) { Log.w(TAG,"Lyricon unavailable",t); }
        try { SuperLyricSource.attach(); }
        catch (Throwable t) { Log.w(TAG,"SuperLyric unavailable",t); }
    }

    static boolean onPayload() {
        PixelLyrics target = attached;
        if (target == null) return false;
        target.main.post(() -> {
            if (target == attached && target.current != null) target.schedule();
        });
        return true;
    }

    public void close() {
        if (attached == this) attached = null;
        generation++;
        current = null;
        main.removeCallbacksAndMessages(null);
    }

    public void bind(MediaController c, MediaMetadata m, String name, boolean network, boolean translation,
                     String liveLine, long position, int state) {
        try {
            String key = c == null ? null : name + "|" + m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID);
            boolean changed = !Objects.equals(track,key) || c != null &&
                    (current == null || !current.getSessionToken().equals(c.getSessionToken()));
            boolean reload = online != network || translate != translation;
            current = c;
            track = key;
            online = network;
            translate = translation;
            if (changed || reload) {
                generation++;
                main.removeCallbacks(lookup);
                loading = false;
                lines = Collections.emptyList();
                duet = DuetTiming.EMPTY;
                translated = false;
                sourceId=0;
                payload = null;
                lookupTrack = null;
            }
            if (changed) {
                main.removeCallbacks(checkOwner);
                retry.resetTrack();
                lastState=-1;
                if (c==null) trace.unbind();
                else {
                    trace.begin(LyriconSource.publications());
                    trace.event("bind player="+LyricTrace.player(c.getPackageName())+
                            " id="+LyricTrace.idKind(m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)));
                }
            }
            boolean hadLive=live.index()>=0;
            if (changed) live.clear();
            live.update(c==null ? null : liveLine,position);
            if (hadLive!=(live.index()>=0)) recordResult();
            if (c == null) return;
            if (state!=lastState) {
                lastState=state;
                trace.event("playback="+state);
                if (state==android.media.session.PlaybackState.STATE_PLAYING) deferCheck();
            }
            String info = LyricSource.infoFor(c);
            if (changed || reload || !Objects.equals(info,payload)) {
                payload = info;
                schedule();
            }
        } catch (Throwable e) { Log.w(TAG,"lyrics binding",e); }
    }

    private void schedule() {
        generation++;
        main.removeCallbacks(lookup);
        main.postDelayed(lookup,180);
        loading = true;
        trace.scheduled();
    }

    private void load() {
        if (current == null || attached != this) return;
        int version = generation;
        try {
            Settings.LYRIC_ONLINE.set(online);
            Settings.LYRIC_TRANS.set(translate);
            try { lookupTrack=TrackIdentity.of(current); }
            catch (Throwable ignored) { lookupTrack=null; }
            recordResult();
            long started=android.os.SystemClock.elapsedRealtime();
            trace.event("lookup "+LyriconSource.status(current.getPackageName(),lookupTrack));
            LyricSource.load(current, (result,why,source) -> {
                if (version != generation || attached != this) return;
                if (!result.isEmpty() || lines.isEmpty()) {
                    lines=result;
                    duet=DuetTiming.of(result);
                    sourceId=result.isEmpty() ? 0 : source;
                }
                loading = false;
                recordResult();
                int timed=0;
                translated=false;
                for (LyricLine line:lines) {
                    if (line.hasWords()) timed++;
                    if (line.translation!=null) translated=true;
                }
                String summary=diagnostics()+" timed="+timed+" elapsed="+(android.os.SystemClock.elapsedRealtime()-started)+"ms";
                trace.event("result "+summary);
                Log.i(TAG,"lyrics source="+source+" "+summary);
                deferCheck();
                redraw.run();
            });
        } catch (Throwable e) { loading = false; trace.result("lookup-error"); redraw.run(); Log.w(TAG,"lyrics lookup",e); }
    }

    public boolean loading() { return loading; }
    public boolean empty() { return lines.isEmpty() && live.index()<0; }
    public boolean usingLive() { return lines.isEmpty() && live.index()>=0; }
    public int index(long ms) {
        if (lines.isEmpty()) return live.index();
        int lo = 0, hi = lines.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).start <= ms) lo = mid + 1; else hi = mid;
        }
        return lo-1;
    }
    public String text(int i) {
        if (lines.isEmpty()) return live.text(i);
        return i < 0 || i >= lines.size() ? "" : lines.get(i).text;
    }
    public boolean hasTranslations() { return translate && translated; }
    public String translation(int i) {
        return translate && i>=0 && i<lines.size() && lines.get(i).translation!=null
                ? lines.get(i).translation : "";
    }
    public boolean hasDuet() { return duet.enabled(); }
    public int alignment(int i,int fallback) { return duet.alignment(i,fallback); }
    public int otherVoice(int latest,long ms) { return duet.otherVoice(latest,ms); }
    public boolean singing(int i,long ms) { return duet.singing(i,ms); }

    public float highlight(int i, long ms, boolean split) {
        if (lines.isEmpty()) return live.highlight(ms);
        if (i<0 || i>=lines.size()) return 0;
        if (split && duet.enabled()) return duet.highlight(i,ms);
        return LiveLyrics.highlight(lines.get(i),ms,i+1<lines.size() ? lines.get(i+1).start : -1);
    }
}
