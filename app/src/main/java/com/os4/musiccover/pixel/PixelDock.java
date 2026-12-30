package com.os4.musiccover.pixel;

import com.os4.musiccover.SystemColors;

import android.graphics.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import com.os4.musiccover.PlayerPlacement;

/** Keeps the real player and the physical unlock target usable in the same vertical band. */
final class PixelDock {
    private final PixelHost host;
    private final FoldButton button;
    final DockPalette palette;
    private final int[] loc=new int[2];
    private final Rect sensor=new Rect();
    private final IdentityHashMap<View,Integer> folded=new IdentityHashMap<>();
    private final IdentityHashMap<View,Integer> insets=new IdentityHashMap<>();
    private final Path outline=new Path();
    private boolean expanded,wasClipped;
    private View clipped,dimmedIcon;
    private float savedIconAlpha;
    private void sensorVisibility(View icon,float amount) {
        if (dimmedIcon!=null && (dimmedIcon!=icon || amount>=1f)) {
            dimmedIcon.setTransitionAlpha(savedIconAlpha);
            dimmedIcon=null;
        }
        if (icon!=null && amount<1f) {
            if (dimmedIcon==null) {
                dimmedIcon=icon;
                savedIconAlpha=icon.getTransitionAlpha();
            }
            icon.setTransitionAlpha(savedIconAlpha*amount);
        }
    }
    private ViewOutlineProvider saved;
    private int stackId,artistId,cutX,cutY,radius;
    private final ViewOutlineProvider cutout=new ViewOutlineProvider() {
        @Override public void getOutline(View v, Outline out) {
            outline.reset();
            outline.addRect(0,0,v.getWidth(),v.getHeight(),Path.Direction.CW);
            if(radius>0) outline.addCircle(cutX,cutY,radius,Path.Direction.CCW);
            out.setPath(outline);
            out.setAlpha(0);
        }
    };

