package com.os4.musiccover.pixel;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;
import com.os4.musiccover.Gen;
import java.util.WeakHashMap;

/** Observe wake boundaries and the current Scene. No writes to SystemUI controller state. */
final class RelockProbe extends BroadcastReceiver {
    private final PixelEntry entry;
    private final Handler main=Gen.handler();
    private final RelockTrace trace;
    private final WeakHashMap<View,SceneLock> sources=new WeakHashMap<>();
    private final WeakHashMap<View,Boolean> watched=new WeakHashMap<>();
    private final Runnable check=this::sample;
    private final Runnable measure=this::measureLayout;
    private int layoutKey=-1;
    private int mediaTop,stageTop,stageBottom;
    private KeyguardManager keyguard;
    private PowerManager power;
    private boolean registered;
    private int draws, frames, hostId;

    RelockProbe(PixelEntry entry) {
        this.entry=entry;
        trace=new RelockTrace(entry.reportStart);
    }

    void source(View root,Object source) {
        try { sources.put(root,new SceneLock(root.getClass().getClassLoader(),source)); }
        catch (Throwable t) { event("scene-probe-unavailable"); }
    }

    void event(String label) { trace.log(SystemClock.elapsedRealtime(),label); }
    void frame() { frames++; }

    // Record changes while the screen stays on, including after the last wake sample.
    // Coalesce all animation frames and never poll for geometry while idle.
    void layout(PixelHost host,boolean show) {
        try {
            boolean stable=show && !host.dock.movingRows()
                    && (host.wallpaper ? host.motion.open==0 : host.motion.open==1);
            int key=stable ? (host.wallpaper?1:host.words()?2:3)+(host.dock.rowsOpen()?4:0)
                    +(host.compact() && host.dock.miniRowsOpen()?256:0)
                    +(entry.scene.canMove()?8:0)+(host.sceneLayout.travel>0?16:0)+host.style*32
                    +(host.footerInset>=0?512:0) : -1;
            // Smartspace can resize without changing the page or dock mode.
            if (key==layoutKey && (!stable || mediaTop==host.sceneBounds.top
                    && stageTop==host.stageTop && stageBottom==host.stageBottom)) return;
            mediaTop=host.sceneBounds.top;
            stageTop=host.stageTop;
            stageBottom=host.stageBottom;
            layoutKey=key;
            main.removeCallbacks(measure);
            if (key!=-1) main.postDelayed(measure,300);
        } catch (Throwable ignored) {}
    }

    private void measureLayout() {
        try {
            PixelHost host=entry.host;
            if (layoutKey==-1 || host==null || host.closed || !host.visible || host.dock.movingRows()) return;
            String page=host.compact() ? "mini" : host.wallpaper ? "collapsed" : host.words() ? "lyrics" : host.style==1 ? "square" : "full";
            android.graphics.Rect button=new android.graphics.Rect();
            String toggle=host.coverSwitch.isShown() && host.coverSwitch.getGlobalVisibleRect(button)
                    ? button.toShortString() : "hidden";
            android.graphics.Rect miniRect=new android.graphics.Rect();
            String mini=host.mini.isShown() && host.mini.getAlpha()>.01f && host.mini.getGlobalVisibleRect(miniRect)
                    ? miniRect.toShortString() : "hidden";
            int goal=host.compact() ? host.root.getHeight()
                    : host.wallpaper || host.dock.rowsOpen() ? 0 : host.sceneLayout.travel;
            trace.layout(SystemClock.elapsedRealtime(),page+" rows="+host.dock.rowsOpen()+" "
                    +entry.scene.geometry(host.sceneBounds,goal)+" fp="+host.sceneSensor.toShortString()
                    +" stage="+(host.wallpaper ? "off" : host.stageTop+".."+host.stageBottom)
                    +" freeFooterInset="+host.footerInset+" coverHeight="+host.coverHeight+" bias="+host.bias
                    +" artAlpha="+(host.wallpaper?0:Math.round(host.sceneContent*100))+" switch="+toggle
                    +" notifyPill="+host.dock.pillBounds()+" mini="+mini+host.dock.rowStatus()
                    +" fpOverlap="+Math.max(0,Math.min(host.sceneSensor.bottom,host.sceneBounds.bottom+entry.scene.applied())
                        -Math.max(host.sceneSensor.top,host.sceneBounds.top+entry.scene.applied()))
                    +(entry.colors==null?"":" "+entry.colors.status())
                    +" root="+host.root.getWidth()+"x"+host.root.getHeight()+" density="+host.backdrop.dp);
        } catch (Throwable t) { event("layout-probe-failed"); }
    }

