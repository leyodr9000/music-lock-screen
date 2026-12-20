package com.os4.musiccover.pixel;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.media.session.PlaybackState;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

/** A lockscreen-only shortcut. Playback and notification actions stay with the current session and SystemUI. */
final class MiniPlayer extends View {
    private final PixelHost host;
    private final float dp;
    private final TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect crop=new Rect();
    private final RectF frame=new RectF();
    private final Path clip=new Path(), triangle=new Path();
    private final ValueAnimator slide=new ValueAnimator();
    private View row;
    private int original, shifted;
    private float downX,downY,page,direction=1;
    private boolean ownsTouch, vertical;
    private boolean notifications,available,playing,dragging,cancelled;
    private Bitmap art;
    private String song="",artist="";
    private int badge;
    private final int slop;

    MiniPlayer(PixelHost host) {
        super(host.root.getContext());
        this.host=host;
        dp=host.backdrop.dp;
        slop=ViewConfiguration.get(getContext()).getScaledTouchSlop();
        setVisibility(INVISIBLE);
        setFocusable(true);
        setClickable(true);
        slide.setInterpolator(new PathInterpolator(.2f,0,0,1));
        slide.addUpdateListener(a -> {page=(float)a.getAnimatedValue();invalidate();});
        triangle.moveTo(-4,-8);triangle.lineTo(8,0);triangle.lineTo(-4,8);triangle.close();
    }

    void attach() {
        host.root.addView(this,new FrameLayout.LayoutParams(Math.round(220*dp),Math.round(58*dp),Gravity.TOP|Gravity.LEFT));
    }

    boolean parked() { return row!=null && row==host.mediaContainer && row.getLeft()==shifted; }
    void restore() {
        if (row!=null && row.getLeft()==shifted) row.offsetLeftAndRight(original-shifted);
        row=null;
    }

    private View fadingCard;
    private float originalAlpha;
    private boolean blending;
    void fadeCard(boolean active) {
        float rows=host.dock.rowsProgress();
        boolean unfolding=!active && host.compact() && isShown() && rows>0 && rows<1;
        View card=active || unfolding ? host.nativeCard : null;
        if (card!=fadingCard) {
            if (fadingCard!=null) fadingCard.setTransitionAlpha(originalAlpha);
            fadingCard=card;
            if (card!=null) originalAlpha=card.getTransitionAlpha();
        }
        if (card!=null) card.setTransitionAlpha(originalAlpha*(active
                ? ShadeMotion.playerAlpha(host.motion.open) : ShadeMotion.miniPlayerAlpha(rows)));
    }
    void bind(boolean park) {
        // Leave the native player on screen until the last frame of collapse.
        if (!park || host.dock.rowsProgress()>0) restore();
        else if (!parked()) {
            restore();
            row=host.mediaContainer;
            original=row.getLeft();
            shifted=host.root.getWidth()*2;
            row.offsetLeftAndRight(shifted-original);
        }
        int h=host.root.getHeight();
        WindowInsets insets=host.root.getRootWindowInsets();
        int nav=insets==null ? 0 : insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
        float center=host.dock.centerY(h,h-59*dp);
        setX((host.root.getWidth()-getWidth())*.5f);
        setY(Math.min(h-nav-getHeight(),center-getHeight()*.5f));
        boolean has=host.dock.hasRows();
        if (!has && notifications) select(false);
        boolean active=host.playback!=null && host.playback.getState()==PlaybackState.STATE_PLAYING;
        if (getVisibility()!=VISIBLE || available!=has || art!=host.image || playing!=active
                || !host.song.equals(song) || !host.artist.equals(artist) || badge!=host.dock.palette.badge) {
            available=has; art=host.image; playing=active; song=host.song; artist=host.artist;
            badge=host.dock.palette.badge;
            describe();
            invalidate();
        }
        // Drive both ends from one progress value, including a reversed tap.
        if (!park || blending || getVisibility()!=VISIBLE) {
            animate().cancel();
            float t=park ? 1 : ShadeMotion.capsuleAlpha(host.motion.open);
            setAlpha(t);
            setScaleX(.79f+.21f*t);
            setScaleY(.86f+.14f*t);
            setVisibility(t>0 ? VISIBLE : INVISIBLE);
            blending=!park;
        }
    }