    private final IdentityHashMap<View,Float> faded=new IdentityHashMap<>();
    private final IdentityHashMap<View,Matrix> lifted=new IdentityHashMap<>();
    private View indication, leftShortcut, rightShortcut;
    private final IdentityHashMap<View,Float> bottomLabels=new IdentityHashMap<>();
    private int indicationId,primaryId,bottomId,indicationHits;
    private long nextLabelScan;
    private int leftId,rightId,artId;
    private final ArrayList<View> maskedArt=new ArrayList<>(), carouselArt=new ArrayList<>();
    private View shelfBackground,shelfIcons;
    private int shelfColor,shelfInk;
    private int cardTint;
    private boolean hasNotifications;
    private long footerRetryAt;
    private boolean footerRetryScheduled;
    // Automatic layout reserves the normal shortcut/notification row. For a
    // manual position only navigation and mandatory gestures limit travel.
    int manualInset() {
        WindowInsets wi=host.root.getRootWindowInsets();
        return wi==null ? -1 : wi.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()
                | WindowInsets.Type.mandatorySystemGestures() | WindowInsets.Type.tappableElement()).bottom;
    }
    // Also check Compose shortcuts, which have no start_button/end_button View.
    int freeFooterInset() {
        SceneColors colors=host.entry.colors;
        WindowInsets wi=host.root.getRootWindowInsets();
        long now=android.os.SystemClock.uptimeMillis();
        boolean shortcutsUnknown=host.entry.scene!=null
                ? colors==null || !colors.buttons.installed || colors.buttons.hits>0
                : leftId==0 || rightId==0;
        if (wi==null || shortcutsUnknown
                || hasNotifications || button.getVisibility()==View.VISIBLE || expanded || reveal>0
                || shortcutCenter(leftShortcut)>=0 || shortcutCenter(rightShortcut)>=0) {
            footerRetryAt=now+350;
            footerRetryScheduled=false;
            return -1;
        }
        // Do not swap sides of the sensor between removal and insertion of a row.
        if (now<footerRetryAt) {
            if (!footerRetryScheduled) host.root.postInvalidateDelayed(footerRetryAt-now);
            footerRetryScheduled=true;
            return -1;
        }
        return wi.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()
                | WindowInsets.Type.mandatorySystemGestures()).bottom;
    }
    private int probeRows=-1,probeTop=-1,probeOpacity=-1;
    int probeBits() {
        return (expanded?1:0) | (hasNotifications?2:0) | (shelfBackground!=null?4:0)
                | (tintedLeft!=null?8:0) | (tintedRight!=null?16:0) | (palette.clockTinted()?32:0)
                | (palette.fingerprintTinted()?64:0) | (maskedArt.isEmpty()?0:128)
                | (folded.isEmpty()?0:256) | (LockProbe.opacity(button)>0?512:0)
                | (Math.min(255,probeRows+1)<<10) | (shelfTarget!=null?1<<18:0)
                | (clipped!=null?1<<19:0) | (liftedStack!=null?1<<20:0);
    }
    String probe() {
        return "rows="+probeRows+" firstY="+probeTop+" opacity="+probeOpacity+" pillAlpha="+LockProbe.opacity(button)
                +" reveal="+Math.round(100*reveal)+" cutout="+(clipped==null?0:radius)
                +" "+alignment()+rowStatus();
    }
    private final HalfScreenRows halfRows=new HalfScreenRows();

    boolean observesRow(MotionEvent event) {
        return !host.tablet.split && host.entry.scene==null && expanded && host.pull==0 && host.mediaContainer!=null
                && host.mediaContainer.getParent() instanceof ViewGroup stack
                && halfRows.observe(event,stack,host.backdrop.dp);
    }
    private final int[] rootPos=new int[2];
    private final DockGeometry.ShortcutRow shortcutRow=new DockGeometry.ShortcutRow();
    private long nextShortcutCheck;

    void resumeShortcuts() {
        nextShortcutCheck=0;
        shortcutRow.resume(android.os.SystemClock.uptimeMillis());
        palette.resumeClock();
    }

    // Hidden during the locked shade does not mean removed. Keep a live
    // instance until SystemUI detaches it or supplies a visible replacement.
    private View refreshShortcut(View current,int id) {
        if (shortcutCenter(current)>=0) return current;
        View found=shortcut(host.root,id);
        if (found!=null) return found;
        return current!=null && current.isAttachedToWindow() ? current : null;
    }

    private int shortcutCenter(View v) {
        if (v==null || !v.isShown() || !v.isAttachedToWindow() || v.getHeight()<=0) return -1;
        v.getLocationInWindow(loc);
        return loc[1]-rootPos[1]+v.getHeight()/2-leftOffset.applied(v)-rightOffset.applied(v);
    }

    // Work in native coordinates. A SystemUI relayout or a replacement
    // shortcut can reset translation while the album remains open.
    private static final class ShortcutOffset {
        View view;
        int dy;
        float base, alpha, appliedAlpha;
        int applied(View v) {
            return view==v && v.getTranslationY()==base+dy ? dy : 0;
        }
        void move(View v,int offset,float opacity) {
            if (offset==0 && opacity==1) v=null;
            if (view!=null && view!=v) {
                if (applied(view)!=0) view.setTranslationY(base);
                if (view.getTransitionAlpha()==appliedAlpha) view.setTransitionAlpha(alpha);
                view=null;
            }
            if (v==null) return;
            if (view!=v || v.getTranslationY()!=base+dy) base=v.getTranslationY();
            if (view!=v || v.getTransitionAlpha()!=appliedAlpha) alpha=v.getTransitionAlpha();
            view=v;
            dy=offset;
            appliedAlpha=alpha*opacity;
            if (view.getTranslationY()!=base+dy) view.setTranslationY(base+dy);
            if (view.getTransitionAlpha()!=appliedAlpha) view.setTransitionAlpha(appliedAlpha);
        }
    }
    private final ShortcutOffset leftOffset=new ShortcutOffset(),rightOffset=new ShortcutOffset();
    private int raisedTop=-1;
    final PlayerPlacement.Arrangement arrangement=new PlayerPlacement.Arrangement();
    private float nativeButtonY;

    void resetControlRow() {
        raisedTop=-1;
        leftOffset.move(null,0,1);
        rightOffset.move(null,0,1);
        if (host.entry.colors!=null) host.entry.colors.moveShortcuts(0,1);
    }

    void positionControlRow(PlayerPlacement p,int gap) {
        int left=shortcutCenter(leftShortcut),right=shortcutCenter(rightShortcut);
        SceneColors colors=host.entry.colors;
        boolean compose=colors!=null && colors.buttons.hits>0;
        int half=Math.round(30*p.density);
        int center=Math.round(DockGeometry.center(p.height,left,right,p.height-59*p.density));
        if (left>=0 || right>=0 || compose) p.shortcutTop=center-half;
        if (hasNotifications) p.notifyTop=Math.round(slot.center-slot.range.card*.5f);
        arrangement.resolve(p,p.top(gap),p.notifyTop,host.manualCard(),host.pillFirst);
        int raised=arrangement.raised;
        // Crossfade between the two anchors while the native card travels.
        // A continuous translation would drag the controls through the player.
        float progress=Math.max(reveal,1-host.motion.open*host.transition.amount);
        float opacity=raised<0 ? 1 : DockGeometry.rowAlpha(progress);
        raisedTop=progress<.4f ? raised : -1;
        int dy=raisedTop<0 ? 0 : raisedTop+half-center;
        leftOffset.move(leftShortcut,dy,opacity);
        rightOffset.move(rightShortcut,dy,opacity);
        if (colors!=null) colors.moveShortcuts(dy,opacity);
        if (button.getVisibility()==View.VISIBLE) {
            boolean movePill=arrangement.pill>=0 && arrangement.pill!=p.notifyTop;
            button.setY(movePill && progress<.4f
                    ? arrangement.pill+half-button.getHeight()*.5f : nativeButtonY);
            float pillOpacity=movePill ? DockGeometry.rowAlpha(progress) : 1;
            if (button.getTransitionAlpha()!=pillOpacity) button.setTransitionAlpha(pillOpacity);
        }
    }

    private View shortcut(View v,int id) {
        if (id==0 || !v.isShown()) return null;
        if (v.getId()==id && v.getHeight()>0) return v;
        if (v instanceof ViewGroup group) for (int i=0;i<group.getChildCount();i++) {
            View found=shortcut(group.getChildAt(i),id);
            if (found!=null) return found;
        }
        return null;
    }

    private final DockGeometry.PillSlot slot=new DockGeometry.PillSlot();
    com.os4.musiccover.PlayerPlacement pillRange() { return slot.range; }

    // Reserve the *unshifted* media row. Reading its animated bottom here
    // would feed the previous pill position back into its own drag range.
    private int minimumPillTop(int height,float dp) {
        if (host.tablet.split) return host.tablet.cardTop;
        int base,card,upper;
        if (host.entry.scene!=null) {
            base=host.sceneBounds.top;
            card=host.sceneBounds.height();
            upper=Math.max(base,Math.round(.22f*height));
        } else {
            View view=host.nativeCard;
            if (view==null || !view.isAttachedToWindow()) return 0;
            view.getLocationInWindow(loc);
            base=loc[1]-rootPos[1];
            if (host.movedCard!=null && host.movedCard==host.mediaContainer
                    && host.movedCard.getTop()==host.appliedY)
                base-=host.appliedY-host.originalY;
            card=view.getHeight();
            upper=host.viewArtTop(height,dp);
        }
        return Math.max(base,upper+Math.round(76*dp))+card+(int)Math.ceil(10*dp);
    }
    private void measureSlot(int height) {
        float dp=host.backdrop.dp;
        long now=android.os.SystemClock.uptimeMillis();
        host.root.getLocationInWindow(rootPos);
        if (now>=nextShortcutCheck && (shortcutCenter(leftShortcut)<0 || shortcutCenter(rightShortcut)<0)) {
            nextShortcutCheck=now+500;
            leftShortcut=refreshShortcut(leftShortcut,leftId);
            rightShortcut=refreshShortcut(rightShortcut,rightId);
        }
        int width=host.root.getWidth();
        float preferred=shortcutRow.resolve(width,height,shortcutCenter(leftShortcut),
                shortcutCenter(rightShortcut),height-59*dp,now);
        WindowInsets wi=host.root.getRootWindowInsets();
        // Manual placement may draw behind the gesture handle, but never
        // behind navigation buttons. Keep the system's touch band intact.
        int manualInset=wi==null ? 0 : wi.getInsetsIgnoringVisibility(WindowInsets.Type.tappableElement()
                | WindowInsets.Type.displayCutout()).bottom;
        int navigation=wi==null ? 0 : Math.max(manualInset,
                wi.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom);
        int gestures=wi==null ? 0 : wi.getInsetsIgnoringVisibility(WindowInsets.Type.mandatorySystemGestures()).bottom;
        int inset=slot.bottomInset(height,dp,navigation,gestures);
        int minTop=minimumPillTop(height,dp);
        // Auto avoids the entry holder even when it shows a padlock.
        View fp=host.fingerprint;
        if (fp!=null && fp.isAttachedToWindow() && fp.isShown() && fp.getHeight()>0 && fp.getWidth()>0) {
            fp.getLocationInWindow(loc);
            int x=loc[0]-rootPos[0]+width/2-host.tablet.center(width), y=loc[1]-rootPos[1];
            slot.measure(width,height,dp,preferred,inset,x,y,x+fp.getWidth(),y+fp.getHeight(),minTop,host.pillGap,manualInset);
        } else slot.measure(width,height,dp,preferred,inset,0,0,0,0,minTop,host.pillGap,manualInset);
    }

    boolean acceptsPillDown(MotionEvent event,float rootY) {
        return slot.acceptsDown(rootY) && (host.pillGap<0 || !host.guard.entryHit(event));
    }

    float miniY(int height) {
        // Also called while the notification stack is being rebound.
        measureSlot(host.root.getHeight());
        return slot.y(height,0);
    }
    // Read after measureSlot has refreshed both shortcut references. Exclude
    // the root itself: it already composites the pill and these siblings.
    float shortcutAlpha() {
        return Math.max(layerAlpha(leftShortcut),layerAlpha(rightShortcut));
    }
    float layerAlpha(View view) {
        if (view==null || !view.isAttachedToWindow() || view.getHeight()<=0) return -1;
        float alpha=1;
        while (view!=host.root) {
            if (view.getVisibility()!=View.VISIBLE) return 0;
            alpha*=view.getAlpha()*view.getTransitionAlpha();
            if (!(view.getParent() instanceof View parent)) return -1;
            view=parent;
        }
        return Math.min(1,Math.max(0,alpha));
    }

    private View tintedLeft,tintedRight;
    private int shortcutColor;
    private float shortcutWeight;
    private RenderEffect shortcutEffect;

    static ColorMatrixColorFilter shortcutFilter(int color,float weight) {
        float r=Color.red(color)*weight/230f,g=Color.green(color)*weight/230f,b=Color.blue(color)*weight/230f;
        float original=1-weight;
        return new ColorMatrixColorFilter(new float[]{
                original+.213f*r,.715f*r,.072f*r,0,0,
                .213f*g,original+.715f*g,.072f*g,0,0,
                .213f*b,.715f*b,original+.072f*b,0,0,
                0,0,0,1,0});
    }

    void sceneColors(boolean tint,boolean cover) {
        SceneColors colors=host.entry.colors;
        if (colors==null) return;
        int alpha=cover && !host.keepColor(SystemColors.PLAYER) ? ShadeMotion.artMaskAlpha(host.dockProgress()*host.transition.amount,host.backdrop.lyricAmount(),host.pull,reveal) : 0;
        colors.update(palette.current.surface,alpha,palette.current.badge,
                tint ? Math.round(255*PixelMotion.range(host.motion.open,.06f,.90f)*host.transition.amount) : 0,
                host.systemColors,host.root.getWidth()/2f);
    }

    private View shortcutForTint(boolean show,View view) {
        if (!show || view==null || !view.isAttachedToWindow()) return null;
        int sides=host.systemColors&SystemColors.SHORTCUTS;
        if (sides==0) return view;
        if (sides==SystemColors.SHORTCUTS || view.getWidth()<=0) return null;
        view.getLocationInWindow(loc);
        return SystemColors.keepShortcut(sides,loc[0]+view.getWidth()/2f,host.root.getWidth()/2f) ? null : view;
    }

    // Use the shortcut's own light/dark mask, including its pressed and active
    // states. Never replace the icons, background drawables or click handlers.
    void tintShortcuts(boolean show) {
        // A measured shortcut can become visible between two module frames.
        // Keep the effect on the attached instance even when temporarily hidden.
        View left=shortcutForTint(show,leftShortcut);
        View right=shortcutForTint(show,rightShortcut);
        if (left==null && right==null) show=false;
        float weight=show ? PixelMotion.range(host.motion.open,.06f,.90f)*host.transition.amount : 0;
        int color=show ? palette.current.badge : 0;
        if (tintedLeft==left && tintedRight==right && shortcutColor==color && weight==shortcutWeight) return;
        if (tintedLeft!=null && tintedLeft!=left) tintedLeft.setRenderEffect(null);
        if (tintedRight!=null && tintedRight!=right) tintedRight.setRenderEffect(null);
        tintedLeft=left;
        tintedRight=right;
        if (shortcutColor!=color || weight!=shortcutWeight) {
            shortcutWeight=weight;
            shortcutColor=color;
            shortcutEffect=null;
            if (show) {
                shortcutEffect=RenderEffect.createColorFilterEffect(shortcutFilter(color,weight));
            }
        }
        if (left!=null) left.setRenderEffect(shortcutEffect);
        if (right!=null) right.setRenderEffect(shortcutEffect);
    }

    private int baseLeft;
    private boolean indicationHidden;
    private float indicationAlpha;
    private boolean fadingIndication;
    private float reveal,spatial;
    // Only an explicit tap on the mini notification page can hide stock rows.
    // Its state must never unpark the media carousel or expand the album page.
    private boolean miniHidden;
    private float miniRows=1;
    private final SpringDriver miniMotion;
    private View shelfTarget;
    private final Runnable openShelf=this::openNativeShelf;
    private boolean opening;

    // Both the main pill and the mini player's notification page use this choice.
    private void openNativeShelf() {
        opening=false;
        View target=shelfTarget;
        if (!host.visible || host.closed || !hasNotifications || host.pull>0 || expanded) return;
        try {
            if (!host.entry.locked() || host.bouncerShowing()) return;
            if (!host.fullShade) { toggleRows(); return; }
            boolean clickable=target!=null && target.isShown() && target.isClickable();
            if ((clickable && target.performClick()) || host.entry.openLockedShade()) {
                unfold();
                resetFade();
            } else toggleRows();
        } catch (Throwable t) { host.fail(t); }
    }

    void foldForMini() {
        if (opening) host.main.removeCallbacks(openShelf);
        opening=false;
        if (expanded) toggleRows();
    }

    private void toggleRows() {
        if (host.compact()) {
            miniHidden=!miniHidden;
            miniMotion.to(miniRows,miniHidden?0:1,MotionSpring.SHELF);
            return;
        }
        expanded=!expanded;
        MotionSpring.Spec spring=expanded ? MotionSpring.CARD : MotionSpring.SHELF;
        if (host.entry.scene==null)
            springRows.move(spatial,expanded?1:0,MotionSpring.ROWS,false,0,0);
        motion.to(reveal,expanded?1:0,spring);
    }
    private final SpringDriver motion,springRows;

    PixelDock(PixelHost h) {
        host=h;
        button=new FoldButton();
        palette=new DockPalette(host,button);
        button.setVisibility(View.INVISIBLE);
        springRows=new SpringDriver(value -> {
            spatial=value;
            host.root.invalidate();
        });
        miniMotion=new SpringDriver(value -> {
            miniRows=value;
            host.mini.invalidate();
            host.root.invalidate();
        });
        motion=new SpringDriver(value -> {
            reveal=value;
            button.invalidate();
            if (host.compact()) host.mini.invalidate();
            host.root.invalidate();
        });
        button.setOnClickListener(v -> {
            if (!host.visible || host.closed || host.changingPlayer() || opening || host.pull>0) return;
            if (!expanded && host.fullShade) {
                opening=true;
                host.main.postDelayed(openShelf,android.animation.ValueAnimator.areAnimatorsEnabled()?100:0);
            } else toggleRows();
            button.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            button.clickMotion();
            host.root.invalidate();
        });
    }
    void start() {
        artId=host.id("album_art");
        indicationId=host.id("keyguard_indication_area");
        primaryId=host.id("keyguard_indication_text");
        bottomId=host.id("keyguard_indication_text_bottom");
        leftId=host.id("start_button"); rightId=host.id("end_button");
        stackId=host.id("notification_stack_scroller");
        artistId=host.id("header_artist");
        float dp=host.backdrop.dp;
        host.root.addView(button,new FrameLayout.LayoutParams(Math.round(200*dp),Math.round(60*dp),
                Gravity.TOP|Gravity.LEFT));
    }

    // Scene wraps the indication and the sensor in separate AndroidView holders.
    // Match only the keyguard area (or its own text children on split layouts).
    // Do not read the owner's message or move the surrounding Compose layout.
    private void collectLabels(View view) {
        int id=view.getId();
        if (view.getClass().getName().endsWith(".KeyguardIndicationArea")
                || id>0 && (id==indicationId || view instanceof TextView && (id==primaryId || id==bottomId))) {
            if (!bottomLabels.containsKey(view)) {
                bottomLabels.put(view,view.getTransitionAlpha());
                indicationHits++;
            }
            return;
        }
        if (view instanceof ViewGroup group) {
            for (int i=0;i<group.getChildCount();i++) collectLabels(group.getChildAt(i));
        }
    }

    void bottomText(boolean hide) {
        // The classic layout already handles its direct sibling, including its
        // offset animation. Only search other holders when it has no such view.
        if (host.entry.scene==null && indication!=null && indication.getHeight()>0) hide=false;
        if (!hide) {
            if (bottomLabels.isEmpty()) { nextLabelScan=0; return; }
            for (Map.Entry<View,Float> label:bottomLabels.entrySet())
                if (label.getKey().getTransitionAlpha()==0f) label.getKey().setTransitionAlpha(label.getValue());
            bottomLabels.clear();
            nextLabelScan=0;
            return;
        }
        long now=android.os.SystemClock.uptimeMillis();
        for (Iterator<Map.Entry<View,Float>> it=bottomLabels.entrySet().iterator();it.hasNext();) {
            Map.Entry<View,Float> item=it.next();
            View view=item.getKey();
            if (!view.isAttachedToWindow()) {
                if (view.getTransitionAlpha()==0f) view.setTransitionAlpha(item.getValue());
                it.remove();
                nextLabelScan=0;
            }
        }
        if (now>=nextLabelScan) {
            collectLabels(host.root);
            nextLabelScan=now+(bottomLabels.isEmpty()?100:700);
        }
        for (Map.Entry<View,Float> item:bottomLabels.entrySet()) {
            View view=item.getKey();
            if (view.getTransitionAlpha()!=0f) {
                item.setValue(view.getTransitionAlpha());
                view.setTransitionAlpha(0f);
            }
        }
    }

    // Use the visible keyguard indication, not the other, zero-size legacy view with the same id.
    private void maskIndication() {
        if (host.entry.scene!=null) return;
        if (indication==null || !indication.isAttachedToWindow()) {
            unmask();
            View icon=host.fingerprint;
            if (icon!=null && icon.getParent() instanceof ViewGroup) {
                ViewGroup group=(ViewGroup)icon.getParent();
                for(int i=0;i<group.getChildCount();i++){
                    View v=group.getChildAt(i);
                    if(v.getClass().getName().endsWith(".KeyguardIndicationArea") && v.getHeight()>0) {
                        if (!bottomLabels.isEmpty()) bottomText(false);
                        indication=v;
                        break;
                    }
                }
            }
        }
        if (indication!=null && indication.getHeight()>0) {
            if (host.dockProgress()*host.transition.amount<.24f) {
                if (indicationHidden && indication.getLeft()>=host.root.getWidth())
                    indication.offsetLeftAndRight(baseLeft-indication.getLeft());
                indicationHidden=false;
                if (!fadingIndication) indicationAlpha=indication.getTransitionAlpha();
                fadingIndication=true;
                indication.setTransitionAlpha(indicationAlpha*(1-PixelMotion.range(host.motion.open*host.transition.amount,0,.22f)));
            } else if(indication.getLeft()<host.root.getWidth()){
                baseLeft=indication.getLeft();
                indication.offsetLeftAndRight(host.root.getWidth()*2);
                indicationHidden=true;
                if (fadingIndication) indication.setTransitionAlpha(indicationAlpha);
                fadingIndication=false;
            }
        }
    }

    private void placeButton(int height) {
        maskIndication();
        measureSlot(height);
        button.setX((host.root.getWidth()-button.getWidth())*.5f);
        float lift=(host.compact()?0:1-PixelMotion.range(host.motion.open,.54f,1))*button.getHeight()*.2f
                +PixelMotion.range(host.pull,0,.15f)*button.getHeight()*.24f;
        nativeButtonY=slot.y(button.getHeight(),lift);
        if (host.compact()) button.setY(nativeButtonY);
    }
    private boolean lastCutout,lastFingerprintTint;
    void rememberSensor() {
        lastCutout=clipped!=null && radius>0;
        lastFingerprintTint=palette.fingerprintTinted();
    }

    String alignment() {
        return "shortcuts="+shortcutCenter(leftShortcut)+","+shortcutCenter(rightShortcut)
                +" shortcutTint="+(tintedLeft!=null)+","+(tintedRight!=null)
                +" stackLift="+(liftedStack==null?0:stackBase-stackTop)
                +" bottomLabels="+bottomLabels.size()+" labelHits="+indicationHits
                +" maskedCards="+maskedArt.size()+" shelfTint="+(shelfBackground!=null)
                +" lastCutout="+lastCutout+" lastFpTint="+lastFingerprintTint
                +" pillCenter="+Math.round(button.getY()+button.getHeight()*.5f)
                +" pillAutoTop="+slot.range.automatic+" pillTouchBottom="+slot.touchBottom
                +" pillMinDp="+(slot.range.density>0?slot.range.margin(slot.range.last):-1)
                +" pillAboveEntry="+slot.above+" pillLimit="+slot.cardLimit+" raisedRow="+raisedTop+halfRows.diagnostics();
    }
    private void unmask() {
        if (indicationHidden && indication!=null && indication.getLeft()>=host.root.getWidth())
            indication.offsetLeftAndRight(baseLeft-indication.getLeft());
        if (indication!=null && fadingIndication) indication.setTransitionAlpha(indicationAlpha);
        fadingIndication=false;
        indicationHidden=false;
        indication=null;
    }

    // Leave the stack's own translations and scroll position entirely to
    // SystemUI. Release our temporary matrix even if a row is detached mid-tap.
    private void lift(View view,boolean notification,float dp,float flex) {
        Matrix matrix=lifted.get(view);
        Matrix current=view.getAnimationMatrix();
        if (current!=null && !current.isIdentity() && !current.equals(matrix)) return;
        if (matrix==null) {
            matrix=new Matrix();
            lifted.put(view,matrix);
        }
        float sx=1+.06f*flex;
        float sy=1+(notification?.085f:.105f)*flex;
        matrix.setScale(sx,sy,view.getWidth()*.5f,view.getHeight()*.5f);
        matrix.postTranslate(0,-36*dp*flex);
        view.setAnimationMatrix(matrix);
    }
    private void clearLift() {
        if (lifted.isEmpty()) return;
        for (Map.Entry<View,Matrix> item:lifted.entrySet()) {
            View view=item.getKey();
            if (item.getValue().equals(view.getAnimationMatrix())) view.setAnimationMatrix(null);
        }
        lifted.clear();
    }

    // Move the stack itself so SystemUI receives touch events in the same local
    // coordinates it uses for its rows. Leave child translations, swipe animations,
    // grouping and shelf clipping under SystemUI control.
    private View liftedStack;
    private int stackBase,stackTop;
    private void positionStack(View stack,int distance) {
        if (liftedStack!=null && (stack!=liftedStack || distance==0)) {
            if (liftedStack.getTop()==stackTop)
                liftedStack.offsetTopAndBottom(stackBase-stackTop);
            liftedStack=null;
        }
        if (stack==null || distance==0) return;
        if (liftedStack==null || stack.getTop()!=stackTop) stackBase=stack.getTop();
        liftedStack=stack;
        stackTop=stackBase-distance;
        if (stackTop!=stack.getTop()) stack.offsetTopAndBottom(stackTop-stack.getTop());
    }

    private boolean independentRows;
    int layoutLimit(int height,float dp) {
        if (host.tablet.split) {
            if (!independentRows) {
                restore();
                independentRows=true;
            }
            // The notification stack belongs to the other column, including
            // the shelf and hidden overflow rows. It needs no lift or folding.
            return height;
        }
        independentRows=false;
        boolean mini=host.compact();
        if (!mini && host.motion.open>=.34f) resetMiniRows();
        boolean half=!mini && host.entry.scene==null && expanded && host.pull==0;
        if (!half) halfRows.reset();
        // Apply exactly one presentation matrix. A player re-grab freezes
        // its current flex, while the native carousel still owns the x axis.
        float flex=0;
        if (host.entry.scene==null && host.pull==0 && !halfRows.dragging() && !mini) {
            if (!host.motion.sliding && reveal>.44f && (reveal<1 || springRows.running()))
                flex=ShadeMotion.rowFlex(spatial,reveal)*PixelMotion.range(reveal,.44f,.82f);
            else if (reveal==0 && !expanded) flex=host.transition.rowFlex();
        }
        boolean lifting=flex!=0;
        if (!lifting) clearLift();
        if (holdingFolded) {
            holdingFolded=false;
            resetFade();
            unfold();
        }
        probeRows=probeTop=probeOpacity=-1;
        Object container=host.entry.scene!=null ? findNotificationStack() : host.mediaContainer.getParent();
        if (!(container instanceof ViewGroup stack) || host.entry.scene!=null && !stack.isShown()) {
            halfRows.reset();
            positionStack(null,0);
            if (host.entry.scene!=null) restore();
            return 0;
        }
        if (half) halfRows.release(stack);
        int limit=height-Math.round((host.entry.scene==null ? 117 : 104)*dp);
        int count=0;
        boolean shelf=false;
        View shelfView=null;
        float firstTop=Float.POSITIVE_INFINITY;
        // Move the player clear before revealing native notifications. Reverse on collapse.
        if (lifting) lift(host.mediaContainer,false,dp,flex);
        float opacity=host.entry.scene==null ? ShadeMotion.rowsAlpha(reveal)
                : Math.max(0f,Math.min(1f,(reveal-.72f)/.28f));
        opacity=ShadeMotion.lockRowsAlpha(host.compactEnabled,host.motion.open,opacity,miniRows);
        opacity=Math.max(opacity,1-PixelMotion.range(host.dockProgress(),0,.18f));
        opacity=Math.max(opacity,PixelMotion.range(host.pull,.33f,ShadeMotion.HANDOFF));
        opacity=Math.max(opacity,host.transition.rows());
        if (opacity>0 && !folded.isEmpty()) unfold();
        boolean shield=opacity==0;
        // Removed rows can be recycled or reparented into a group. Never carry
        // the lock-screen mask or the previous row offset into that new parent.
        if (shield) releaseMovedRows(stack);
        for (int i=0;i<stack.getChildCount();i++) {
            View v=stack.getChildAt(i);
            String name=v.getClass().getName();
            boolean isShelf=name.endsWith("NotificationShelf");
            if (!isShelf && !name.endsWith("NotificationRow")) continue;
            // The stack's own pre-draw listener can promote an invisible row
            // after this pass. Guard its first frame, even before it counts as
            // visible. Keep the offset too, so hidden rows cannot receive taps.
            if (half && !isShelf) halfRows.round(v);
            if (shield) maskWhileHidden(v);
            boolean visible=v.getVisibility()==View.VISIBLE && v.getAlpha()>=.02f;
            if (opacity>0 && opacity<1 && (visible || faded.containsKey(v))) {
                Float original=faded.get(v);
                if (original==null) { original=v.getTransitionAlpha(); faded.put(v,original); }
                v.setTransitionAlpha(original*opacity);
            }
            if (!visible) continue;
            firstTop=Math.min(firstTop,v.getY());
            if (lifting) lift(v,true,dp,flex);
            if (isShelf) { shelf=true; shelfView=v; } else count++;
            if (opacity>0) continue;
            int x=v.getLeft();
            if (x<stack.getWidth()) {
                folded.put(v,x);
                v.offsetLeftAndRight(stack.getWidth()*2);
            }
        }
        int distance=0;
        if (host.entry.scene==null && host.compactEnabled && stackId!=0 && stack.getId()==stackId && host.motion.open<.28f) {
            View media=host.mediaContainer;
            int base=host.movedCard==media && media.getTop()==host.appliedY ? host.originalY : media.getTop();
            distance=ShadeMotion.compactLift(base+media.getTranslationY(),media.getHeight(),
                    firstTop,dp,host.motion.open,host.pull);
        }
        if (host.entry.scene!=null && host.compactEnabled && host.motion.open<.28f
                && Float.isFinite(firstTop) && isNotificationStack(stack)) {
            stack.getLocationInWindow(loc);
            int prior=stack==liftedStack && stack.getTop()==stackTop ? stackBase-stackTop : 0;
            distance=SceneLayout.lift(host.sceneBounds.top,host.sceneBounds.height(),
                    loc[1]+prior+Math.round(firstTop),dp,host.motion.open,host.pull);
        }
        probeRows=count;
        probeTop=Float.isFinite(firstTop)?Math.round(firstTop):-1;
        probeOpacity=Math.round(opacity*100);
        positionStack(stack,Math.round(distance*host.transition.travel()));
        if (!shield && (opacity>=1 || opacity<=0) && !faded.isEmpty()) resetFade();
        if (half) halfRows.updateCorners(android.os.SystemClock.uptimeMillis(),opacity>=1);
        shelfTarget=shelfView;
        boolean has=count>0 || shelf;
        if (half && halfRows.waitForRow(has,android.os.SystemClock.uptimeMillis())) {
            host.root.postInvalidateOnAnimation();
            placeButton(height);
            return Math.min(limit,slot.cardLimit);
        }
        hasNotifications=has;
        if (!has) {
            resetMiniRows();
            if (expanded || reveal>0 || button.getVisibility()==View.VISIBLE || !folded.isEmpty()) {
                restore();
                if (shield) maskStack(stack);
            }
            placeButton(height);
            return limit;
        }
        placeButton(height);
        float t=PixelMotion.range(host.motion.open,host.entry.scene!=null?.61f:.54f,1)*(1-PixelMotion.range(host.pull,0,.15f))*(1-host.motion.exit);
        t*=host.transition.pill();
        button.setClickable(!host.changingPlayer());
        button.setAlpha(t*host.albumSwipe.alpha);
        button.setScaleX(.84f+.16f*t);
        button.setScaleY(.84f+.16f*t);
        button.setVisibility(t>.01f?View.VISIBLE:View.INVISIBLE);
        button.state(expanded,shelf?0:count);
        return Math.min(limit,slot.cardLimit);
    }
    void languageChanged() { button.updateLabel(); }
    String rowStatus() {
        int y=-1;
        if (shelfTarget!=null) {
            shelfTarget.getLocationInWindow(loc);
            y=loc[1];
        }
        return " rowsVisible="+(host.compact()?miniRowsOpen():expanded)+" hasRows="+hasNotifications
                +" shelfY="+y+" stackLift="+(liftedStack==null?0:stackBase-stackTop)
                +" folded="+folded.size()+" masked="+faded.size()+" shelfTint="+(shelfBackground!=null);
    }
    boolean hasRows() { return hasNotifications; }
    void toggleNotifications() {
        if (hasNotifications && host.visible && !host.closed) button.performClick();
    }

    boolean rowsOpen() { return expanded; }
    boolean miniRowsOpen() { return !host.fullShade && !miniHidden; }
    float miniRowsProgress() { return host.fullShade ? 0 : miniRows; }
    private void resetMiniRows() {
        if (!miniHidden && miniRows==1 && !miniMotion.running()) return;
        miniMotion.cancel();
        miniHidden=false;
        miniRows=1;
        host.mini.invalidate();
    }
    boolean movingRows() { return motion.running() || springRows.running() || miniMotion.running(); }
    String pillBounds() {
        if (!button.isShown()) return "hidden";
        Rect area=new Rect();
        return button.getGlobalVisibleRect(area) ? area.toShortString() : "clipped";
    }

    float sceneContent() {
        return 1-PixelMotion.range(reveal,0,host.entry.scene==null ? .53f : .38f);
    }

    int shift(int distance) {
        float travel=host.entry.scene==null ? ShadeMotion.cardTravel(reveal) : 1-Math.min(1f,reveal/.77f);
        return Math.round(distance*travel);
    }
    private void releaseMovedRows(ViewGroup stack) {
        for (Iterator<Map.Entry<View,Float>> it=faded.entrySet().iterator();it.hasNext();) {
            Map.Entry<View,Float> e=it.next();
            View v=e.getKey();
            if (v.getParent()==stack) continue;
            v.setTransitionAlpha(e.getValue());
            Integer left=folded.remove(v);
            if (left!=null && v.getLeft()==left+stack.getWidth()*2)
                v.offsetLeftAndRight(left-v.getLeft());
            it.remove();
        }
    }

    // The carousel may be reparented into a new lock stack one frame before
    // findCard can resolve its title. Never mask the QS player or the shade list.
    private final IdentityHashMap<View,Float> returningRows=new IdentityHashMap<>();
    private View compactContainer;
    private float compactAlpha;

    void compactContainer(boolean hold) {
        View row=hold ? host.mediaContainer : null;
        if (row!=null && (!(row.getParent() instanceof ViewGroup stack)
                || stack.getId()!=stackId || stackId==0 || !row.isAttachedToWindow())) row=null;
        if (compactContainer!=row) {
            if (compactContainer!=null && compactContainer.getTransitionAlpha()==0)
                compactContainer.setTransitionAlpha(compactAlpha);
            compactContainer=row;
            if (row!=null) compactAlpha=row.getTransitionAlpha();
        }
        if (row!=null && row.getTransitionAlpha()!=0) row.setTransitionAlpha(0);
    }

    // SystemUI can relayout the stack during a cancelled swipe. Keep its last
    // offset without changing notification visibility or the system's scrim.
    private void retainStackOffset() {
        if (liftedStack==null) return;
        if (liftedStack.isAttachedToWindow() && liftedStack.getRootView()==host.root.getRootView())
            positionStack(liftedStack,stackBase-stackTop);
        else positionStack(null,0);
    }

    void holdCompactLayout() {
        if (host.tablet.split) return;
        retainStackOffset();
        maskIndication();
        hideReturningRows(true);
    }

    private boolean isNotificationStack(View view) {
        return stackId>0 && view.getId()==stackId
                || view.getClass().getName().endsWith(".NotificationStackScrollLayout");
    }

    private ViewGroup resolvedStack;
    private long retryStackAt;
    private ViewGroup findNotificationStack() {
        if (resolvedStack!=null && resolvedStack.isAttachedToWindow() && resolvedStack.isShown()
                && resolvedStack.getRootView()==host.root.getRootView()) return resolvedStack;
        resolvedStack=null;
        long now=android.os.SystemClock.uptimeMillis();
        if (now<retryStackAt) return null;
        if (stackId>0 && host.root.findViewById(stackId) instanceof ViewGroup direct && direct.isShown()) {
            return resolvedStack=direct;
        }
        resolvedStack=findStack(host.root);
        retryStackAt=resolvedStack==null ? now+250 : 0;
        return resolvedStack;
    }

    private ViewGroup findStack(View view) {
        if (view==null || !view.isShown()) return null;
        if (view instanceof ViewGroup group) {
            if (isNotificationStack(group)) return group;
            for (int i=0;i<group.getChildCount();i++) {
                ViewGroup found=findStack(group.getChildAt(i));
                if (found!=null) return found;
            }
        }
        return null;
    }

    void hideReturningRows(boolean mediaOnly) {
        if (host.tablet.split) return;
        ViewGroup stack=host.entry.scene!=null ? findNotificationStack()
                : (stackId>0 && host.root.findViewById(stackId) instanceof ViewGroup s ? s : null);
        if (stack==null) return;
        for (int i=0;i<stack.getChildCount();i++) {
            View child=stack.getChildAt(i);
            String name=child.getClass().getName();
            if (!ShadeMotion.maskReturningChild(name,mediaOnly)) continue;
            float alpha=child.getTransitionAlpha();
            if (alpha==0) continue;
            returningRows.put(child,alpha);
            child.setTransitionAlpha(0);
        }
    }

    void releaseReturningRows() {
        if (returningRows.isEmpty()) return;
        for (Map.Entry<View,Float> row:returningRows.entrySet()) {
            if (row.getKey().getTransitionAlpha()==0) row.getKey().setTransitionAlpha(row.getValue());
        }
        returningRows.clear();
    }

    private void maskStack(ViewGroup stack) {
        for (int i=0;i<stack.getChildCount();i++) {
            View child=stack.getChildAt(i);
            String name=child.getClass().getName();
            if (name.endsWith("NotificationRow") || name.endsWith("NotificationShelf"))
                maskWhileHidden(child);
        }
    }

    private void maskWhileHidden(View v) {
        if (!faded.containsKey(v)) faded.put(v,v.getTransitionAlpha());
        if (v.getTransitionAlpha()!=0) v.setTransitionAlpha(0);
    }

    private void resetFade() {
        for (Map.Entry<View,Float> e:faded.entrySet()) e.getKey().setTransitionAlpha(e.getValue());
        faded.clear();
    }

    private void unfold() {
        for (Map.Entry<View,Integer> entry:folded.entrySet()) {
            View v=entry.getKey();
            if (v.getLeft()>=host.root.getWidth()) v.offsetLeftAndRight(entry.getValue()-v.getLeft());
        }
        folded.clear();
    }

    void protectSensor(boolean docked) {
        View fp=host.fingerprint;
        View card=host.mediaContainer;
        // The native seek bar crosses the fixed sensor midway through a vertical move.
        // Keep the scan target intact and reveal its cutout only as the card settles.
        // The mini page only moves the player near the clock. No part of that
        // transition crosses the sensor, so keep the system lock icon steady.
        float travel=host.compact() ? 0 : host.dockProgress()*ShadeMotion.cardTravel(reveal)*host.transition.travel();
        float sensorFade=1-(1-host.motion.sensor)*host.transition.amount;
        float vis=(1-PixelMotion.range(host.pull,0,.14f))*sensorFade*(1-PixelMotion.range(travel,.025f,.32f)
                +PixelMotion.range(travel,.926f,1f));
        sensorVisibility(host.guard.stock() ? fp : null,vis);
        // A manually placed card can cover the entry icon without a hole or
        // truncated labels. FingerprintGuard still protects the touch target.
        if (!docked || host.manualCard() || fp==null || !fp.isShown() || !fp.getGlobalVisibleRect(sensor)) {
            clearSensor(); return;
        }
        card.getLocationInWindow(loc);
        int x=sensor.centerX()-loc[0], y=sensor.centerY()-loc[1];
        int r=Math.max(sensor.width(),sensor.height())/2+Math.round(host.backdrop.dp*4);
        if (x+r<0 || x-r>card.getWidth() || y+r<0 || y-r>card.getHeight()) {
            clearSensor();return;
        }
        r=host.guard.cutout() ? Math.max(0,Math.round(r*vis)) : 0;
        if (clipped!=card) {
            clearSensor();
            clipped=card;
            saved=card.getOutlineProvider();
            wasClipped=card.getClipToOutline();
            cutX=x;cutY=y;radius=r;
            card.setOutlineProvider(cutout);
            card.setClipToOutline(true);
        } else if (cutX!=x || cutY!=y || radius!=r) {
            cutX=x;cutY=y;radius=r;
            card.invalidateOutline();
        }
        int mode=host.guard.labelMode();
        if (mode==2) {
            restoreLabels();
            return;
        }
        TextView label=host.title;
        if (host.motion.sliding || label==null || !(label.getParent() instanceof ViewGroup)) return;
        inset(label,mode);
        View artist=((ViewGroup)label.getParent()).findViewById(artistId);
        if (artist instanceof TextView) inset((TextView)artist,mode);
    }
    private void inset(TextView v,int mode) {
        if (v.getWidth()==0 || v.getHeight()==0) return;
        v.getLocationOnScreen(loc);
        Integer savedRight=insets.get(v);
        int original=savedRight==null ? v.getPaddingRight() : savedRight;
        int top=loc[1],bottom=top+v.getHeight();
        if (mode==1 && v.getLineCount()==1 && v.getBaseline()>=0) {
            int baseline=top+v.getBaseline();
            top=Math.max(top,baseline+(int)Math.floor(v.getPaint().ascent()));
            bottom=Math.min(bottom,baseline+(int)Math.ceil(v.getPaint().descent()));
        }
        int right=SensorZone.labelPadding(original,loc[0],top,v.getWidth(),bottom-top,
                sensor.left,sensor.top,sensor.bottom,host.backdrop.dp,mode);
        if (right==original) insets.remove(v);
        else if (savedRight==null) insets.put(v,original);
        if (right!=v.getPaddingRight())
            v.setPadding(v.getPaddingLeft(),v.getPaddingTop(),right,v.getPaddingBottom());
    }
    private void clearSensor() {
        if (clipped!=null && clipped.getOutlineProvider()==cutout) {
            clipped.setOutlineProvider(saved);
            clipped.setClipToOutline(wasClipped);
        }
        clipped=null;
        restoreLabels();
    }
    private void restoreLabels() {
        if (insets.isEmpty()) return;
        for (Map.Entry<View,Integer> entry:insets.entrySet()) {
            View v=entry.getKey();
            v.setPadding(v.getPaddingLeft(),v.getPaddingTop(),entry.getValue(),v.getPaddingBottom());
        }
        insets.clear();
    }

    private boolean holdingFolded;
    void restore() { restore(false,false); }
    void restore(boolean keepPill,boolean holdStack) {
        resetControlRow();
        if (button.getTransitionAlpha()!=1) button.setTransitionAlpha(1);
        if (holdStack || keepPill) retainStackOffset();
        else positionStack(null,0);
        halfRows.reset();
        tintShelf(false);
        clearLift();
        hasNotifications=false;
        sensorVisibility(null,1f);
        if (opening) host.main.removeCallbacks(openShelf);
        opening=false;
        shelfTarget=null;
        motion.cancel();
        springRows.cancel();
        spatial=reveal=0;
        expanded=false;
        resetMiniRows();
        holdingFolded=!host.tablet.split && (host.credentialWash && !host.compact() || host.holdingRows());
        if (holdingFolded) {
            // On a fresh lock the old folded map has already been released.
            // Cover only native notification rows in the guarded media stack,
            // including replacements inserted before media measurement.
            if (host.holdingRows() && host.mediaContainer!=null
                    && host.mediaContainer.getParent() instanceof ViewGroup stack) {
                maskStack(stack);
            }
            for (View v:folded.keySet()) maskWhileHidden(v);
            if (host.credentialWash && indicationHidden && indication!=null) maskWhileHidden(indication);
        } else if (!faded.isEmpty()) resetFade();
        if (keepPill) maskIndication();
        else if (!host.credentialWash && (indicationHidden || fadingIndication)) unmask();
        if (button.getVisibility()!=View.INVISIBLE) {
            button.resetMotion();
            button.setVisibility(View.INVISIBLE);
        }
        // Restore offsets as soon as SystemUI leaves the transition.
        if (!holdingFolded && !folded.isEmpty()) unfold();
        if (clipped!=null) clearSensor();
    }
    private TextView cleanedLabel;
    private CharSequence originalArtist;
    private String appliedArtist;

    private TextView scrollingTitle;
    private TextUtils.TruncateAt oldEllipsize;
    private int oldRepeat;
    private boolean oldSelected,oldHorizontal;

    // The shade shares this TextView. Return its original configuration on
    // every page change and before handing the carousel back to SystemUI.
    void bindMarquee(TextView view) {
        if (view!=null && (!view.isShown() || !view.isAttachedToWindow())) view=null;
        if (scrollingTitle==view) return;
        if (scrollingTitle!=null) {
            TextView old=scrollingTitle;
            scrollingTitle=null;
            old.setSelected(oldSelected);
            old.setMarqueeRepeatLimit(oldRepeat);
            if (old.getEllipsize()==TextUtils.TruncateAt.MARQUEE) old.setEllipsize(oldEllipsize);
            if (!oldHorizontal) old.setHorizontallyScrolling(false);
        }
        if (view==null || view.getLineCount()!=1) return;
        int available=view.getWidth()-view.getCompoundPaddingLeft()-view.getCompoundPaddingRight();
        if (available<=0 || (view.getLayout().getEllipsisCount(0)==0
                && view.getLayout().getLineWidth(0)<=available)) return;
        scrollingTitle=view;
        oldSelected=view.isSelected();
        oldEllipsize=view.getEllipsize();
        oldRepeat=view.getMarqueeRepeatLimit();
        oldHorizontal=view.isHorizontallyScrollable();
        if (!oldHorizontal) view.setHorizontallyScrolling(true);
        view.setMarqueeRepeatLimit(-1);
        view.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        view.setSelected(true);
    }

    // Only replace an exact duplicate from the current track. SystemUI owns
    // this label and may bind another page or track before we release it.
    void bindArtist(TextView title) {
        TextView label=null;
        if (title!=null && host.combinedArtist!=null && title.getParent() instanceof ViewGroup group
                && group.findViewById(artistId) instanceof TextView artist) label=artist;
        if (cleanedLabel!=null) {
            if (cleanedLabel==label && appliedArtist.equals(host.artist)
                    && appliedArtist.contentEquals(cleanedLabel.getText())) return;
            if (appliedArtist.contentEquals(cleanedLabel.getText())) cleanedLabel.setText(originalArtist);
            cleanedLabel=null;
            originalArtist=null;
            appliedArtist=null;
        }
        if (label!=null && host.combinedArtist.contentEquals(label.getText())) {
            cleanedLabel=label;
            originalArtist=label.getText();
            appliedArtist=host.artist;
            label.setText(appliedArtist);
        }
    }

    // The centered page is deliberately unset while paging. Mask every bound
    // player in the strip until the large art itself leaves the music page.
    void coverBackground(boolean hide) {
        int alpha=hide ? ShadeMotion.artMaskAlpha(host.dockProgress()*host.transition.amount,host.backdrop.lyricAmount(),host.pull,reveal) : 0;
        carouselArt.clear();
        if (alpha>0 && artId!=0 && host.nativeCard instanceof ViewGroup scroll
                && scroll.getChildAt(0) instanceof ViewGroup strip) {
            for (int i=0;i<strip.getChildCount();i++) {
                View page=strip.getChildAt(i);
                if (host.hasExclusions() && page.findViewById(host.titleId) instanceof TextView label
                        && host.excludes(host.entry.viewOwner(label))) continue;
                View art=page.findViewById(artId);
                if (art!=null) carouselArt.add(art);
            }
        }
        for (int i=maskedArt.size()-1;i>=0;i--) {
            View old=maskedArt.get(i);
            if (!carouselArt.contains(old)) {
                old.setRenderEffect(null);
                maskedArt.remove(i);
            }
        }
        int color=(palette.current.surface&0xffffff) | (alpha<<24);
        RenderEffect effect=null;
        for (int i=0;i<carouselArt.size();i++) {
            View art=carouselArt.get(i);
            boolean added=!maskedArt.contains(art);
            if (!added && color==cardTint) continue;
            if (added) maskedArt.add(art);
            if (effect==null) effect=RenderEffect.createColorFilterEffect(
                    new BlendModeColorFilter(color,BlendMode.SRC_ATOP));
            art.setRenderEffect(effect);
        }
        cardTint=color;
    }

    // Recolor just the shelf's two masks. SystemUI owns the app glyphs,
    // overflow dot, hit testing, animation and all notification row colors.
    void tintShelf(boolean music) {
        View bg=null,icons=null;
        if (music && (reveal>0 || host.compact() && !miniHidden) && host.pull<.15f && shelfTarget instanceof ViewGroup shelf) {
            for (int i=0;i<shelf.getChildCount();i++) {
                View child=shelf.getChildAt(i);
                String name=child.getClass().getSimpleName();
                if ("NotificationShelfBackgroundView".equals(name)) bg=child;
                if ("NotificationShelfIconContainer".equals(name)) icons=child;
            }
        }
        if (bg==null || icons==null) { bg=null; icons=null; }
        if (shelfBackground!=null && bg!=shelfBackground) shelfBackground.setRenderEffect(null);
        if (shelfIcons!=null && icons!=shelfIcons) shelfIcons.setRenderEffect(null);
        if (bg!=null) {
            int color=palette.shelfAccent();
            if (bg!=shelfBackground || color!=shelfColor) {
                bg.setRenderEffect(RenderEffect.createColorFilterEffect(new BlendModeColorFilter(color,BlendMode.SRC_IN)));
                shelfColor=color;
            }
            if (icons!=shelfIcons || shelfInk!=palette.current.glyph) {
                shelfInk=palette.current.glyph;
                icons.setRenderEffect(RenderEffect.createColorFilterEffect(new BlendModeColorFilter(shelfInk,BlendMode.SRC_IN)));
            }
        }
        shelfBackground=bg;
        shelfIcons=icons;
    }

    private View toned;
    private RenderEffect softAccents;
    private boolean toneUnavailable;

    // Compress only high chroma in the native player's output. The same transform
    // follows SystemUI's color animation, including pages moving through the viewport.
    void tonePlayer(View player) {
        if (toned==player || toneUnavailable) return;
        if (toned!=null) toned.setRenderEffect(null);
        toned=null;
        if (player==null) return;
        try {
            if (softAccents==null) {
                RuntimeShader shader=new RuntimeShader(
                    "uniform shader card;"+
                    "half4 main(float2 pt) {"+
                    "  half4 c=card.eval(pt);"+
                    "  half hi=max(c.r,max(c.g,c.b)), lo=min(c.r,min(c.g,c.b));"+
                    "  half k=min(1.0,0.18+0.18*c.a/max(hi-lo,0.001));"+
                    "  half y=dot(c.rgb,half3(0.213,0.715,0.072));"+
                    "  return half4(mix(half3(y),c.rgb,k),c.a);"+
                    "}");
                softAccents=RenderEffect.createRuntimeShaderEffect(shader,"card");
            }
            player.setRenderEffect(softAccents);
            toned=player;
        } catch (RuntimeException e) {
            toneUnavailable=true;
            android.util.Log.w(PixelEntry.TAG,"Native player color effect unavailable",e);
        }
    }

    void close() {
        bottomText(false);
        compactContainer(false);
        tintShortcuts(false);
        coverBackground(false);
        bindArtist(null);
        bindMarquee(null);
        tonePlayer(null);
        palette.close();
        restore();
        if (button.getParent()==host.root) host.root.removeView(button);
    }

    private final class FoldButton extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path bell=new Path(),clip=new Path(),badge=new Path();
        private final RectF capsule=new RectF();
        private final android.animation.ValueAnimator bounce=new android.animation.ValueAnimator();
        private int count=-1;
        private boolean open;
        private float pulse=1f,press;
        private final SpringDriver pressure=new SpringDriver(value -> {press=value;invalidate();});
        private String label="";
        FoldButton() {
            super(host.root.getContext());
            setFocusable(true);
            setClickable(true);
            p.setTypeface(Typeface.create(Typeface.DEFAULT,650,false));
            // Eight rounded lobes, prepared once; the bell swings independently on tap.
            for (int i=0;i<160;i++) {
                double angle=Math.PI*i/80;
                double radius=19.1+1.18*Math.cos(8*angle);
                float x=(float)(radius*Math.cos(angle)), y=(float)(radius*Math.sin(angle));
                if(i==0) badge.moveTo(x,y); else badge.lineTo(x,y);
            }
            badge.close();
            p.setTextAlign(Paint.Align.CENTER);
            bell.moveTo(-7,4);bell.quadTo(-5,2,-5,-1);
            bell.lineTo(-5,-2);bell.cubicTo(-5,-9,5,-9,5,-2);
            bell.lineTo(5,-1);bell.quadTo(5,2,7,4);bell.quadTo(7,5,6,5);
            bell.lineTo(-6,5);bell.quadTo(-7,5,-7,4);bell.close();
            bounce.setInterpolator(new android.view.animation.LinearInterpolator());
            bounce.setDuration(485);
            bounce.addUpdateListener(a -> {
                pulse=(float)a.getAnimatedValue();
                invalidate();
            });
        }
        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked()==MotionEvent.ACTION_DOWN && !acceptsPillDown(event,getY()+event.getY()))
                return false;
            return super.onTouchEvent(event);
        }
        @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            if (pressure!=null) pressure.press(press,isPressed());
        }
        void clickMotion() {
            bounce.cancel();bounce.setFloatValues(0f,1f);bounce.start();
        }
        void resetMotion() {
            bounce.cancel();pressure.cancel();pulse=1f;press=0f;
        }
        void state(boolean expanded,int number) {
            if (open==expanded && number==count) return;
            open=expanded; count=number;
            updateLabel();
        }
        void updateLabel() {
            label=host.text.count(count);
            setContentDescription(host.text.notificationAction(open,count));
            invalidate();
        }
        private void text(Canvas c,String text,float y,float opacity,int color) {
            p.setTextSize(16f);
            float width=p.measureText(text);
            if (width>80f) p.setTextSize(Math.min(14.5f,16f*88f/width));
            p.setColor(color);
            p.setAlpha(Math.round(255*Math.min(1,Math.max(0,opacity))));
            c.drawText(text,2f,y-(p.ascent()+p.descent())*.5f,p);
        }
        @Override protected void onDraw(Canvas c) {
            float scale=Math.min(getHeight()/60f,getWidth()/200f);
            c.translate(getWidth()/2f,getHeight()/2f);
            float wave=pulse>=1?0:(float)(Math.sin(pulse*11)*Math.exp(-pulse*5));
            c.scale(scale*(1f-.076f*press-.018f*wave),scale*(1f-.12f*press+.028f*wave));
            float half=(count>9?94f:91f)*(1-reveal)+87f*reveal+3*Math.max(0,-wave);
            float radius=26-press*9f-5*Math.max(0,-wave);
            capsule.set(-half,-26,half,26);
            palette.frame();
            DockColors colors=palette.controls(SystemColors.NOTIFICATION);
            int ink=colors.ink;
            p.setColor(DockColors.blend(colors.surface,colors.badge,.075f*reveal));
            c.drawRoundRect(capsule,radius,radius,p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(.7f);
            p.setColor(colors.rim);
            c.drawRoundRect(capsule,radius,radius,p);
            p.setStyle(Paint.Style.FILL);
            if (pulse<.72f || press>.001f) {
                int save=c.save();
                clip.reset();clip.addRoundRect(capsule,radius,radius,Path.Direction.CW);
                c.clipPath(clip);
                p.setColor(colors.badge);
                p.setAlpha(Math.round(Math.max(38*press,46*(1-pulse/.72f))));
                c.drawCircle(0,0,pulse<.72f?14+pulse*150:105,p);
                c.restoreToCount(save);
            }
            int accent=colors.badge;
            int save=c.save();
            c.translate(-half+27,0);
            p.setColor(accent);
            c.save();
            c.rotate(45*reveal+17*wave);
            c.drawPath(badge,p);
            c.restore();
            c.scale(1.27f,1.27f);
            float tilt=pulse>=1?0:(float)(Math.sin(pulse*17)*Math.exp(-pulse*3.8)*36);
            c.rotate(tilt,0,-6);
            p.setColor(colors.glyph);
            c.drawPath(bell,p);c.drawCircle(0,-6.8f,1.45f,p);
            c.drawArc(-2.2f,4.5f,2.2f,9f,0,180,false,p);
            c.restoreToCount(save);
            // Keep the pill legible at the midpoint instead of fading both labels to zero.
            float labelShift=PixelMotion.range(reveal,.08f,.92f);
            c.save();
            c.clipRect(-52,-17,56,17);
            if (labelShift<1) text(c,label,-20*labelShift,1-labelShift,ink);
            if (labelShift>0) text(c,host.text.collapse,20*(1-labelShift),labelShift,ink);
            c.restore();
            float lift=pulse<.52f?(float)Math.sin(Math.PI*pulse/.52f):0;
            c.translate(half-26,0);
            c.translate(0,-2.8f*lift);c.rotate(180*labelShift);
            p.setColor(colors.arrow);p.setStrokeWidth(2.4f);p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(-5,2.3f,0,-2.7f,p); c.drawLine(0,-2.7f,5,2.3f,p);
        }
    }
}
