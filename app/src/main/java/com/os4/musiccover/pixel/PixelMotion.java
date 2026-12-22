package com.os4.musiccover.pixel;

import android.animation.ValueAnimator;
import android.os.SystemClock;
import android.graphics.Matrix;
import android.view.*;
import android.widget.TextView;

/** One clock for the card, artwork, switch and dock. Native scroll remains in charge of x. */
final class PixelMotion {
    static float artBlend(long elapsed) {
        return MotionSpring.blend(elapsed,ValueAnimator.getDurationScale());
    }
    private final PixelHost host;
    private final int[] pos=new int[2];
    private final SpringDriver toggle,returnToLock,fade;
    private float downY, downX, downExit;
    float exit;
    private boolean lifting;
    float open=1, sensor=1, offset;
    private float startX,startY;
    private boolean tracking,dragging;
    boolean sliding;
    private long centeredAt;
    private View candidate;
    private final PageSettle settle=new PageSettle();
    View centeredPage;
    private final int nextId,prevId,playId;
    private final Matrix bounceMatrix=new Matrix();
    private View accent;
    private final SpringDriver pulse=new SpringDriver(this::applyPulse);

    private void applyPulse(float phase) {
        View button=accent;
        if (button==null) return;
        Matrix current=button.getAnimationMatrix();
        if (current!=null && !current.isIdentity() && !current.equals(bounceMatrix)) {
            accent=null;
            return;
        }
        if (!pulse.running() || !button.isAttachedToWindow()) {
            if (bounceMatrix.equals(current)) button.setAnimationMatrix(null);
            accent=null;
            return;
        }
        bounceMatrix.setScale(1-.17f*phase,1-.24f*phase,button.getWidth()/2f,button.getHeight()/2f);
        button.setAnimationMatrix(bounceMatrix);
    }

    private void clearPulse() {
        pulse.cancel();
        applyPulse(0);
    }

    private void bounce(int id) {
        clearPulse();
        View button=centeredPage.findViewById(id);
        if (button==null || button.getAnimationMatrix()!=null) return;
        accent=button;
        pulse.move(0,0,MotionSpring.POP,false,0,30);
    }
    private int tapped;

    PixelMotion(PixelHost owner) {
        host=owner;
        returnToLock=new SpringDriver(v -> {
            exit=v;
            host.updateLyrics();
        });
        nextId=host.id("actionNext");
        prevId=host.id("actionPrev");
        playId=host.id("actionPlayPause");
        toggle=new SpringDriver(v -> {
            open=v;
            host.coverSwitch.invalidate();
            host.updateLyrics();
        });
        fade=new SpringDriver(v -> {
            sensor=v;
            host.root.invalidate();
        });
    }
    static float range(float x,float a,float b) {
        return ShadeMotion.curve(x,a,b);
    }
    void expand(boolean show) {
        if (host.compactEnabled && !show) host.dock.foldForMini();
        host.backdrop.touch(false);
        host.wallpaper=!show;
        host.fingerDown=false;
        if (show) {
            host.wordsPage=false;
            if (open==0) host.backdrop.resetPage();
        }
        host.backdrop.present(show && !host.dock.rowsOpen());
        toggle.to(open,show?1:0,MotionSpring.SLOW);
    }
    void reset() {
        clearPulse();
        tracking=dragging=sliding=lifting=false;
        returnToLock.cancel();
        exit=0;
        settle.reset();
        candidate=centeredPage=null; centeredAt=0; offset=0; tapped=0;
        toggle.cancel();
        fade.cancel();
        sensor=1;open=host.wallpaper?0:1;
        host.backdrop.resetPage();
    }
    private boolean hits(int id,MotionEvent e) {
        if (id==0 || centeredPage==null) return false;
        View button=centeredPage.findViewById(id);
        return button!=null && button.isEnabled() && button.getGlobalVisibleRect(host.bounds)
            && host.bounds.contains((int)e.getX(),(int)e.getY());
    }

    void observe(MotionEvent e) {
        int action=e.getActionMasked();
        if (!host.wallpaper) {
            if (action==MotionEvent.ACTION_DOWN) {
                downExit=exit;
                returnToLock.cancel();
                downY=e.getY(); downX=e.getX();
                float inset=(host.entry.scene==null ? 80 : 20)*host.backdrop.dp;
                lifting=downY>host.stageTop && downY<host.root.getHeight()-inset
                        && (host.entry.scene==null || !host.dock.rowsOpen());
            } else if (lifting && action==MotionEvent.ACTION_MOVE && e.getPointerCount()==1) {
                float distance=downY-e.getY();
                if (Math.abs(distance)>Math.abs(e.getX()-downX)) {
                    float drag=range(Math.abs(distance),12*host.backdrop.dp,host.root.getHeight()*.18f);
                    exit=distance>0 ? downExit+(1-downExit)*drag : downExit*(1-drag);
                    host.updateLyrics();
                }
            }
            if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL || e.getPointerCount()!=1) {
                lifting=false;
                if (exit>0) {
                    returnToLock.move(exit,0,MotionSpring.FADE,true,exit>.6f?100:0,0);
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
                tapped=hits(nextId,e)?nextId:hits(prevId,e)?prevId:hits(playId,e)?playId:0;
            }
        } else if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL || e.getPointerCount()!=1) {
            if (tracking && !dragging && tapped!=0 && action==MotionEvent.ACTION_UP
                    && hits(tapped,e)) {
                if (tapped!=playId) host.track.tap(tapped==nextId?1:-1,SystemClock.uptimeMillis());
                if (!host.wallpaper && e.getEventTime()-e.getDownTime()<450) bounce(tapped);
            }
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
        if (active) clearPulse();
        fade.to(sensor,active?0:1,active?MotionSpring.EFFECT:MotionSpring.FADE);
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
