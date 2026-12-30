package com.os4.musiccover.pixel;

import com.os4.musiccover.SystemColors;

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
    private View clock, adjustedFace;
    private int smallFaceId, largeFaceId;
    private boolean idsRead;
    private String lastFace="none";
    private boolean lastTint;
    private int originalLeft, correctedLeft;
    private final int[] position=new int[2];

    private void restoreFace() {
        if (adjustedFace!=null && adjustedFace.getLeft()==correctedLeft)
            adjustedFace.offsetLeftAndRight(originalLeft-correctedLeft);
        adjustedFace=null;
    }

    // Inflate can keep its large-face centering offset in the small clock
    // slot. Only correct true edge clipping; leave SystemUI transitions alone.
    private void alignFace(boolean stage) {
        if (!stage || clock!=adjustedFace) restoreFace();
        if (!stage || clock==null || host.entry.scene!=null || !clock.isShown()
                || !clock.getClass().getName().endsWith(".InflateClockSmallViewGroup")) return;
        if (clock==adjustedFace && clock.getLeft()==correctedLeft) return;
        adjustedFace=null;
        if (clock.getLeft()>=0 || host.motion.exit>0 || host.pull>0) return;
        clock.getLocationInWindow(position);
        if (position[0]>=0 || clock.getWidth()>=host.root.getWidth()) return;
        originalLeft=clock.getLeft();
        correctedLeft=Math.min(Math.round(30*host.backdrop.dp),host.root.getWidth()-clock.getWidth());
        adjustedFace=clock;
        clock.offsetLeftAndRight(correctedLeft-originalLeft);
    }
    private Field lockColor;
    private long nextClockRead;
    private int clockColor=DockColors.DEFAULT_CLOCK, album=DockColors.NEUTRAL;
    private volatile int generation;
    private Bitmap requested;
    private int requestedId;
    private long started;
    private DockColors old=DockColors.from(album,clockColor), next=old;
    DockColors current=old;
    private DockColors system;

    DockColors controls(int part) {
        return system!=null && host.keepColor(part) ? system : current;
    }

    // Custom drawings have no native tint to restore. Use paired Android
    // dynamic roles without changing the palette of other controls.
    void refreshSystem() {
        system=null;
        if (host.keepColor(SystemColors.PILL|SystemColors.NOTIFICATION|SystemColors.SWITCH)) {
            android.content.Context c=target.getContext();
            boolean dark=c.getResources().getConfiguration().isNightModeActive();
            try {
                system=new DockColors(
                        c.getColor(dark ? android.R.color.system_surface_container_high_dark : android.R.color.system_surface_container_high_light),
                        c.getColor(dark ? android.R.color.system_on_surface_dark : android.R.color.system_on_surface_light),
                        c.getColor(dark ? android.R.color.system_primary_dark : android.R.color.system_primary_light),
                        c.getColor(dark ? android.R.color.system_on_primary_dark : android.R.color.system_on_primary_light),
                        c.getColor(dark ? android.R.color.system_on_surface_variant_dark : android.R.color.system_on_surface_variant_light),
                        c.getColor(dark ? android.R.color.system_outline_variant_dark : android.R.color.system_outline_variant_light));
            } catch (android.content.res.Resources.NotFoundException unavailable) {
                system=DockColors.from(DockColors.NEUTRAL,clockColor);
            }
        }
        target.invalidate();
        host.mini.invalidate();
        host.coverSwitch.invalidate();
    }

    DockPalette(PixelHost host,View button) { this.host=host; target=button; }

    private View tinted, fingerprintTint;
    private int fingerprintColor;
    private float fingerprintWeight;
    private int applied,fromClock,toClock;
    private long clockStart;
    private long resumeUntil;

    void resumeClock() {
        nextClockRead=0;
        resumeUntil=SystemClock.elapsedRealtime()+500;
    }

    private void clearClock() {
        if (tinted!=null) tinted.setRenderEffect(null);
        tinted=null;
        applied=fromClock=toClock=0;
    }

    void clearFingerprint() {
        if (fingerprintTint!=null) fingerprintTint.setRenderEffect(null);
        fingerprintTint=null;
        fingerprintColor=0;
    }

    void bindFingerprint(boolean tint) {
        View icon=host.fingerprint;
        if (!host.guard.tintBackground(tint) || icon==null || !icon.isShown()) {
            clearFingerprint();
            return;
        }
        View bg=icon.findViewById(host.id("device_entry_icon_bg"));
        if (bg!=fingerprintTint) clearFingerprint();
        int value=current.badge;
        float weight=host.transition.amount;
        if (bg==null || value==fingerprintColor && weight==fingerprintWeight) return;
        // Discard wallpaper hue while preserving luminance for dark sensors.
        bg.setRenderEffect(RenderEffect.createColorFilterEffect(PixelDock.shortcutFilter(value,weight)));
        fingerprintTint=bg;
        fingerprintColor=value;
        fingerprintWeight=weight;
    }

    // Tint only the clock pixels. Its original text color, doze animation and
    // lockscreenColor stay owned by SystemUI on both music pages.
    void bindClock(boolean stage,boolean tint) {
        boolean resume=stage && tint && SystemClock.elapsedRealtime()<resumeUntil;
        if (stage) updateClock();
        alignFace(stage);
        int goal=tint ? DockColors.albumClock(album,albumFallback()) : clockColor;
        // A returning page already has a sampled album. Do not fade from
        // wallpaper colors again. Leave ongoing changes between songs intact.
        if (resume && tinted==null && old!=next) {
            started=0;
            frame();
        }
        if (!stage || host.pull>=.24f) {
            clearClock();
            return;
        }
        if (clock==null || !clock.isShown()) {
            if (resume) nextClockRead=0;
            if (clock==null || !clock.isAttachedToWindow() || !tint || host.entry.scene!=null) clearClock();
            return;
        }
        resumeUntil=0;
        if (tinted!=null && tinted!=clock) clearClock();
        if (goal==clockColor && tinted==null) return;
        long now=SystemClock.elapsedRealtime();
        if (goal!=toClock) {
            boolean rebind=tinted==null && tint && host.entry.scene==null && (resume || host.motion.open==1);
            fromClock=tinted==null ? clockColor : applied;
            toClock=goal;
            clockStart=rebind ? 0 : now;
        }
        float t=clockStart==0 ? 1 : PixelMotion.artBlend(now-clockStart);
        if (t>=1 && goal==clockColor) { clearClock(); return; }
        int value=DockColors.blend(fromClock,goal,t);
        if (host.transition.amount<1) value=DockColors.blend(clockColor,value,host.transition.amount);
        if (value!=applied) {
            clock.setRenderEffect(clockEffect(clock,value));
            tinted=clock;
            applied=value;
        }
        if (stage && host.motion.open==1) lastTint=tinted!=null;
        if (t<1) host.root.postInvalidateOnAnimation();
    }

    private static RenderEffect clockEffect(View face,int value) {
        // A flat SRC_IN would merge overlapping digits and erase clock hands.
        // Map the original luminance to the album hue for layered faces.
        if (face instanceof ViewGroup) {
            float r=((value>>16)&255)/230f,g=((value>>8)&255)/230f,b=(value&255)/230f;
            float[] matrix={
                    .213f*r,.715f*r,.072f*r,0,0,
                    .213f*g,.715f*g,.072f*g,0,0,
                    .213f*b,.715f*b,.072f*b,0,0,
                    0,0,0,1,0};
            return RenderEffect.createColorFilterEffect(new android.graphics.ColorMatrixColorFilter(matrix));
        }
        return RenderEffect.createColorFilterEffect(new BlendModeColorFilter(value,BlendMode.SRC_IN));
    }

    private boolean clockFace(View view,String name,int id,int width,int height) {
        if (height>host.root.getHeight()*.45f || width>host.root.getWidth() || height<32*host.backdrop.dp) return false;
        if (DockColors.pluginFace(name)) return true;
        if (view instanceof android.widget.RelativeLayout group && group.getChildCount()==4
                && DockColors.dial(id,width,height,view.getTop(),host.root.getHeight())) {
            for (int i=0;i<4;i++) if (!(group.getChildAt(i) instanceof android.widget.ImageView)) return false;
            return true;
        }
        String lower=name.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("clock") && !lower.contains("smartspace")
                && !lower.contains("weather") && !lower.contains("date") && !lower.contains("statusbar")) return true;
        if (id<=0) return false;
        try {
            String key=host.root.getResources().getResourceEntryName(id);
            return key.equals("lockscreen_clock_view") || key.equals("lockscreen_clock")
                    || key.equals("small_clock") || key.equals("clock_view");
        } catch (android.content.res.Resources.NotFoundException ignored) { return false; }
    }

    int shelfAccent() { return current.badge; }

    boolean fingerprintTinted() { return fingerprintTint!=null; }

    boolean clockTinted() { return tinted!=null; }

    String diagnostics() {
        return "clock="+(clock==null?"unavailable":clock.getClass().getSimpleName())
                +" tint="+(tinted!=null)+" accent="+Integer.toHexString(current.badge)+" systemColors="+host.systemColors
                +" lastFace="+lastFace+" lastTint="+lastTint;
    }

    // Scene embeds individual faces in AndroidView holders. ClockViewIds
    // generates these IDs at runtime, so resource lookups cannot find them.
    private View findClockFace(View v,int depth,int limit) {
        if (depth>24 || v.getVisibility()!=View.VISIBLE || v.getAlpha()==0) return null;
        if (!idsRead) {
            idsRead=true;
            try {
                Class<?> ids=host.root.getClass().getClassLoader().loadClass(
                        "com.android.systemui.plugins.keyguard.ui.clocks.ClockViewIds");
                Object instance=null;
                try { instance=ids.getField("INSTANCE").get(null); }
                catch (NoSuchFieldException ignored) {}
                smallFaceId=readClockViewId(ids,instance,"LOCKSCREEN_CLOCK_VIEW_SMALL");
                largeFaceId=readClockViewId(ids,instance,"LOCKSCREEN_CLOCK_VIEW_LARGE");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
        }
        int id=v.getId();
        if ((id>0 && (id==smallFaceId || id==largeFaceId) || DockColors.sceneFace(v.getClass().getName()))
                && v.getWidth()>0 && v.getHeight()>=24*host.backdrop.dp
                && v.getHeight()<host.root.getHeight()*.45f) {
            v.getLocationInWindow(position);
            if (position[1]>=0 && position[1]<limit && v.isShown()) return v;
        }
        if (v instanceof ViewGroup group) for (int i=0;i<group.getChildCount();i++) {
            View found=findClockFace(group.getChildAt(i),depth+1,limit);
            if (found!=null) return found;
        }
        return null;
    }

    private static int readClockViewId(Class<?> ids,Object instance,String name) {
        try {
            return (int)ids.getMethod("get"+name).invoke(instance);
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        java.lang.reflect.Field field=PixelReflect.optionalField(ids,name);
        if (field!=null) {
            try {
                boolean isStatic=java.lang.reflect.Modifier.isStatic(field.getModifiers());
                if (isStatic || instance!=null) return field.getInt(isStatic ? null : instance);
            } catch (IllegalAccessException | RuntimeException ignored) {}
        }
        return 0;
    }

    private View viewClock() {
        View face=siblingClock();
        if (face!=null) return face;
        // LOS 23 may nest the clock or omit DeviceEntryIconView. Never
        // search the notification shade for a replacement lock clock.
        View keyguard=host.keyguardRoot();
        return keyguard==null ? null : findClockFace(keyguard,0,host.root.getHeight()/2);
    }

    private View siblingClock() {
        if (host.fingerprint==null || !(host.fingerprint.getParent() instanceof ViewGroup group)) return null;
        for (int i=0;i<group.getChildCount();i++) {
            View v=group.getChildAt(i);
            if (!v.isShown() || v.getWidth()==0 || v.getHeight()==0) continue;
            String name=v.getClass().getName();
            if (name.endsWith(".FlexClockTextView") || clockFace(v,name,v.getId(),v.getWidth(),v.getHeight())) return v;
        }
        return null;
    }

    private void updateClock() {
        long now=SystemClock.elapsedRealtime();
        if (now<nextClockRead && (clock==null || clock.isAttachedToWindow())) return;
        if (now<resumeUntil && clock!=null && clock.isAttachedToWindow() && !clock.isShown()) return;
        nextClockRead=now+240;
        if (clock==null || !clock.isAttachedToWindow() || !clock.isShown()
                || host.entry.scene!=null && clock.getAlpha()==0) {
            clearClock();
            lockColor=null;
            clock=host.entry.scene!=null ? findClockFace(host.root,0,host.sceneBounds.top) : viewClock();
            lastFace=clock==null ? "unavailable" : clock.getClass().getSimpleName();
            lastTint=false;
            if (clock==null) return;
            try {
                Field f=clock.getClass().getSuperclass().getDeclaredField("lockscreenColor");
                f.setAccessible(true);
                lockColor=f;
            } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
        if (clock==null || !clock.isShown()) return;
        int color=clock instanceof TextView text ? text.getCurrentTextColor() : DockColors.DEFAULT_CLOCK;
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
                transition(SystemClock.elapsedRealtime());
                host.updateLyrics();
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

    private int albumFallback() {
        return DockColors.fallback(requested!=null,clockColor);
    }

    private void transition(long start) {
        DockColors palette=DockColors.controls(album,albumFallback());
        if (palette.surface==next.surface && palette.badge==next.badge) return;
        old=current;
        next=palette;
        started=start;
        target.invalidate();
    }

    void frame() {
        if (old==next) return;
        float t=started==0 ? 1 : PixelMotion.artBlend(SystemClock.elapsedRealtime()-started);
        current=t>=1 ? next : new DockColors(
                DockColors.blend(old.surface,next.surface,t),DockColors.blend(old.ink,next.ink,t),
                DockColors.blend(old.badge,next.badge,t),DockColors.blend(old.glyph,next.glyph,t),
                DockColors.blend(old.arrow,next.arrow,t),DockColors.blend(old.rim,next.rim,t));
        if (host.mini.getVisibility()==View.VISIBLE) host.mini.invalidate();
        if (t<1) { target.postInvalidateOnAnimation(); host.coverSwitch.postInvalidateOnAnimation(); }
        else old=next;
    }

    void close() { restoreFace(); clearClock(); clearFingerprint(); generation++; requested=null;clock=null; }
}
