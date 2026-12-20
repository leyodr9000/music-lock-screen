package com.os4.musiccover.pixel;

import android.graphics.*;
import android.view.*;
import android.widget.*;

/** The Pixel carousel has no dedicated thumbnail. Use the free space beside the app glyph. */
final class CoverSwitch extends View {
    private final PixelHost host;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] xy=new int[2];
    private boolean expanded;
    private final float dp;
    private float compact=1;
    private int lastBadge;

    CoverSwitch(PixelHost h) {
        super(h.root.getContext());
        host=h;
        dp=h.backdrop.dp;
        setVisibility(INVISIBLE);
        setFocusable(true);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT,600,false));
        setOnClickListener(v -> {
            try {
                if (!host.visible || host.motion.sliding || !host.allowed() || host.pull>0) return;
                host.motion.expand(!expanded);
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                animate().cancel();
                setScaleX(.88f);setScaleY(.88f);
                animate().scaleX(1).scaleY(1).setDuration(300)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
                host.updateLyrics();
            } catch (Throwable t) { host.fail(t); }
        });
    }
    @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
    @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
    void attach() {
        host.root.addView(this,new FrameLayout.LayoutParams(Math.round(73*dp),Math.round(44*dp),
                Gravity.LEFT|Gravity.TOP));
    }
    void detach(){
        animate().cancel();
        if (getParent()==host.root) host.root.removeView(this);
    }
    void bind(boolean display,boolean stage) {
        boolean scene=host.entry.scene!=null;
        if (!display || !scene && host.nativeCard.getWidth()<258*dp) {
            if(getVisibility()!=INVISIBLE) setVisibility(INVISIBLE);
            return;
        }
        float dx=host.motion.offset;
        float fraction=scene ? 0 : Math.abs(dx)/Math.max(1,host.nativeCard.getWidth());
        float opacity=(1-PixelMotion.range(fraction,.035f,.19f))*(1-PixelMotion.range(host.pull,0,.135f));
        if (host.compactEnabled) opacity*=PixelMotion.range(host.motion.open,.58f,1);
        if (opacity<=0) { setVisibility(INVISIBLE); return; }
        setAlpha(opacity);
        if (lastBadge!=host.dock.palette.badge) {
            lastBadge=host.dock.palette.badge;
            invalidate();
        }
        if (scene) {
            float factor=SceneLayout.switchScale(host.root.getWidth(),dp,host.sceneSensor.left);
            if (compact!=factor) {
                compact=factor;
                invalidate();
            }
            setX(60*dp);
            setY(host.sceneBounds.top+host.entry.scene.applied()+6*dp);
        } else {
            host.mediaContainer.getLocationInWindow(xy);
            setX(xy[0]+49*dp+dx-host.mediaContainer.getTranslationX());
            setY(xy[1]+6*dp);
        }
        if ((stage || host.compactEnabled)!=expanded || getVisibility()!=VISIBLE) {
            expanded=stage || host.compactEnabled;
            setContentDescription(expanded?"收起音乐封面":"打开音乐封面");
            setVisibility(VISIBLE);
            invalidate();
        }
    }
    @Override protected void onDraw(Canvas c) {
        c.scale(dp,dp);
        boolean scene=host.entry.scene!=null;
        if (scene) c.scale(compact,compact,0,22);
        paint.setStyle(Paint.Style.FILL);
        DockPalette palette=host.dock.palette;
        int surface=palette.badge;
        paint.setColor(!isPressed() ? surface : DockColors.blend(surface,0xff25304a,.17f));
        c.drawRoundRect(2,10,71,34,12,12,paint);
        paint.setColor(palette.glyph);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(1.55f);
        float t=host.compactEnabled ? 1 : host.motion.open;
        c.save();
        c.rotate((1-t)*-55,18,22);
        paint.setAlpha(Math.round(255*t));
        c.drawLine(13,20,18,24.5f,paint);
        c.drawLine(18,24.5f,23,20,paint);
        c.restore();
        paint.setAlpha(Math.round(255*(1-t)));
        c.drawCircle(18,22,6.3f-3*t,paint);
        c.drawCircle(18,22,1.7f,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(12.5f);
        float baseline=22-(paint.ascent()+paint.descent())*.5f;
        paint.setAlpha(Math.round(255*(1-PixelMotion.range(t,0,.54f))));
        c.drawText("封面",45,baseline-6*t,paint);
        paint.setAlpha(Math.round(255*PixelMotion.range(t,.4f,1)));
        c.drawText("收起",45,baseline+6*(1-t),paint);
    }
}
