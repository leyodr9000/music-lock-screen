package com.os4.musiccover.pixel;

import com.os4.musiccover.SystemColors;

import com.os4.musiccover.Gen;
import com.os4.musiccover.PlayerExclusions;
import com.os4.musiccover.PlayerPlacement;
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
    final CoverWindow coverWindow=new CoverWindow();
    final Rect sceneBounds=new Rect(), sceneSensor=new Rect();
    float sceneContent=1;
    private final SceneLayout.FirstFrame firstFrame=new SceneLayout.FirstFrame();
    private int sceneGoal;
    private int playerGap=-1;
    int pillGap=-1;
    boolean pillFirst;
    private final PlayerPlacement placement=new PlayerPlacement();
    private final PlayerPlacement lastPlacement=new PlayerPlacement();
    private final PlayerPlacement lastPill=new PlayerPlacement();

    boolean manualCard() { return !tablet.split && playerGap>=0 && placement.above(); }

    String placementReport() {
        if (lastPlacement.width<=0 || root.getWidth()!=lastPlacement.width
                || root.getHeight()!=lastPlacement.height) return "";
        return lastPlacement.encode()+";"+lastPill.encode();
    }
    private long layerWait=-1,miniExit=-1;
    private final SceneFade.MiniWake miniWake=new SceneFade.MiniWake();
    int unfoldedArtBottom;
    private MediaSession.Token selectedToken;
    // Keep only the page choice across a stock card, never the outgoing lyrics or artwork.
    private MediaSession.Token returnToLyrics;
    private String selectedPackage="";
    private Bitmap sceneArtwork;
    private boolean sceneBound, matchedByLabel;
    private int retries;
    private long resumeAt;
    final LockProbe lockProbe=new LockProbe(this);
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
    int systemColors;
    boolean keepColor(int part) { return (systemColors&part)!=0; }
    final CoverSwitch coverSwitch;
    final MiniPlayer mini;
    boolean compactEnabled, fullShade, scrollTitle=true;
    private boolean compactRequested;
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
    private String cardLabel="";
    String combinedArtist;
    final Runnable selectPage=() -> refresh("page");
    final TrackChange track=new TrackChange();
    final Runnable expireTrack=() -> { refresh("deadline"); updateLyrics(); };
    private final Runnable confirmStop=() -> refresh("confirm-stop");
    boolean waitingForTrack;
    private boolean hidePreviousLyrics;
    long duration;
    int style=-1, coverChoice, scrollerId, titleId;
    int statusMediaId;
    private View statusHost;
    private boolean statusPlayer;
    final TabletLayout tablet=new TabletLayout();
    private final int[] cardLocation=new int[2],rootLocation=new int[2];
    float bias,coverHeight=1f;
    int footerInset=-1;
    private boolean lowerDock;
    long lastChange;
    int flips;
    int gap,holdSeconds;
    boolean sweep, duet;
    boolean closed, visible, enabled, lyrics, albumClock, keepLyrics, warned;
    // Continue discovering cards while the current player uses the stock UI.
    // All presentation and transition code uses the effective flag, enabled.
    private boolean configured;
    private Set<String> exclusions=Collections.emptySet();
    final PlayerTransition transition=new PlayerTransition();
    private boolean leaving;
    boolean hasExclusions() { return !exclusions.isEmpty(); }
    boolean excludes(String pkg) { return exclusions.contains(pkg); }
    boolean changingPlayer() {
        // A parked carousel can relayout behind the mini. Keep it parked
        // until a real page change starts fading the capsule out.
        return leaving || transition.amount<1 || motion.sliding && hasExclusions() && !compact();
    }
    boolean observesTouch() {
        return !closed && configured && (visible || !enabled && "excluded-app".equals(sceneReason));
    }
    // LSPosed emits one callback per changed key, even for a single preference commit.
    private final Runnable updateSettings=this::readSettings;
    final SharedPreferences.OnSharedPreferenceChangeListener settings = (p,k) -> {
        main.removeCallbacks(updateSettings);
        main.post(updateSettings);
    };
    final MediaSessionManager.OnActiveSessionsChangedListener listListener = this::bind;
    final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState state) {
            resolver.callback(1,null,state==null?null:state.getExtras());
            refresh("play:"+(state==null?NO_STATE:state.getState()));
        }
        @Override public void onExtrasChanged(android.os.Bundle extras) { resolver.callback(2,null,extras); }
        @Override public void onSessionEvent(String name,android.os.Bundle extras) { resolver.callback(3,name,extras); }
        @Override public void onMetadataChanged(MediaMetadata md) { resolver.callback(0,null,null); refresh("metadata"); }
        @Override public void onSessionDestroyed() { refresh("destroyed"); }
    };

    PixelHost(PixelEntry e, ViewGroup v, SharedPreferences p) {
        entry=e; root=v; prefs=p;
        sessions=v.getContext().getSystemService(MediaSessionManager.class);
        backdrop=new PixelArtwork(this);
        screen=new LyricScreen(backdrop);
        dock=new PixelDock(this);
        guard=new FingerprintGuard(this);
        coverSwitch=new CoverSwitch(this);
        mini=new MiniPlayer(this);
        motion=new PixelMotion(this);
        resolver=new com.os4.musiccover.lyrics.PixelLyrics(this::updateLyrics,entry.reportStart);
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
        smartId=id("bc_smartspace_view");
        smart=root.findViewById(smartId);
        if (entry.scene==null) {
            keyguardRootId=id("keyguard_root_view");
            headerIds=new int[]{id("date_smartspace_view"),id("date_smartspace_view_large"),
                    id("keyguard_slice_view")};
            headerViews=new View[headerIds.length];
        }
        scrollerId=id("media_carousel_scroller"); titleId=id("header_title");
        statusMediaId=id("status_view_media_container");
        if (entry.scene==null && (bouncer==null || scrollerId==0 || titleId==0)) throw new IllegalStateException("Unknown layout");
        backdrop.setVisibility(View.INVISIBLE);
        backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(backdrop,entry.scene==null ? root.indexOfChild(behind) : 0,new FrameLayout.LayoutParams(-1,-1));
        dock.start();
        coverSwitch.attach();
        mini.attach();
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
        mini.languageChanged();
        dock.languageChanged();
        backdrop.invalidate();
    }

    void readSettings() {
        if (closed) return;
        try {
            language=prefs.getString("display_language","");
            updateLanguage(root.getResources().getConfiguration());
            configured=prefs.getBoolean("enabled",true);
            exclusions=PlayerExclusions.decode(prefs.getString(PlayerExclusions.KEY,""));
            align=prefs.getInt("align",0);
            size=Math.max(18,Math.min(36,prefs.getFloat("size",25)));
            neighborSize=Math.max(14,Math.min(36,prefs.getFloat("neighbor_size",Math.round(size*.87f))));
            lyrics=prefs.getBoolean("lyrics",true);
            fullShade=prefs.getBoolean("notification_full_shade",false);
            scrollTitle=prefs.getBoolean("scroll_title",true);
            mini.invalidate();
            int oldCard=playerGap,oldPill=pillGap;
            boolean oldFirst=pillFirst;
            playerGap=prefs.getInt("player_gap_dp",-1);
            if (playerGap<0 || playerGap>4096) playerGap=-1;
            pillGap=prefs.getInt("pill_gap_dp",-1);
            if (pillGap<0 || pillGap>4096) pillGap=-1;
            pillFirst=pillGap>=0 && prefs.getBoolean("pill_position_first",false);
            if (oldCard!=playerGap || oldPill!=pillGap || oldFirst!=pillFirst)
                entry.journal.event(SystemClock.elapsedRealtime(),"position dp="+oldCard+"/"+oldPill
                        +" -> "+playerGap+"/"+pillGap+" pillFirst="+pillFirst+" visible="+visible,true);
            compactRequested=prefs.getBoolean("compact_player",true);
            compactEnabled=compactRequested && (entry.scene==null || entry.scene.canMove());
            int requested=prefs.getInt("fingerprint_style",0);
            fingerprintStyle=requested==1 || requested==2 ? requested : 0;
            int colors=SystemColors.fromSaved(prefs.getInt(SystemColors.KEY,0),prefs.getBoolean(SystemColors.SPLIT,false));
            if (colors!=systemColors) {
                systemColors=colors;
                dock.palette.refreshSystem();
                root.invalidate();
            }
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
                entry.mark("cover-choice style="+selected+" previous="+style);
                wallpaper=wordsPage=fingerDown=false;
                returnToLyrics=null;
                motion.reset();
            }
            style=selected;
            coverChoice=choice;
            bias=Math.max(0f,Math.min(1f,prefs.getFloat("bias",.34f)));
            coverHeight=CoverWindow.height(prefs.getFloat("cover_height",1f));
            if(!lyrics) wordsPage=false;
            if (!configured || !lyrics) returnToLyrics=null;
            Log.i(TAG,"settings enabled="+configured+" style="+style+" lyrics="+lyrics+" online="+online);
            refresh("settings");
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
            entry.journal.event(SystemClock.elapsedRealtime(),"session-list received="
                    +(list==null?-1:list.size())+" bound="+players.size()+" gate="+lastDecision,false);
            if (returnToLyrics!=null && !hasPlayer(returnToLyrics)) returnToLyrics=null;
            refresh("sessions");
        } catch (Throwable t) { fail(t); }
    }
    private boolean hasPlayer(MediaSession.Token token) {
        for (MediaController player:players) if (token.equals(player.getSessionToken())) return true;
        return false;
    }

    // Schedule once, even if the player keeps sending BUFFERING updates.
    private boolean holdTrack() {
        long now=SystemClock.uptimeMillis();
        if (!track.pending()) main.postAtTime(expireTrack,now+TrackChange.WAIT_MS);
        return track.hold(now);
    }

    void resetTrack() {
        boolean retry=waitingForTrack;
        waitingForTrack=hidePreviousLyrics=false;
        track.reset();
        main.removeCallbacks(expireTrack);
        main.removeCallbacks(confirmStop);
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
            return "enabled="+lyrics+" module="+configured+" excluded="+(configured && !enabled)
                    +" coverMode="+style+" fullShade="+fullShade+" viewHeader="+headerSource
                    +" playerGapDp="+playerGap+" pillGapDp="+pillGap+" coverChoice="+coverChoice+" coverHeight="+coverHeight+" bias="+bias
                    +" squareFallback="+(backdrop.squareFallback==null?"none":backdrop.squareFallback)
                    +" artColumn="+coverWindow.columnLeft+"+"+coverWindow.columnWidth+" tablet="+tablet.status()+" footerInset="+footerInset+" align="+align+" duetSetting="+duet+" keepAwake="+keepLyrics+" holdSeconds="+holdSeconds+" sweep="+sweep+" translation="+translation
                    +" lyricSize="+size+"/"+neighborSize+" gap="+gap+" "+resolver.diagnostics()+" cover="+imageSource+" "
                    +(art==null || art.isRecycled() ? "none" : art.getWidth()+"x"+art.getHeight())
                    +" wakeFrames="+wakeFrames+" "+dock.palette.diagnostics()+" clockSetting="+albumClock+" "+dock.alignment()+guard.diagnostics()
                    +" scrollTitle="+scrollTitle+" compactRequested="+compactRequested+" compact="+compactEnabled+" miniVisible="+mini.isShown()
                    +" shadeGaps="+shadeReturn.gaps+" miniGaps="+miniReturn.gaps
                    +" miniCredentials="+miniCredential.transitions+" miniEarly="+miniReturn.early+" miniExpired="+miniReturn.expired+resolver.services();
        } catch (Throwable t) { return "media-diagnostics-unavailable"; }
    }

    // UCAR publishes a vendor key outside Android's @StringKey list.
    @android.annotation.SuppressLint("WrongConstant")
    private static String carTitle(MediaMetadata metadata) {
        return metadata.getString("ucar.media.metadata.UCAR_TITLE");
    }

    private static TrackLabels labels(MediaController player,MediaMetadata m) {
        if (m==null) return TrackLabels.EMPTY;
        var neri=com.os4.musiccover.lyrics.NeriMetadata.from(player.getPackageName(),m);
        if (neri!=null) return new TrackLabels(neri);
        return TrackLabels.read(player.getPackageName(),m.getString(MediaMetadata.METADATA_KEY_TITLE),
                m.getString(MediaMetadata.METADATA_KEY_ARTIST),m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
                m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),carTitle(m));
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
            TrackLabels metadata=labels(player,player.getMetadata());
            String name=metadata.matchesTitle(preferred) ? preferred : metadata.title;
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

    private boolean sameCard() {
        if (active==null || excludes(active.getPackageName())) return false;
        boolean exact=selectedToken!=null && selectedToken.equals(active.getSessionToken());
        if (selectedToken!=null && !exact && hasPlayer(selectedToken) && hasPlayer(active.getSessionToken()))
            return false; // Two live pages, even if they belong to one app.
        return TrackChange.ownsCard(active.getPackageName(),selectedPackage,selectedToken!=null,exact);
    }

    private boolean canKeepTrack() {
        return keepBlocker()==null;
    }

    private String keepBlocker() {
        if (!enabled) return "disabled";
        if (motion.sliding) return "slide";
        if (playback==null) return "no-playback";
        if (!sameCard()) return "different-card";
        if (wallpaper && !compact()) return "wallpaper";
        if (style!=2 && image!=null && !image.isRecycled()) return null;
        return lyrics && (hasWords() || track.hadLyricLayout()) ? null : "no-art-or-lyrics";
    }

    private static final int NOT_LISTED=-2, NO_STATE=-1;

    // Scene may filter the controller before the ranking loop. View can reuse
    // the actual rejected state instead of making a second, racy binder call.
    private int bindingState() {
        boolean listed=hasPlayer(active.getSessionToken());
        for (MediaController player:players) {
            if (!TrackChange.continuesPlayer(active.getSessionToken().equals(player.getSessionToken()),
                    listed,active.getPackageName(),player.getPackageName())) continue;
            PlaybackState state=player.getPlaybackState();
            return state==null ? NO_STATE : state.getState();
        }
        return NOT_LISTED;
    }

    private boolean allowGap(int state) {
        if (state==PlaybackState.STATE_STOPPED || state==PlaybackState.STATE_ERROR) {
            long now=SystemClock.uptimeMillis();
            if (!track.confirmingStop()) main.postAtTime(confirmStop,now+TrackChange.STOP_GRACE_MS);
            return track.waitForResume(now);
        }
        if (track.confirmingStop()) {
            main.removeCallbacks(confirmStop);
            track.resumed();
        }
        return state!=NOT_LISTED;
    }

    void refresh() { refresh("update"); }

    private void refresh(String cause) {
        if (closed) return;
        try {
            MediaController best=null;
            PlaybackState bestState=null;
            MediaMetadata m=null;
            TrackLabels selected=TrackLabels.EMPTY;
            String blocker=(visible || entry.scene!=null && (wakeWash || shadeWash || credentialWash || mini.isShown()))
                    ? keepBlocker() : "not-visible";
            boolean keep=blocker==null;
            boolean missing=false;
            int rejectedState=NOT_LISTED;
            String outcome="not-listed";
            PlayerChoice choice=new PlayerChoice(exclusions,selectedPackage,entry.scene==null);
            boolean constrained=configured && !choice.excluded() && hasSelection();
            MediaController chosen=constrained ? selectScene() : null;
            if (configured) for (MediaController p:players) {
                boolean current=active!=null && p.getSessionToken().equals(active.getSessionToken());
                if (constrained && chosen!=p || !choice.accepts(p.getPackageName())) {
                    if (current) outcome=constrained && chosen!=p?"scene-filter":"owner-filter";
                    continue;
                }
                PlaybackState state=p.getPlaybackState();
                if (current) {
                    rejectedState=state==null ? NO_STATE : state.getState();
                    outcome=state==null?"no-state":"state-filter";
                }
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
                    if (current) outcome=snapshot==null?"no-metadata":"empty-title";
                    if (keep && p.getSessionToken().equals(active.getSessionToken()) && rank>0) missing=true;
                    continue;
                }
                if (current) outcome=candidate.matchesTitle(preferred)?"matched":"different-title";
                if (choice.consider(p.getPackageName(),rank,candidate.matchesTitle(preferred))) {
                    best=p;
                    bestState=state;
                    m=snapshot;
                    selected=candidate;
                }
            }
            int score=choice.score;
            // Keep only the outgoing music binding for the post-landing exit.
            // A settings change excluding the active app always clears it now.
            leaving=configured && choice.excluded() && visible && enabled && pull==0
                    && active!=null && playback!=null && !excludes(active.getPackageName())
                    && transition.amount>0 && !players.isEmpty() && !preferred.isEmpty()
                    && android.animation.ValueAnimator.areAnimatorsEnabled();
            if (leaving) {
                main.removeCallbacks(retrySession);
                updateLyrics();
                return;
            }
            enabled=configured && !choice.excluded();
            if (!enabled) {
                // Never hold a previous cover or mini player over a stock card,
                // even during a metadata gap or the first frame after wake.
                keep=constrained=wakeArmed=false;
                blocker=configured?"excluded":"disabled";
                best=null;
                bestState=null;
                m=null;
                selected=TrackLabels.EMPTY;
                if (configured && wordsPage && active!=null && !excludes(active.getPackageName())
                        && hasPlayer(active.getSessionToken())) returnToLyrics=active.getSessionToken();
                wordsPage=false;
            }
            boolean same=active!=null && best!=null && active.getSessionToken().equals(best.getSessionToken());
            boolean continued=same || keep && best!=null && TrackChange.continuesPlayer(false,
                    hasPlayer(active.getSessionToken()),active.getPackageName(),best.getPackageName());
            Bitmap incoming=artwork(m);
            String next=selected.title;
            if (best!=null)
                incoming=sharper(incoming,entry.cards.find(root.getContext(),best.getSessionToken(),selected),"notification");
            if (constrained && best!=null && selected.matchesTitle(preferred))
                incoming=sharper(incoming,sceneArtwork,"carousel");
            // Hold the entire previous binding. Don't send null art to the palette or
            // reset the layout while the same session is between two tracks.
            // SystemUI applies the new label asynchronously. Commit the artwork
            // when that same card binds it, whichever callback arrived first.
            boolean sameTrack=continued && song.equals(next) && artist.equals(selected.artist);
            int gapState=keep && best==null
                    ? (rejectedState==NOT_LISTED ? bindingState() : rejectedState) : NOT_LISTED;
            boolean gap=allowGap(gapState);
            boolean incomplete=gap || missing && best!=null && score<=3
                    || style!=2 && TrackChange.waitForArt(sameTrack,realArt(),incoming!=null)
                    || continued && !selected.matchesTitle(preferred) && selectedToken==null;
            boolean held=waitingForTrack;
            waitingForTrack=keep && incomplete && holdTrack();
            hidePreviousLyrics=waitingForTrack && (!sameTrack || !selected.matchesTitle(preferred));
            long eventTime=SystemClock.elapsedRealtime();
            boolean lost=active!=null && best==null;
            if (lost || waitingForTrack && !held) entry.journal.expand(eventTime);
            if (lost || held || waitingForTrack || best!=null && !sameTrack || entry.journal.detailed(eventTime)) {
                entry.journal.event(eventTime,cause+" "+(waitingForTrack?"hold":best==null?"clear":"bind")
                        +" count="+players.size()+" current="+outcome+" state="+rejectedState
                        +" next="+(bestState==null?NO_STATE:bestState.getState())+" score="+score
                        +" same="+same+" continued="+continued+" title="+selected.matchesTitle(preferred)
                        +" keep="+keep+" block="+(blocker!=null?blocker:incomplete && !waitingForTrack?"timeout":"none")
                        +" visible="+visible+" enabled="+enabled+" slide="+motion.sliding
                        +" gapState="+gapState+" confirm="+track.confirmingStop()+" art="+(incoming!=null),
                        lost && !held || held!=waitingForTrack || best!=null && !sameTrack && !waitingForTrack);
            }
            if (waitingForTrack) {
                entry.trace.media(SystemClock.elapsedRealtime(),"selection holding score="+score+" missing="+missing
                        +" gap="+gap+" gapState="+gapState+" art="+(incoming!=null),false);
                updateLyrics();
                return;
            }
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
            if (!continued) {
                resetTrack();
                if (active!=null && best!=null) wordsPage=false;
            }
            if (best!=null && returnToLyrics!=null) {
                wordsPage=returnToLyrics.equals(best.getSessionToken());
                returnToLyrics=null;
            }
            if (players.isEmpty()) { wallpaper=false;wordsPage=false;motion.reset(); }
            Bitmap old=image;
            String oldSong=song,oldArtist=artist;
            active=best;
            // Use the state that qualified the candidate. A second binder read can
            // already see the next gap and leave an otherwise valid binding empty.
            playback=bestState;
            song=next;
            cardLabel=selected.card;
            artist=selected.artist;
            combinedArtist=selected.combined;
            duration=m==null ? 0 : m.getLong(MediaMetadata.METADATA_KEY_DURATION);
            String live=lyrics && m!=null ? selected.liveLine(m.getString(MediaMetadata.METADATA_KEY_TITLE),
                    m.getString(MediaMetadata.METADATA_KEY_ARTIST)) : null;
            resolver.bind(lyrics && m!=null ? best : null,m,song+"|"+artist,online,translation,
                    live,selected.liveTranslation,position(SystemClock.elapsedRealtime()),playback==null ? -1 : playback.getState());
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
            try {
                entry.trace.media(colorStart,"selection player="+com.os4.musiccover.lyrics.PixelLyrics.alias(best)
                        +" sessions="+players.size()+" score="+score+" constrained="+constrained+" byLabel="+matchedByLabel
                        +" state="+(playback==null?-1:playback.getState())+" source="+imageSource
                        +(best==null ? " keep="+keep+" gapState="+gapState+" rejected="+rejectedState : "")
                        +" size="+(image==null?"-":image.getWidth()+"x"+image.getHeight())
                        +" tile="+(image!=null && image==missingCover)+" live="+(live!=null)
                        +" titleMatch="+(!preferred.isEmpty() && selected.matchesTitle(preferred))
                        +" slide="+motion.sliding,changed || !same && best!=null);
            } catch (Throwable ignored) {}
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
        // Split shade has a second host in the keyguard status area. The QS
        // carousel can have the same id and come first in the window.
        View status=null;
        statusPlayer=false;
        if (statusMediaId!=0 && TabletLayout.landscape(root.getWidth(),root.getHeight(),backdrop.dp)) {
            if (statusHost==null || !statusHost.isAttachedToWindow() || statusHost.getId()!=statusMediaId)
                statusHost=root.findViewById(statusMediaId);
            status=statusHost;
            if (status!=null && status.isShown()) {
                View candidate=status.findViewById(scrollerId);
                if (candidate!=null && candidate.isShown()) {
                    scroll=candidate;
                    statusPlayer=true;
                }
            }
        }
        if (scroll==null) { viewWait="no-scroller"; return false; }
        if (!scroll.isShown()) { viewWait="scroller-hidden"; return false; }
        if (!(scroll.getParent() instanceof FrameLayout)) { viewWait="scroller-parent"; return false; }
        View ancestor=scroll;
        while (ancestor!=null && ancestor!=status && !ancestor.getClass().getName().endsWith(".MediaContainerView"))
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

    // Only for the held, non-interactive mini. The bouncer host is visible
    // from the first pixel of a swipe, before SystemUI paints the PIN surface.
    // Keep the normal lock/interaction checks strict throughout the gesture.
    private int flipperId=-1;
    private boolean credentialPainted() throws IllegalAccessException {
        if (entry.windowBouncerShowing()) return true;
        if (bouncer==null || !bouncer.isShown()) return false;
        if (flipperId<0) flipperId=id("view_flipper");
        View content=flipperId>0 ? bouncer.findViewById(flipperId) : null;
        if (content instanceof android.widget.ViewAnimator pages && pages.getCurrentView()!=null)
            content=pages.getCurrentView();
        // An unfamiliar layout must never leave the pill over a keypad.
        return content==null || dock.layerAlpha(content)!=0;
    }

    private void cardChanged() {
        main.removeCallbacks(selectPage);
        if (excludes(selectedPackage) || leaving || !enabled) refresh();
        else main.post(selectPage);
    }

    private boolean holdPage() {
        if (!enabled) sceneReason="excluded-app";
        return visible && active!=null && playback!=null;
    }

    private boolean sceneAllowed() {
        SceneMedia scene=entry.scene;
        float dp=backdrop.dp;
        if (SystemClock.uptimeMillis()<resumeAt) { sceneReason="settling"; return false; }
        if (!scene.read(sceneBounds)) { sceneReason=scene.reason; return false; }
        if (scene.awaitingLayer()) {
            long now=SystemClock.uptimeMillis();
            if (layerWait<0) layerWait=now;
            if (now-layerWait<120) {
                sceneReason="layer";
                root.postInvalidateOnAnimation();
                return false;
            }
        } else layerWait=-1;
        compactEnabled=compactRequested && scene.canMove();
        sceneReason="layout";
        if (sceneBounds.width()<180*dp) return false;
        if (coverWindow.column(root.getWidth(),sceneBounds.left,sceneBounds.right,dp)) backdrop.invalidate();
        tablet.bind(root.getWidth(),root.getHeight(),dp,sceneBounds.left,sceneBounds.top,sceneBounds.right,sceneBounds.bottom);
        if (fingerprint==null || !fingerprint.isAttachedToWindow() || !fingerprint.isShown()
                || !fingerprint.getGlobalVisibleRect(sceneSensor)) {
            fingerprint=guard.visibleEntry(root,sensorId);
            if (fingerprint==null || !fingerprint.getGlobalVisibleRect(sceneSensor)) sceneSensor.setEmpty();
        }
        if (!tablet.split && !sceneLayout.prepare(root.getHeight(),dp,sceneBounds.top,sceneBounds.bottom,
                sceneSensor.top,sceneSensor.bottom,scene.canMove())) return false;
        if (motion.waitingForCenter(scene.selected!=null ? scene.selected : scene.pkg,
                scene.current,SystemClock.uptimeMillis())) return holdPage();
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
            cardChanged();
        }
        if (!enabled) { sceneReason="excluded-app"; return false; }
        if (leaving) return true;
        sceneReason="session";
        return active!=null && playback!=null && !song.isEmpty() && (sceneBound
                || selectedToken!=null && selectedToken.equals(active.getSessionToken())
                || visible && canKeepTrack() && holdTrack());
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
        if (scene==null && nativeCard instanceof ViewGroup carousel && carousel.isAttachedToWindow()
                && carousel.getChildAt(0) instanceof ViewGroup strip) {
            count=strip.getChildCount();
            if (motion.centeredPage!=null) current=strip.indexOfChild(motion.centeredPage);
        }
        String line=entry.report.add(SystemClock.elapsedRealtime(),reason,count,current,
                players.size(),realArt(),hasWords());
        if (line!=null) {
            Xp.log("[HMC-Pixel] "+line);
            if (configured) entry.journal.checkMedia(root.getContext(),reason,players.size());
        }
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

    private boolean supportedWindow() {
        return CoverWindow.supported(root.getWidth(),root.getHeight(),backdrop.dp);
    }

    boolean allowed() throws Exception {
        if (!TabletLayout.landscape(root.getWidth(),root.getHeight(),backdrop.dp)) tablet.split=false;
        pull=entry.pull();
        if (closed || !configured) { sceneReason="disabled"; return false; }
        String blocked=entry.lockBlock();
        if (entry.scene!=null && entry.probe!=null && entry.probe.returnedToLock(this,blocked))
            blocked=entry.lockBlock();
        if (blocked!=null) { sceneReason=blocked; return false; }
        if (pull>=ShadeMotion.HANDOFF) { sceneReason="shade"; return false; }
        if (bouncerShowing()) { sceneReason="bouncer"; return false; }
        if (!root.isShown() || root.getDisplay()==null || root.getDisplay().getState()!=Display.STATE_ON) {
            sceneReason="display-off";
            return false;
        }
        if (!supportedWindow()) { sceneReason="landscape"; return false; }
        if (entry.scene!=null) return sceneAllowed();
        sceneReason="native-card";
        if (!findCard()) return false;
        viewWait="clipped";
        if (!mini.parked() && (!nativeCard.getGlobalVisibleRect(bounds)
                || bounds.height()<nativeCard.getHeight()*.7f)) return false;
        int w=root.getWidth(),h=root.getHeight();
        // A narrow MediaContainerView inside the stack can still have
        // notifications below it. Only the separate status host owns a pane.
        if (statusPlayer) {
            nativeCard.getLocationInWindow(cardLocation);
            root.getLocationInWindow(rootLocation);
            int x=cardLocation[0]-rootLocation[0]-mini.parkOffset();
            int y=cardLocation[1]-rootLocation[1];
            if (movedCard==mediaContainer && movedCard.getTop()==appliedY) y-=appliedY-originalY;
            tablet.bind(w,h,backdrop.dp,x,y,x+nativeCard.getWidth(),y+nativeCard.getHeight());
            if (tablet.split && coverWindow.column(w,tablet.left,tablet.right,backdrop.dp)) backdrop.invalidate();
            if (!tablet.split) {
                viewWait="split-bounds";
                return false;
            }
        } else tablet.split=false;
        viewWait="no-title";
        View previousPage=motion.centeredPage;
        TextView centered=motion.page();
        if (motion.sliding) return holdPage();
        // In mini mode the native page is parked off-screen and may be
        // recreated during buffering. Do not require the old title View.
        boolean samePage=motion.centeredPage!=null && previousPage==motion.centeredPage && title!=null
                && (centered==null || centered==title);
        boolean canWait=visible && (compact() || samePage);
        if (centered==null || centered.getText()==null) return canWait && canKeepTrack() && holdTrack();
        title=centered;
        viewWait="session";
        String owner=entry.viewOwner(title);
        if (!preferred.contentEquals(title.getText()) || !selectedPackage.equals(owner)) {
            selectedPackage=owner;
            preferred=title.getText().toString();
            cardChanged();
            if (enabled && visible && active!=null && playback!=null) return true;
        }
        if (!enabled) { sceneReason="excluded-app"; return false; }
        if (leaving) return true;
        boolean matched=active!=null && playback!=null && !song.isEmpty()
                && (song.equals(preferred) || cardLabel.equals(preferred));
        if (matched && !waitingForTrack && track.pending()) {
            track.ready();
            main.removeCallbacks(expireTrack);
        }
        return matched || canWait && canKeepTrack() && holdTrack();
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

    final ShadeMotion.AlbumCredential albumSwipe=new ShadeMotion.AlbumCredential();
    private long washStart;
    private float washAlpha;
    boolean credentialWash,shadeWash;
    private boolean credentialFingerprint;
    private final ShadeMotion.Return shadeReturn=new ShadeMotion.Return();

    final ShadeMotion.CompactReturn miniReturn=new ShadeMotion.CompactReturn();

    private final ShadeMotion.CompactCredential miniCredential=new ShadeMotion.CompactCredential();

    private boolean rebinding() {
        return entry.scene==null ? "native-card".equals(sceneReason) : SceneFade.rebinding(sceneReason);
    }

    private boolean holdCompactCredential(boolean ready) throws IllegalAccessException {
        boolean eligible=enabled && compact() && pull==0 && active!=null && playback!=null
                && (style!=2 && image!=null || hasWords()) && root.isShown()
                && root.getDisplay()!=null && root.getDisplay().getState()==Display.STATE_ON
                && supportedWindow() && !entry.inQuickSettings();
        boolean guard=eligible && !ready && ("bouncer-guard".equals(sceneReason) || "bouncer".equals(sceneReason))
                && entry.credentialTransition();
        return miniCredential.frame(eligible,ready,guard,rebinding(),
                SystemClock.uptimeMillis());
    }

    private boolean returningToMini(boolean miniPage,boolean ready) throws IllegalAccessException {
        boolean eligible=miniPage && enabled && active!=null && playback!=null
                && root.isShown() && root.getDisplay()!=null && root.getDisplay().getState()==Display.STATE_ON
                && supportedWindow() && !bouncerShowing();
        boolean shade=eligible && !ready && (entry.lockedShade() || "shade".equals(sceneReason));
        // Rebinding is eligible only after the lockscreen checks in allowed().
        return miniReturn.frame(eligible && (ready || shade || rebinding()),
                ready,shade,pull,SystemClock.uptimeMillis());
    }

    private boolean returningFromShade(boolean stage) throws IllegalAccessException {
        boolean eligible=enabled && !wallpaper && style!=2 && image!=null && !image.isRecycled()
                && active!=null && playback!=null && !credentialWash && root.isShown()
                && root.getDisplay()!=null && root.getDisplay().getState()==Display.STATE_ON
                && supportedWindow() && !bouncerShowing();
        boolean shade=eligible && !stage && entry.lockedShade();
        boolean holding=shadeReturn.frame(eligible && (stage || shade || entry.locked()),stage,shade,pull,
                SystemClock.uptimeMillis());
        boolean wash=holding && !stage && shadeReturn.wash>0;
        if (wash!=shadeWash) { shadeWash=wash; backdrop.invalidate(); }
        if (holding && shadeReturn.animating) root.postInvalidateOnAnimation();
        return holding;
    }

    // Release all controls immediately. Keep the non-interactive album layer
    // behind the OS scrim until the cancelled gesture returns to a usable card.
    private void handOffWash(boolean show) throws IllegalAccessException {
        long now=SystemClock.uptimeMillis();
        boolean wasFading=credentialWash;
        boolean transition=!show && enabled && !wallpaper && pull==0 && root.getDisplay()!=null
                && root.getDisplay().getState()==Display.STATE_ON && (visible || wasFading || credentialFingerprint)
                && (entry.scene==null ? entry.credentialTransition()
                        : SceneFade.keepWash(sceneReason,entry.sceneLockSurface(),visible ? 0 : now-washStart));
        boolean view=entry.scene==null;
        boolean bridge=view && albumSwipe.bridge(!show && wasFading && !transition && enabled
                && !wallpaper && pull==0 && rebinding() && root.isShown() && supportedWindow()
                && root.getDisplay()!=null && root.getDisplay().getState()==Display.STATE_ON
                && entry.locked() && !entry.inQuickSettings() && !bouncerShowing(),now);
        if (bridge) {
            transition=true;
            root.postInvalidateDelayed(181);
        }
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
            if (entry.scene!=null && credentialWash && visible) root.postInvalidateDelayed(600);
            if (credentialWash) {
                // Let the OS animate its own scrim in both directions. Keep a
                // stable wash underneath it, without a timer racing its reversal.
                float remaining=ShadeMotion.exitWash(now-washStart);
                backdrop.setAlpha(view ? 1f : .96f+(washAlpha-.96f)*remaining);
                if (!view && remaining>0) root.postInvalidateOnAnimation();
            }
        }
        if (view) {
            float previous=albumSwipe.alpha;
            if (albumSwipe.frame(credentialWash,show && !wallpaper && pull==0 && !dock.rowsOpen(),now))
                root.postInvalidateOnAnimation();
            if (previous!=albumSwipe.alpha) backdrop.invalidate();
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
        if (show && motion.exit<=0 && albumSwipe.alpha==1) { releaseExit(); return; }
        boolean leaving=visible && !show && (!entry.keyguardPresent() || bouncerShowing());
        if (leaving) exitUntil=now+250;
        if (!show && !credentialWash && exitUntil==0) { releaseExit(); return; }
        if (exitRow==null) {
            exitRow=mediaContainer;
            exitAlpha=mediaContainer.getTransitionAlpha();
        }
        if (!show && !credentialWash) root.postInvalidateDelayed(Math.max(1,exitUntil-now));
        exitRow.setTransitionAlpha(show ? exitAlpha*(1-motion.exit)*albumSwipe.alpha : 0);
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
        boolean parked=mini.parked();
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
        if (entry.scene!=null && !show && !rebinding() && !SceneFade.sleep(sceneReason)) {
            wakeAppearance.frame(false,false,false,0);
            carryingAppearance=pendingFingerprint=false;
            return false;
        }
        boolean eligible=!show && wakeArmed && enabled && !wallpaper && active!=null && playback!=null
                && (art || hasWords()) && pull==0 && root.isShown() && root.getDisplay()!=null
                && supportedWindow() && !credentialWash && exitRow==null
                && entry.wakingLock() && !bouncerShowing() && !entry.inQuickSettings();
        if (eligible && power==null) power=root.getContext().getSystemService(PowerManager.class);
        // A non-AOD fingerprint can be drawn before the power service publishes
        // interactive=true. Keep its style without drawing any content in that gap.
        boolean on=eligible && root.getDisplay().getState()==Display.STATE_ON;
        // Match guardWake: a powered panel can still be in the dreaming transition.
        // Never release the fingerprint early while its matching row is held.
        boolean ready=on && (entry.scene==null ? entry.lockSurface() : entry.sceneLockSurface());
        boolean interactive=entry.scene!=null ? on : ready || eligible && power!=null && power.isInteractive();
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

    private boolean transitionFrame(boolean show) {
        if (!show || pull>0 || !configured) {
            // No visible -> hidden edge on a stock page. Drop its pointer
            // here if the shade, display or keyguard took over dispatch.
            if (!"excluded-app".equals(sceneReason) || pull>0) motion.cancelCardTouch();
            if (leaving) {
                transition.snap(0);
                refresh();
                show=false;
            }
            if ("excluded-app".equals(sceneReason)) transition.snap(0);
            else if (!rebinding() || !configured || pull>0) transition.snap(1);
            return show;
        }
        float scale=android.animation.ValueAnimator.areAnimatorsEnabled()
                ? android.animation.ValueAnimator.getDurationScale() : 0;
        if (transition.frame(motion.sliding,!leaving,SystemClock.uptimeMillis(),scale))
            root.postInvalidateOnAnimation();
        if (leaving && transition.amount==0) {
            refresh();
            if (!enabled) { sceneReason="excluded-app"; return false; }
        }
        return true;
    }

    @Override public boolean onPreDraw() {
        if (closed) return true;
        try {
            dock.releaseReturningRows();
            if (entry.probe!=null) entry.probe.frame();
            boolean show=transitionFrame(allowed());
            boolean entering=show && !visible;
            if (entry.scene!=null && !show && (SceneFade.sleep(sceneReason)
                    || "bar-state-0".equals(sceneReason) || "bar-state-2".equals(sceneReason)
                    || "shade".equals(sceneReason) || "bouncer".equals(sceneReason)
                    || "bouncer-guard".equals(sceneReason) || visible && rebinding())) firstFrame.arm();
            boolean resumingMini=miniCredential.holding && show;
            boolean credentialMini=holdCompactCredential(show);
            // The lock container can return before the scroller is measurable.
            // Keep the QS carousel itself and the open notification list untouched.
            if (entry.scene==null) dock.compactContainer(!show && compact() && enabled && wakeArmed
                    && active!=null && playback!=null && (style!=2 && image!=null || hasWords())
                    && pull>0 && pull<1 && root.isShown() && root.getDisplay()!=null
                    && root.getDisplay().getState()==Display.STATE_ON && supportedWindow()
                    && entry.locked() && !bouncerShowing());
            handOffWash(show);
            boolean shadePark=entry.scene!=null && !show && enabled && wakeArmed
                    && active!=null && playback!=null && entry.lockedShade();
            boolean exitingMini=false;
            if (entry.scene!=null && !show && enabled && compact() && entry.sceneLockSurface()
                    && ("going-away".equals(sceneReason) || "fading-away".equals(sceneReason))) {
                long now=SystemClock.uptimeMillis();
                if (visible) {
                    miniExit=now+250;
                    root.postInvalidateDelayed(251);
                }
                exitingMini=now<miniExit;
            } else miniExit=-1;
            if (entry.scene==null) {
                if (wakingRow!=null && (show || !entry.keyguardPresent())) restoreWakeRow();
                guardExit(show);
                if (exitRow==null) guardWake(show);
            }
            if (!show && !credentialMini && !exitingMini && !shadePark && !credentialWash
                    && (!preferred.isEmpty() || selectedToken!=null || !selectedPackage.isEmpty())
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
                if (pull>0 || "excluded-app".equals(sceneReason) || changingPlayer()) flips=0;
                if (flips>=8) {
                    if (entry.scene==null) throw new IllegalStateException("unstable media bounds");
                    // Scene transitions may detach and replace the carousel several times.
                    flips=0;
                    show=false;
                    sceneReason="settling";
                    resumeAt=now+320;
                    root.postInvalidateDelayed(330);
                }
                if (!show) {
                    motion.reset();
                    if (entry.scene==null || !rebinding()) resetTrack();
                }
                else dock.resumeShortcuts();
                visible=show;
                Log.i(TAG,"lock="+show+" art="+(image!=null)+" state="+(playback==null?-1:playback.getState())
                        +" wakeFrames="+wakeFrames+" gate="+(show?"ready":sceneReason));
            }
            dock.bindArtist(show && !changingPlayer() && !motion.sliding && song.equals(preferred) ? title : null);
            dock.tonePlayer(show && !keepColor(SystemColors.PLAYER) ? nativeCard : null);
            boolean art=style!=2 && image!=null;
            boolean wordsAvailable=hasWords();
            // resetTrack() disarms this on a session or centered page change.
            boolean lyricsOnly=show && style==2 && lyrics && !wallpaper
                    && !motion.sliding && !changingPlayer() && active!=null && playback!=null;
            if (track.updateLyricLayout(lyricsOnly,wordsAvailable,hidePreviousLyrics || resolver.loading(),SystemClock.uptimeMillis()))
                root.postInvalidateDelayed(TrackChange.WAIT_MS);
            boolean content=art || wordsAvailable || track.holdingLyricLayout();
            reportState(show,content);
            if (!show) fingerDown=false;
            boolean stage=show && (motion.open>0 || !wallpaper) && content;
            boolean miniPage=compact() && content;
            boolean compact=show && miniPage;
            boolean compactGap=returningToMini(miniPage,compact);
            boolean canHoldMini=enabled && miniPage && active!=null && playback!=null
                    && pull==0 && !changingPlayer() && supportedWindow() && !bouncerShowing()
                    && !entry.inQuickSettings() && (!SceneFade.sleep(sceneReason) || entry.keyguardPresent());
            boolean miniWaking=miniWake.frame(canHoldMini,compact,sceneReason,SystemClock.uptimeMillis());
            if (show) wakeArmed=stage || compact;
            else if (entry.scene!=null && ("disabled".equals(sceneReason) || "landscape".equals(sceneReason)
                    || "occluded".equals(sceneReason) || active==null || playback==null)) wakeArmed=false;
            boolean returning=wakingAlbum(show,art);
            boolean returningShade=returningFromShade(stage);
            boolean wash=returning && art && !image.isRecycled();
            if (wakeWash!=wash) { wakeWash=wash; backdrop.invalidate(); }
            boolean switching=stage && compactEnabled && motion.open<1 && pull==0;
            if (stage && !switching) mini.hide();
            if (switching) mini.restore();
            if ((stage || compact || compactGap) && entry.scene==null
                    && (fingerprint==null || !fingerprint.isAttachedToWindow()))
                fingerprint=root.findViewById(sensorId);
            if (stage) {
                guard.prepare(FingerprintStyle.onAlbum(wallpaper && !switching,dock.rowsOpen(),entry.scene==null,pull));
                arrange();
                if (!tablet.split && !changingPlayer() && motion.open==1 && motion.exit==0 && pull==0 && !dock.movingRows()
                        && !dock.rowsOpen() && placement.card>0 && placement.automatic>=0
                        && placement.automatic+placement.card<=placement.height) {
                    lastPlacement.copyFrom(placement);
                    lastPill.copyFrom(dock.pillRange());
                }
                guard.place();
                backdrop.present(!wallpaper && !dock.rowsOpen());
                if (switching) mini.bind(false);
            }
            else if (compact) {
                dock.resetControlRow();
                guard.reset();
                restoreCard();
                if (entry.scene==null) dock.protectSensor(false);
                else if (transition.amount==1) parkScene();
                else {
                    entry.scene.fade(1-transition.amount);
                    entry.scene.move(0,sceneBounds,sceneSensor,0);
                }
                dock.layoutLimit(root.getHeight(),backdrop.dp);
                if (resumingMini) miniReturn.resumeCredential(mini.getAlpha(),SystemClock.uptimeMillis());
                mini.bind(transition.amount==1);
            } else if (credentialMini) {
                // Keep visible=false: the credential surface owns every gesture.
                if (entry.scene!=null) parkScene();
                dock.holdCompactLayout();
                mini.holdCredential(credentialPainted());
                if (rebinding()) root.postInvalidateOnAnimation();
            } else {
                boolean reattaching=returningShade && shadeReturn.maskRows;
                restorePosition(returning || reattaching,pendingFingerprint,compactGap || miniWaking,
                        shadePark || exitingMini,miniWake.holdStack());
                if (miniWaking) {
                    mini.hide();
                    root.postInvalidateOnAnimation();
                }
                // The current stack can differ from the one saved before the
                // fling. Mask its direct children until bind(true) parks the row.
                if (reattaching || compactGap || entry.scene!=null && (returning || credentialWash))
                    dock.hideReturningRows(compactGap);
                if (compactGap) {
                    // The session is live but the native carrier is not. Draw
                    // the same pill without moving the carousel or taking input.
                    mini.bind(true);
                    root.postInvalidateOnAnimation();
                }
            }
            dock.bindMarquee(stage && !switching && !changingPlayer() && scrollTitle && !motion.sliding && pull==0
                    && motion.exit==0 && android.animation.ValueAnimator.areAnimatorsEnabled() ? title : null);
            dock.bottomText((stage && (!wallpaper || switching)) || compact
                    || compactGap || miniWaking || returning || credentialWash || credentialMini || exitingMini
                    || returningShade && shadeReturn.maskRows);
            // Lyrics and folded notification rows share the same album palette as the cover.
            boolean albumPage=(stage || returning) && (!wallpaper || switching && entry.scene!=null) && image!=null;
            if (returning && !albumTinted) dock.resumeShortcuts();
            if (returning || !holdShadeTint(show)) {
                tintHandoff.reset();
                dock.palette.bindClock(stage || returning,albumPage && albumClock);
                if (show || returning) dock.palette.frame();
                boolean tint=DockColors.tintShortcuts(albumPage || stage && motion.open>0,art,pull);
                // During a credential transition the guard owns the held icon.
                if (show || returning) guard.tintIcon(tint,dock.palette.current.badge,transition.amount);
                dock.palette.bindFingerprint(tint);
                dock.tintShortcuts(tint);
                if (entry.scene!=null) dock.sceneColors(tint,stage && art && stageBottom>stageTop);
                albumTinted=tint;
            }
            if (entry.scene==null) {
                mini.fadeCard(switching || compact && transition.amount<1);
                dock.coverBackground(stage && art && !keepColor(SystemColors.PLAYER));
            }
            dock.tintShelf(!keepColor(SystemColors.SHELF) && show && (stage || compact && entry.scene!=null) && image!=null);
            boolean pending=entry.scene!=null && !changingPlayer() && (stage || compact) && entry.scene.canMove()
                    && motion.exit==0 && Math.abs(sceneGoal-entry.scene.applied())>2;
            coverSwitch.bind(show && !compact && !leaving && content && !(pending && !dock.movingRows()),!wallpaper);
            if (pending) root.postInvalidateOnAnimation();
            if (stage) {
                if (motion.exit>0 || albumSwipe.alpha<1)
                    coverSwitch.setAlpha(coverSwitch.getAlpha()*(1-motion.exit)*albumSwipe.alpha);
                // The artwork and text already fade independently in PixelArtwork.
                // Do not also fade the blurred base into the lock-screen wallpaper.
                float alpha=entry.scene==null && art && !wallpaper ? 1 : ShadeMotion.background(pull);
                if (returningShade) alpha=Math.max(alpha,shadeReturn.wash);
                backdrop.setAlpha(transition.amount*PixelMotion.range(motion.open,0,.84f)*alpha*(1-(entry.scene==null?.28f:.04f)*motion.exit));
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
            if (entry.scene!=null) {
                boolean preparing=!show && active!=null && image!=null && rebinding();
                boolean defer=firstFrame.waitForLayer(SystemClock.uptimeMillis(),pending || preparing,show);
                if (entry.probe!=null) {
                    if (entering || defer) entry.probe.event("entry defer="+defer+" gate="+(show?"pass":sceneReason)
                            +" goal="+sceneGoal+" applied="+entry.scene.applied()+" "+dock.rowStatus());
                    entry.probe.layout(this,show);
                }
                lockProbe.frame(show,stage,compact,pending,defer);
                if (defer) {
                    resolver.resetRendering();
                    root.postInvalidateOnAnimation();
                    return false;
                }
            } else lockProbe.frame(show,stage,compact,false,false);
            if (!stage || changingPlayer() || !words() || wallpaper || dock.rowsOpen() || pull>0 || motion.exit>0
                    || motion.open<.99f || motion.sliding || waitingForTrack)
                resolver.resetRendering();
            boolean reading=keepLyrics && show && !changingPlayer() && sceneContent>.98f && !wallpaper && lyrics && (wordsPage || style==2 || image==null);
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
        return lyrics && !hidePreviousLyrics && !resolver.empty();
    }

    void updateLyrics() { backdrop.invalidate(); root.invalidate(); }

    void fail(Throwable t) {
        if (!warned) {
            entry.journal.event(SystemClock.elapsedRealtime(),"host-failed "+t.getClass().getSimpleName(),true);
            warned=true;
            Log.e(TAG,"returning to stock UI",t);
            entry.report.add(SystemClock.elapsedRealtime(),"host-closed",-1,-1,players.size(),realArt(),false);
            Xp.w("[HMC-Pixel] host closed "+t.getClass().getSimpleName());
            main.post(this::close);
        }
        configured=enabled=false;
    }
    void close() {
        if (closed) return;
        closed=true;
        entry.mark("host-close");
        credentialWash=credentialFingerprint=false;
        if (entry.probe!=null) entry.probe.event("host-closed");
        screen.update(false,false,0);
        releaseExit();
        restoreWakeRow();
        restorePosition();
        motion.reset();
        backdrop.clearTransition();
        coverSwitch.detach();
        mini.detach();
        guard.close();
        dock.releaseReturningRows();
        if (entry.scene!=null) dock.sceneColors(false,false);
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

    View fingerprint,smart,movedCard;
    private int keyguardRootId,smartId;
    private long nextSmartCheck;
    private View lockRoot;
    private int[] headerIds;
    private View[] headerViews;
    private long nextHeaderCheck;
    private String headerSource="none";
    private final Rect headerBounds=new Rect();

    View keyguardRoot() {
        if (keyguardRootId!=0 && (lockRoot==null || !lockRoot.isAttachedToWindow()))
            lockRoot=root.findViewById(keyguardRootId);
        return lockRoot;
    }

    // Neko-LineageOS / LOS 23 can bind KeyguardSliceView in place of the Smartspace
    // plugin. Never fold this row as a forecast. The pill and player must
    // agree on its visible lower edge, including during a clock size change.
    int viewArtTop(int height,float dp) {
        int upper=(int)(height*.201f);
        if (headerViews==null) return upper;
        long now=SystemClock.uptimeMillis();
        boolean refresh=now>=nextHeaderCheck;
        if (refresh) nextHeaderCheck=now+300;
        View container=keyguardRoot();
        headerSource="none";
        int edge=0;
        for (int i=0;i<headerViews.length;i++) {
            if (headerIds[i]==0) continue;
            View v=headerViews[i];
            if (v==null ? refresh : !v.isAttachedToWindow()) {
                v=container==null ? null : container.findViewById(headerIds[i]);
                if (v==null) v=root.findViewById(headerIds[i]);
                headerViews[i]=v;
            }
            if (v!=null && v.isShown() && v.getAlpha()>0 && v.getGlobalVisibleRect(headerBounds)
                    && headerBounds.bottom>edge && headerBounds.top>=0 && headerBounds.bottom<height/2) {
                edge=headerBounds.bottom;
                headerSource=i==2 ? "slice" : i==1 ? "large-date" : "date";
            }
        }
        return Math.max(upper,edge+(int)(9*dp));
    }
    int originalY,appliedY,originalX,appliedX;
    float tapX,tapY,smartAlpha;
    boolean smartFading;
    boolean measured,shiftedSmart,wordsPage,wallpaper,fingerDown;

    boolean words() {
        return lyrics && (wordsPage || track.holdingLyricLayout() || (style==2 || image==null) && hasWords());
    }

    // Only shift a standalone media row. Leave real notifications at their platform positions.
    void arrange() {
        float dp=backdrop.dp;
        int w=root.getWidth(), h=root.getHeight();
        if (tablet.split) {
            restoreCard();
            dock.layoutLimit(h,dp);
            if (entry.scene!=null) {
                sceneGoal=SceneLayout.playerShift(h,0,motion.open,compactEnabled);
                entry.scene.fade((compactEnabled ? ShadeMotion.playerAlpha(motion.open) : 1f)*(1-motion.exit));
                entry.scene.move(sceneGoal,sceneBounds,sceneSensor,0);
            } else {
                if (fingerprint==null || !fingerprint.isShown() || !fingerprint.getGlobalVisibleRect(sceneSensor))
                    sceneSensor.setEmpty();
                dock.protectSensor(false);
            }
            tablet.fit(h,dp,dock.manualInset(),sceneSensor.left,sceneSensor.top,sceneSensor.right);
            float opacity=tablet.bottom>tablet.top ? (1-motion.exit)*transition.foreground() : 0;
            if (stageTop!=tablet.top || stageBottom!=tablet.bottom || sceneContent!=opacity) backdrop.invalidate();
            stageTop=tablet.top;
            unfoldedArtBottom=stageBottom=tablet.bottom;
            sceneContent=opacity;
            return;
        }
        if (entry.scene!=null) {
            SceneMedia scene=entry.scene;
            // Notification rows can be detached independently. The measured
            // Scene layer owns its slot even with no notification stack.
            int limit=dock.layoutLimit(h,dp);
            sceneLayout.reservePill(h,dp,sceneBounds.top,sceneBounds.bottom,
                    sceneSensor.top,sceneSensor.bottom,limit);
            footerInset=limit>0 && scene.canMove() ? dock.freeFooterInset() : -1;
            if (footerInset>=0) sceneLayout.useFreeFooter(h,dp,sceneBounds.top,sceneBounds.bottom,
                    sceneSensor.top,sceneSensor.bottom,footerInset);
            int base=sceneBounds.top;
            int upper=Math.max(base,Math.round(.22f*h));
            placement.measure(w,h,dp,base,sceneBounds.height(),upper,sceneSensor.top,sceneSensor.bottom,
                    limit>0 ? limit : h-Math.round(104*dp),dock.manualInset(),base+sceneLayout.travel,scene.canMove());
            dock.positionControlRow(placement,playerGap);
            if (manualCard()) {
                int target=dock.arrangement.player;
                sceneLayout.travel=target-base;
                sceneLayout.top=upper;
                sceneLayout.bottom=dock.arrangement.artBottom;
            }
            int distance=sceneLayout.travel;
            boolean below=sceneSensor.bottom>0 && sceneBounds.top+distance>=sceneSensor.bottom;
            // The Compose layer applies a move on a later traversal. Avoid one
            // frame of the old player over a new pill or the expanded cover.
            if (below!=lowerDock && !dock.movingRows() && motion.exit==0) firstFrame.arm();
            lowerDock=below;
            int dy=SceneLayout.playerShift(h,dock.shift(distance),motion.open,compactEnabled);
            dy=SceneLayout.liftOnExit(dy,sceneBounds.top,sceneSensor.bottom,dp,motion.exit);
            dy=Math.round(dy*transition.travel());
            int radius=dy==0 || manualCard() || !guard.cutout() ? 0 : Math.max(sceneSensor.width(),sceneSensor.height())/2+Math.round(4*dp);
            sceneGoal=dy;
            scene.fade((compactEnabled ? ShadeMotion.playerAlpha(motion.open) : 1f)*(1-motion.exit));
            scene.move(dy,sceneBounds,sceneSensor,radius);
            float opacity=sceneLayout.bottom>sceneLayout.top ? dock.sceneContent()*(1-motion.exit)*transition.foreground() : 0;
            if (distance>0) opacity*=PixelMotion.range(scene.applied()/(float)distance,.37f,.94f);
            if (stageTop!=sceneLayout.top || stageBottom!=sceneLayout.bottom || sceneContent!=opacity) {
                sceneContent=opacity;
                stageTop=sceneLayout.top;
                stageBottom=sceneLayout.bottom;
                backdrop.invalidate();
            }
            return;
        }
        // LOS builds without the plugin never attach a forecast. Avoid a
        // hierarchy search on every frame while still supporting late bind.
        if (smartId!=0 && (smart==null ? SystemClock.uptimeMillis()>=nextSmartCheck : !smart.isAttachedToWindow())) {
            if (smartFading && smart!=null) smart.setTransitionAlpha(smartAlpha);
            smartFading=false;
            nextSmartCheck=SystemClock.uptimeMillis()+300;
            smart=root.findViewById(smartId);
            shiftedSmart=false;
        }
        int upper=viewArtTop(h,dp);
        int limit=dock.layoutLimit(h,dp);
        boolean free=limit>0;
        nativeCard.getGlobalVisibleRect(bounds);
        int applied=0, y=mediaContainer.getTop();
        if (movedCard==mediaContainer && Math.abs(y-appliedY)<.5f) applied=appliedY-originalY;
        int top=bounds.top-applied;
        if (coverWindow.column(w,bounds.left,bounds.right,dp)) backdrop.invalidate();
        int height=nativeCard.getHeight();
        footerInset=free ? dock.freeFooterInset() : -1;
        int target=-1;
        if (fingerprint==null || !fingerprint.isShown() || !fingerprint.getGlobalVisibleRect(sceneSensor))
            sceneSensor.setEmpty();
        if (footerInset>=0 && sceneSensor.top-upper>=160*dp) {
            target=SceneLayout.lowerTarget(h,dp,top,top+height,
                    sceneSensor.top,sceneSensor.bottom,footerInset);
        }
        boolean below=target>top && target+height>limit;
        int normal=below ? target : top+Math.max(0,limit-(bounds.bottom-applied));
        placement.measure(w,h,dp,top,height,upper,sceneSensor.top,sceneSensor.bottom,
                limit,dock.manualInset(),!below && normal-top>=h*.48f ? top : normal,free);
        dock.positionControlRow(placement,playerGap);
        if (manualCard()) {
            target=dock.arrangement.player;
            below=sceneSensor.bottom>0 && target>=sceneSensor.bottom;
            normal=target;
        }
        int move=free ? dock.shift(normal-top) : 0;
        move=Math.round(ShadeMotion.offset(move,h,pull)*dockProgress());
        if (move>0 && (move<h*.48f || (below || playerGap>=0) && top+move<=target)) {
            movedCard=mediaContainer;
            originalY=y-applied;
            appliedY=originalY+Math.round(move*transition.travel());
            if (y!=appliedY) movedCard.offsetTopAndBottom(appliedY-y);
        } else {
            restoreCard();
            move=0;
        }
        // Clock weather is retained. Fold the extra forecast row while the artwork is open.
        if (smart!=null && smart.isShown() && smart.getWidth()>0) {
            float opening=motion.open*transition.amount;
            if (opening<.24f) {
                if (shiftedSmart && smart.getLeft()==appliedX) smart.offsetLeftAndRight(originalX-appliedX);
                shiftedSmart=false;
                if (!smartFading) smartAlpha=smart.getTransitionAlpha();
                smartFading=true;
                smart.setTransitionAlpha(smartAlpha*(1-PixelMotion.range(opening,0,.18f)));
            } else foldForecast(w);
        }
        dock.protectSensor(move>0);
        int lower=Math.round(top+move-12*dp);
        if (below || playerGap>=0 && move>0) lower=placement.artEnd(top+move);
        if (manualCard() && move>0) lower=Math.min(lower,dock.arrangement.artBottom);
        // Fade the artwork before the card crosses it, without squeezing lyrics
        // into the narrowing gap. The blurred background remains continuous.
        float content=dock.sceneContent()*transition.foreground();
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

    private void foldForecast(int width) {
        if (shiftedSmart && smart.getLeft()==appliedX) return;
        originalX=smart.getLeft();
        appliedX=originalX+width*2;
        shiftedSmart=true;
        smart.offsetLeftAndRight(appliedX-originalX);
        if (smartFading) smart.setTransitionAlpha(smartAlpha);
        smartFading=false;
    }

    void restoreCard() {
        if (movedCard!=null && Math.abs(movedCard.getTop()-appliedY)<.5f)
            movedCard.offsetTopAndBottom(originalY-appliedY);
        movedCard=null;
    }

    private void parkScene() {
        sceneGoal=root.getHeight();
        entry.scene.fade(0);
        entry.scene.move(sceneGoal,sceneBounds,sceneSensor,0);
    }

    void restorePosition() { restorePosition(false,false,false,false,false); }

    private void restorePosition(boolean returning,boolean pending,boolean keepPill,boolean parkLock,
                                 boolean holdStack) {
        if (returning || pending || credentialFingerprint) {
            if (fingerprint==null || !fingerprint.isAttachedToWindow() || entry.scene!=null && !fingerprint.isShown())
                fingerprint=entry.scene==null ? root.findViewById(sensorId) : guard.visibleEntry(root,sensorId);
            if (credentialFingerprint) guard.credential();
            else guard.prewarm(returning);
        } else guard.reset();
        if (!keepPill) mini.hide();
        if (entry.scene!=null) {
            // The credential surface owns the gesture. Do not snap the original
            // player back above the wash while the lock screen is receding.
            if (credentialWash || returning || keepPill || parkLock) parkScene();
            else entry.scene.resetPosition();
        }
        dock.restore(keepPill,holdStack);
        restoreCard();
        // The forecast was already folded on the album. Restoring it at
        // bouncer-guard exposes the stock clock layout for a cancelled swipe.
        if (credentialWash && entry.scene==null && shiftedSmart && smart!=null && smart.isAttachedToWindow()) {
            foldForecast(root.getWidth());
            return;
        }
        if (shiftedSmart && smart!=null && smart.getLeft()==appliedX)
            smart.offsetLeftAndRight(originalX-appliedX);
        if (smartFading && smart!=null) smart.setTransitionAlpha(smartAlpha);
        smartFading=false;
        shiftedSmart=false;
    }

    void observe(MotionEvent event) throws Exception {
        if (closed) return;
        if (!visible || leaving) {
            motion.observeCard(event,false);
            return;
        }
        if (pull>0 || !entry.locked() || entry.inQuickSettings() || bouncerShowing()
                || dock.observesRow(event) || compact()) {
            motion.cancelCardTouch();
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
        if (changingPlayer()) { fingerDown=false; backdrop.touch(false); return; }
        int action=event.getActionMasked();
        float x=event.getX(),y=event.getY();
        if (action==MotionEvent.ACTION_DOWN) {
            if (keepLyrics && !wallpaper && words()) screen.touch();
            fingerDown=sceneContent>.98f && event.getPointerCount()==1 && y>stageTop && y<stageBottom &&
                coverWindow.hit(x) && !wallpaper;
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
