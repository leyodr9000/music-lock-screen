package com.os4.musiccover.pixel;

import com.os4.musiccover.Gen;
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
    final PixelEntry entry;
    final ViewGroup root;
    final SharedPreferences prefs;
    final Handler main = Gen.handler();
    final MediaSessionManager sessions;
    final Rect bounds = new Rect();
    final List<MediaController> players = new ArrayList<>();
    final PixelArtwork backdrop;
    final LyricScreen screen;
    final PixelDock dock;
    final CoverSwitch coverSwitch;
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
    int style, scrollerId, titleId;
    float bias;
    long lastChange;
    int flips;
    int gap,holdSeconds;
    boolean sweep;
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
        coverSwitch=new CoverSwitch(this);
        motion=new PixelMotion(this);
        resolver=new com.os4.musiccover.lyrics.PixelLyrics(this::updateLyrics);
    }

    int id(String name) {
        return root.getResources().getIdentifier(name,"id",PixelEntry.HOST);
    }

    void start() {
        View behind = root.findViewById(id("scrim_behind"));
        if (behind == null || behind.getParent()!=root) throw new IllegalStateException("No rear scrim");
        bouncer=root.findViewById(id("keyguard_bouncer_container"));
        fingerprint=root.findViewById(id("device_entry_icon_view"));
        smart=root.findViewById(id("bc_smartspace_view"));
        date=root.findViewById(id("date_smartspace_view"));
        scrollerId=id("media_carousel_scroller"); titleId=id("header_title");
        if (bouncer==null || scrollerId==0 || titleId==0) throw new IllegalStateException("Unknown layout");
        backdrop.setVisibility(View.INVISIBLE);
        backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(backdrop,root.indexOfChild(behind),new FrameLayout.LayoutParams(-1,-1));
        dock.start();
        coverSwitch.attach();
        Gen.attachState(root,this);
        Gen.preDraw(root,this);
        Gen.prefListener(prefs,settings);
        resolver.attach(root.getContext());
        readSettings();
        Gen.activeSessionsListener(sessions,listListener,main);
        bind(sessions.getActiveSessions(null));
        Log.i(TAG,"attached controllers="+entry.ready()+" sessions="+players.size());
    }

    void readSettings() {
        if (closed) return;
        try {
            enabled=prefs.getBoolean("enabled",true);
            align=prefs.getInt("align",0);
            size=Math.max(18,Math.min(36,prefs.getFloat("size",25)));
            neighborSize=Math.max(14,Math.min(36,prefs.getFloat("neighbor_size",Math.round(size*.87f))));
            lyrics=prefs.getBoolean("lyrics",true);
            albumClock=prefs.getBoolean("lyric_clock",true);
            gap=Math.max(4,Math.min(48,prefs.getInt("lyric_gap",22)));
            holdSeconds=Math.max(0,Math.min(1800,prefs.getInt("lyric_seconds",0)));
            sweep=prefs.getBoolean("lyric_sweep",true);
            keepLyrics=prefs.getBoolean("lyric_keep",true);
            online=prefs.getBoolean("online",false);
            translation=prefs.getBoolean("translation",true);
            style=prefs.getBoolean("cover",true) ? prefs.getInt("style",0) : 2;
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

    private static Bitmap artwork(MediaMetadata m) {
        if (m==null) return null;
        Bitmap art=m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (art==null) art=m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art==null) art=m.getDescription().getIconBitmap();
        return art!=null && !art.isRecycled() && art.getWidth()<=4096 && art.getHeight()<=4096 ? art : null;
    }

    private static TrackLabels labels(MediaController player,MediaMetadata m) {
        if (m==null) return TrackLabels.EMPTY;
        return TrackLabels.read(player.getPackageName(),m.getString(MediaMetadata.METADATA_KEY_TITLE),
                m.getString(MediaMetadata.METADATA_KEY_ARTIST),m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
                m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),m.getString("ucar.media.metadata.UCAR_TITLE"));
    }

    void refresh() {
        if (closed) return;
        try {
            MediaController best=null;
            MediaMetadata m=null;
            TrackLabels selected=TrackLabels.EMPTY;
            boolean keep=visible && !wallpaper && !motion.sliding && active!=null
                && image!=null && !image.isRecycled() && style!=2;
            boolean missing=false;
            int score=0;
            if (enabled) for (MediaController p:players) {
                PlaybackState state=p.getPlaybackState();
                if (state==null) continue;
                int mode=state.getState();
                boolean skipping=mode==PlaybackState.STATE_SKIPPING_TO_NEXT
                    || mode==PlaybackState.STATE_SKIPPING_TO_PREVIOUS || mode==PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM;
                int rank=mode==PlaybackState.STATE_PLAYING ? 3 : (mode==PlaybackState.STATE_BUFFERING || skipping) ? 2
                    : mode==PlaybackState.STATE_PAUSED ? 1 : 0;
                // NetEase leaves the completed song on the keyguard with STATE_STOPPED.
                // Only accept it when SystemUI still shows this exact title.
                if (rank==0 && (mode!=PlaybackState.STATE_STOPPED || preferred.isEmpty())) continue;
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
            if (incoming==null && best!=null) {
                incoming=entry.cards.find(root.getContext(),best.getSessionToken(),selected);
                if (incoming!=null && incoming!=image) Log.i(TAG,"using matched media card artwork");
            }
            // Hold the entire previous binding. Don't send null art to the palette or
            // reset the layout while the same session is between two tracks.
            // SystemUI applies the new label asynchronously. Commit the artwork
            // when that same card binds it, whichever callback arrived first.
            boolean incomplete=missing && score<=3
                    || same && (incoming==null || next.isEmpty() || !next.equals(preferred));
            waitingForTrack=keep && incomplete && holdTrack();
            if (waitingForTrack) return;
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
                    live,position(SystemClock.elapsedRealtime()));
            image=incoming;
            long colorStart=SystemClock.elapsedRealtime();
            if (visible && motion.open>0 && old!=image && (!oldSong.equals(song) || !oldArtist.equals(artist)))
                backdrop.changeArt(old,image,colorStart,track.takeDirection(SystemClock.uptimeMillis()));
            dock.palette.updateArt(image,colorStart);
            updateLyrics();
        } catch (Throwable t) { fail(t); }
    }

    boolean findCard() {
        // The entire FrameLayout moves with the carousel into QS. Its immediate parent
        // alone cannot tell us that it is still in the keyguard notification stack.
        View scroll=nativeCard!=null && nativeCard.isAttachedToWindow() && nativeCard.isShown()
                ? nativeCard : root.findViewById(scrollerId);
        if (scroll==null || !scroll.isShown() || !(scroll.getParent() instanceof FrameLayout)) return false;
        View ancestor=scroll;
        while (ancestor!=null && !ancestor.getClass().getName().endsWith(".MediaContainerView"))
            ancestor=ancestor.getParent() instanceof View ? (View)ancestor.getParent() : null;
        if (ancestor==null || !ancestor.isShown()) return false;
        if (scroll==nativeCard && ancestor==mediaContainer && scroll.getParent()==parent) return true;
        restorePosition();
        dock.tonePlayer(null);
        nativeCard=scroll; parent=(FrameLayout)scroll.getParent(); mediaContainer=ancestor;
        title=null;
        return true;
    }

    float pull;
    boolean allowed() throws Exception {
        pull=entry.pull();
        if (closed || !enabled || !entry.locked() || pull>=ShadeMotion.HANDOFF
            || bouncer.isShown() || !root.isShown() || root.getDisplay()==null
            || root.getDisplay().getState()!=Display.STATE_ON || root.getWidth()>root.getHeight()) return false;
        if (!findCard() || !nativeCard.getGlobalVisibleRect(bounds) || bounds.height()<nativeCard.getHeight()*.7f) return false;
        View previousPage=motion.centeredPage;
        TextView centered=motion.page();
        if (motion.sliding && visible) return active!=null && playback!=null;
        boolean canWait=visible && !wallpaper && active!=null && playback!=null && image!=null
                && !image.isRecycled() && motion.centeredPage!=null && previousPage==motion.centeredPage && title!=null
                && (centered==null || centered==title);
        if (centered==null || centered.getText()==null) return canWait && holdTrack();
        title=centered;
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

    // The media row can become visible one frame before Android exits doze.
    // Mask only the previously docked keyguard container during that gap.
    private View wakingRow;
    private float rowAlpha;
    private long wakeDeadline;

    private void restoreWakeRow() {
        if (wakingRow!=null && wakingRow.getTransitionAlpha()==0f)
            wakingRow.setTransitionAlpha(rowAlpha);
        wakingRow=null;
        wakeDeadline=0;
    }

    private void guardWake(boolean show) throws IllegalAccessException {
        if (show || !enabled || !entry.keyguardPresent() || pull>0 || bouncer.isShown()
                || root.getDisplay()==null || mediaContainer==null || !mediaContainer.isAttachedToWindow()) {
            restoreWakeRow();
            return;
        }
        boolean ambient=!entry.locked() || root.getDisplay().getState()!=Display.STATE_ON;
        if (visible && !wallpaper && movedCard==mediaContainer && wakingRow==null) {
            wakingRow=mediaContainer;
            rowAlpha=wakingRow.getTransitionAlpha();
        }
        if (wakingRow==null) return;
        if (!ambient) {
            long now=SystemClock.uptimeMillis();
            if (wakeDeadline==0) wakeDeadline=now+120;
            if (now>=wakeDeadline) { restoreWakeRow(); return; }
            root.postInvalidateOnAnimation();
        }
        if (wakingRow.getTransitionAlpha()!=0f) wakingRow.setTransitionAlpha(0f);
    }

    @Override public boolean onPreDraw() {
        if (closed) return true;
        try {
            boolean show=allowed();
            guardWake(show);
            if (!show && !preferred.isEmpty() && (!entry.locked() || nativeCard==null || !nativeCard.isShown())) {
                preferred="";
                main.removeCallbacks(selectPage);
                main.post(selectPage);
            }
            if (show!=visible) {
                long now=SystemClock.uptimeMillis();
                flips=now-lastChange<100 ? flips+1 : 0;
                lastChange=now;
                if (pull>0) flips=0;
                if(flips>=8) throw new IllegalStateException("unstable media bounds");
                if (!show) { motion.reset(); resetTrack(); }
                visible=show;
                Log.i(TAG,"lock="+show+" art="+(image!=null)+" state="+(playback==null?-1:playback.getState()));
            }
            dock.bindArtist(show && !motion.sliding && song.equals(preferred) ? title : null);
            dock.tonePlayer(show ? nativeCard : null);
            boolean art=style!=2 && image!=null;
            if (!show) fingerDown=false;
            boolean stage=show && (motion.open>0 || !wallpaper) && (art || hasWords());
            if (stage) arrange();
            else restorePosition();
            dock.palette.bindClock(stage,stage && !wallpaper && albumClock && image!=null);
            coverSwitch.bind(show && (art || hasWords()),!wallpaper);
            if (stage) {
                backdrop.setAlpha(PixelMotion.range(motion.open,0,.84f)*ShadeMotion.background(pull));
                backdrop.shade(pull);
            }
            else backdrop.clearTransition();
            int bg=stage ? View.VISIBLE : View.INVISIBLE;
            if (backdrop.getVisibility()!=bg) backdrop.setVisibility(bg);
            boolean reading=keepLyrics && show && !wallpaper && lyrics && (wordsPage || style==2 || image==null);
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
        if (!warned) { warned=true; Log.e(TAG,"returning to stock UI",t); main.post(this::close); }
        enabled=false;
    }
    void close() {
        if (closed) return;
        closed=true;
        screen.update(false,false,0);
        restoreWakeRow();
        restorePosition();
        motion.reset();
        backdrop.clearTransition();
        coverSwitch.detach();
        dock.close();
        resolver.close();
        try { Gen.unpreDraw(root,this); } catch(Throwable ignored) {}
        try { Gen.unattachState(root,this); } catch(Throwable ignored) {}
        try { Gen.unprefListener(prefs,settings); } catch(Throwable ignored) {}
        try { Gen.unactiveSessionsListener(sessions,listListener); } catch(Throwable ignored) {}
        unbind();
        try { root.removeView(backdrop); } catch(Throwable ignored) {}
        active=null; image=null; main.removeCallbacksAndMessages(null);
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
        if (fingerprint==null || !fingerprint.isAttachedToWindow()) fingerprint=root.findViewById(id("device_entry_icon_view"));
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
        move=Math.round(ShadeMotion.offset(move,h,pull)*motion.open);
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
        if (stageTop!=upper || stageBottom!=lower) {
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

    void restorePosition() {
        dock.restore();
        restoreCard();
        if (shiftedSmart && smart!=null && smart.getLeft()==appliedX)
            smart.offsetLeftAndRight(originalX-appliedX);
        if (smartFading && smart!=null) smart.setTransitionAlpha(smartAlpha);
        smartFading=false;
        shiftedSmart=false;
    }

    void observe(MotionEvent event) throws Exception {
        if (closed || !visible || pull>0 || !entry.locked() || entry.inQuickSettings() || bouncer.isShown()) { fingerDown=false; return; }
        motion.observe(event);
        int action=event.getActionMasked();
        float x=event.getX(),y=event.getY();
        if (action==MotionEvent.ACTION_DOWN) {
            if (keepLyrics && !wallpaper && words()) screen.touch();
            fingerDown=event.getPointerCount()==1 && y>stageTop && y<stageBottom &&
                x>root.getWidth()*.08f && x<root.getWidth()*.92f && !wallpaper;
            if (fingerDown) { tapX=x; tapY=y; }
            return;
        }
        if (!fingerDown) return;
        if (event.getPointerCount()!=1 || action==MotionEvent.ACTION_CANCEL
                || Math.abs(x-tapX)>12*backdrop.dp || Math.abs(y-tapY)>12*backdrop.dp) fingerDown=false;
        if (action!=MotionEvent.ACTION_UP || !fingerDown) return;
        fingerDown=false;
        if (event.getEventTime()-event.getDownTime()>350) return;
        if (lyrics && style!=2 && image!=null) wordsPage=!wordsPage;
        else motion.expand(false);
        backdrop.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        updateLyrics();
    }
}
