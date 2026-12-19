package com.os4.musiccover.pixel;

import android.graphics.Bitmap;
import android.graphics.BlendMode;
import android.graphics.BlendModeColorFilter;
import android.graphics.RenderEffect;
import android.os.SystemClock;
import android.view.*;
import android.widget.TextView;
import com.os4.musiccover.Gen;
import java.lang.reflect.Field;

/** Samples only the current session artwork. Clock color comes from the small lock clock. */
final class DockPalette {
    private final PixelHost host;
    private final View target;
    private TextView clock;
    private Field lockColor;
    private long nextClockRead;
    private int clockColor=DockColors.DEFAULT_CLOCK, album=DockColors.NEUTRAL;
    private volatile int generation;
    private Bitmap requested;
    private int requestedId;
    private long started;
    private DockColors old=DockColors.from(album,clockColor), next=old;
    int surface=old.surface,ink=old.ink,badge=old.badge,glyph=old.glyph,arrow=old.arrow,rim=old.rim;

    DockPalette(PixelHost host,View button) { this.host=host; target=button; }

    private TextView tinted;
    private int applied,fromClock,toClock;
    private long clockStart;
    private boolean useArt;

    private void clearClock() {
        if (tinted!=null) tinted.setRenderEffect(null);
        tinted=null;
        applied=fromClock=toClock=0;
    }

    // Tint only the clock pixels. Its original text color, doze animation and
    // lockscreenColor stay owned by SystemUI on both music pages.
    void bindClock(boolean stage,boolean tint) {
        if (stage) updateClock();
        int goal=tint ? DockColors.albumClock(album,clockColor) : clockColor;
        if (useArt!=tint) {
            useArt=tint;
            transition(SystemClock.elapsedRealtime());
        }
        if (!stage || clock==null || !clock.isShown() || host.pull>=.24f) {
            clearClock();
            return;
        }
        if (tinted!=null && tinted!=clock) clearClock();
        if (goal==clockColor && tinted==null) return;
        long now=SystemClock.elapsedRealtime();
        if (goal!=toClock) {
            fromClock=tinted==null ? clockColor : applied;
            toClock=goal;
            clockStart=now;
        }
        float t=PixelMotion.range(now-clockStart,0,PixelMotion.ART_MS);
        if (t>=1 && goal==clockColor) { clearClock(); return; }
        int value=DockColors.blend(fromClock,goal,t);
        if (value!=applied) {
            clock.setRenderEffect(RenderEffect.createColorFilterEffect(
                    new BlendModeColorFilter(value,BlendMode.SRC_IN)));
            tinted=clock;
            applied=value;
        }
        if (t<1) host.root.postInvalidateOnAnimation();
    }

    private void updateClock() {
        long now=SystemClock.elapsedRealtime();
        if (now<nextClockRead) return;
        nextClockRead=now+240;
        if (clock==null || !clock.isAttachedToWindow()) {
            clock=null;lockColor=null;
            if (host.fingerprint==null || !(host.fingerprint.getParent() instanceof ViewGroup)) return;
            ViewGroup group=(ViewGroup)host.fingerprint.getParent();
            for (int i=0;i<group.getChildCount();i++) {
                View v=group.getChildAt(i);
                if (v instanceof TextView && v.getClass().getName().endsWith(".FlexClockTextView")) {
                    clock=(TextView)v;
                    try {
                        Field f=v.getClass().getSuperclass().getDeclaredField("lockscreenColor");
                        f.setAccessible(true);
                        lockColor=f;
                    } catch (Throwable ignored) { }
                    break;
                }
            }
        }
        if (clock==null || !clock.isShown()) return;
        int color=clock.getCurrentTextColor();
        if (lockColor!=null) {
            try { color=lockColor.getInt(clock); }
            catch(Throwable ignored) { lockColor=null; }
        }
        if (color>>>24==0 || color==clockColor) return;
        clockColor=color;
        transition(now);
    }

    void updateArt(Bitmap art,long start) {
        int id=art==null?0:art.getGenerationId();
        if (art==requested && requestedId==id) return;
        requested=art;requestedId=id;
        final int ticket=++generation;
        if (art==null) {
            album=DockColors.NEUTRAL;
            transition(start);
            return;
        }
        Gen.thread("HMC-DockColor",() -> {
            if (ticket!=generation) return;
            int result=sample(art);
            if (ticket!=generation) return;
            host.main.post(() -> {
                if (host.closed || generation!=ticket) return;
                album=result;
                transition(start);
            });
        });
    }

    private static int sample(Bitmap art) {
        Bitmap small=null,cpu=null;
        try {
            if (art.isRecycled()) return DockColors.NEUTRAL;
            small=Bitmap.createScaledBitmap(art,32,32,true);
            cpu=small.getConfig()==Bitmap.Config.HARDWARE?small.copy(Bitmap.Config.ARGB_8888,false):small;
            int[] pixels=new int[32*32];
            cpu.getPixels(pixels,0,32,0,0,32,32);
            return DockColors.albumTone(pixels);
        } catch (Throwable ignored) { return DockColors.NEUTRAL; }
        finally {
            if (cpu!=null && cpu!=small && cpu!=art) cpu.recycle();
            if (small!=null && small!=art) small.recycle();
        }
    }

    private void transition(long start) {
        DockColors palette=DockColors.from(album,useArt ? DockColors.albumClock(album,clockColor) : clockColor);
        if (palette.surface==next.surface && palette.badge==next.badge) return;
        old=new DockColors(surface,ink,badge,glyph,arrow,rim);
        next=palette;
        started=start;
        target.invalidate();
    }

    void frame() {
        if (old==next) return;
        float t=PixelMotion.range(SystemClock.elapsedRealtime()-started,0,PixelMotion.ART_MS);
        surface=DockColors.blend(old.surface,next.surface,t);
        ink=DockColors.blend(old.ink,next.ink,t);
        badge=DockColors.blend(old.badge,next.badge,t);
        glyph=DockColors.blend(old.glyph,next.glyph,t);
        arrow=DockColors.blend(old.arrow,next.arrow,t);
        rim=DockColors.blend(old.rim,next.rim,t);
        if (t<1) target.postInvalidateOnAnimation();
        else old=next;
    }

    void close() { clearClock(); generation++; requested=null;clock=null; }
}
