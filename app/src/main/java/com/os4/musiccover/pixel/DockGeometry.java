package com.os4.musiccover.pixel;

final class DockGeometry {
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
