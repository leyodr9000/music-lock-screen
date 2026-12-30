package com.os4.musiccover.pixel;

import android.graphics.Rect;
import android.graphics.Outline;
import android.view.ViewOutlineProvider;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import java.lang.reflect.Method;
import java.util.ArrayList;

/** Only observes touches. SystemUI owns the swipe, falsing checks and dismissal. */
final class HalfScreenRows {
    private final ArrayList<View> rounded=new ArrayList<>();
    private final ArrayList<Arrival> arrivals=new ArrayList<>();
    private int clips;
    private final Rect bounds=new Rect();
    private Method round;
    private Object source;
    private boolean attempted,unsupported;
    private View pressed;
    private float downX,downY;
    private long emptySince=-1;
    private int sequence;
    private String lastSwipe="none";

    String diagnostics() {
        return " rowCorners="+(unsupported ? "unsupported" : attempted ? "native" : "idle")
                +" rowClips="+clips+" swipes="+sequence+" lastSwipe="+lastSwipe;
    }

    // SystemUI animates the background from a square even with a native
    // roundness request. Clip just that child until the animation settles.
    // Its measured height includes invisible expanded content.
    private static final class Arrival extends ViewOutlineProvider {
        final View row,background;
        final Method height;
        final ViewOutlineProvider previous;
        final float radius;
        int actual;
        long since=-1;
        boolean owned,disabled,waiting;
        float originalAlpha;

        // The first geometry can be the expanded measurement. SystemUI
        // publishes the clipped height after our pre-draw in the same frame.
        // Hold a new row through that pass, including invisible -> visible.
        void waitForLayout(boolean wait) {
            if (wait==waiting) return;
            if (wait) {
                originalAlpha=row.getTransitionAlpha();
                row.setTransitionAlpha(0f);
            } else if (row.getTransitionAlpha()==0f) {
                row.setTransitionAlpha(originalAlpha);
            }
            waiting=wait;
        }

        Arrival(View row, View bg, Method height) {
            this.row=row;
            background=bg;
            this.height=height;
            previous=bg.getOutlineProvider();
            radius=28*bg.getResources().getDisplayMetrics().density;
        }

        @Override public void getOutline(View v,Outline out) {
            int h=Math.min(actual,v.getHeight());
            out.setRoundRect(0,0,v.getWidth(),Math.max(0,h),Math.min(radius,Math.max(0,h)*.5f));
            out.setAlpha(0);
        }

        void clear() {
            waitForLayout(false);
            if (owned && background.getOutlineProvider()==this) {
                background.setClipToOutline(false);
                background.setOutlineProvider(previous);
            }
            owned=false;
        }

        boolean update(long now, boolean touching, boolean open) {
            if (disabled) return false;
            boolean visible=row.getVisibility()==View.VISIBLE && row.getAlpha()>=.02f;
            boolean hold=ShadeMotion.waitForHeight(open,touching,visible,since>=0);
            waitForLayout(hold);
            if (hold && visible) row.postInvalidateOnAnimation();
            if (!visible) {
                since=-1;
                if (owned) return false;
            } else if (since<0) since=now;
            if (touching || since>=0 && now-since>=180) { clear(); return false; }
            if (owned && background.getOutlineProvider()!=this) {
                waitForLayout(false);
                disabled=true;
                return false;
            }
            if (!owned && (background.getClipToOutline() || background.getOutlineProvider()!=previous)) return false;
            try {
                int h=(Integer)height.invoke(background);
                if (h<=0) h=background.getHeight();
                if (h!=actual) { actual=h; if (owned) background.invalidateOutline(); }
                if (!owned && actual>0) {
                    background.setOutlineProvider(this);
                    background.setClipToOutline(true);
                    owned=true;
                    return true;
                }
            } catch (Throwable unavailable) { clear(); disabled=true; }
            return false;
        }
    }

    private void prepareBackground(View row) {
        if (!(row instanceof ViewGroup group)) return;
        for (int i=0;i<group.getChildCount();i++) {
            View child=group.getChildAt(i);
            if (!child.getClass().getName().endsWith(".NotificationBackgroundView")) continue;
            try {
                Method height=PixelReflect.methodStartingWith(child.getClass(),"getActualHeight",int.class);
                arrivals.add(new Arrival(row,child,height));
            } catch (ReflectiveOperationException ignored) {}
            return;
        }
    }

