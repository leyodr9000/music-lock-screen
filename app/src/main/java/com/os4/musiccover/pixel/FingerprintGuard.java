package com.os4.musiccover.pixel;

import android.graphics.*;
import android.graphics.drawable.AnimatedStateListDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** A sibling above the carousel, never a listener on the biometric view or its window. */
final class FingerprintGuard extends View {
    private final PixelHost host;
    private final int bgId,fgId;
    private final SensorZone zone=new SensorZone();
    private final int[] location=new int[2];
    private final Rect sensor=new Rect(), card=new Rect();
    private final Paint glyph=new Paint();
    private ImageView bg,fg;
    private boolean maskedBg,maskedFg;
    private ImageView tintedForeground;
    private boolean tintableIcon, tintedDisc;
    private int tintedColor, tintedWeight;
    private int mode,blocked;
    private String state="unknown";
    private int lastX,lastY,lastAlpha;

    FingerprintGuard(PixelHost owner) {
        super(owner.root.getContext());
        host=owner;
        bgId=host.id("device_entry_icon_bg");
        fgId=host.id("device_entry_icon_fg");
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
        setWillNotDraw(true);
    }

    // NativeComplements changes the ImageView alpha and/or background layout.
    // SystemUI fades the View itself during authentication. Do not treat that as a conflict.
    private String inspect(View entry) {
        if (entry==null || !entry.isAttachedToWindow()) return "unknown";
        View back=entry.findViewById(bgId), front=entry.findViewById(fgId);
        if (!(back instanceof ImageView b) || !(front instanceof ImageView f)) return "unsupported";
        return FingerprintStyle.classify(b.getImageAlpha(),f.getImageAlpha(),
                FingerprintStyle.customScale(host.entry.scene!=null,b.getScaleX(),b.getScaleY(),f.getScaleX(),f.getScaleY()),
                sized(b,entry) || sized(f,entry),
                b.getDrawable()!=null && f.getDrawable()!=null,
                b.getDrawable() instanceof GradientDrawable && f.getDrawable() instanceof AnimatedStateListDrawable);
    }

    private FingerprintStyle.Icon icon=FingerprintStyle.Icon.NONE, lastIcon=FingerprintStyle.Icon.NONE;

    private static boolean sized(View layer,View entry) {
        ViewGroup.LayoutParams p=layer.getLayoutParams();
        if (p==null || entry.getWidth()==0 || entry.getHeight()==0) return false;
        return p.width>0 && Math.abs(p.width-entry.getWidth())>1
                || p.height>0 && Math.abs(p.height-entry.getHeight())>1;
    }

    private String lastLayers="unknown";
    private int lastMode;
    private float lastZ,bx,by,fx,fy;

    // A retained Scene may keep an older, invisible holder with the same ID.
    View visibleEntry(View v,int id) {
        if (v.getVisibility()!=VISIBLE) return null;
        if ((id>0 && v.getId()==id || v.getClass().getName().endsWith(".DeviceEntryIconView"))
                && v.getWidth()>0 && v.getHeight()>0 && v.getGlobalVisibleRect(sensor)) return v;
        if (v instanceof ViewGroup group) for (int i=0;i<group.getChildCount();i++) {
            View result=visibleEntry(group.getChildAt(i),id);
            if (result!=null) return result;
        }
        return null;
    }

    String status() {
        View entry=host.fingerprint;
        if (entry==null || !entry.isAttachedToWindow())
            entry=host.root.findViewById(host.id("device_entry_icon_view"));
        String current=inspect(entry);
        return host.entry.scene!=null && "unknown".equals(current) ? lastLayers : current;
    }
    String diagnostics() { return " fpStyle="+host.fingerprintStyle+" fpLayers="+status()+" fpBlocked="+blocked
            +" lastLayers="+lastLayers+" lastFingerprint="+(lastIcon==FingerprintStyle.Icon.FINGERPRINT)
            +" lastIcon="+lastIcon+" lastMode="+lastMode
            +" lastZ="+lastZ+" scaleBg="+bx+"/"+by+" scaleFg="+fx+"/"+fy; }
    int probeBits() {
        return mode | (maskedBg?4:0) | (maskedFg?8:0) | (zone.radius>0?16:0)
                | (LockProbe.opacity(bg)>0?32:0) | (LockProbe.opacity(fg)>0?64:0)
                | (lastIcon==FingerprintStyle.Icon.FINGERPRINT?128:0) | ((blocked&255)<<8);
    }
    String probe() {
        return "fp="+sensor.toShortString()+" zone="+zone.radius+" state="+state+" style="+host.fingerprintStyle
                +" mode="+mode+" bg/fg="+LockProbe.opacity(bg)+"/"+LockProbe.opacity(fg)
                +" masks="+maskedBg+"/"+maskedFg+" blocked="+blocked;
    }
    boolean stock() { return "stock".equals(state); }
    boolean tintBackground(boolean albumTint) {
        return FingerprintStyle.tintBackground(state,mode,albumTint) && !maskedBg
                && !FingerprintStyle.keepColor(host.systemColors,icon);
    }
    // Only reclaim label space for the style actually applied.
    int labelMode() {
        if (!maskedBg) return 0;
        return mode==2 && maskedFg ? 2 : mode==1 ? 1 : 0;
    }
    boolean cutout() {
        if (mode!=0) return false;
        return bg==null || bg.getImageAlpha()!=0;
    }

