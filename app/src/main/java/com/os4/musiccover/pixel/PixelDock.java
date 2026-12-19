package com.os4.musiccover.pixel;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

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
    private int artistId,cutX,cutY,radius;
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
    private View indication;
    private int baseLeft;
    private boolean indicationHidden;
    private float indicationAlpha;
    private boolean fadingIndication;
    private float reveal;
    private View shelfTarget;
    private final Runnable openShelf=this::openNativeShelf;
    private boolean opening;

    // Pixel can supply only an interactive notification shelf. Invoke its normal click
    // rather than animating to a second button that would need another tap.
    private void openNativeShelf() {
        opening=false;
        View target=shelfTarget;
        if (target==null || !host.visible || host.closed || !target.isShown() || !target.isClickable()) return;
        try {
            if (!host.entry.locked() || host.bouncer.isShown()) return;
            unfold();
            if (!target.performClick()) toggleRows();
        } catch (Throwable t) { host.fail(t); }
    }

    private void toggleRows() {
        expanded=!expanded;
        motion.cancel();
        motion.setFloatValues(reveal,expanded?1f:0f);
        motion.setDuration(expanded?470:395);
        motion.start();
    }
    private final android.animation.ValueAnimator motion=new android.animation.ValueAnimator();

    PixelDock(PixelHost h) {
        host=h;
        button=new FoldButton();
        palette=new DockPalette(host,button);
        button.setVisibility(View.INVISIBLE);
        motion.setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f));
        motion.addUpdateListener(a -> {
            reveal=(float)a.getAnimatedValue();
            button.invalidate();
            host.root.invalidate();
        });
        button.setOnClickListener(v -> {
            if (!host.visible || host.closed || opening || host.pull>0) return;
            if (!expanded && shelfTarget!=null && shelfTarget.isClickable()) {
                opening=true;
                host.main.postDelayed(openShelf,220);
            } else toggleRows();
            button.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            button.clickMotion();
            host.root.invalidate();
        });
    }
    void start() {
        artistId=host.id("header_artist");
        float dp=host.backdrop.dp;
        host.root.addView(button,new FrameLayout.LayoutParams(Math.round(200*dp),Math.round(60*dp),
                Gravity.TOP|Gravity.LEFT));
    }

    // Use the visible keyguard indication, not the other, zero-size legacy view with the same id.
    private void placeButton(int height,int playerBottom) {
        if (indication==null || !indication.isAttachedToWindow()) {
            unmask();
            View icon=host.fingerprint;
            if (icon!=null && icon.getParent() instanceof ViewGroup) {
                ViewGroup group=(ViewGroup)icon.getParent();
                for(int i=0;i<group.getChildCount();i++){
                    View v=group.getChildAt(i);
                    if(v.getClass().getName().endsWith(".KeyguardIndicationArea")) { indication=v;break; }
                }
            }
        }
        // Balance the visible space on either side of the pill, independently of
        // the number of lines the stock battery label happens to occupy.
        float center=(playerBottom+height)*.5f;
        if (indication!=null && indication.getHeight()>0) {
            if (host.motion.open<.24f) {
                if (indicationHidden && indication.getLeft()>=host.root.getWidth())
                    indication.offsetLeftAndRight(baseLeft-indication.getLeft());
                indicationHidden=false;
                if (!fadingIndication) indicationAlpha=indication.getTransitionAlpha();
                fadingIndication=true;
                indication.setTransitionAlpha(indicationAlpha*(1-PixelMotion.range(host.motion.open,0,.22f)));
            } else if(indication.getLeft()<host.root.getWidth()){
                baseLeft=indication.getLeft();
                indication.offsetLeftAndRight(host.root.getWidth()*2);
                indicationHidden=true;
                if (fadingIndication) indication.setTransitionAlpha(indicationAlpha);
                fadingIndication=false;
            }
        }
        // Keep the touch box above the bottom gesture inset, even on a single-line indication.
        WindowInsets wi=host.root.getRootWindowInsets();
        int inset=wi==null?0:wi.getInsets(WindowInsets.Type.navigationBars()).bottom;
        button.setX((host.root.getWidth()-button.getWidth())*.5f);
        float lift=(1-PixelMotion.range(host.motion.open,.54f,1))*button.getHeight()*.2f
                +PixelMotion.range(host.pull,0,.15f)*button.getHeight()*.24f;
        button.setY(Math.min(center-button.getHeight()*.5f+lift,height-inset-button.getHeight()));
    }
    private void unmask() {
        if (indicationHidden && indication!=null && indication.getLeft()>=host.root.getWidth())
            indication.offsetLeftAndRight(baseLeft-indication.getLeft());
        if (indication!=null && fadingIndication) indication.setTransitionAlpha(indicationAlpha);
        fadingIndication=false;
        indicationHidden=false;
        indication=null;
    }

    int layoutLimit(int height,float dp) {
        if (!(host.mediaContainer.getParent() instanceof ViewGroup)) return 0;
        ViewGroup stack=(ViewGroup)host.mediaContainer.getParent();
        int limit=height-Math.round(117*dp);
        int count=0;
        boolean shelf=false;
        View shelfView=null;
        // Move the player clear before revealing native notifications. Reverse on collapse.
        float opacity=Math.max(0f,Math.min(1f,(reveal-.72f)/.28f));
        opacity=Math.max(opacity,1-PixelMotion.range(host.motion.open,0,.18f));
        opacity=Math.max(opacity,PixelMotion.range(host.pull,.33f,ShadeMotion.HANDOFF));
        if (opacity>0 && !folded.isEmpty()) unfold();
        for (int i=0;i<stack.getChildCount();i++) {
            View v=stack.getChildAt(i);
            if (v.getVisibility()!=View.VISIBLE || v.getAlpha()<.02f) continue;
            String name=v.getClass().getName();
            boolean isShelf=name.endsWith("NotificationShelf");
            if (!isShelf && !name.endsWith("NotificationRow")) continue;
            if (isShelf) { shelf=true; shelfView=v; } else count++;
            if (opacity>0 && opacity<1) {
                Float original=faded.get(v);
                if(original==null) { original=v.getTransitionAlpha(); faded.put(v,original); }
                v.setTransitionAlpha(original*opacity);
            }
            if (opacity>0) continue;
            int x=v.getLeft();
            if (x<stack.getWidth()) {
                folded.put(v,x);
                v.offsetLeftAndRight(stack.getWidth()*2);
            }
        }
        if ((opacity<=0 || opacity>=1) && !faded.isEmpty()) resetFade();
        shelfTarget=count==0 && shelf ? shelfView : null;
        boolean has=count>0 || shelf;
        if (!has) {
            if (button.getVisibility()==View.VISIBLE || !folded.isEmpty()) restore();
            placeButton(height,limit);
            return limit;
        }
        placeButton(height,limit);
        float t=PixelMotion.range(host.motion.open,.54f,1)*(1-PixelMotion.range(host.pull,0,.15f));
        button.setAlpha(t);
        button.setScaleX(.84f+.16f*t);
        button.setScaleY(.84f+.16f*t);
        button.setVisibility(t>.01f?View.VISIBLE:View.INVISIBLE);
        button.state(expanded,shelf?0:count);
        return limit;
    }
    int shift(int distance) {
        return Math.round(distance*(1-Math.min(1f,reveal/.77f)));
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
        float travel=host.motion.open*(1-Math.min(1f,reveal/.77f));
        float vis=(1-PixelMotion.range(host.pull,0,.14f))*host.motion.sensor*(1-PixelMotion.range(travel,.025f,.32f)
                +PixelMotion.range(travel,.926f,1f));
        sensorVisibility(fp,vis);
        if (!docked || fp==null || !fp.isShown() || !fp.getGlobalVisibleRect(sensor)) {
            clearSensor(); return;
        }
        card.getLocationInWindow(loc);
        int x=sensor.centerX()-loc[0], y=sensor.centerY()-loc[1];
        int r=Math.max(sensor.width(),sensor.height())/2+Math.round(host.backdrop.dp*4);
        if (x+r<0 || x-r>card.getWidth() || y+r<0 || y-r>card.getHeight()) {
            clearSensor();return;
        }
        r=Math.max(0,Math.round(r*vis));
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
        TextView label=host.title;
        if (host.motion.sliding || label==null || !(label.getParent() instanceof ViewGroup)) return;
        inset(label);
        View artist=((ViewGroup)label.getParent()).findViewById(artistId);
        if (artist instanceof TextView) inset((TextView)artist);
    }
    private void inset(TextView v) {
        if (insets.containsKey(v) || v.getWidth()==0) return;
        v.getLocationInWindow(loc);
        int width=sensor.left-Math.round(host.backdrop.dp*10)-loc[0];
        if (width<60*host.backdrop.dp || width>=v.getWidth()) return;
        insets.put(v,v.getPaddingRight());
        v.setPadding(v.getPaddingLeft(),v.getPaddingTop(),v.getWidth()-width,v.getPaddingBottom());
    }
    private void clearSensor() {
        if (clipped!=null && clipped.getOutlineProvider()==cutout) {
            clipped.setOutlineProvider(saved);
            clipped.setClipToOutline(wasClipped);
        }
        clipped=null;
        for (Map.Entry<View,Integer> entry:insets.entrySet()) {
            View v=entry.getKey();
            v.setPadding(v.getPaddingLeft(),v.getPaddingTop(),entry.getValue(),v.getPaddingBottom());
        }
        insets.clear();
    }

    void restore() {
        sensorVisibility(null,1f);
        if (opening) host.main.removeCallbacks(openShelf);
        opening=false;
        shelfTarget=null;
        if (motion.isStarted()) motion.cancel();
        reveal=0;
        expanded=false;
        if (indicationHidden || fadingIndication) unmask();
        if (!faded.isEmpty()) resetFade();
        if (button.getVisibility()!=View.INVISIBLE) {
            button.resetMotion();
            button.setVisibility(View.INVISIBLE);
        }
        if (!folded.isEmpty()) unfold();
        if (clipped!=null) clearSensor();
    }
    private TextView cleanedLabel;
    private CharSequence originalArtist;
    private String appliedArtist;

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
        bindArtist(null);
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
        private String label="通知";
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
        @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            press=isPressed()?1f:0f;
            invalidate();
        }
        void clickMotion() {
            bounce.cancel();bounce.setFloatValues(0f,1f);bounce.start();
        }
        void resetMotion() {
            bounce.cancel();pulse=1f;press=0f;
        }
        void state(boolean expanded,int number) {
            if (open==expanded && number==count) return;
            open=expanded; count=number;
            label=number>0?(number>99?"99+":Integer.toString(number))+" 条通知":"查看通知";
            setContentDescription(open?"收起通知":number>0?"展开"+label:"查看通知");
            invalidate();
        }
        private void text(Canvas c,String text,float y,float opacity,int color) {
            p.setTextSize(16f);
            if (p.measureText(text)>80f) p.setTextSize(14.5f);
            p.setColor(color);
            p.setAlpha(Math.round(255*Math.min(1,Math.max(0,opacity))));
            c.drawText(text,2f,y-(p.ascent()+p.descent())*.5f,p);
        }
        @Override protected void onDraw(Canvas c) {
            float scale=Math.min(getHeight()/60f,getWidth()/200f);
            c.translate(getWidth()/2f,getHeight()/2f);
            float wave=pulse>=1?0:(float)(-Math.cos(pulse*10.5)*Math.exp(-pulse*5));
            c.scale(scale*(1f-.06f*press+.085f*wave),scale*(1f-.075f*press+.07f*wave));
            float half=(count>9?94f:91f)*(1-reveal)+87f*reveal+3*Math.max(0,-wave);
            float radius=26-press*9f-5*Math.max(0,-wave);
            capsule.set(-half,-26,half,26);
            palette.frame();
            int ink=palette.ink;
            p.setColor(DockColors.blend(palette.surface,palette.badge,.075f*reveal));
            c.drawRoundRect(capsule,radius,radius,p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(.7f);
            p.setColor(palette.rim);
            c.drawRoundRect(capsule,radius,radius,p);
            p.setStyle(Paint.Style.FILL);
            if (pulse<.72f || press>0) {
                int save=c.save();
                clip.reset();clip.addRoundRect(capsule,radius,radius,Path.Direction.CW);
                c.clipPath(clip);
                p.setColor(palette.badge);
                p.setAlpha(press>0?38:Math.round(55*(1-pulse/.72f)));
                c.drawCircle(0,0,press>0?105:14+pulse*150,p);
                c.restoreToCount(save);
            }
            int accent=palette.badge;
            int save=c.save();
            c.translate(-half+27,0);
            p.setColor(accent);
            c.save();
            c.rotate(45*reveal+17*wave);
            c.drawPath(badge,p);
            c.restore();
            c.scale(1.27f,1.27f);
            float tilt=pulse>=1?0:(float)(Math.sin(pulse*17)*Math.exp(-pulse*3.8)*27);
            c.rotate(tilt,0,-6);
            p.setColor(palette.glyph);
            c.drawPath(bell,p);c.drawCircle(0,-6.8f,1.45f,p);
            c.drawArc(-2.2f,4.5f,2.2f,9f,0,180,false,p);
            c.restoreToCount(save);
            if (reveal<.5f) text(c,label,-reveal*13,1-reveal*2,ink);
            else text(c,"收起通知",(1-reveal)*13,reveal*2-1,ink);
            float lift=pulse<.52f?(float)Math.sin(Math.PI*pulse/.52f):0;
            c.translate(half-26,0);
            c.translate(0,-2.8f*lift);c.rotate(180*reveal);
            p.setColor(palette.arrow);p.setStrokeWidth(2.4f);p.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(-5,2.3f,0,-2.7f,p); c.drawLine(0,-2.7f,5,2.3f,p);
        }
    }
}