    // PixelOS merges independent roundness requests. Drop only our source
    // when closing the half panel, leaving grouping and shade outlines intact.
    void round(View row) {
        if (unsupported || rounded.contains(row)) return;
        try {
            if (!attempted) {
                attempted=true;
                ClassLoader loader=row.getClass().getClassLoader();
                String pkg="com.android.systemui.statusbar.notification.";
                Class<?> paramType;
                try {
                    paramType=loader.loadClass(pkg+"SourceType$Companion$from$1");
                    source=paramType.getMethod("from",String.class).invoke(null,"MusicLockScreen");
                    round=loader.loadClass(pkg+"Roundable").getMethod("requestRoundness",
                            float.class,float.class,paramType,boolean.class);
                } catch (ClassNotFoundException | NoSuchMethodException unoptimized) {
                    paramType=loader.loadClass(pkg+"SourceType");
                    try {
                        source=paramType.getMethod("from",String.class).invoke(null,"MusicLockScreen");
                    } catch (NoSuchMethodException companion) {
                        Class<?> companionType=loader.loadClass(pkg+"SourceType$Companion");
                        Object instance=PixelReflect.field(paramType,"Companion").get(null);
                        source=companionType.getMethod("from",String.class).invoke(instance,"MusicLockScreen");
                    }
                    round=loader.loadClass(pkg+"Roundable").getMethod("requestRoundness",
                            float.class,float.class,paramType,boolean.class);
                }
            }
            if (source==null || !round.getDeclaringClass().isInstance(row)) return;
            rounded.add(row);
            round.invoke(row,1f,1f,source,false);
            prepareBackground(row);
        } catch (Throwable ignored) {
            unsupported=true;
            release(null);
        }
    }

    void updateCorners(long now,boolean open) {
        for (int i=0;i<arrivals.size();i++) {
            Arrival a=arrivals.get(i);
            if (a.update(now,pressed==a.row,open)) clips++;
        }
    }

    void release(ViewGroup retained) {
        for (int i=arrivals.size()-1;i>=0;i--) {
            Arrival a=arrivals.get(i);
            if (retained!=null && a.row.getParent()==retained) continue;
            arrivals.remove(i);
            a.clear();
        }
        for (int i=rounded.size()-1;i>=0;i--) {
            View row=rounded.get(i);
            if (retained!=null && row.getParent()==retained) continue;
            rounded.remove(i);
            try { round.invoke(row,0f,0f,source,false); }
            catch (Throwable ignored) { unsupported=true; }
        }
    }

    void reset() {
        release(null);
        pressed=null;
        emptySince=-1;
    }

    boolean dragging() { return pressed!=null; }

    // During dismiss/replace both the outgoing row and its successor may
    // report alpha zero. Do not collapse the panel under an active swipe.
    boolean waitForRow(boolean has,long now) {
        if (has) { emptySince=-1; return false; }
        if (emptySince<0) emptySince=now;
        return ShadeMotion.keepRows(pressed!=null,now-emptySince);
    }

    boolean observe(MotionEvent e,ViewGroup stack,float dp) {
        int action=e.getActionMasked();
        if (action==MotionEvent.ACTION_DOWN) {
            pressed=null;
            downX=e.getRawX();
            downY=e.getRawY();
            for (int i=stack.getChildCount()-1;i>=0;i--) {
                View child=stack.getChildAt(i);
                if (child.getClass().getName().endsWith("NotificationRow")
                        && child.isShown() && child.getAlpha()>.02f && child.getGlobalVisibleRect(bounds)
                        && bounds.contains((int)downX,(int)downY)) {
                    pressed=child;
                    break;
                }
            }
        }
        if (pressed==null) return false;
        if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL || e.getPointerCount()>1) {
            View row=pressed;
            pressed=null;
            float dx=Math.abs(e.getRawX()-downX),dy=Math.abs(e.getRawY()-downY);
            if (action==MotionEvent.ACTION_UP && dx>dy && dx>12*dp) {
                int attempt=++sequence;
                String policy="unknown";
                try {
                    Object allowed=row.getClass().getMethod("canViewBeDismissed").invoke(row);
                    policy=Boolean.TRUE.equals(allowed) ? "allowed" : "restricted";
                } catch (Throwable ignored) {}
                String start=policy+(dx>row.getWidth()*.5f ? "/long" : "/short");
                lastSwipe=start+"/pending";
                stack.postDelayed(() -> {
                    if (sequence==attempt)
                        lastSwipe=start+(row.isAttachedToWindow() && row.getParent()==stack ? "/retained" : "/removed");
                },650);
            }
        }
        return true;
    }
}