    // Keep ImageAlpha, visibility, layout, click actions and the actual sensor untouched.
    private void clearIconTint() {
        if (tintedForeground==null) return;
        tintedForeground.setRenderEffect(null);
        tintedForeground=null;
        glyph.setColorFilter(null);
        if (!willNotDraw()) invalidate();
    }

    // SystemUI tints the foreground independently of the circle. A side-mounted
    // sensor can have a GONE background even in Default. Preserve light and dark
    // masks on a visible disc, and use the exact album accent for a bare icon.
    void tintIcon(boolean tint,int color,float weight) {
        int alpha=Math.round(255*weight);
        if (!tint || !tintableIcon || alpha<=0 || fg==null || !fg.isShown()) {
            clearIconTint();
            return;
        }
        if (fg.getColorFilter()!=null) {
            clearIconTint(); // An external filter superseded ours.
            return;
        }
        boolean disc=mode==0 && bg.isShown() && bg.getTransitionAlpha()>0;
        if (fg==tintedForeground && tintedDisc==disc
                && tintedColor==color && tintedWeight==alpha) return;
        ColorFilter filter=disc ? PixelDock.shortcutFilter(color,weight)
                : new PorterDuffColorFilter((color&0xffffff)|(alpha<<24),PorterDuff.Mode.SRC_ATOP);
        // Mutating AnimatedStateListDrawable's filter can suppress the system
        // tint on later states even after clearColorFilter(). Leave it intact.
        fg.setRenderEffect(RenderEffect.createColorFilterEffect(filter));
        glyph.setColorFilter(filter);
        tintedForeground=fg;
        tintedDisc=disc;
        tintedColor=color;
        tintedWeight=alpha;
        if (!willNotDraw()) invalidate();
    }

    private void restore() {
        clearIconTint();
        tintableIcon=false;
        if (maskedBg && bg.getTransitionAlpha()==0) bg.setTransitionAlpha(1);
        if (maskedFg && fg.getTransitionAlpha()==0) fg.setTransitionAlpha(1);
        maskedBg=maskedFg=false;
        bg=fg=null;
        mode=0;
    }

    // Once the card disappears the native foreground is exposed. Keep the same
    // accent without keeping a second drawing layer or a media hit target.
    void credential() {
        disable();
        prepare(true,true);
        tintIcon(mode==1,host.dock.palette.current.badge,1);
    }

    void prewarm(boolean interactive) {
        disable(); // No player hit area or duplicate foreground until layout is valid.
        prepare(true,interactive);
    }

    void prepare(boolean expanded) {
        // Both paths have passed display, doze, dream and keyguard checks.
        prepare(expanded,true);
        if (expanded) {
            lastLayers=state;
            lastIcon=icon;
            lastMode=mode;
            if (host.fingerprint!=null && bg!=null && fg!=null) {
                lastZ=host.fingerprint.getTranslationZ();
                bx=bg.getScaleX(); by=bg.getScaleY(); fx=fg.getScaleX(); fy=fg.getScaleY();
            }
        }
    }

    private void prepare(boolean expanded,boolean liveAlbum) {
        View entry=host.fingerprint;
        String detected=inspect(entry);
        if (!detected.equals(state)) android.util.Log.i(PixelEntry.TAG,"fingerprint layers="+detected);
        state=detected;
        ImageView back=entry!=null && entry.findViewById(bgId) instanceof ImageView b ? b : null;
        ImageView front=entry!=null && entry.findViewById(fgId) instanceof ImageView f ? f : null;
        icon=front==null || front.getDrawable()==null ? FingerprintStyle.Icon.NONE
                : FingerprintStyle.icon(front.getDrawable().getState(),liveAlbum);
        boolean shown=entry!=null && entry.isShown();
        int next=FingerprintStyle.resolve(state,host.fingerprintStyle,expanded && shown,icon!=FingerprintStyle.Icon.NONE);
        if (back!=bg || front!=fg || next!=mode) restore();
        bg=back;
        fg=front;
        mode=next;
        // Only the layer masks depend on expansion. PixelHost passes the same
        // album tint to the exposed glyph, its disc and the shortcuts.
        boolean keep=FingerprintStyle.keepColor(host.systemColors,icon);
        tintableIcon=shown && !keep && FingerprintStyle.canTintIcon(state,mode,icon);
        if (!tintableIcon) clearIconTint();
        if (mode!=0 && bg.getTransitionAlpha()==1) {
            bg.setTransitionAlpha(0);
            maskedBg=true;
        }
        if (mode==2 && fg.getTransitionAlpha()==1) {
            fg.setTransitionAlpha(0);
            maskedFg=true;
        }
        if (keep || !stock() || mode!=0) host.dock.palette.clearFingerprint();
    }

