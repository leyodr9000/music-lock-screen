package com.os4.musiccover.pixel;

import com.os4.musiccover.Gen;
import com.os4.musiccover.Xp;
import android.content.*;
import android.graphics.*;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.*;
import static com.os4.musiccover.pixel.PixelEntry.TAG;

/** Main-thread binding for the lifetime of the attached shade window. */
final class PixelHost implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
    LockText text=LockText.ZH;
    private String language="";
    final PixelEntry entry;
    final ViewGroup root;
    final SharedPreferences prefs;
    final Handler main = Gen.handler();
    final MediaSessionManager sessions;
    final Rect bounds = new Rect();
    final SceneLayout sceneLayout=new SceneLayout();
    final Rect sceneBounds=new Rect(), sceneSensor=new Rect();
    float sceneContent=1;
    int unfoldedArtBottom;
    private MediaSession.Token selectedToken;
    private String selectedPackage="";
    private Bitmap sceneArtwork;
    private boolean sceneBound, matchedByLabel;
    private int retries;
    private long resumeAt;
    private String sceneReason="";
    private String viewWait="";
    String lastDecision="not-drawn";
    private final Runnable retrySession=this::retryScene;
    private int sensorId;
    final List<MediaController> players = new ArrayList<>();
    final PixelArtwork backdrop;
    final LyricScreen screen;
    final PixelDock dock;
    final FingerprintGuard guard;
    int fingerprintStyle;
    final CoverSwitch coverSwitch;
    final MiniPlayer mini;
    boolean compactEnabled, fullShade;
    final PixelMotion motion;
    int stageTop, stageBottom, align;
    float size,neighborSize;
    final com.os4.musiccover.lyrics.PixelLyrics resolver;
    boolean online, translation;
    View bouncer, nativeCard, mediaContainer;
    FrameLayout parent;
    TextView title;
    MediaController active;
    Bitmap image;
    PlaybackState playback;
    String song = "", artist = "", preferred = "";
    String combinedArtist;
    final Runnable selectPage=this::refresh;
    final TrackChange track=new TrackChange();
    final Runnable expireTrack=() -> { refresh(); updateLyrics(); };
    boolean waitingForTrack;
    long duration;
    int style=-1, coverChoice, scrollerId, titleId;
    float bias;
    long lastChange;
    int flips;
    int gap,holdSeconds;
    boolean sweep, duet;
    boolean closed, visible, enabled, lyrics, albumClock, keepLyrics, warned;
    // LSPosed emits one callback per changed key, even for a single preference commit.
    private final Runnable updateSettings=this::readSettings;
    final SharedPreferences.OnSharedPreferenceChangeListener settings = (p,k) -> {
        main.removeCallbacks(updateSettings);
        main.post(updateSettings);
    };
    final MediaSessionManager.OnActiveSessionsChangedListener listListener = this::bind;
    final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) { refresh(); }
        @Override public void onMetadataChanged(MediaMetadata md) { refresh(); }
        @Override public void onSessionDestroyed() { refresh(); }
    };

    PixelHost(PixelEntry e, ViewGroup v, SharedPreferences p) {
        entry=e; root=v; prefs=p;
        sessions=v.getContext().getSystemService(MediaSessionManager.class);
        backdrop=new PixelArtwork(this);
        screen=new LyricScreen(backdrop);
        dock=new PixelDock(this);
        guard=new FingerprintGuard(this);
        coverSwitch=new CoverSwitch(this);
        mini=entry.scene==null ? new MiniPlayer(this) : null;
        motion=new PixelMotion(this);
        resolver=new com.os4.musiccover.lyrics.PixelLyrics(this::updateLyrics);
    }

    int id(String name) {
        return root.getResources().getIdentifier(name,"id",PixelEntry.HOST);
    }

    void start() {
        View behind = root.findViewById(id("scrim_behind"));
        if (entry.scene==null && (behind == null || behind.getParent()!=root)) throw new IllegalStateException("No rear scrim");
        if (entry.scene==null) bouncer=root.findViewById(id("keyguard_bouncer_container"));
        sensorId=id("device_entry_icon_view");
        fingerprint=root.findViewById(sensorId);
        smart=root.findViewById(id("bc_smartspace_view"));
        date=root.findViewById(id("date_smartspace_view"));
        scrollerId=id("media_carousel_scroller"); titleId=id("header_title");
        if (entry.scene==null && (bouncer==null || scrollerId==0 || titleId==0)) throw new IllegalStateException("Unknown layout");
        backdrop.setVisibility(View.INVISIBLE);
        backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(backdrop,entry.scene==null ? root.indexOfChild(behind) : 0,new FrameLayout.LayoutParams(-1,-1));
        dock.start();
        coverSwitch.attach();
        if (mini!=null) mini.attach();
        Gen.attachState(root,this);
        Gen.preDraw(root,this);
        Gen.prefListener(prefs,settings);
        resolver.attach(root.getContext());
        readSettings();
        Gen.activeSessionsListener(sessions,listListener,main);
        bind(sessions.getActiveSessions(null));
        Log.i(TAG,"attached controllers="+entry.ready()+" sessions="+players.size());
    }

    void updateLanguage(android.content.res.Configuration configuration) {
        LockText next=LockText.choose(language,configuration.getLocales().toLanguageTags());
        if (text==next) return;
        text=next;
        coverSwitch.languageChanged();
        if (mini!=null) mini.languageChanged();
        dock.languageChanged();
        backdrop.invalidate();
    }

    void readSettings() {
        if (closed) return;
        try {
            language=prefs.getString("display_language","");
            updateLanguage(root.getResources().getConfiguration());
            enabled=prefs.getBoolean("enabled",true);
            align=prefs.getInt("align",0);
            size=Math.max(18,Math.min(36,prefs.getFloat("size",25)));
            neighborSize=Math.max(14,Math.min(36,prefs.getFloat("neighbor_size",Math.round(size*.87f))));
            lyrics=prefs.getBoolean("lyrics",true);
            fullShade=prefs.getBoolean("notification_full_shade",false);
            compactEnabled=mini!=null && prefs.getBoolean("compact_player",true);
            int requested=prefs.getInt("fingerprint_style",0);
            fingerprintStyle=requested==1 || requested==2 ? requested : 0;
            albumClock=prefs.getBoolean("lyric_clock",true);
            gap=Math.max(4,Math.min(48,prefs.getInt("lyric_gap",22)));
            holdSeconds=Math.max(0,Math.min(1800,prefs.getInt("lyric_seconds",0)));
            sweep=prefs.getBoolean("lyric_sweep",true);
            duet=prefs.getBoolean("lyric_duet",true);
            keepLyrics=prefs.getBoolean("lyric_keep",true);
            online=prefs.getBoolean("online",false);
            translation=prefs.getBoolean("translation",true);
            int selected=prefs.getBoolean("cover",true) ? prefs.getInt("style",0) : 2;
            int choice=prefs.getInt("cover_choice",0);
            if (DockGeometry.showCover(style,selected,coverChoice,choice)) {
                wallpaper=wordsPage=fingerDown=false;
                motion.reset();
            }
            style=selected;
            coverChoice=choice;
            bias=Math.max(0f,Math.min(1f,prefs.getFloat("bias",.34f)));
            if(!lyrics) wordsPage=false;
            Log.i(TAG,"settings enabled="+enabled+" style="+style+" lyrics="+lyrics+" online="+online);
            refresh();
        } catch (Throwable t) { fail(t); }
    }

    void unbind() {
        for (MediaController p:players) try { Gen.unsessionCallback(p,callback); } catch (Throwable ignored) {}
        players.clear();
    }
    void bind(List<MediaController> list) {
        if (closed) return;
        try {
            unbind();
            if (list!=null) for (MediaController p:list) {
                if (players.size()>=12) break;
                players.add(p);
                Gen.sessionCallback(p,callback,main);
            }
            refresh();
        } catch (Throwable t) { fail(t); }
    }
    // Schedule once, even if the player keeps sending BUFFERING updates.
    private boolean holdTrack() {
        if (!track.pending()) main.postDelayed(expireTrack,TrackChange.WAIT_MS);
        return track.hold(SystemClock.uptimeMillis());
    }

    void resetTrack() {
        boolean retry=waitingForTrack;
        waitingForTrack=false;
        track.reset();
        main.removeCallbacks(expireTrack);
        if (retry && !closed) {
            main.removeCallbacks(selectPage);
            main.post(selectPage);
        }
    }

    private final MissingCover tile=new MissingCover();
    private Bitmap missingCover;
    private String imageSource="none",candidateSource="none";

    private boolean realArt() {
        return image!=null && image!=missingCover && !image.isRecycled();
    }

    boolean tileChanged(Bitmap previous) {
        return missingCover!=null && previous!=image && (previous==missingCover || image==missingCover);
    }

    private int bestEdge;

    private Bitmap sharper(Bitmap current,Bitmap candidate,String source) {
        if (candidate==null || candidate.isRecycled()) return current;
        int w=candidate.getWidth(),h=candidate.getHeight();
        if (!DockGeometry.upgrade(bestEdge,w,h)) return current;
        bestEdge=Math.min(w,h);
        candidateSource=source;
        return candidate;
    }

    private Bitmap artwork(MediaMetadata m) {
        bestEdge=0;
        candidateSource="none";
        if (m==null) return null;
        Bitmap art=sharper(null,m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART),"album");
        art=sharper(art,m.getBitmap(MediaMetadata.METADATA_KEY_ART),"art");
        art=sharper(art,m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),"display");
        return sharper(art,m.getDescription().getIconBitmap(),"description");
    }

    String diagnostics() {
        try {
            Bitmap art=image;
            return "enabled="+lyrics+" "+resolver.diagnostics()+" cover="+imageSource+" "
                    +(art==null || art.isRecycled() ? "none" : art.getWidth()+"x"+art.getHeight())
                    +" wakeFrames="+wakeFrames+" "+dock.palette.diagnostics()+" clockSetting="+albumClock+" "+dock.alignment()+guard.diagnostics()
                    +" shadeGaps="+shadeReturn.gaps+" miniGaps="+miniReturn.gaps
                    +" miniCredentials="+miniCredential.transitions+" miniEarly="+miniReturn.early+" miniExpired="+miniReturn.expired+resolver.history();
        } catch (Throwable t) { return "media-diagnostics-unavailable"; }
    }

    private static TrackLabels labels(MediaController player,MediaMetadata m) {
        if (m==null) return TrackLabels.EMPTY;
        return TrackLabels.read(player.getPackageName(),m.getString(MediaMetadata.METADATA_KEY_TITLE),
                m.getString(MediaMetadata.METADATA_KEY_ARTIST),m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
                m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),m.getString("ucar.media.metadata.UCAR_TITLE"));
    }

    private boolean hasSelection() {
        return entry.scene!=null && (selectedToken!=null || !preferred.isEmpty());
    }

    private MediaController selectScene() {
        SceneSelection match=new SceneSelection(selectedToken,selectedPackage,preferred);
        for (int i=0;i<players.size();i++) {
            MediaController player=players.get(i);
            String owner=player.getPackageName();
            if (!player.getSessionToken().equals(selectedToken) && !owner.equals(selectedPackage)) continue;
            PlaybackState state=player.getPlaybackState();
            if (state==null || state.getState()==PlaybackState.STATE_ERROR
                    || state.getState()==PlaybackState.STATE_NONE) continue;
            String name=labels(player,player.getMetadata()).title;
            if (!name.isEmpty()) match.consider(i,player.getSessionToken(),owner,name);
        }
        matchedByLabel=match.fallback();
        int i=match.selected();
        return i<0 ? null : players.get(i);
    }

    // ActiveSessions and the Compose carousel are dispatched independently.
    private void retryScene() {
        if (closed || !enabled || !hasSelection() || sceneBound) return;
        try {
            if (entry.locked() && !entry.inQuickSettings() && !bouncerShowing())
                bind(sessions.getActiveSessions(null));
        } catch (Throwable t) { Xp.w("[HMC-Pixel] Session retry "+t.getClass().getSimpleName()); }
    }

    void refresh() {
        if (closed) return;
        try {
            MediaController best=null;
            MediaMetadata m=null;
            TrackLabels selected=TrackLabels.EMPTY;
            boolean keep=visible && (!wallpaper || compact()) && !motion.sliding && active!=null
                && image!=null && !image.isRecycled() && style!=2;
            boolean missing=false;
            boolean constrained=enabled && hasSelection();
            MediaController chosen=constrained ? selectScene() : null;
            int score=0;
            if (enabled) for (MediaController p:players) {
                if (constrained && chosen!=p) continue;
                PlaybackState state=p.getPlaybackState();
                if (state==null) continue;
                int mode=state.getState();
                boolean skipping=mode==PlaybackState.STATE_SKIPPING_TO_NEXT
                    || mode==PlaybackState.STATE_SKIPPING_TO_PREVIOUS || mode==PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM;
                int rank=mode==PlaybackState.STATE_PLAYING ? 3 : (mode==PlaybackState.STATE_BUFFERING || skipping) ? 2
                    : mode==PlaybackState.STATE_PAUSED ? 1 : 0;
                // NetEase leaves the completed song on the keyguard with STATE_STOPPED.
                // Only accept it when SystemUI still shows this exact title.
                if (rank==0 && (mode!=PlaybackState.STATE_STOPPED || preferred.isEmpty() && selectedToken==null)) continue;
                MediaMetadata snapshot=p.getMetadata();
                TrackLabels candidate=labels(p,snapshot);
                if (candidate.title.isEmpty()) {
                    if (keep && p.getSessionToken().equals(active.getSessionToken()) && rank>0) missing=true;
                    continue;
                }
                if (preferred.equals(candidate.title)) rank+=4;
                if (rank>score) {
                    score=rank;
                    best=p;
                    m=snapshot;
                    selected=candidate;
                }
            }
            boolean same=active!=null && best!=null && active.getSessionToken().equals(best.getSessionToken());
            Bitmap incoming=artwork(m);
            String next=selected.title;
            if (best!=null)
                incoming=sharper(incoming,entry.cards.find(root.getContext(),best.getSessionToken(),selected),"notification");
            if (constrained && best!=null && preferred.equals(next))
                incoming=sharper(incoming,sceneArtwork,"carousel");
            // Hold the entire previous binding. Don't send null art to the palette or
            // reset the layout while the same session is between two tracks.
            // SystemUI applies the new label asynchronously. Commit the artwork
            // when that same card binds it, whichever callback arrived first.
            boolean sameTrack=same && song.equals(next) && artist.equals(selected.artist);
            boolean incomplete=missing && score<=3
                    || TrackChange.waitForArt(sameTrack,realArt(),incoming!=null)
                    || same && (next.isEmpty() || !next.equals(preferred) && selectedToken==null);
            waitingForTrack=keep && incomplete && holdTrack();
            if (waitingForTrack) return;
            if (entry.scene!=null) {
                sceneBound=constrained && best!=null;
                main.removeCallbacks(retrySession);
                if (sceneBound) {
                    retries=0;
                    track.ready();
                    main.removeCallbacks(expireTrack);
                } else if (constrained && retries<2) {
                    main.postDelayed(retrySession,retries++==0 ? 250 : 1000);
                }
            }
            if (!same) {
                resetTrack();
                if (active!=null && best!=null) wordsPage=false;
            }
            if (players.isEmpty()) { wallpaper=false;wordsPage=false;motion.reset(); }
            Bitmap old=image;
            String oldSong=song,oldArtist=artist;
            active=best;
            playback=best==null ? null : best.getPlaybackState();
            song=next;
            artist=selected.artist;
            combinedArtist=selected.combined;
            duration=m==null ? 0 : m.getLong(MediaMetadata.METADATA_KEY_DURATION);
            String live=lyrics && m!=null ? selected.liveLine(m.getString(MediaMetadata.METADATA_KEY_TITLE),
                    m.getString(MediaMetadata.METADATA_KEY_ARTIST)) : null;
            resolver.bind(lyrics && m!=null ? best : null,m,song+"|"+artist+"|"+duration,online,translation,
                    live,position(SystemClock.elapsedRealtime()),playback==null ? -1 : playback.getState());
            imageSource=candidateSource;
            if (TrackChange.useTile(best!=null && playback!=null,!song.isEmpty(),incoming!=null)) {
                missingCover=tile.get(root.getContext());
                incoming=missingCover;
                imageSource="placeholder";
            }
            image=incoming;
            long colorStart=SystemClock.elapsedRealtime();
            // Re-reading metadata after a shade transition can produce a new
            // Bitmap for the same track. Only invalidate the handoff on a
            // session or track change, never on bitmap object identity.
            boolean changed=!oldSong.equals(song) || !oldArtist.equals(artist);
            if (!same || changed || image==null) albumTinted=false;
            if (visible && motion.open>0 && old!=image && (changed || tileChanged(old)))
                backdrop.changeArt(old,image,colorStart,changed ? track.takeDirection(SystemClock.uptimeMillis()) : 0);
            dock.palette.updateArt(image,colorStart);
            updateLyrics();
        } catch (Throwable t) { fail(t); }
    }

    boolean findCard() {
        // The entire FrameLayout moves with the carousel into QS. Its immediate parent
        // alone cannot tell us that it is still in the keyguard notification stack.
        View scroll=nativeCard!=null && nativeCard.isAttachedToWindow() && nativeCard.isShown()
                ? nativeCard : root.findViewById(scrollerId);
        if (scroll==null) { viewWait="no-scroller"; return false; }
        if (!scroll.isShown()) { viewWait="scroller-hidden"; return false; }
        if (!(scroll.getParent() instanceof FrameLayout)) { viewWait="scroller-parent"; return false; }
        View ancestor=scroll;
        while (ancestor!=null && !ancestor.getClass().getName().endsWith(".MediaContainerView"))
            ancestor=ancestor.getParent() instanceof View ? (View)ancestor.getParent() : null;
        if (ancestor==null) { viewWait="no-container"; return false; }
        if (!ancestor.isShown()) { viewWait="container-hidden"; return false; }
        if (scroll==nativeCard && ancestor==mediaContainer && scroll.getParent()==parent) return true;
        restorePosition();
        dock.tonePlayer(null);
        nativeCard=scroll; parent=(FrameLayout)scroll.getParent(); mediaContainer=ancestor;
        title=null;
        return true;
    }

    boolean bouncerShowing() throws IllegalAccessException {
        return bouncer!=null ? bouncer.isShown() : entry.windowBouncerShowing();
    }

    private boolean sceneAllowed() {
        SceneMedia scene=entry.scene;
        float dp=backdrop.dp;
        if (SystemClock.uptimeMillis()<resumeAt) { sceneReason="settling"; return false; }
        if (!scene.read(sceneBounds)) { sceneReason=scene.reason; return false; }
        sceneReason="layout";
        if (sceneBounds.width()<180*dp) return false;
        if (fingerprint==null || !fingerprint.isAttachedToWindow()) fingerprint=root.findViewById(sensorId);
        if (fingerprint==null || !fingerprint.isShown() || !fingerprint.getGlobalVisibleRect(sceneSensor))
            sceneSensor.setEmpty();
        if (!(scene.canMove() && sceneLayout.dock(root.getHeight(),dp,sceneBounds.top,sceneBounds.bottom,
                sceneSensor.top,sceneSensor.bottom)) && !sceneLayout.place(root.getHeight(),dp,sceneBounds.top,
                sceneBounds.bottom,sceneSensor.top)) return false;
        boolean changed=!Objects.equals(scene.selected,selectedToken) || !preferred.equals(scene.label)
                || !selectedPackage.equals(scene.pkg);
        boolean artChanged=sceneArtwork!=scene.art;
        sceneArtwork=scene.art;
        if (changed || artChanged) {
            if (changed) {
                sceneBound=false;
                retries=0;
                main.removeCallbacks(retrySession);
            }
            selectedToken=scene.selected;
            selectedPackage=scene.pkg;
            preferred=scene.label;
            main.removeCallbacks(selectPage);
            main.post(selectPage);
        }
        sceneReason="session";
        return active!=null && playback!=null && !song.isEmpty() && (sceneBound
                || selectedToken!=null && selectedToken.equals(active.getSessionToken()));
    }

    // Only report transitions, never track names, notification text, tokens or lyrics.
    private void reportState(boolean show,boolean content) {
        SceneMedia scene=entry.scene;
        String reason=!show ? sceneReason : !content ? "no-content" : wallpaper ? "collapsed"
                : matchedByLabel ? "shown-by-label" : "shown";
        // Keep the transition gate stable; diagnostics may distinguish each missing View.
        if (!show && scene==null && "native-card".equals(reason)) reason="native-card/"+viewWait;
        lastDecision=reason;
        int count=scene==null ? -1 : scene.count;
        int current=scene==null ? -1 : scene.current;
        String line=entry.report.add(SystemClock.elapsedRealtime(),reason,count,current,
                players.size(),realArt(),hasWords());
        if (line!=null) Xp.log("[HMC-Pixel] "+line);
    }

    float pull;
    private boolean albumTinted;
    private final ShadeMotion.TintHandoff tintHandoff=new ShadeMotion.TintHandoff();

    // Only retain effects already applied to lockscreen views. Never keep
    // the media overlay, gestures or notification masks alive for the shade.
    private boolean holdShadeTint(boolean show) throws IllegalAccessException {
        if (show || !albumTinted || image==null || !enabled || wallpaper
                || root.getDisplay()==null || root.getDisplay().getState()!=Display.STATE_ON) return false;
        // A cancelled unlock can enter and immediately leave the credential
        // transition. Keep existing color effects on the lock-only views until
        // their exit ends. Never retain media content or touches here.
        if (credentialWash || exitRow!=null && (entry.lockSurface() || exitUntil>SystemClock.uptimeMillis()))
            return true;
        if (bouncerShowing()) return false;
        boolean shade=entry.lockedShade();
        return tintHandoff.keep(shade,!shade && entry.locked(),SystemClock.uptimeMillis());
    }
    float dockProgress() { return ShadeMotion.dockProgress(compactEnabled,motion.open); }
    boolean compact() { return ShadeMotion.compactPage(compactEnabled,wallpaper,motion.open); }

    boolean allowed() throws Exception {
        pull=entry.pull();
        if (closed || !enabled) { sceneReason="disabled"; return false; }
        String blocked=entry.lockBlock();
        if (blocked!=null) { sceneReason=blocked; return false; }
        if (pull>=ShadeMotion.HANDOFF) { sceneReason="shade"; return false; }
        if (bouncerShowing()) { sceneReason="bouncer"; return false; }
        if (!root.isShown() || root.getDisplay()==null || root.getDisplay().getState()!=Display.STATE_ON) {
            sceneReason="display-off";
            return false;
        }
        if (root.getWidth()>root.getHeight()) { sceneReason="landscape"; return false; }
        if (entry.scene!=null) return sceneAllowed();
        sceneReason="native-card";
        if (!findCard()) return false;
        viewWait="clipped";
        if (!mini.parked() && (!nativeCard.getGlobalVisibleRect(bounds)
                || bounds.height()<nativeCard.getHeight()*.7f)) return false;
        viewWait="no-title";
        View previousPage=motion.centeredPage;
        TextView centered=motion.page();
        if (motion.sliding && visible) return active!=null && playback!=null;
        // In mini mode the native page is parked off-screen and may be
        // recreated during buffering. Do not require the old title View.
        boolean samePage=motion.centeredPage!=null && previousPage==motion.centeredPage && title!=null
                && (centered==null || centered==title);
        boolean canWait=visible && active!=null && playback!=null && image!=null && !image.isRecycled()
                && (compact() || !wallpaper && samePage);
        if (centered==null || centered.getText()==null) return canWait && holdTrack();
        title=centered;
        viewWait="session";
        if (!preferred.contentEquals(title.getText())) {
            preferred=title.getText().toString();
            main.removeCallbacks(selectPage);
            // The outgoing page stays mounted for the one frame before the session binds.
            main.post(selectPage);
            if (visible && active!=null && playback!=null) return true;
        }
        boolean matched=active!=null && playback!=null && !song.isEmpty() && song.equals(preferred);
        if (matched && !waitingForTrack && track.pending()) {
            track.ready();
            main.removeCallbacks(expireTrack);
        }
        return matched || canWait && holdTrack();
    }

    // The stock stack can draw before the first usable lock-screen frame.
    // A parked mini player never owns the native notification list.
    boolean holdingRows() {
        return !closed && !visible && !compact() && (wakingRow!=null || exitRow!=null);
    }
    private boolean wakeArmed;
    private final WakeAppearance wakeAppearance=new WakeAppearance();
    private PowerManager power;
    boolean wakeWash;
    private int wakeFrames;
    private boolean pendingFingerprint;
    private boolean carryingAppearance;
    private View wakingRow;
    private float rowAlpha;
    private long wakeDeadline;
    private View exitRow;
    private float exitAlpha;
    private long exitUntil;

    private long washStart;
    private float washAlpha;
    boolean credentialWash,shadeWash;
    private boolean credentialFingerprint;
    private final ShadeMotion.Return shadeReturn=new ShadeMotion.Return();

    final ShadeMotion.CompactReturn miniReturn=new ShadeMotion.CompactReturn();

    private final ShadeMotion.CompactCredential miniCredential=new ShadeMotion.CompactCredential();

    private boolean holdCompactCredential(boolean ready) throws IllegalAccessException {
        boolean eligible=enabled && compact() && pull==0 && active!=null && playback!=null
                && (style!=2 && image!=null || hasWords()) && root.isShown()
                && root.getDisplay()!=null && root.getDisplay().getState()==Display.STATE_ON
                && root.getWidth()<=root.getHeight() && !entry.inQuickSettings();
        boolean guard=eligible && !ready && ("bouncer-guard".equals(sceneReason) || "bouncer".equals(sceneReason))
                && entry.credentialTransition();
        return miniCredential.frame(eligible,ready,guard,"native-card".equals(sceneReason),
                SystemClock.uptimeMillis());
    }

    private boolean returningToMini(boolean miniPage,boolean ready) throws IllegalAccessException {
        boolean eligible=miniPage && enabled && active!=null && playback!=null
                && root.isShown() && root.getDisplay()!=null && root.getDisplay().getState()==Display.STATE_ON
                && root.getWidth()<=root.getHeight() && !bouncerShowing();
        boolean shade=eligible && !ready && (entry.lockedShade() || "shade".equals(sceneReason));
        // allowed() only reports native-card after all lockscreen checks pass.
        return miniReturn.frame(eligible && (ready || shade || "native-card".equals(sceneReason)),
                ready,shade,pull,SystemClock.uptimeMillis());
    }

    private boolean returningFromShade(boolean stage) throws IllegalAccessException {
        boolean eligible=enabled && !wallpaper && style!=2 && image!=null && !image.isRecycled()
                && active!=null && playback!=null && !credentialWash && root.isShown()
                && root.getDisplay()!=null && root.getDisplay().getState()==Display.STATE_ON
                && root.getWidth()<=root.getHeight() && !bouncerShowing();
        boolean shade=eligible && !stage && entry.lockedShade();
        boolean holding=shadeReturn.frame(eligible && (stage || shade || entry.locked()),stage,shade,pull,
                SystemClock.uptimeMillis());
        boolean wash=holding && !stage && shadeReturn.wash>0;
        if (wash!=shadeWash) { shadeWash=wash; backdrop.invalidate(); }
        if (holding && shadeReturn.animating) root.postInvalidateOnAnimation();
        return holding;
    }

    // Keep only the already blurred, non-interactive background below the system
    // scrim. All music views and gestures release immediately at the PIN boundary.
    private void handOffWash(boolean show) throws IllegalAccessException {
        long now=SystemClock.uptimeMillis();
        boolean wasFading=credentialWash;
        boolean transition=!show && enabled && !wallpaper && pull==0 && root.getDisplay()!=null
                && root.getDisplay().getState()==Display.STATE_ON && (visible || wasFading || credentialFingerprint)
                && entry.credentialTransition();
        credentialFingerprint=FingerprintStyle.carryCredential(transition,visible,
                !dock.rowsOpen() && (style!=2 && image!=null || hasWords()),credentialFingerprint,fingerprintStyle);
        if (!transition) {
            credentialWash=false;
        } else {
            if (visible) {
                washStart=now;
                washAlpha=backdrop.isShown() ? backdrop.getAlpha() : 0;
            }
            credentialWash=washAlpha>0 && image!=null && !image.isRecycled() && style!=2;
            if (credentialWash) {
                // Let the OS animate its own scrim in both directions. Keep a
                // stable wash underneath it, without a timer racing its reversal.
                float remaining=ShadeMotion.exitWash(now-washStart);
                backdrop.setAlpha(.96f+(washAlpha-.96f)*remaining);
                if (remaining>0) root.postInvalidateOnAnimation();
            }
        }
        if (wasFading!=credentialWash) {
            if (wasFading) dock.restore();
            backdrop.invalidate();
        }
    }

    // Only fade the old row. The credential UI is always drawn by SystemUI.
    private void releaseExit() {
        if (exitRow!=null) exitRow.setTransitionAlpha(exitAlpha);
        exitRow=null;
        exitUntil=0;
    }
    private void guardExit(boolean show) throws IllegalAccessException {
        long now=SystemClock.uptimeMillis();
        if (exitRow!=null && (mediaContainer!=exitRow || pull>0 || !enabled
                || (!credentialWash && exitUntil!=0 && now>=exitUntil)))
            releaseExit();
        if (!enabled || mediaContainer==null || pull>0 || (wallpaper && !compactEnabled) || root.getDisplay()==null
                || root.getDisplay().getState()!=Display.STATE_ON) { releaseExit(); return; }
        if (show && motion.exit<=0) { releaseExit(); return; }
        boolean leaving=visible && !show && (!entry.keyguardPresent() || bouncerShowing());
        if (leaving) exitUntil=now+250;
        if (!show && !credentialWash && exitUntil==0) { releaseExit(); return; }
        if (exitRow==null) {
            exitRow=mediaContainer;
            exitAlpha=mediaContainer.getTransitionAlpha();
        }
        if (!show && !credentialWash) root.postInvalidateDelayed(Math.max(1,exitUntil-now));
        exitRow.setTransitionAlpha(show ? exitAlpha*(1-motion.exit) : 0);
    }

    private void restoreWakeRow() {
        if (wakingRow!=null && wakingRow.getTransitionAlpha()==0f)
            wakingRow.setTransitionAlpha(rowAlpha);
        wakingRow=null;
        wakeDeadline=0;
    }

    private void guardWake(boolean show) throws IllegalAccessException {
        if (show || !enabled || !entry.keyguardPresent() || pull>0 || entry.inQuickSettings() || bouncerShowing()
                || (wakingRow!=null && wakingRow!=mediaContainer)
                || root.getDisplay()==null || mediaContainer==null || !mediaContainer.isAttachedToWindow()) {
            restoreWakeRow();
            return;
        }
        String gate=entry.lockBlock();
        if ("bar-state-2".equals(gate)) { restoreWakeRow(); return; }
        boolean ambient=root.getDisplay().getState()!=Display.STATE_ON
                || "dozing".equals(gate) || "dreaming".equals(gate);
        boolean parked=mini!=null && mini.parked();
        // After unlocking, visible is already false before the next wake.
        // Arm once per music page, including when SystemUI relays out the row.
        if (wakingRow==null && (wakeArmed || visible && (movedCard==mediaContainer || parked))) {
            wakingRow=mediaContainer;
            rowAlpha=wakingRow.getTransitionAlpha();
        }
        if (wakingRow==null) return;
        if (ambient) wakeDeadline=0;
        else {
            long now=SystemClock.uptimeMillis();
            if (wakeDeadline==0) wakeDeadline=now+220;
            if (now>=wakeDeadline) { wakeArmed=false; restoreWakeRow(); return; }
            root.postInvalidateOnAnimation();
        }
        if (wakingRow.getTransitionAlpha()!=0f) wakingRow.setTransitionAlpha(0f);
    }

    // The first interactive lock frame may precede the media container, and
    // SystemUI can still report dreaming. Never authorize content or input here.
    private boolean wakingAlbum(boolean show,boolean art) throws IllegalAccessException {
        if (mini==null) return false;
        boolean eligible=!show && wakeArmed && enabled && !wallpaper && active!=null && playback!=null
                && (art || hasWords()) && pull==0 && root.isShown() && root.getDisplay()!=null
                && root.getWidth()<=root.getHeight() && !credentialWash && exitRow==null
                && entry.wakingLock() && !bouncerShowing() && !entry.inQuickSettings();
        if (eligible && power==null) power=root.getContext().getSystemService(PowerManager.class);
        // A non-AOD fingerprint can be drawn before the power service publishes
        // interactive=true. Keep its style without drawing any content in that gap.
        boolean on=eligible && root.getDisplay().getState()==Display.STATE_ON;
        // Match guardWake: a powered panel can still be in the dreaming transition.
        // Never release the fingerprint early while its matching row is held.
        boolean ready=on && entry.lockSurface();
        boolean interactive=ready || eligible && power!=null && power.isInteractive();
        pendingFingerprint=eligible && !interactive && fingerprintStyle!=0;
        boolean carry=wakeAppearance.frame(eligible,interactive,ready,SystemClock.uptimeMillis());
        if (carryingAppearance && !carry && !show)
            Log.d(TAG,"wake interrupted gate="+sceneReason+" eligible="+eligible+" interactive="+interactive
                    +" ready="+ready+" row="+(wakingRow!=null)+" "+entry.lockFlags());
        carryingAppearance=carry;
        if (carry) {
            wakeFrames++;
            // A powered-down display needs no animation loop.
            if (on) root.postInvalidateOnAnimation();
        }
        return carry;
    }

    @Override public boolean onPreDraw() {
        if (closed) return true;
        try {
            dock.releaseReturningRows();
            if (entry.probe!=null) entry.probe.frame();
            boolean show=allowed();
            boolean resumingMini=miniCredential.holding && show;
            boolean credentialMini=mini!=null && holdCompactCredential(show);
            // The lock container can return before the scroller is measurable.
            // Keep the QS carousel itself and the open notification list untouched.
            if (mini!=null) dock.compactContainer(!show && compact() && enabled && wakeArmed
                    && active!=null && playback!=null && (style!=2 && image!=null || hasWords())
                    && pull>0 && pull<1 && root.isShown() && root.getDisplay()!=null
                    && root.getDisplay().getState()==Display.STATE_ON && root.getWidth()<=root.getHeight()
                    && entry.locked() && !bouncerShowing());
            if (entry.scene==null) {
                handOffWash(show);
                if (wakingRow!=null && (show || !entry.keyguardPresent())) restoreWakeRow();
                guardExit(show);
                if (exitRow==null) guardWake(show);
            }
            if (!show && !credentialMini && (!preferred.isEmpty() || selectedToken!=null)
                    && (!entry.locked() || entry.scene==null && (nativeCard==null || !nativeCard.isShown()))) {
                selectedToken=null;
                selectedPackage="";
                sceneArtwork=null;
                sceneBound=false;
                main.removeCallbacks(retrySession);
                preferred="";
                main.removeCallbacks(selectPage);
                main.post(selectPage);
            }
            if (show!=visible) {
                long now=SystemClock.uptimeMillis();
                flips=now-lastChange<100 ? flips+1 : 0;
                lastChange=now;
                if (pull>0) flips=0;
                if (flips>=8) {
                    if (entry.scene==null) throw new IllegalStateException("unstable media bounds");
                    // Scene transitions may detach and replace the carousel several times.
                    flips=0;
                    show=false;
                    sceneReason="settling";
                    resumeAt=now+320;
                    root.postInvalidateDelayed(330);
                }
                if (!show) { motion.reset(); resetTrack(); }
                else if (mini!=null) dock.resumeShortcuts();
                visible=show;
                Log.i(TAG,"lock="+show+" art="+(image!=null)+" state="+(playback==null?-1:playback.getState())
                        +" wakeFrames="+wakeFrames+" gate="+(show?"ready":sceneReason));
            }
            dock.bindArtist(show && !motion.sliding && song.equals(preferred) ? title : null);
            dock.tonePlayer(show ? nativeCard : null);
            boolean art=style!=2 && image!=null;
            reportState(show,art || hasWords());
            if (!show) fingerDown=false;
            boolean stage=show && (motion.open>0 || !wallpaper) && (art || hasWords());
            boolean miniPage=compact() && (art || hasWords());
            boolean compact=show && miniPage;
            boolean compactGap=mini!=null && returningToMini(miniPage,compact);
            if (show && mini!=null) wakeArmed=stage || compact;
            boolean returning=wakingAlbum(show,art);
            boolean returningShade=mini!=null && returningFromShade(stage);
            boolean wash=returning && art && !image.isRecycled();
            if (wakeWash!=wash) { wakeWash=wash; backdrop.invalidate(); }
            boolean switching=stage && compactEnabled && motion.open<1 && pull==0;
            if (mini!=null) {
                if (stage && !switching) mini.hide();
                if (switching) mini.restore();
            }
            if (stage) {
                if (fingerprint==null || !fingerprint.isAttachedToWindow()) fingerprint=root.findViewById(sensorId);
                guard.prepare(FingerprintStyle.onAlbum(wallpaper,dock.rowsOpen(),entry.scene==null,pull));
                arrange();
                guard.place();
                backdrop.present(!wallpaper && !dock.rowsOpen());
                if (switching) mini.bind(false);
            }
            else if (compact) {
                guard.reset();
                restoreCard();
                dock.protectSensor(false);
                dock.layoutLimit(root.getHeight(),backdrop.dp);
                if (resumingMini) miniReturn.resumeCredential(mini.getAlpha(),SystemClock.uptimeMillis());
                mini.bind(true);
            } else if (credentialMini) {
                // Keep visible=false: the credential surface owns every gesture.
                dock.holdCompactLayout();
                mini.holdCredential(bouncerShowing() || entry.windowBouncerShowing());
                if ("native-card".equals(sceneReason)) root.postInvalidateOnAnimation();
            } else {
                boolean reattaching=returningShade && shadeReturn.maskRows;
                restorePosition(returning || reattaching,pendingFingerprint,compactGap);
                // The current stack can differ from the one saved before the
                // fling. Mask its direct children until bind(true) parks the row.
                if (reattaching || compactGap) dock.hideReturningRows(compactGap);
                if (compactGap) {
                    // The session is live but the native carrier is not. Draw
                    // the same pill without moving the carousel or taking input.
                    mini.bind(true);
                    root.postInvalidateOnAnimation();
                }
            }
            // Lyrics and folded notification rows share the same album palette as the cover.
            boolean albumPage=(stage || returning) && !wallpaper && image!=null;
            if (returning && !albumTinted) dock.resumeShortcuts();
            if (returning || !holdShadeTint(show)) {
                tintHandoff.reset();
                dock.palette.bindClock(stage || returning,albumPage && albumClock);
                if (show || returning) dock.palette.frame();
                if (mini!=null) {
                    boolean tint=DockColors.tintShortcuts(albumPage || stage && motion.open>0,art,pull);
                    dock.tintShortcuts(tint);
                    albumTinted=tint;
                }
            }
            if (mini!=null) {
                mini.fadeCard(switching);
                dock.coverBackground(stage && art);
            }
            dock.tintShelf(show && stage && image!=null);
            coverSwitch.bind(show && !compact && (art || hasWords()),!wallpaper);
            if (stage) {
                if (motion.exit>0) coverSwitch.setAlpha(coverSwitch.getAlpha()*(1-motion.exit));
                // The artwork and text already fade independently in PixelArtwork.
                // Do not also fade the blurred base into the lock-screen wallpaper.
                float alpha=mini!=null && art && !wallpaper ? 1 : ShadeMotion.background(pull);
                if (returningShade) alpha=Math.max(alpha,shadeReturn.wash);
                backdrop.setAlpha(PixelMotion.range(motion.open,0,.84f)*alpha*(1-.28f*motion.exit));
                backdrop.shade(returningShade ? Math.max(pull,.205f*(1-shadeReturn.content)) : pull);
            } else {
                backdrop.clearTransition();
                if (wakeWash) backdrop.setAlpha(1);
                else if (shadeWash) backdrop.setAlpha(shadeReturn.wash);
            }
            int bg=stage || credentialWash || shadeWash || wakeWash ? View.VISIBLE : View.INVISIBLE;
            if (backdrop.getVisibility()!=bg) backdrop.setVisibility(bg);
            if (stage && !wallpaper && sceneContent>.98f && motion.open>.98f && pull==0)
                dock.rememberSensor();
            if (entry.probe!=null) entry.probe.layout(this,show);
            boolean reading=keepLyrics && show && sceneContent>.98f && !wallpaper && lyrics && (wordsPage || style==2 || image==null);
            screen.update(reading,stage && hasWords() && motion.open>.84f && pull==0
                    && !entry.inQuickSettings() && !waitingForTrack && playback!=null
                    && playback.getState()==PlaybackState.STATE_PLAYING,holdSeconds);
        } catch (Throwable t) { fail(t); }
        return true;
    }

    long position(long now) {
        if (playback==null) return 0;
        long pos=Math.max(0,playback.getPosition());
        if (playback.getState()==PlaybackState.STATE_PLAYING && playback.getLastPositionUpdateTime()>0)
            pos+=Math.max(0,(long)((now-playback.getLastPositionUpdateTime())*playback.getPlaybackSpeed()));
        return pos;
    }

    boolean hasWords() {
        return lyrics && !resolver.empty();
    }

    void updateLyrics() { backdrop.invalidate(); root.invalidate(); }

    void fail(Throwable t) {
        if (!warned) {
            warned=true;
            Log.e(TAG,"returning to stock UI",t);
            entry.report.add(SystemClock.elapsedRealtime(),"host-closed",-1,-1,players.size(),realArt(),false);
            Xp.w("[HMC-Pixel] host closed "+t.getClass().getSimpleName());
            main.post(this::close);
        }
        enabled=false;
    }
    void close() {
        if (closed) return;
        closed=true;
        credentialWash=credentialFingerprint=false;
        if (entry.probe!=null) entry.probe.event("host-closed");
        screen.update(false,false,0);
        releaseExit();
        restoreWakeRow();
        restorePosition();
        motion.reset();
        backdrop.clearTransition();
        coverSwitch.detach();
        if (mini!=null) mini.detach();
        guard.close();
        dock.releaseReturningRows();
        dock.close();
        resolver.close();
        try { Gen.unpreDraw(root,this); } catch(Throwable ignored) {}
        try { Gen.unattachState(root,this); } catch(Throwable ignored) {}
        try { Gen.unprefListener(prefs,settings); } catch(Throwable ignored) {}
        try { Gen.unactiveSessionsListener(sessions,listListener); } catch(Throwable ignored) {}
        unbind();
        try { root.removeView(backdrop); } catch(Throwable ignored) {}
        active=null; image=missingCover=null; main.removeCallbacksAndMessages(null);
    }
    @Override public void onViewAttachedToWindow(View v) {}
    @Override public void onViewDetachedFromWindow(View v) { close(); }

    View fingerprint,smart,date,movedCard;
    int originalY,appliedY,originalX,appliedX;
    float tapX,tapY,smartAlpha;
    boolean smartFading;
    boolean measured,shiftedSmart,wordsPage,wallpaper,fingerDown;

    boolean words() {
        return lyrics && (wordsPage || (style==2 || image==null) && hasWords());
    }

    // Only shift a standalone media row. Leave real notifications at their platform positions.
    void arrange() {
        float dp=backdrop.dp;
        int w=root.getWidth(), h=root.getHeight();
        if (entry.scene!=null) {
            SceneMedia scene=entry.scene;
            int limit=dock.layoutLimit(h,dp);
            if (limit==0 && sceneLayout.travel>0 && !sceneLayout.place(h,dp,sceneBounds.top,sceneBounds.bottom,sceneSensor.top)) {
                scene.resetPosition();
                sceneContent=0;
                backdrop.invalidate();
                return;
            }
            int distance=sceneLayout.travel;
            int dy=Math.round(dock.shift(distance)*motion.open);
            int radius=dy==0 || !guard.cutout() ? 0 : Math.max(sceneSensor.width(),sceneSensor.height())/2+Math.round(4*dp);
            scene.move(dy,sceneBounds,sceneSensor,radius);
            float opacity=dock.sceneContent();
            if (distance>0) opacity*=PixelMotion.range(scene.applied()/(float)distance,.37f,.94f);
            if (stageTop!=sceneLayout.top || stageBottom!=sceneLayout.bottom || sceneContent!=opacity) {
                sceneContent=opacity;
                stageTop=sceneLayout.top;
                stageBottom=sceneLayout.bottom;
                backdrop.invalidate();
            }
            return;
        }
        if (smart==null || !smart.isAttachedToWindow()) {
            if (smartFading && smart!=null) smart.setTransitionAlpha(smartAlpha);
            smartFading=false;
            smart=root.findViewById(id("bc_smartspace_view"));
            shiftedSmart=false;
        }
        if (date==null || !date.isAttachedToWindow()) date=root.findViewById(id("date_smartspace_view"));
        int upper=(int)(h*.201f);
        if (date!=null && date.isShown() && date.getGlobalVisibleRect(bounds))
            upper=Math.max(upper,bounds.bottom+(int)(9*dp));
        int limit=dock.layoutLimit(h,dp);
        boolean free=limit>0;
        nativeCard.getGlobalVisibleRect(bounds);
        int applied=0, y=mediaContainer.getTop();
        if (movedCard==mediaContainer && Math.abs(y-appliedY)<.5f) applied=appliedY-originalY;
        float top=bounds.top-applied;
        int move=free ? dock.shift(Math.max(0,limit-(bounds.bottom-applied))) : 0;
        move=Math.round(ShadeMotion.offset(move,h,pull)*dockProgress());
        if (move>0 && move<h*.48f) {
            movedCard=mediaContainer;
            originalY=y-applied;
            appliedY=originalY+move;
            if (y!=appliedY) movedCard.offsetTopAndBottom(appliedY-y);
        } else {
            restoreCard();
            move=0;
        }
        // Clock weather is retained. Fold the extra forecast row while the artwork is open.
        if (smart!=null && smart.isShown() && smart.getWidth()>0) {
            if (motion.open<.24f) {
                if (shiftedSmart && smart.getLeft()==appliedX) smart.offsetLeftAndRight(originalX-appliedX);
                shiftedSmart=false;
                if (!smartFading) smartAlpha=smart.getTransitionAlpha();
                smartFading=true;
                smart.setTransitionAlpha(smartAlpha*(1-PixelMotion.range(motion.open,0,.18f)));
            } else if (!shiftedSmart || smart.getLeft()!=appliedX) {
                originalX=smart.getLeft();
                appliedX=originalX+w*2;
                shiftedSmart=true;
                smart.offsetLeftAndRight(appliedX-originalX);
                if (smartFading) smart.setTransitionAlpha(smartAlpha);
                smartFading=false;
            }
        }
        dock.protectSensor(move>0);
        int lower=Math.round(top+move-12*dp);
        // Fade the artwork before the card crosses it, without squeezing lyrics
        // into the narrowing gap. The blurred background remains continuous.
        float content=dock.sceneContent();
        if (content==1) unfoldedArtBottom=lower;
        if (stageTop!=upper || stageBottom!=lower || sceneContent!=content) {
            sceneContent=content;
            stageTop=upper; stageBottom=lower;
            if (!measured && move>0) {
                measured=true;
                Log.i(TAG,"stage="+upper+".."+lower+" shift="+move+" smart="+(smart!=null)+" limit="+limit);
            }
            backdrop.invalidate();
        }
    }

    void restoreCard() {
        if (movedCard!=null && Math.abs(movedCard.getTop()-appliedY)<.5f)
            movedCard.offsetTopAndBottom(originalY-appliedY);
        movedCard=null;
    }

    void restorePosition() { restorePosition(false,false,false); }

    private void restorePosition(boolean returning,boolean pending,boolean keepPill) {
        if (returning || pending || credentialFingerprint) {
            if (fingerprint==null || !fingerprint.isAttachedToWindow()) fingerprint=root.findViewById(sensorId);
            if (credentialFingerprint) guard.credential();
            else guard.prewarm(returning);
        } else guard.reset();
        if (mini!=null && !keepPill) mini.hide();
        if (entry.scene!=null) entry.scene.resetPosition();
        dock.restore(keepPill);
        restoreCard();
        if (shiftedSmart && smart!=null && smart.getLeft()==appliedX)
            smart.offsetLeftAndRight(originalX-appliedX);
        if (smartFading && smart!=null) smart.setTransitionAlpha(smartAlpha);
        smartFading=false;
        shiftedSmart=false;
    }

    void observe(MotionEvent event) throws Exception {
        if (closed || !visible || pull>0 || !entry.locked() || entry.inQuickSettings() || bouncerShowing()
                || dock.observesRow(event) || compact()) {
            backdrop.touch(false);
            fingerDown=false;
            return;
        }
        // Native dispatch continues. Only skip our own synthetic tap feedback in this area.
        if (event.getActionMasked()==MotionEvent.ACTION_DOWN && guard.hit(event)) {
            fingerDown=false;
            backdrop.touch(false);
            return;
        }
        motion.observe(event);
        int action=event.getActionMasked();
        float x=event.getX(),y=event.getY();
        if (action==MotionEvent.ACTION_DOWN) {
            if (keepLyrics && !wallpaper && words()) screen.touch();
            fingerDown=sceneContent>.98f && event.getPointerCount()==1 && y>stageTop && y<stageBottom &&
                x>root.getWidth()*.08f && x<root.getWidth()*.92f && !wallpaper;
            backdrop.touch(fingerDown);
            if (fingerDown) { tapX=x; tapY=y; }
            return;
        }
        if (!fingerDown || sceneContent<=.98f) { backdrop.touch(false); fingerDown=false; return; }
        if (event.getPointerCount()!=1 || action==MotionEvent.ACTION_CANCEL
                || Math.abs(x-tapX)>12*backdrop.dp || Math.abs(y-tapY)>12*backdrop.dp) fingerDown=false;
        if (!fingerDown || action==MotionEvent.ACTION_UP) backdrop.touch(false);
        if (action!=MotionEvent.ACTION_UP || !fingerDown) return;
        fingerDown=false;
        if (event.getEventTime()-event.getDownTime()>350) return;
        if (lyrics && style!=2 && image!=null) {
            wordsPage=!wordsPage;
            if (wordsPage) resolver.frame("requested");
        }
        else motion.expand(false);
        backdrop.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        updateLyrics();
    }
}
