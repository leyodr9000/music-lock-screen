package com.os4.musiccover.pixel;

import android.animation.ValueAnimator;
import android.os.SystemClock;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

/** One clock for the card, artwork, switch and dock. Native scroll remains in charge of x. */
final class PixelMotion {
    static final int ART_MS=390;
    private final PixelHost host;
    private final int[] pos=new int[2];
    private final ValueAnimator toggle=new ValueAnimator();
    private final ValueAnimator returnToLock=new ValueAnimator();
    private float downY, downX;
    float exit;
    private boolean lifting;
    private final ValueAnimator fade=new ValueAnimator();
    private static final PathInterpolator IN=new PathInterpolator(.24f,.02f,.18f,1f);
    private static final PathInterpolator OUT=new PathInterpolator(.28f,0,.21f,1f);
    float open=1, sensor=1, offset;
    private float startX,startY;
    private boolean tracking,dragging;
    boolean sliding;
    private long centeredAt;
    private View candidate;
    private final PageSettle settle=new PageSettle();
    View centeredPage;
    private final int nextId,prevId;
    private int tapped;

    PixelMotion(PixelHost owner) {
        host=owner;
        returnToLock.setInterpolator(OUT);
        returnToLock.addUpdateListener(a -> {
            exit=(float)a.getAnimatedValue();
            host.updateLyrics();
        });
        nextId=host.id("actionNext");
        prevId=host.id("actionPrev");
        toggle.addUpdateListener(a -> {
            open=(float)a.getAnimatedValue();
            host.coverSwitch.invalidate();
            host.updateLyrics();
        });
        fade.setInterpolator(IN);
        fade.addUpdateListener(a -> {
            sensor=(float)a.getAnimatedValue();
            host.root.invalidate();
        });
    }
    static float range(float x,float a,float b) {
        return ShadeMotion.curve(x,a,b);
    }
    void expand(boolean show) {
        if (host.compactEnabled && !show) host.dock.foldForMini();
        host.wallpaper=!show;
        host.fingerDown=false;
        if (show) host.wordsPage=false;
        toggle.cancel();
        float goal=show?1:0;
        toggle.setFloatValues(open,goal);
        toggle.setDuration((long)((show?520:440)*Math.sqrt(Math.abs(goal-open))));
        toggle.setInterpolator(show?IN:OUT);
        toggle.start();
    }
    void reset() {
        tracking=dragging=sliding=lifting=false;
        returnToLock.cancel();
        exit=0;
        settle.reset();
        candidate=centeredPage=null; centeredAt=0; offset=0; tapped=0;
        if (toggle.isStarted()) toggle.cancel();
        if (fade.isStarted()) fade.cancel();
        sensor=1;open=host.wallpaper?0:1;
    }
    private boolean hits(int id,MotionEvent e) {
        if (id==0 || centeredPage==null) return false;
        View button=centeredPage.findViewById(id);
        return button!=null && button.isEnabled() && button.getGlobalVisibleRect(host.bounds)
            && host.bounds.contains((int)e.getX(),(int)e.getY());
    }

