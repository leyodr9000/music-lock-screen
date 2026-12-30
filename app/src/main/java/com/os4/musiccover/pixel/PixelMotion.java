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
    private boolean tracking,dragging,hidingSensor;
    boolean sliding;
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
        tracking=dragging=sliding=lifting=hidingSensor=false;
        returnToLock.cancel();
        exit=0;
        settle.reset();
        centeredPage=null; offset=0; tapped=0;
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
        observeCard(e,true);
        int action=e.getActionMasked();
        if (!host.wallpaper) {
            if (action==MotionEvent.ACTION_DOWN) {
                downExit=exit;
                returnToLock.cancel();
                downY=e.getY(); downX=e.getX();
                float inset=(host.entry.scene==null ? 80 : 20)*host.backdrop.dp;
                lifting=downY>host.stageTop && downY<host.root.getHeight()-inset
                        && (!host.tablet.split || downX>=host.tablet.left && downX<host.tablet.right)
                        && (host.entry.scene==null || !host.dock.rowsOpen());
            } else if (dragging) {
                lifting=false;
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
    }

    void cancelCardTouch() {
        if (tracking && sliding) host.root.postInvalidateOnAnimation();
        tracking=dragging=false;
        tapped=0;
    }

    // On an excluded card only observe the pointer lifetime. SystemUI keeps
    // its normal dispatch, including all transport controls and fling physics.
    void observeCard(MotionEvent e,boolean feedback) {
        int action=e.getActionMasked();
        if (action==MotionEvent.ACTION_DOWN) {
            dragging=false;
            int x=(int)e.getX(),y=(int)e.getY();
            tracking=host.entry.scene==null
                    ? host.nativeCard!=null && host.nativeCard.getGlobalVisibleRect(host.bounds)
                        && host.bounds.contains(x,y)
                    : host.hasExclusions() && host.sceneBounds.contains(x,y-host.entry.scene.applied());
            tapped=0;
            if (tracking) {
                settle.reset();
                startX=e.getX();startY=e.getY();
                if (feedback) tapped=hits(nextId,e)?nextId:hits(prevId,e)?prevId:hits(playId,e)?playId:0;
            }
        } else if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
            if (feedback && tracking && !dragging && tapped!=0 && action==MotionEvent.ACTION_UP
                    && hits(tapped,e)) {
                if (tapped!=playId) {
                    long now=SystemClock.elapsedRealtime();
                    host.entry.journal.expand(now);
                    host.entry.journal.event(now,tapped==nextId?"tap next":"tap previous",false);
                    host.track.tap(tapped==nextId?1:-1,SystemClock.uptimeMillis());
                }
                if (!host.wallpaper && e.getEventTime()-e.getDownTime()<450) bounce(tapped);
            }
            cancelCardTouch();
        } else if (e.getPointerCount()!=1) {
            tapped=0;
        } else if (tracking && action==MotionEvent.ACTION_MOVE) {
            float dx=Math.abs(e.getX()-startX),dy=Math.abs(e.getY()-startY);
            if (!dragging && dx>8*host.backdrop.dp && dx>dy*1.25f) {
                dragging=true;
                // A fast fling may cross a whole page between pre-draws.
                if (host.hasExclusions()) slide(true,false);
            }
        }
    }
    private void slide(boolean active,boolean stalled) {
        if (active && !sliding) clearPulse();
        sliding=active;
        boolean hide=active && !stalled && host.visible && host.entry.scene==null;
        if (hidingSensor==hide) return;
        hidingSensor=hide;
        fade.to(sensor,hide?0:1,hide?MotionSpring.EFFECT:MotionSpring.FADE);
    }

    // View supplies the actual page and x. Scene supplies a session and index.
    boolean waitingForCenter(Object page,int position,long now) {
        if (!sliding) return false;
        if (tracking) return true;
        if (settle.centered(page,position,now)) {
            slide(false,false);
            settle.reset();
        } else host.root.postInvalidateOnAnimation();
        return sliding;
    }

    // A partially clipped label is not a session change. Track the nearest *page*,
    // including translations applied by Android when overscrolling the first card.
    TextView page() {
        if (!(host.nativeCard instanceof ViewGroup)) return null;
        ViewGroup carousel=(ViewGroup)host.nativeCard;
        if (!(carousel.getChildAt(0) instanceof ViewGroup)) return null;
        ViewGroup strip=(ViewGroup)carousel.getChildAt(0);
        // The clock's media host can have horizontal padding on large screens.
        View viewport=host.tablet.split ? carousel : host.mediaContainer;
        viewport.getLocationInWindow(pos);
        int left=pos[0];
        if (!host.tablet.split && viewport.getParent() instanceof View) {
            ((View)viewport.getParent()).getLocationInWindow(pos);
            left=pos[0]+viewport.getLeft();
        }
        int distance=Integer.MAX_VALUE;
        View nearest=null;
        boolean before=false,after=false;
        for (int i=0;i<strip.getChildCount();i++) {
            View v=strip.getChildAt(i);
            if (v.getVisibility()!=View.VISIBLE || v.getWidth()==0) continue;
            v.getLocationInWindow(pos);
            int x=pos[0]-left;
            if (Math.abs(x)<Math.abs(distance)) { distance=x; nearest=v; }
            if (x<0) before=true;
            if (x>0) after=true;
        }
        long now=SystemClock.uptimeMillis();
        if (nearest==null) { offset=0; settle.reset(); slide(false,false); return null; }
        offset=distance;
        boolean moving=Math.abs(distance)>Math.max(2f,host.backdrop.dp);
        boolean stalled=false;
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
                    // Restore the sensor and stop polling a stationary strip.
                    // A timeout between two pages is never a landing.
                    stalled=true;
                    moving=before && after && host.hasExclusions() && !host.mini.parked();
                    break;
                case WAIT:
                    break;
            }
            if (!stalled) host.root.postInvalidateOnAnimation();
        } else settle.resetRecovery();
        if (moving && (host.visible || !host.enabled && host.hasExclusions())) {
            settle.interrupt();
            slide(true,stalled);
            return null;
        }
        if (waitingForCenter(nearest,distance,now)) return null;
        if (nearest!=centeredPage) {
            centeredPage=nearest;
            host.resetTrack();
        }
        View label=nearest.findViewById(host.titleId);
        return label instanceof TextView && label.isShown() ? (TextView)label : null;
    }
}
