package com.os4.musiccover.pixel;

import com.os4.musiccover.SystemColors;

import android.graphics.*;
import android.media.session.PlaybackState;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.*;
import android.widget.FrameLayout;

/** A lockscreen-only shortcut. Playback and notification actions stay with the current session and SystemUI. */
final class MiniPlayer extends View {
    private final PixelHost host;
    private final float dp;
    private final TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Rect crop=new Rect();
    private final RectF frame=new RectF();
    private final Path clip=new Path(), glyph=new Path();
    private float press,icon,dragStart,mix=1,arrival=1;
    private final SpringDriver entrance=new SpringDriver(v -> {arrival=v;scalePill();});
    private Bitmap previousArt;
    private String previousSong,previousArtist;
    private final SpringDriver slide=new SpringDriver(v -> {page=v;invalidate();});
    private final SpringDriver pressure=new SpringDriver(v -> {press=v;scalePill();invalidate();});
    private final SpringDriver playback=new SpringDriver(v -> {icon=v;invalidate();});
    private final SpringDriver track=new SpringDriver(v -> {
        mix=v;
        if (v==1) { previousArt=null;previousSong=previousArtist=null; }
        invalidate();
    });
    private VelocityTracker velocity;
    private View row;
    private int original, shifted;
    private float downX,downY,page,direction=1;
    private boolean ownsTouch, vertical;
    private boolean notifications,available,playing,dragging,cancelled;
    private Bitmap art;
    private String song="",artist="";
    private final TitleScroll titleScroll=new TitleScroll();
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
    }

    void attach() {
        host.root.addView(this,new FrameLayout.LayoutParams(Math.round(220*dp),Math.round(58*dp),Gravity.TOP|Gravity.LEFT));
    }

    int draws;
    int probeBits() { return (waiting?1:0) | (notifications?2:0) | (available?4:0) | (dragging?8:0); }
    String probe() {
        return "miniPage="+(notifications?"rows":"media")+" available="+available+" wait="+waiting
                +" drag="+dragging+" touch="+ownsTouch+" blend="+blending;
    }
    boolean parked() { return row!=null && row==host.mediaContainer && row.getLeft()==shifted; }
    int parkOffset() { return parked() ? shifted-original : 0; }
    void restore() {
        if (row!=null && row.getLeft()==shifted) row.offsetLeftAndRight(original-shifted);
        row=null;
    }

    private View fadingCard;
    private float originalAlpha;
    private boolean blending,waiting;
    void fadeCard(boolean active) {
        View card=active ? host.nativeCard : null;
        if (card!=fadingCard) {
            if (fadingCard!=null) fadingCard.setTransitionAlpha(originalAlpha);
            fadingCard=card;
            if (card!=null) originalAlpha=card.getTransitionAlpha();
        }
        if (card!=null) card.setTransitionAlpha(originalAlpha*
                (1-host.transition.amount*(1-ShadeMotion.playerAlpha(host.motion.open))));
    }
    private void pending(boolean pending) {
        if (waiting!=pending) {
            waiting=pending;
            setImportantForAccessibility(waiting ? IMPORTANT_FOR_ACCESSIBILITY_NO : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            if (waiting) {
                host.dock.resumeShortcuts();
                ownsTouch=dragging=false;
                cancelled=true;
                releaseTracker();
                pressure.cancel();press=0;scalePill();
            }
        }
    }

    // Do not bind new metadata, unpark the player or accept input during a
    // credential gesture. Only the already displayed pill can follow shortcuts.
    void holdCredential(boolean passwordVisible) {
        pending(true);
        float alpha=ShadeMotion.CompactCredential.alpha(passwordVisible,host.dock.shortcutAlpha());
        setAlpha(alpha);
        setVisibility(alpha>0 ? VISIBLE : INVISIBLE);
    }

    void bind(boolean park) {
        pending(!host.visible || host.changingPlayer());
        // Leave the native player on screen until the last frame of collapse.
        if (waiting || !park || host.entry.scene!=null) restore();
        else if (!parked()) {
            restore();
            row=host.mediaContainer;
            original=row.getLeft();
            shifted=host.root.getWidth()*2;
            row.offsetLeftAndRight(shifted-original);
        }
        setX(host.tablet.split ? host.tablet.center(host.root.getWidth())-getWidth()*.5f
                : (host.root.getWidth()-getWidth())*.5f);
        setY(host.dock.miniY(getHeight()));
        boolean has=waiting ? available : host.dock.hasRows();
        if (!has && notifications) select(false);
        boolean active=host.playback!=null && host.playback.getState()==PlaybackState.STATE_PLAYING;
        if (getVisibility()!=VISIBLE || available!=has || art!=host.image || playing!=active
                || !host.song.equals(song) || !host.artist.equals(artist) || badge!=host.dock.palette.controls(SystemColors.PILL).badge) {
            boolean shown=getVisibility()==VISIBLE && !blending && park;
            if (!shown || !host.song.equals(song) || !host.artist.equals(artist)) titleScroll.reset();
            if (shown && (!host.song.equals(song) || !host.artist.equals(artist) || host.tileChanged(art))) {
                previousSong=song;previousArtist=artist;previousArt=art;
                track.cancel();mix=0;
                track.to(0,1,MotionSpring.FADE);
            }
            if (!shown) { playback.cancel();icon=active?1:0; }
            else if (playing!=active) playback.to(icon,active?1:0,MotionSpring.DEFAULT);
            available=has; art=host.image; playing=active; song=host.song; artist=host.artist;
            badge=host.dock.palette.controls(SystemColors.PILL).badge;
            describe();
            invalidate();
        }
        // Drive both ends from one progress value, including a reversed tap.
        if (!park || blending || getVisibility()!=VISIBLE) {
            if (!blending) {
                entrance.cancel();
                pressure.cancel();press=0;
                arrival=park?1:0;
            }
            float t=park ? 1 : ShadeMotion.capsuleAlpha(host.motion.open)*host.transition.amount;
            setAlpha(t);
            if (!park && host.wallpaper && t>0 && !entrance.running() && arrival==0)
                entrance.move(0,1,MotionSpring.POP,false,0,0);
            if (!host.wallpaper) { entrance.cancel();arrival=t; }
            else if (park && !entrance.running()) arrival=1;
            scalePill();
            setVisibility(t>0 ? VISIBLE : INVISIBLE);
            blending=!park;
        }
        if (park) {
            ShadeMotion.CompactReturn handoff=host.miniReturn;
            float shortcut=host.dock.shortcutAlpha();
            setAlpha(handoff.alpha(host.pull,shortcut,android.os.SystemClock.uptimeMillis()));
            if (handoff.fading() && !waiting) postInvalidateOnAnimation();
        }
    }

    private void scalePill() {
        setScaleX((.76f+.24f*arrival)*(1-.066f*press));
        setScaleY((.72f+.28f*arrival)*(1-.11f*press));
    }

    void languageChanged() {
        describe();
        invalidate();
    }
    private void describe() {
        setContentDescription(notifications ? host.text.notificationAction(host.dock.miniRowsOpen(),0)
                : host.text.player(song,artist,available));
    }
    void hide() {
        titleScroll.reset();
        if (waiting) {
            waiting=false;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        }
        restore();
        fadeCard(false);
        if (getVisibility()!=VISIBLE && !blending) return;
        blending=false;
        slide.cancel();pressure.cancel();playback.cancel();track.cancel();entrance.cancel();
        releaseTracker();
        press=0;mix=1;previousArt=null;previousSong=previousArtist=null;
        page=0; notifications=false; dragging=false; ownsTouch=false; art=null;
        setVisibility(INVISIBLE);
    }
    void detach() { hide(); if (getParent()==host.root) host.root.removeView(this); }

    private void releaseTracker() {
        if (velocity!=null) { velocity.recycle();velocity=null; }
    }
    private void select(boolean next) { select(next,0); }
    private void select(boolean next,float speed) {
        host.entry.mark(next?"mini-to-rows":"mini-to-media");
        notifications=next;
        slide.move(page,next?1:0,MotionSpring.PAGE,false,0,speed);
        describe();
    }
    private boolean usable() {
        try {
            return !waiting && getAlpha()>.8f && host.visible && !host.closed && host.compact() && host.pull==0 && host.entry.locked()
                    && !host.bouncerShowing() && !host.entry.inQuickSettings();
        } catch (Throwable unavailable) { return false; }
    }
    @Override public boolean performClick() {
        super.performClick();
        if (!usable()) return false;
        host.entry.mark(notifications?"mini-tap-rows":"mini-expand");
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
            ownsTouch=isShown() && getAlpha()>.8f && (available || host.entry.scene!=null) && usable()
                    && host.dock.acceptsPillDown(event,event.getY())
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

    private float span() { return vertical ? getHeight() : getWidth()*.87f; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        float dx=event.getX()-downX,dy=event.getY()-downY;
        if (velocity!=null) velocity.addMovement(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!usable() || !host.dock.acceptsPillDown(event,getY()+event.getY())
                        || !DockGeometry.pillHit(event.getX(),event.getY(),getWidth(),getHeight(),dp)) return false;
                downX=event.getX();downY=event.getY();dragging=cancelled=false;
                releaseTracker();
                velocity=VelocityTracker.obtain();
                velocity.addMovement(event);
                pressure.press(press,true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.max(Math.abs(dx),Math.abs(dy))>slop) {
                    if (!available) { cancelled=true; break; }
                    // A tap must not freeze a settling page. Take over only after slop,
                    // retaining the axis and position of an interrupted swipe.
                    if (page<=.001f || page>=.999f) {
                        vertical=Math.abs(dy)>Math.abs(dx)*1.3f;
                        direction=((vertical?dy:dx)>0?-1:1)*(notifications?-1:1);
                    }
                    dragStart=Math.min(1,Math.max(0,page));
                    slide.cancel();
                    dragging=true;
                }
                if (dragging && !cancelled) {
                    float distance=vertical?dy:dx;
                    if (dragStart==0 || dragStart==1)
                        direction=(distance>0?-1:1)*(dragStart==1?-1:1);
                    page=ShadeMotion.dragPage(dragStart,-distance*direction/span());
                    invalidate();
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN: cancelled=true; break;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                pressure.press(press,false);
                float speed=0;
                if (velocity!=null && dragging) {
                    velocity.computeCurrentVelocity(1000);
                    float rate=(vertical ? velocity.getYVelocity() : velocity.getXVelocity())/span();
                    speed=Math.max(-7f,Math.min(7f,-direction*rate));
                }
                releaseTracker();
                if (cancelled || event.getActionMasked()!=MotionEvent.ACTION_UP || !usable()) select(notifications);
                else if (dragging) {
                    boolean next=available && ShadeMotion.snapPage(notifications,
                            dragStart,page,speed,Math.abs(vertical?dy:dx)/dp);
                    boolean flip=next!=notifications;
                    if (page<=0 && speed<0 || page>=1 && speed>0) speed*=.12f;
                    select(next,speed);
                    if (flip) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                } else if (page>.1f && page<.9f) {
                    select(page>=.5f && available);
                } else if (Math.abs(dx)<slop && Math.abs(dy)<slop) {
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

    private void drawNotificationPage(Canvas c,float w,DockColors colors) {
        float t=ShadeMotion.curve(host.dock.miniRowsProgress(),.04f,.96f);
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
        if (t<1) text(c,host.text.notifications,66,28-21*t,host.text==LockText.EN?14:16,w-114,ink|(Math.round(255*(1-t))<<24),true);
        if (t>0) text(c,host.text.collapse,66,49-21*t,16,w-114,ink|(Math.round(255*t)<<24),true);
        c.restore();
        c.save();
        c.translate(w-32,29-3*lift);
        c.rotate(180*t);
        paint.setStrokeWidth(2.2f);paint.setColor(colors.badge);
        paint.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(-6,3,0,-3,paint);c.drawLine(0,-3,6,3,paint);
        c.restore();
    }

    private void drawTitle(Canvas c,String value,float y,float width,int color,boolean scroll) {
        if (scroll) {
            paint.setTypeface(Typeface.create(Typeface.DEFAULT,650,false));
            paint.setTextSize(14);
            paint.setColor(color);
            float length=paint.measureText(value);
            int delay=titleScroll.frame(android.os.SystemClock.uptimeMillis(),length,width);
            if (delay>0) postInvalidateDelayed(delay);
            else if (delay==0) postInvalidateOnAnimation();
            if (length>width && width>0) {
                float baseline=y-(paint.ascent()+paint.descent())*.5f;
                c.save();
                c.clipRect(57,6,57+width,48);
                float x=57-titleScroll.offset;
                c.drawText(value,x,baseline,paint);
                if (x+titleScroll.stride<57+width) c.drawText(value,x+titleScroll.stride,baseline,paint);
                c.restore();
                return;
            }
        }
        text(c,value,57,y,14,width,color,true);
    }

    private void drawTrack(Canvas c,DockColors colors,float w,Bitmap bitmap,String title,
                           String subtitle,float opacity,float dy) {
        int alpha=Math.round(255*opacity);
        if (alpha==0) return;
        paint.setColor(colors.badge);paint.setAlpha(alpha);c.drawCircle(29,29,20,paint);
        if (bitmap!=null && !bitmap.isRecycled()) {
            int edge=Math.min(bitmap.getWidth(),bitmap.getHeight());
            int x=(bitmap.getWidth()-edge)/2,y=(bitmap.getHeight()-edge)/2;
            crop.set(x,y,x+edge,y+edge);
            frame.set(10,10,48,48);clip.reset();clip.addCircle(29,29,19,Path.Direction.CW);
            c.save();c.clipPath(clip);c.drawBitmap(bitmap,crop,frame,paint);c.restore();
        } else text(c,"♪",22,29,19,18,(colors.glyph&0xffffff)|(alpha<<24),true);
        c.save();
        c.clipRect(54,6,w-52,48);
        boolean scroll=host.scrollTitle && mix==1 && page==0 && !notifications && !dragging
                && !waiting && !blending && host.pull==0 && android.animation.ValueAnimator.areAnimatorsEnabled();
        if (!scroll) titleScroll.reset();
        drawTitle(c,title,(subtitle.isEmpty()?28:19)+dy,w-114,(colors.ink&0xffffff)|(alpha<<24),scroll);
        text(c,subtitle,57,36+dy,12,w-114,(colors.arrow&0xffffff)|(alpha<<24),false);
        c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        draws++;
        DockColors colors=host.dock.palette.controls(SystemColors.PILL);
        float w=getWidth()/dp;
        c.scale(dp,dp);
        float t=Math.min(1,Math.max(0,page));
        float stretch=4*t*(1-t);
        // Overshoot only within the content padding. Never expose the next page.
        float shift=t+Math.max(-.035f,Math.min(.035f,(page-t)*.55f));
        float radius=27-9*press+3*stretch;
        frame.set(1,2,w-1,56);
        paint.setStyle(Paint.Style.FILL);paint.setColor(colors.surface);
        c.drawRoundRect(frame,radius,radius,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.75f);paint.setColor(colors.rim);
        c.drawRoundRect(frame,radius,radius,paint);
        paint.setStyle(Paint.Style.FILL);
        clip.reset();clip.addRoundRect(frame,radius,radius,Path.Direction.CW);c.clipPath(clip);
        int save=c.save();
        c.translate(vertical?0:-direction*w*shift,vertical?-direction*58*shift:0);
        if (mix<1 && previousSong!=null)
            drawTrack(c,colors,w,previousArt,previousSong,previousArtist,1-mix,-10*mix);
        drawTrack(c,colors,w,art,song,artist,mix,10*(1-mix));
        c.save();c.translate(w-28,29);
        float morph=(float)Math.sin(icon*Math.PI);
        paint.setColor(colors.badge);
        c.drawRoundRect(-19,-19,19,19,19-6*morph,19-6*morph,paint);
        paint.setColor(colors.glyph);
        c.rotate(-10*morph);
        // Two adjoining halves of the play triangle separate into pause bars.
        glyph.reset();
        glyph.moveTo(-4-2*icon,-8+icon);
        glyph.lineTo(2-3.5f*icon,-4-3*icon);
        glyph.lineTo(2-3.5f*icon,4+3*icon);
        glyph.lineTo(-4-2*icon,8-icon);
        glyph.close();
        glyph.moveTo(2-.5f*icon,-4-3*icon);
        glyph.lineTo(8-2*icon,-7*icon);
        glyph.lineTo(8-2*icon,7*icon);
        glyph.lineTo(2-.5f*icon,4+3*icon);
        glyph.close();
        c.drawPath(glyph,paint);
        c.restore();
        if (t>0) {
            c.translate(vertical?0:direction*w,vertical?direction*58:0);
            drawNotificationPage(c,w,colors);
        }
        c.restoreToCount(save);
        if (available) {
            float mid=w*.5f;
            paint.setColor(colors.rim);c.drawRoundRect(mid-10,49,mid+10,51.5f,2,2,paint);
            paint.setColor(colors.badge);c.drawRoundRect(mid-10+11*t-3*stretch,49,mid-1+11*t+3*stretch,51.5f,2,2,paint);
        }
    }
}