    void observe(MotionEvent e) {
        int action=e.getActionMasked();
        if (host.entry.scene==null && !host.wallpaper) {
            if (action==MotionEvent.ACTION_DOWN) {
                returnToLock.cancel();
                downY=e.getY(); downX=e.getX();
                lifting=downY>host.stageTop && downY<host.root.getHeight()-80*host.backdrop.dp;
            } else if (lifting && action==MotionEvent.ACTION_MOVE && e.getPointerCount()==1) {
                float distance=downY-e.getY();
                if (distance>Math.abs(e.getX()-downX)) {
                    exit=range(distance,12*host.backdrop.dp,host.root.getHeight()*.18f);
                    host.updateLyrics();
                }
            }
            if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL || e.getPointerCount()!=1) {
                lifting=false;
                if (exit>0) {
                    returnToLock.setStartDelay(exit>.6f ? 100 : 0);
                    returnToLock.setFloatValues(exit,0);
                    returnToLock.setDuration(225);
                    returnToLock.start();
                }
            }
        }
        if (action==MotionEvent.ACTION_DOWN) {
            dragging=false;
            tracking=host.nativeCard!=null && host.nativeCard.getGlobalVisibleRect(host.bounds)
                    && host.bounds.contains((int)e.getX(),(int)e.getY());
            tapped=0;
            if (tracking) {
                startX=e.getX();startY=e.getY();
                tapped=hits(nextId,e)?1:hits(prevId,e)?-1:0;
            }
        } else if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL || e.getPointerCount()!=1) {
            if (tracking && !dragging && tapped!=0 && action==MotionEvent.ACTION_UP
                    && hits(tapped>0?nextId:prevId,e))
                host.track.tap(tapped,SystemClock.uptimeMillis());
            if (dragging) host.root.postInvalidateOnAnimation();
            tracking=dragging=false;
        } else if (tracking && action==MotionEvent.ACTION_MOVE) {
            float dx=Math.abs(e.getX()-startX),dy=Math.abs(e.getY()-startY);
            if (dx>8*host.backdrop.dp && dx>dy*1.25f) dragging=true;
        }
    }
    private void slide(boolean active) {
        if (sliding==active) return;
        sliding=active;
        fade.cancel();
        fade.setFloatValues(sensor,active?0f:1f);
        fade.setDuration(active?125:215);
        fade.start();
    }

    // A partially clipped label is not a session change. Track the nearest *page*,
    // including translations applied by Android when overscrolling the first card.
    TextView page() {
        if (!(host.nativeCard instanceof ViewGroup)) return null;
        ViewGroup carousel=(ViewGroup)host.nativeCard;
        if (!(carousel.getChildAt(0) instanceof ViewGroup)) return null;
        ViewGroup strip=(ViewGroup)carousel.getChildAt(0);
        View viewport=host.mediaContainer;
        viewport.getLocationInWindow(pos);
        int left=pos[0];
        if (viewport.getParent() instanceof View) {
            ((View)viewport.getParent()).getLocationInWindow(pos);
            left=pos[0]+viewport.getLeft();
        }
        int distance=Integer.MAX_VALUE;
        View nearest=null;
        for (int i=0;i<strip.getChildCount();i++) {
            View v=strip.getChildAt(i);
            if (v.getVisibility()!=View.VISIBLE || v.getWidth()==0) continue;
            v.getLocationInWindow(pos);
            int x=pos[0]-left;
            if (Math.abs(x)<Math.abs(distance)) { distance=x; nearest=v; }
        }
        long now=SystemClock.uptimeMillis();
        if (nearest==null) { offset=0; settle.reset(); slide(false); return null; }
        offset=distance;
        boolean moving=Math.abs(distance)>Math.max(2f,host.backdrop.dp);
        // SystemUI may remove a media session while the shade is detached.
        // Its LinearLayout can keep the former child positions after wakeup.
        // Request a fresh layout before falling back to a native scroll.
        if (moving && !tracking && host.pull==0) {
            PageSettle.Action action=settle.check(nearest,distance,carousel.getWidth(),now);
            switch (action) {
                case LAYOUT:
                    strip.requestLayout();
                    carousel.requestLayout();
                    break;
                case ALIGN:
                    carousel.scrollBy(distance,0);
                    break;
                case RELEASE:
                    // A static translation is not a swipe. Never leave the
                    // physical fingerprint affordance hidden indefinitely.
                    moving=false;
                    break;
                case WAIT:
                    break;
            }
            if (moving) host.root.postInvalidateOnAnimation();
        } else settle.reset();
        if (moving && host.visible) {
            candidate=null; centeredAt=0;
            slide(true);
        } else if (sliding) {
            if (candidate!=nearest || dragging) {
                candidate=nearest;
                centeredAt=now;
            }
            if (!dragging && now-centeredAt>=48) slide(false);
            else if (!dragging) host.root.postInvalidateOnAnimation();
        }
        if (sliding) return null;
        if (nearest!=centeredPage) {
            centeredPage=nearest;
            host.resetTrack();
        }
        View label=nearest.findViewById(host.titleId);
        return label instanceof TextView && label.isShown() ? (TextView)label : null;
    }
}
