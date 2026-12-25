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
    private String track, payload,mediaId;
    private long duration;
    private final Runnable expireLine=() -> expireLive();
    private void expireLive() {
        if (live.index()<0) return;
        live.clear();
        trace.event("live-clear reason=metadata-timeout");
        recordResult();
        redraw.run();
    }
    // Same session and canonical song only. Keep known identifiers over a
    // partial update, but reject a positive ID change even with the same title.
    static boolean differentRecording(String before,String next,long oldMs,long newMs) {
        if (before!=null && !before.isBlank() && next!=null && !next.isBlank() && !before.equals(next)) return true;
        return oldMs>0 && newMs>0 && Math.abs(oldMs-newMs)>1000;
    }
    private int generation, sourceId;
    private TrackIdentity lookupTrack;
    private int lastState=-1;
    private final BridgeRetry retry=new BridgeRetry();
    private int serviceRetries;
    private final Runnable checkOwner=this::checkOwner;

    static void note(String event) {
        PixelLyrics target=attached;
        if (target!=null) target.main.post(() -> {
            if (attached==target) target.trace.event(event);
        });
    }

    static void checkBridgeLater() {
        PixelLyrics target=attached;
        if (target!=null) target.main.post(() -> {
            if (target==attached) target.deferCheck();
        });
    }

    private void checkOwner() {
        if (current==null || attached!=this || !LyricPriority.needsProvider(sourceId)) return;
        try {
            String pkg=current.getPackageName();
            android.media.session.PlaybackState state=current.getPlaybackState();
            long now=android.os.SystemClock.elapsedRealtime();
            boolean playing=state!=null && state.getState()==android.media.session.PlaybackState.STATE_PLAYING;
            if (retry.claimService(now,playing,LyriconSource.serviceMissing())) {
                serviceRetries++;
                trace.event("retry-service player="+LyricTrace.player(pkg));
                LyriconSource.retryService();
                SuperLyricSource.retryIfMissing();
                trace.event("retry-result "+SuperLyricSource.status());
            } else if (retry.claim(now,playing,LyriconSource.needsRefresh(pkg))) {
                trace.event("refresh-subscription "+diagnostics());
                LyriconSource.refreshSubscription(pkg);
            }
        } catch (RuntimeException e) { trace.event("refresh-unavailable"); }
    }

    private void deferCheck() {
        if (current==null || !LyricPriority.needsProvider(sourceId) || main.hasCallbacks(checkOwner)
                || lastState!=android.media.session.PlaybackState.STATE_PLAYING) return;
        if (LyriconSource.serviceMissing()) {
            long delay=retry.serviceDelay(android.os.SystemClock.elapsedRealtime());
            if (delay>=0) main.postDelayed(checkOwner,delay);
        } else if (LyriconSource.needsRefresh(current.getPackageName()))
            main.postDelayed(checkOwner,LyriconSource.wrongPlayer(current.getPackageName())?1800:5000);
    }
    private final LyricTrace trace;
    private java.lang.ref.WeakReference<MediaMetadata> inspected=new java.lang.ref.WeakReference<>(null);
    private int updates, coalesced, staleResults;
    private final LyricFrames frames=new LyricFrames();
    private String lastLookup="none";
    private long lookupAt;
    private int runningVersion;
    private int metadataCallbacks,playbackCallbacks,extrasCallbacks,sessionEvents,lyricHints,unreadable;
    public void callback(int kind,String name,android.os.Bundle extras) {
        // The controller callback is shared by the carousel. Never assign these hints to a player.
        if (kind==0) metadataCallbacks++;
        if (kind==1) playbackCallbacks++;
        if (kind==2) extrasCallbacks++;
        if (kind==3) sessionEvents++;
        try {
            boolean hint=SessionProbe.lyricKey(name);
            if (!hint && extras!=null) for (String key:extras.keySet())
                if (SessionProbe.lyricKey(key)) { hint=true; break; }
            if (hint && (++lyricHints<=3 || lyricHints%25==0))
                trace.event("carousel lyric hint kind="+kind+" count="+lyricHints);
        } catch (Throwable ignored) { unreadable++; }
    }
    public String summary(boolean english) {
        if (!loading && lines.isEmpty() && !usingLive() && current!=null) {
            if (NeriMetadata.PACKAGE.equals(current.getPackageName()) && !online
                    && LyriconSource.serviceMissing())
                return english ? "NeriPlayer has supplied neither a timeline nor a live line. Lyricon is disconnected. For local music, place a matching .lrc beside the track." :
                        "音理音理未传入整首歌词或实时单句，词幕未连接。悬浮歌词句数只影响播放器。本地歌曲可在音频旁放置同名 .lrc。";
            if (LyriconSource.wrongPlayer(current.getPackageName()))
                return english ? "Lyricon is bound to a different player. No usable lyrics yet." :
                        "词幕当前绑定的是其他播放器，锁屏尚未取得可用歌词。";
            if (LyriconSource.serviceMissing())
                return english ? "No Lyricon connection or usable lyrics. Check provider and session signals below." :
                        "词幕服务未连接，锁屏尚未取得可用歌词。下方可核对其他来源和回调。";
            return english ? "No usable lyrics for this track. Check the lookup path below." :
                    "当前曲目还没有可用歌词，可查看下方 path 中各来源的结果。";
        }
        if (current!=null && LyricPriority.APPLE.equals(current.getPackageName())
                && !lines.isEmpty() && LyricPriority.needsProvider(sourceId))
            return english ? "Apple Music is using online lyrics. No matching player lyrics have arrived." :
                    "Apple Music 正在使用联网补词，尚未收到匹配的播放器歌词。";
        if (loading) return english ? "Lookup pending." : "仍在取词。";
        if (usingLive()) return english ? "Using live metadata lines." : "正在使用媒体信息中的实时单句歌词。";
        if (!lines.isEmpty()) return english ? "Lyrics received. Check page and render state below." :
                "已取得歌词，可查看下方 page 和 render 确认是否绘制。";
        return english ? "No lyric session bound." : "当前没有绑定歌词会话。";
    }
    public String probe() {
        try {
            return trace.digest()+"\n"+LyriconSource.signals()+"\n"
                    +SuperLyricSource.signals(current==null?null:current.getPackageName(),lookupTrack)
                    +"\nlookup gen="+generation+" pending="+main.hasCallbacks(lookup)+" loading="+loading
                    +" running="+(runningVersion==generation && loading ? trace.now()-lookupAt+"ms":"-")
                    +" last="+lastLookup+" staleResults="+staleResults+" coalesced="+coalesced+" updates="+updates
                    +"\ncarousel callbacks meta/play/extras/events="+metadataCallbacks+"/"+playbackCallbacks+"/"+extrasCallbacks
                    +"/"+sessionEvents+" lyricHints="+lyricHints+" unreadable="+unreadable
                    +"\n"+frames.status();
        } catch (Throwable ignored) { return "lyricsProbe unavailable"; }
    }
    public void frame(String state) { trace.frame(state); }
    public void resetRendering() { frames.reset(); }

    public void rendered(int index,boolean playing,long now,long position) {
        String event=frames.sample(index,playing,now,position);
        if (event!=null) trace.event(event);
    }
    public static String alias(MediaController controller) {
        return LyricTrace.player(controller==null?null:controller.getPackageName());
    }
    public String history() { return trace.snapshot(); }
    public String services() { return " serviceRetries="+serviceRetries+" "+SuperLyricSource.status(); }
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
                +" sessionPayload="+(payload!=null && !payload.isBlank())+" liveLine="+(live.index()>=0)
                +" liveRows="+live.count();
    }
    private DuetTiming duet = DuetTiming.EMPTY;
    private List<LyricLine> lines = Collections.emptyList();
    private final LiveLyrics live=new LiveLyrics();
    private boolean loading, online, translate, translated;

    public PixelLyrics(Runnable redraw,long epoch) {
        this.redraw=redraw;
        trace=new LyricTrace(epoch);
    }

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
            if (target==attached && target.current!=null) {
                target.schedule();
                target.deferCheck();
            }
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
                     String liveLine, String liveTranslation,long position, int state) {
        try {
            String key=c==null ? null : name;
            String id=c==null ? null : m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID);
            long length=c==null ? 0 : m.getLong(MediaMetadata.METADATA_KEY_DURATION);
            boolean sessionChanged=c!=null && (current==null || !current.getSessionToken().equals(c.getSessionToken()));
            boolean labelChanged=!Objects.equals(track,key);
            boolean changed=sessionChanged || labelChanged || differentRecording(mediaId,id,duration,length);
            if (changed || id!=null && !id.isBlank()) mediaId=id;
            if (changed || length>0) duration=length;
            boolean reload = online != network || translate != translation;
            if (changed) {
                try {
                    trace.beforeSwitch(()->"\nNeri at switch "+diagnostics()+" "+SuperLyricSource.signals(
                            current==null?null:current.getPackageName(),lookupTrack)+" "+LyriconSource.signals());
                } catch (Throwable ignored) {}
            }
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
            if (reload && !changed) deferCheck();
            if (changed) {
                main.removeCallbacks(checkOwner);
                retry.resetTrack();
                resetRendering();
                lastState=-1;
                if (c==null) trace.unbind();
                else {
                    trace.begin(LyriconSource.publications());
                    trace.event("bind reason="+(sessionChanged?"session":labelChanged?"metadata":"recording")
                            +" player="+LyricTrace.player(c.getPackageName())+
                            " id="+LyricTrace.idKind(m.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)));
                }
            }
            if (c!=null && m!=null && (changed || inspected.get()!=m)) {
                try {
                    updates++;
                    inspected=new java.lang.ref.WeakReference<>(m);
                    String player=LyricTrace.player(c.getPackageName());
                    trace.metadata(SessionProbe.describe(m,player,id,liveLine!=null),player.startsWith("Neri"));
                } catch (Throwable ignored) { trace.event("metadata unavailable"); }
            }
            int previous=live.index();
            if (changed || c==null || liveLine!=null) main.removeCallbacks(expireLine);
            if (changed) live.bindPlayer(c==null ? null : c.getPackageName());
            if (liveLine!=null) {
                live.update(liveLine,liveTranslation,position);
                if (live.index()!=previous || changed) {
                    trace.event("live row="+live.index()+" sub="+!liveTranslation.isBlank()
                            +" timedRows="+lines.size()+" pos="+position);
                }
            } else if (live.index()>=0 && !main.hasCallbacks(expireLine)) {
                trace.event("live-gap grace=1200ms");
                main.postDelayed(expireLine,1200);
            }
            if ((previous>=0)!=(live.index()>=0) || changed) recordResult();
            if (c == null) return;
            if (state!=lastState) {
                lastState=state;
                trace.event("playback="+state);
                if (state==android.media.session.PlaybackState.STATE_PLAYING) deferCheck();
                else resetRendering();
            }
            String info = LyricSource.infoFor(c);
            if (changed || reload || !Objects.equals(info,payload)) {
                payload = info;
                schedule();
            }
        } catch (Throwable e) { trace.event("bind-error"); Log.w(TAG,"lyrics binding",e); }
    }

    private void schedule() {
        if (main.hasCallbacks(lookup)) coalesced++;
        generation++;
        main.removeCallbacks(lookup);
        main.postDelayed(lookup,180);
        loading = true;
        trace.scheduled();
    }

    private void load() {
        if (current == null || attached != this) return;
        int version = generation;
        int number=trace.number();
        runningVersion=version;
        lookupAt=trace.now();
        try {
            Settings.LYRIC_ONLINE.set(online);
            Settings.LYRIC_TRANS.set(translate);
            try { lookupTrack=TrackIdentity.of(current); }
            catch (Throwable ignored) { lookupTrack=null; }
            recordResult();
            long started=android.os.SystemClock.elapsedRealtime();
            trace.event("lookup "+LyriconSource.status(current.getPackageName(),lookupTrack));
            LyricSource.load(current, (result,why,source) -> {
                if (attached!=this) return;
                if (version!=generation) {
                    staleResults++;
                    trace.event("stale-result from=#"+number+" gen="+version+" current="+generation);
                    return;
                }
                boolean lower=!result.isEmpty() && !LyricPriority.replace(current.getPackageName(),sourceId,source);
                if (lower) trace.event("kept preferred lyrics prior="+sourceId+" incoming="+source);
                if (!lower && (!result.isEmpty() || lines.isEmpty())) {
                    if (lines!=result) resetRendering();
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
                lastLookup="gen"+version;
                String summary=diagnostics()+" wordTimed="+timed+" translation="+translated+" elapsed="+(android.os.SystemClock.elapsedRealtime()-started)+"ms";
                trace.event("result "+summary);
                Log.i(TAG,"lyrics source="+source+" "+summary);
                deferCheck();
                redraw.run();
            }, path -> main.post(() -> {
                if (attached==this) trace.path(number,version!=generation,path);
            }));
        } catch (Throwable e) { trace.event("lookup-error"); loading = false; trace.result("lookup-error"); redraw.run(); Log.w(TAG,"lyrics lookup",e); }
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
    public long frameDelay(long ms,float speed) {
        int next=index(ms)+1;
        return LyricFrames.delay(ms,next>=0 && next<lines.size()?lines.get(next).start:-1,speed);
    }

    public String text(int i) {
        if (lines.isEmpty()) return live.text(i);
        return i < 0 || i >= lines.size() ? "" : lines.get(i).text;
    }
    public boolean hasTranslations() { return translate && (usingLive() ? live.translated() : translated); }
    public String translation(int i) {
        if (translate && usingLive()) return live.translation(i);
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
