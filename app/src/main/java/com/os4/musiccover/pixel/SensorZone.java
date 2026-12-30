package com.os4.musiccover.pixel;

/** In window coordinates. A visual cutout can shrink or disappear during motion.
 * Its touch exclusion stays the size of the sensor, clipped to the actual card. */
final class SensorZone {
    private int left,top,right,bottom;
    int x,y,radius;

    void set(int cx,int cy,int r,int l,int t,int end,int base) {
        x=cx; y=cy; radius=r;
        left=l; top=t; right=end; bottom=base;
    }

    boolean overlaps() {
        return radius>0 && right>left && bottom>top
                && x+radius>left && x-radius<right && y+radius>top && y-radius<bottom;
    }

    // The title and artist can be above or below the sensor on other devices.
    // Re-evaluate after SystemUI resizes the label or reuses a carousel page.
    static int labelPadding(int original,int x,int y,int width,int height,
                            int sensorLeft,int sensorTop,int sensorBottom,float dp) {
        return labelPadding(original,x,y,width,height,sensorLeft,sensorTop,sensorBottom,dp,0);
    }

    // The standalone glyph occupies only the center of the entry button.
    // This is a visual exclusion only. The full sensor still owns every tap.
    static int labelPadding(int original,int x,int y,int width,int height,
                            int sensorLeft,int sensorTop,int sensorBottom,float dp,int mode) {
        if (mode==2) return original;
        boolean glyph=mode==1;
        int gap=Math.round((glyph?4:10)*dp);
        if (glyph) {
            int inset=Math.max(0,(sensorBottom-sensorTop)/2-Math.round(14*dp));
            sensorLeft+=inset;
            sensorTop+=inset;
            sensorBottom-=inset;
        }
        int vertical=glyph ? Math.round(dp) : gap;
        if (y+height<=sensorTop-vertical || y>=sensorBottom+vertical) return original;
        int available=sensorLeft-gap-x;
        if (available<60*dp) return original;
        return Math.max(original,width-available);
    }

    boolean hit(float px,float py) {
        return px>=left && px<right && py>=top && py<bottom && contains(px,py,x,y,radius);
    }

    static boolean contains(float px,float py,int x,int y,int radius) {
        float dx=px-x,dy=py-y;
        return radius>0 && dx*dx+dy*dy<=radius*radius;
    }
}