    void place() {
        View entry=host.fingerprint;
        boolean scene=host.entry.scene!=null;
        ViewGroup container=scene ? host.root : host.parent;
        if (entry==null || !entry.isAttachedToWindow() || container==null
                || entry.getWidth()==0 || entry.getHeight()==0) { disable(); return; }
        entry.getLocationOnScreen(location);
        sensor.set(location[0],location[1],location[0]+entry.getWidth(),location[1]+entry.getHeight());
        if (scene) {
            host.root.getLocationOnScreen(location);
            card.set(host.sceneBounds);
            card.offset(location[0],location[1]+host.entry.scene.applied());
        } else {
            host.nativeCard.getLocationOnScreen(location);
            card.set(location[0],location[1],location[0]+host.nativeCard.getWidth(),location[1]+host.nativeCard.getHeight());
        }
        int radius=Math.max(sensor.width(),sensor.height())/2+Math.round(4*host.backdrop.dp);
        zone.set(sensor.centerX(),sensor.centerY(),radius,card.left,card.top,card.right,card.bottom);
        // The View carousel uses an effectively unbounded AT_MOST height.
        // A MATCH_PARENT plain View takes 0xffffff px and inflates its siblings.
        // Only measure the sensor hit target, then position it independently.
        int size=radius*2;
        if (getParent()!=container) {
            detach();
            container.addView(this,new FrameLayout.LayoutParams(size,size));
        } else if (getLayoutParams().width!=size) {
            ViewGroup.LayoutParams params=getLayoutParams();
            params.width=params.height=size;
            setLayoutParams(params);
        }
        if (getWidth()!=size || getHeight()!=size) layout(0,0,size,size);
        container.getLocationOnScreen(location);
        setX(sensor.centerX()-radius-location[0]);
        setY(sensor.centerY()-radius-location[1]);
        // The notification stack draws over keyguard on View builds. Paint the
        // native foreground in front of the uncut player without creating a second button.
        boolean draw=!host.manualCard() && zone.overlaps() && mode==1 && fg!=null && fg.isShown();
        if (willNotDraw()==draw) {
            setWillNotDraw(!draw);
            invalidate();
        }
        if (draw) {
            int x=radius-sensor.width()/2,y=radius-sensor.height()/2;
            int alpha=Math.round(255*entry.getAlpha()*entry.getTransitionAlpha()*fg.getAlpha());
            if (lastX!=x || lastY!=y || lastAlpha!=alpha || fg.isDirty()) {
                lastX=x; lastY=y; lastAlpha=alpha;
                invalidate();
            }
        }
    }

    @Override protected void onDraw(Canvas c) {
        if (mode!=1 || fg==null || lastAlpha<=0 || !zone.overlaps()) return;
        int save=c.save();
        c.translate(lastX+fg.getLeft(),lastY+fg.getTop());
        // Direct draw() bypasses the ImageView's render node.
        glyph.setAlpha(Math.min(255,lastAlpha));
        c.saveLayer(0,0,fg.getWidth(),fg.getHeight(),glyph);
        fg.draw(c);
        c.restoreToCount(save);
    }

    // In mini mode the card guard is disarmed. Test the live entry on DOWN
    // so a manually overlapping pill cannot take the unlock gesture.
    boolean entryHit(MotionEvent event) {
        View entry=host.fingerprint;
        if (entry==null || !entry.isAttachedToWindow() || !entry.isShown()
                || entry.getWidth()<=0 || entry.getHeight()<=0) return false;
        entry.getLocationOnScreen(location);
        int radius=Math.max(entry.getWidth(),entry.getHeight())/2+Math.round(4*host.backdrop.dp);
        return SensorZone.contains(event.getRawX(),event.getRawY(),location[0]+entry.getWidth()/2,
                location[1]+entry.getHeight()/2,radius);
    }

    boolean hit(MotionEvent event) {
        return host.visible && !host.closed && host.enabled && host.pull==0
                && zone.hit(event.getRawX(),event.getRawY());
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        // Only claim a DOWN that would otherwise start a media gesture. Android
        // keeps the stream here through UP/CANCEL, even if the card moves away.
        if (event.getActionMasked()!=MotionEvent.ACTION_DOWN) return true;
        if (!hit(event)) return false;
        blocked++;
        return true;
    }

    private void disable() {
        zone.radius=0;
        if (!willNotDraw()) { setWillNotDraw(true); invalidate(); }
    }
    void reset() {
        disable();
        restore();
    }
    private void detach() {
        if (getParent() instanceof ViewGroup parent) parent.removeView(this);
    }
    void close() { reset(); detach(); }
}
