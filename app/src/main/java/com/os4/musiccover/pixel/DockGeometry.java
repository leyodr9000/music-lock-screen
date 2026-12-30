package com.os4.musiccover.pixel;

import com.os4.musiccover.PlayerPlacement;

final class DockGeometry {
    static float rowAlpha(float progress) {
        return 1-PixelMotion.range(progress,.09f,.36f)+PixelMotion.range(progress,.44f,.74f);
    }
    // One envelope for both touch targets (60dp notification / 58dp mini).
    // Keep the resting slot independent of the reveal animation and of the
    // media card it constrains, so neither can push the other back next frame.
    static final class PillSlot {
        final PlayerPlacement range=new PlayerPlacement();
        float center, maxCenter;
        int cardLimit;
        int touchBottom=Integer.MAX_VALUE;
        boolean above;

        // Mandatory gestures own new touches, not the pixels behind them.
        // Auto keeps 48dp of the smaller pill hittable above that band. Its top
        // is 1dp inside the 60dp slot and its hit shape starts another 2dp in.
        int bottomInset(int height,float dp,int navigation,int gestures) {
            touchBottom=height-Math.max(navigation,gestures);
            int allowance=(int)Math.floor((60-1-2-48)*dp);
            return Math.max(navigation,gestures-allowance);
        }

        boolean acceptsDown(float rootY) {
            return rootY<touchBottom;
        }

        void measure(int width,int height,float dp,float preferred,int inset,
                     int left,int top,int right,int bottom) {
            measure(width,height,dp,preferred,inset,left,top,right,bottom,0,-1);
        }

        void measure(int width,int height,float dp,float preferred,int inset,
                     int left,int top,int right,int bottom,int minTop,int margin) {
            measure(width,height,dp,preferred,inset,left,top,right,bottom,minTop,margin,inset);
        }

        void measure(int width,int height,float dp,float preferred,int inset,
                     int left,int top,int right,int bottom,int minTop,int margin,int manualInset) {
            float half=Math.round(60*dp)*.5f;
            int gap=Math.round(12*dp);
            float lowest=height-Math.max(inset,manualInset)-half;
            center=Math.min(preferred,lowest);
            float reach=110*dp+gap;
            boolean overlaps=right>left && right>width*.5f-reach && left<width*.5f+reach
                    && top>0 && top<height && bottom>top;
            if (overlaps) {
                float upper=top-gap-half, lower=bottom+gap+half;
                if (lower>lowest) center=Math.min(center,upper);
                else if (center>upper) center=Math.max(center,lower);
            }
            range.measurePill(width,height,dp,overlaps?top:0,overlaps?bottom:0,
                    manualInset,minTop,Math.round(center-half));
            if (margin>=0) {
                center=range.top(margin)+half;
                lowest=height-manualInset-half;
            }
            // Only Auto has a ceiling at the entry icon. In manual mode even
            // the reveal animation must start at the selected position.
            above=margin<0 && overlaps && center<top;
            maxCenter=above ? Math.min(lowest,top-gap-half) : lowest;
            cardLimit=(int)Math.floor(center-half-10*dp);
        }

        float y(int viewHeight,float lift) {
            return Math.min(maxCenter,center+lift)-viewHeight*.5f;
        }
    }

    static boolean showCover(int previous,int selected,int lastChoice,int choice) {
        return previous>=0 && (selected==0 || selected==1) && (previous!=selected || lastChoice!=choice);
    }

    // Only the right-hand control toggles playback. The cover belongs to the title.
    static boolean playButton(float x,float y,float width,float height,float dp) {
        float dx=x-(width-28*dp),dy=y-height*.5f;
        float radius=24*dp;
        return dx*dx+dy*dy<=radius*radius;
    }

    static boolean pillHit(float x,float y,float width,float height,float dp) {
        float r=height*.5f-2*dp;
        if (r<=0 || width<height) return false;
        float dx=x-Math.max(r+dp,Math.min(width-r-dp,x)),dy=y-height*.5f;
        return dx*dx+dy*dy<=r*r;
    }

    static boolean upgrade(int edge,int width,int height) {
        return width<=4096 && height<=4096 && Math.min(width,height)>edge;
    }

    // A locked shade can hide both shortcuts before the media card disappears.
    // Reuse the last measured row only during the brief gap in the same layout.
    static final class ShortcutRow {
        private int width, height;
        private long until;
        private float measured;

        void resume(long now) {
            // The shade may have been open for minutes. Start the grace
            // period on return, not when SystemUI last drew the shortcuts.
            if (measured>0) until=now+500;
        }

        float resolve(int w,int h,int left,int right,float fallback,long now) {
            if (width!=w || height!=h) {
                measured=0;
                until=0;
            }
            float row=center(h,left,right,-1);
            if (row>=0) {
                width=w;
                height=h;
                measured=row;
                until=now+500;
            }
            if (now<until) return measured;
            measured=0;
            return fallback;
        }
    }

    static float center(int height,int left,int right,float fallback) {
        boolean l=left>height*.72f && left<height;
        boolean r=right>height*.72f && right<height;
        if (l && r) return (left+right)*.5f;
        return l ? left : r ? right : fallback;
    }
}
