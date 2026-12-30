package com.os4.musiccover.pixel;

/** A lock-only media column and an independent notification column. Coordinates
 * are local to the shade window. Never infer the media side from locale. */
final class TabletLayout {
    boolean split;
    int left,right,cardTop,cardBottom,top,bottom;

    static boolean landscape(int width,int height,float dp) {
        return width>height && height>=600*dp;
    }

    boolean bind(int w,int h,float dp,int x,int y,int end,int base) {
        int width=end-x;
        split=landscape(w,h,dp) && x>=0 && end<=w && width>=258*dp
                && (end<=w/2+dp || x>=w/2-dp)
                && y>=0 && base<=h && base-y>=72*dp;
        if (split) {
            left=x; right=end; cardTop=y; cardBottom=base;
        } else top=bottom=0;
        return split;
    }

    int center(int width) { return split ? (left+right)/2 : width/2; }

    // The clock and its weather live above the native player. Never offset
    // their parent to make room or take space from the adjacent notification list.
    void fit(int height,float dp,int inset,int sensorLeft,int sensorTop,int sensorRight) {
        int gap=Math.round(12*dp);
        top=cardBottom+gap;
        int end=height-Math.max(Math.round(92*dp),inset+gap);
        if (sensorLeft<right && sensorRight>left && sensorTop>0)
            end=Math.min(end,sensorTop-gap);
        bottom=end-top>=Math.round(64*dp) ? end : top;
    }

    String status() {
        return split ? "split["+left+","+cardTop+","+right+","+cardBottom+"] stage="+top+".."+bottom : "normal";
    }
}