    private void describe() {
        setContentDescription(notifications ? (host.dock.rowsOpen()?"收起通知":"查看通知")
                : song+"，"+artist+"，点小封面或歌名展开，点右侧按钮播放或暂停"+(available?"，滑动胶囊查看通知":""));
    }
    void hide() {
        restore();
        fadeCard(false);
        if (getVisibility()!=VISIBLE && !blending) return;
        blending=false;
        animate().cancel();slide.cancel();
        page=0; notifications=false; dragging=false; ownsTouch=false; art=null;
        setVisibility(INVISIBLE);
    }
    void detach() { hide(); if (getParent()==host.root) host.root.removeView(this); }

    private void select(boolean next) {
        notifications=next;
        slide.cancel();
        slide.setFloatValues(page,next?1f:0f);
        slide.setDuration(290);
        slide.start();
        describe();
    }
    private boolean usable() {
        try {
            return host.visible && !host.closed && host.compact() && host.entry.locked()
                    && !host.bouncerShowing() && !host.entry.inQuickSettings();
        } catch (Throwable unavailable) { return false; }
    }
    @Override public boolean performClick() {
        super.performClick();
        if (!usable()) return false;
        if (notifications) {host.dock.toggleNotifications();describe();}
        else host.motion.expand(true);
        return true;
    }
    private void toggle() {
        if (!usable() || host.active==null) return;
        try {
            PlaybackState state=host.active.getPlaybackState();
            if (state==null) return;
            if (state.getState()==PlaybackState.STATE_PLAYING) host.active.getTransportControls().pause();
            else host.active.getTransportControls().play();
        } catch (RuntimeException ignored) {}
    }
    // SystemUI's widget panel starts watching on DOWN, before child dispatch.
    // Reserve just the painted capsule, and never synthesize input outside it.
    boolean route(MotionEvent event) {
        int action=event.getActionMasked();
        if (action==MotionEvent.ACTION_DOWN) {
            ownsTouch=isShown() && getAlpha()>.8f && available && usable()
                    && DockGeometry.pillHit(event.getX()-getX(),event.getY()-getY(),getWidth(),getHeight(),dp);
        }
        if (!ownsTouch) return false;
        MotionEvent local=MotionEvent.obtain(event);
        try {
            local.offsetLocation(-getX(),-getY());
            dispatchTouchEvent(local);
            return true;
        } finally {
            local.recycle();
            if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) ownsTouch=false;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        float dx=event.getX()-downX,dy=event.getY()-downY;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!usable() || !DockGeometry.pillHit(event.getX(),event.getY(),getWidth(),getHeight(),dp)) return false;
                downX=event.getX();downY=event.getY();dragging=cancelled=false;
                slide.cancel();
                animate().scaleX(.96f).scaleY(.96f).setDuration(95).start();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.max(Math.abs(dx),Math.abs(dy))>slop) {
                    if (!available) { cancelled=true; break; }
                    vertical=Math.abs(dy)>Math.abs(dx);
                    dragging=true;
                    direction=((vertical?dy:dx)>0?-1:1)*(notifications?-1:1);
                }
                if (dragging && !cancelled) {
                    float progress=(vertical ? dy/(getHeight()*.9f) : dx/(getWidth()*.6f))*direction;
                    page=Math.min(1,Math.max(0,(notifications?1:0)-progress));
                    invalidate();
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN: cancelled=true; break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                animate().scaleX(1).scaleY(1).setDuration(175).start();
                if (cancelled || event.getActionMasked()!=MotionEvent.ACTION_UP || !usable()) select(notifications);
                else if (dragging || Math.abs(dx)>slop) {
                    boolean flip=available && dragging && Math.abs(vertical?dy:dx)>24*dp;
                    select(flip?!notifications:notifications);
                    if (flip) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                } else if (Math.abs(dy)<slop) {
                    if (!notifications && DockGeometry.playButton(downX,downY,getWidth(),getHeight(),dp)
                            && DockGeometry.playButton(event.getX(),event.getY(),getWidth(),getHeight(),dp)) toggle();
                    else performClick();
                }
                break;
        }
        return true;
    }

    private void text(Canvas c,String value,float x,float y,float size,float max,int color,boolean bold) {
        paint.setTypeface(Typeface.create(Typeface.DEFAULT,bold?650:450,false));
        paint.setTextSize(size);paint.setColor(color);
        String label=TextUtils.ellipsize(value,paint,max,TextUtils.TruncateAt.END).toString();
        c.drawText(label,x,y-(paint.ascent()+paint.descent())*.5f,paint);
    }

    private void drawNotificationPage(Canvas c,float w,DockPalette colors) {
        float t=ShadeMotion.curve(host.dock.rowsProgress(),.04f,.96f);
        float lift=(float)Math.sin(t*Math.PI);
        c.save();
        c.translate(29,29);
        c.scale(1+.10f*lift,1+.10f*lift);
        paint.setColor(colors.badge);c.drawCircle(0,0,19,paint);
        c.rotate(24*(float)Math.sin(t*Math.PI*2)*lift,0,-7);
        paint.setColor(colors.glyph);
        c.drawRoundRect(-7,-9,7,5,7,7,paint);
        c.drawRoundRect(-9,2,9,6,2,2,paint);
        c.drawCircle(0,-9,1.6f,paint);
        c.drawArc(-3,5,3,10,0,180,false,paint);
        c.restore();

        c.save();
        c.clipRect(52,10,w-48,46);
        int ink=colors.ink&0xffffff;
        if (t<1) text(c,"查看通知",66,28-21*t,16,w-110,ink|(Math.round(255*(1-t))<<24),true);
        if (t>0) text(c,"收起通知",66,49-21*t,16,w-110,ink|(Math.round(255*t)<<24),true);
        c.restore();
        c.save();
        c.translate(w-32,29-3*lift);
        c.rotate(180*t);
        paint.setStrokeWidth(2.2f);paint.setColor(colors.badge);
        paint.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(-6,3,0,-3,paint);c.drawLine(0,-3,6,3,paint);
        c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        DockPalette colors=host.dock.palette;
        float w=getWidth()/dp;
        c.scale(dp,dp);
        frame.set(1,2,w-1,56);
        paint.setStyle(Paint.Style.FILL);paint.setColor(colors.surface);
        c.drawRoundRect(frame,27,27,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.75f);paint.setColor(colors.rim);
        c.drawRoundRect(frame,27,27,paint);
        paint.setStyle(Paint.Style.FILL);
        clip.reset();clip.addRoundRect(frame,27,27,Path.Direction.CW);c.clipPath(clip);
        int save=c.save();
        c.translate(vertical?0:-direction*w*page,vertical?-direction*58*page:0);
        paint.setColor(colors.badge);c.drawCircle(29,29,20,paint);
        if (art!=null && !art.isRecycled()) {
            int edge=Math.min(art.getWidth(),art.getHeight());
            int x=(art.getWidth()-edge)/2,y=(art.getHeight()-edge)/2;
            crop.set(x,y,x+edge,y+edge);
            frame.set(10,10,48,48);clip.reset();clip.addCircle(29,29,19,Path.Direction.CW);
            c.save();c.clipPath(clip);c.drawBitmap(art,crop,frame,paint);c.restore();
        } else text(c,"♪",22,29,19,18,colors.glyph,true);
        text(c,song,57,artist.isEmpty()?28:19,14,w-114,colors.ink,true);
        text(c,artist,57,36,12,w-114,colors.arrow,false);
        c.save();c.translate(w-28,29);
        paint.setColor(colors.badge);c.drawCircle(0,0,19,paint);paint.setColor(colors.glyph);
        if (playing) {c.drawRoundRect(-6,-7,-1.5f,7,2,2,paint);c.drawRoundRect(1.5f,-7,6,7,2,2,paint);}
        else c.drawPath(triangle,paint);
        c.restore();
        if (page>0) {
            c.translate(vertical?0:direction*w,vertical?direction*58:0);
            drawNotificationPage(c,w,colors);
        }
        c.restoreToCount(save);
        if (available) {
            float mid=w*.5f;
            paint.setColor(colors.rim);c.drawRoundRect(mid-10,49,mid+10,51.5f,2,2,paint);
            paint.setColor(colors.badge);c.drawRoundRect(mid-10+11*page,49,mid-1+11*page,51.5f,2,2,paint);
        }
    }
}
