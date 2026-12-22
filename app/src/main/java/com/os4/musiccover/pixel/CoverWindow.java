package com.os4.musiccover.pixel;

/** The artwork crop never changes the gesture area or the lyric layout. */
final class CoverWindow {
    float left,top,edge,start,end;

    int columnLeft,columnWidth;

    // A rotated phone has very little vertical room. A tablet or unfolded
    // lockscreen can keep a full media column alongside the clock instead.
    static boolean supported(int width,int height,float dp) {
        return width<=height || height>=600*dp;
    }

    boolean column(int width,int left,int right,float dp) {
        int span=right-left;
        boolean constrained=width>=600*dp && left>=0 && right<=width
                && span>=180*dp && span<=width*.72f;
        int x=constrained ? left : 0;
        int w=constrained ? span : width;
        boolean changed=x!=columnLeft || w!=columnWidth;
        columnLeft=x;
        columnWidth=w;
        return changed;
    }

    boolean hit(float x) {
        return x>columnLeft+columnWidth*.08f && x<columnLeft+columnWidth*.92f;
    }

    static float height(float value) {
        return Float.isFinite(value) ? Math.max(.5f,Math.min(1f,value)) : 1f;
    }

    void fit(float width,float upper,float lower,boolean square,float scale,float bias) {
        float room=lower-upper;
        float size=height(scale);
        edge=square ? Math.min(width*.85f,room*.96f)*size : width;
        left=(width-edge)*.5f;
        float center=(upper+lower)*.5f;
        if (square) {
            start=top=center-edge*.5f;
            end=start+edge;
            return;
        }
        // Preserve the original default as center. Use all available pan
        // travel in each direction without cutting a strip out of the image.
        float value=Float.isFinite(bias) ? Math.max(0f,Math.min(1f,bias)) : .34f;
        float pan=(value-.34f)/(value<.34f?.34f:.66f);
        float visible=Math.min(room,edge)*size;
        center+=Math.max(0f,room-edge)*.5f*pan;
        start=center-visible*.5f;
        end=center+visible*.5f;
        top=center-edge*.5f+(edge-visible)*.5f*pan;
    }
}
