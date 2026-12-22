package com.os4.musiccover;

/** Vertical travel ranges for a media card or bottom pill, shared by SystemUI and the settings preview.
 * All measurements are window pixels.
 * Only the preferred bottom margin is persisted, in dp. A negative margin means auto. */
public final class PlayerPlacement {
    public int width,height,card,artTop,sensorTop,sensorBottom,automatic;
    public int first,last,belowFirst,belowLast;
    public float density;

    public void measure(int w,int h,float dp,int base,int cardHeight,int upper,int sensorStart,
                        int sensorEnd,int limit,int footer,int normal,boolean movable) {
        width=w; height=h; density=dp; card=cardHeight; artTop=upper; automatic=normal;
        boolean sensor=sensorStart>0 && sensorEnd>sensorStart && sensorEnd<h;
        sensorTop=sensor ? sensorStart : 0;
        sensorBottom=sensor ? sensorEnd : 0;
        first=Math.max(base,upper+Math.round(76*dp));
        last=belowLast=-1;
        belowFirst=0;
        if (!movable || base<0 || card<72*dp || upper<0 || base+card>h) return;
        int gap=Math.round(10*dp);
        int end=footer<0 ? limit : h-Math.max(Math.round(24*dp),footer+Math.round(dp));
        last=Math.min(end,sensor ? sensorTop-gap : Math.round(.77f*h))-card;
        if (sensor && sensorTop-gap>=upper+64*dp && footer>=0 && sensorTop>base+card) {
            belowFirst=Math.max(first,sensorBottom+Math.round(6*dp));
            belowLast=end-card;
        }
    }

    // Both pills use the same 60dp touch envelope, even though the mini view is 58dp.
    // Keep the automatic anchor reachable even on a particularly short display.
    public void measurePill(int w,int h,float dp,int sensorStart,int sensorEnd,
                            int inset,int minTop,int autoTop) {
        width=w; height=h; density=dp; card=Math.round(60*dp);
        automatic=autoTop;
        sensorTop=sensorStart; sensorBottom=sensorEnd;
        int gap=Math.round(12*dp);
        int end=h-inset-card;
        first=Math.min(autoTop,Math.max(h/2,minTop));
        last=sensorTop>0 ? Math.min(end,sensorTop-gap-card) : end;
        belowFirst=sensorTop>0 ? Math.max(first,sensorBottom+gap) : 0;
        belowLast=sensorTop>0 ? end : -1;
    }

    public boolean above() { return first<=last; }
    public boolean below() { return belowFirst<=belowLast; }

    public int top(int marginDp) {
        if (marginDp<0 || !above() && !below()) return automatic;
        int y=height-card-Math.round(marginDp*density);
        if (below() && (!above() || y-last>belowFirst-y))
            return fit(y,marginDp,belowFirst,belowLast);
        return fit(y,marginDp,first,last);
    }

    // Preserve the exact safe edges even when dp cannot represent a single pixel.
    private int fit(int y,int marginDp,int start,int end) {
        if (marginDp>=margin(start)) return start;
        if (marginDp<=margin(end)) return end;
        return Math.max(start,Math.min(end,y));
    }

    public int margin(int y) { return Math.round((height-card-y)/density); }

    public int artEnd(int y) {
        int end=y-Math.round(12*density);
        return sensorTop>0 ? Math.min(end,sensorTop-Math.round(10*density)) : end;
    }

    public void copyFrom(PlayerPlacement p) {
        width=p.width; height=p.height; density=p.density; card=p.card; artTop=p.artTop;
        sensorTop=p.sensorTop; sensorBottom=p.sensorBottom; automatic=p.automatic;
        first=p.first; last=p.last; belowFirst=p.belowFirst; belowLast=p.belowLast;
    }

    // Only share geometry. No song, notification or biometric data.
    public String encode() {
        return width+","+height+","+density+","+card+","+artTop+","+sensorTop+","+sensorBottom+","
                +automatic+","+first+","+last+","+belowFirst+","+belowLast;
    }

    public static PlayerPlacement decode(String value) {
        try {
            String[] f=value.split(",");
            if (f.length!=12) return null;
            PlayerPlacement p=new PlayerPlacement();
            p.width=Integer.parseInt(f[0]); p.height=Integer.parseInt(f[1]); p.density=Float.parseFloat(f[2]);
            p.card=Integer.parseInt(f[3]); p.artTop=Integer.parseInt(f[4]);
            p.sensorTop=Integer.parseInt(f[5]); p.sensorBottom=Integer.parseInt(f[6]);
            p.automatic=Integer.parseInt(f[7]); p.first=Integer.parseInt(f[8]); p.last=Integer.parseInt(f[9]);
            p.belowFirst=Integer.parseInt(f[10]); p.belowLast=Integer.parseInt(f[11]);
            if (p.width<=0 || p.height<=0 || !(p.density>0 && p.density<20)
                    || p.card<=0 || p.card>=p.height || p.automatic<0 || p.automatic+p.card>p.height) return null;
            return p;
        } catch (NumberFormatException ignored) { return null; }
    }
}