    void watch(View root) {
        try {
            if (!registered) {
                Context context=root.getContext().getApplicationContext();
                keyguard=context.getSystemService(KeyguardManager.class);
                power=context.getSystemService(PowerManager.class);
                IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_ON);
                filter.addAction(Intent.ACTION_SCREEN_OFF);
                filter.addAction(Intent.ACTION_USER_PRESENT);
                Gen.receiver(context,this,filter,Context.RECEIVER_NOT_EXPORTED);
                registered=true;
            }
            main.removeCallbacks(measure);
            layoutKey=-1;
            cancelled.clear();
            entry.wakeFade.clear();
            event("host-start#"+(++hostId));
            if (watched.put(root,Boolean.TRUE)!=null) return;
            View.OnAttachStateChangeListener observer=new View.OnAttachStateChangeListener() {
                private final ViewTreeObserver.OnDrawListener draw=() -> {
                    if (entry.host!=null && entry.host.root==root) draws++;
                };
                @Override public void onViewAttachedToWindow(View v) {
                    try { Gen.draw(v,draw); event("window-attached"); }
                    catch (Throwable t) { event("draw-probe-unavailable"); }
                }
                @Override public void onViewDetachedFromWindow(View v) {
                    event("window-detached");
                    try { Gen.undraw(v,draw); } catch (Throwable ignored) {}
                }
            };
            Gen.weakAttachState(root,observer);
            if (root.isAttachedToWindow()) observer.onViewAttachedToWindow(root);
        } catch (Throwable t) { event("probe-unavailable"); }
    }

    String currentScene() {
        PixelHost host=entry.host;
        if (host==null || host.closed || !host.root.isAttachedToWindow()) return "unavailable";
        SceneLock source=sources.get(host.root);
        return source==null ? "unavailable" : source.snapshot();
    }

    private final SceneFade.CancelledExit cancelled=new SceneFade.CancelledExit();

    boolean returnedToLock(PixelHost host,String gate) throws IllegalAccessException {
        if (!cancelled.waiting() && !(host.visible && "going-away".equals(gate))) return false;
        if (!entry.sceneLockSurface() || host.bouncerShowing() || host.root.getDisplay()==null
                || host.root.getDisplay().getState()!=android.view.Display.STATE_ON) {
            cancelled.clear();
            return false;
        }
        boolean returned=cancelled.sample(host.visible,gate,currentScene(),SystemClock.uptimeMillis());
        if (cancelled.waiting()) host.root.postInvalidateDelayed(32);
        if (!returned || !"yes".equals(lockedState())) return false;
        // Only the module's stale fade marker changes. Recheck every system gate.
        entry.wakeFade.wake(true,true);
        event("cancelled-exit idle-lock");
        return true;
    }

    private String lockedState() {
        try { if (keyguard!=null) return keyguard.isKeyguardLocked() ? "yes" : "no"; }
        catch (RuntimeException ignored) {}
        return "unknown";
    }

    @Override public void onReceive(Context context,Intent intent) {
        if (intent==null) return;
        String action=intent.getAction();
        try {
            main.removeCallbacks(check);
            main.removeCallbacks(measure);
            layoutKey=-1;
            cancelled.clear();
            entry.wakeFade.clear();
            if (Intent.ACTION_SCREEN_ON.equals(action)) {
                entry.mark("screen-on");
                String locked=lockedState();
                entry.wakeFade.wake("yes".equals(locked),entry.fadingOnWake());
                if (entry.wakeFade.carried()) entry.scene.requestFrame.run();
                trace.begin(SystemClock.elapsedRealtime(),capture(locked));
                main.postDelayed(check,450);
                main.postDelayed(check,1650);
                main.postDelayed(check,3750);
            } else if (Intent.ACTION_SCREEN_OFF.equals(action) || Intent.ACTION_USER_PRESENT.equals(action)) {
                entry.mark(Intent.ACTION_USER_PRESENT.equals(action)?"user-present":"screen-off");
                trace.end(SystemClock.elapsedRealtime(),Intent.ACTION_USER_PRESENT.equals(action));
            }
        } catch (Throwable t) { event("screen-probe-failed"); }
    }

    private void sample() {
        try {
            String locked=lockedState();
            if (!"yes".equals(locked) && entry.wakeFade.carried()) {
                entry.wakeFade.clear();
                entry.scene.requestFrame.run();
            }
            trace.observe(SystemClock.elapsedRealtime(),capture(locked));
        }
        catch (Throwable t) { event("sample-failed"); }
    }

    private RelockTrace.Sample capture(String locked) {
        PixelHost host=entry.host;
        View root=host==null ? null : host.root;
        String gate;
        try { gate=entry.lockBlock(); }
        catch (Throwable t) { gate="unavailable"; }
        return new RelockTrace.Sample(hostId,power!=null && power.isInteractive(),locked,
                currentScene(),root!=null && root.isAttachedToWindow(),
                host==null || host.closed,root!=null && root.isShown(),draws,frames,
                host==null ? "no-host" : host.lastDecision,gate==null ? "pass" : gate,
                host!=null && host.backdrop.getParent()==root && host.coverSwitch.getParent()==root,
                host!=null && host.backdrop.isShown() && host.backdrop.getAlpha()>.01f,
                host!=null && host.coverSwitch.isShown() && host.coverSwitch.getAlpha()>.01f,
                entry.lockFlags()+" "+entry.scene.diagnostics()
                +(host==null ? "" : " card="+host.sceneBounds.toShortString()+" fp="+host.sceneSensor.toShortString()
                +" mini="+host.mini.isShown()+" target="+(host.compact()?host.root.getHeight():host.sceneLayout.travel)+" stage="+host.stageTop+".."+host.stageBottom)
                +" bindings="+entry.scene.sampleBindings());
    }

    String snapshot(boolean english) { return trace.snapshot(english); }
}
