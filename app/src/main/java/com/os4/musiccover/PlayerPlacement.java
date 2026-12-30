package com.os4.musiccover;

/** Vertical travel ranges for a media card or bottom pill, shared by SystemUI and the settings preview.
 * All measurements are window pixels.
 * Only the preferred bottom margin is persisted, in dp. A negative margin means auto. */
public final class PlayerPlacement {
    public int width,height,card,artTop,sensorTop,sensorBottom,automatic;
    public int first,last,belowFirst,belowLast;
    public int shortcutTop=-1, notifyTop=-1;
    public float density;

    public void measure(int w,int h,float dp,int base,int cardHeight,int upper,int sensorStart,
                        int sensorEnd,int limit,int footer,int normal,boolean movable) {
        width=w; height=h; density=dp; card=cardHeight; artTop=upper; automatic=normal;
        shortcutTop=notifyTop=-1;
        boolean sensor=sensorStart>0 && sensorEnd>sensorStart && sensorEnd<h;
        sensorTop=sensor ? sensorStart : 0;
        sensorBottom=sensor ? sensorEnd : 0;
        first=Math.max(base,upper+Math.round(76*dp));
        last=belowLast=-1;
        belowFirst=0;
        if (!movable || base<0 || card<72*dp || upper<0 || base+card>h) return;
        // Manual placement can use all space above the actual system insets.
        // Keep the conservative row limit until the window reports its insets.
        int end=footer<0 ? limit : h-footer;
        last=Math.min(h,end)-card;
    }

    public int aboveTarget() {
        if (sensorTop<=0) return last;
        return Math.max(first,Math.min(last,sensorTop-Math.round(10*density)-card));
    }

    // Keep the below-sensor preset reachable even on very short displays.
    public int belowTarget() {
        return Math.min(last,Math.max(first,sensorBottom+Math.round(6*density)));
    }

    private boolean touchesRow(int y,int row) {
        return row>=0 && y+card>row-Math.round(10*density) && y<row+Math.round(70*density);
    }

    // A collapsed mini player and the expanded card are mutually exclusive.
    // Simulate a notification only when editing the pill itself.
    public int previewPillTop(PlayerPlacement capsule,int gap,boolean editingPill) {
        return !editingPill && notifyTop<0 ? -1 : capsule.top(gap);
    }

    private int rowAbove(int y) {
        int top=y-Math.round(70*density);
        if (sensorTop>0 && top<sensorBottom+Math.round(12*density)
                && top+Math.round(72*density)>sensorTop)
            top=sensorTop-Math.round(72*density);
        return Math.max(0,top);
    }

    /** Shared by the lock screen and both editors. Inputs are the preferred positions,
     * never last frame's displaced coordinates. No preference is lost on collision. */
    public static final class Arrangement {
        public int player, pill, raised, artBottom;

        public void resolve(PlayerPlacement p,int cardY,int pillY,boolean manual,boolean pillFirst) {
            player=cardY;
            pill=pillY;
            raised=-1;
            if (pillY>=0 && (pillFirst || !manual) && p.above()) {
                // The pill can push the player up as far as the minimum art band.
                int ceiling=pillY-(int)Math.ceil(10*p.density)-p.card;
                player=Math.min(cardY,Math.max(p.first,ceiling));
            }
            // A shortcut at the bottom can still collide after the pill has
            // pushed the card clear. Never move the pill a second time for it.
            boolean hitsPill=p.touchesRow(player,pillY);
            boolean hitsShortcut=p.touchesRow(player,p.shortcutTop);
            if (manual && (hitsShortcut || hitsPill)) {
                int row=p.rowAbove(player);
                // A high manual pill can meet the player at the very first slider step.
                // Keep the same minimum art band as first - 12dp. Never steal it
                // for a second row when the pill can fit below the card.
                if (row>=p.artTop+Math.round(72*p.density)) {
                    raised=row;
                    if (hitsPill) pill=row;
                } else {
                    int gap=(int)Math.ceil(10*p.density);
                    int below=player+p.card+gap;
                    int rowHeight=Math.round(60*p.density);
                    if (p.sensorTop>0 && below+rowHeight+gap>p.sensorTop)
                        below=Math.max(below,p.sensorBottom+gap);
                    if (hitsPill && !hitsShortcut && below+rowHeight<=p.last+p.card) {
                        pill=below;
                    } else {
                        int anchor=hitsPill ? pillY : p.shortcutTop;
                        if (hitsShortcut) anchor=Math.min(anchor,p.shortcutTop);
                        player=Math.max(p.first,anchor-gap-p.card);
                    }
                }
            }
            artBottom=p.artEnd(player);
            if (raised>=0) artBottom=Math.min(artBottom,raised-Math.round(8*p.density));
            if (pill>=0 && pill<player) artBottom=Math.min(artBottom,pill-Math.round(8*p.density));
        }
    }

    // Both pills share one continuous manual range. Keep the entry bounds for
    // the preview and presets, but apply avoidance only to the automatic anchor.
    public void measurePill(int w,int h,float dp,int sensorStart,int sensorEnd,
                            int inset,int minTop,int autoTop) {
        width=w; height=h; density=dp; card=Math.round(60*dp);
        automatic=autoTop;
        sensorTop=sensorStart; sensorBottom=sensorEnd;
        first=Math.min(autoTop,Math.max(h/2,minTop));
        last=h-inset-card;
        belowFirst=0;
        belowLast=-1;
    }

    public boolean above() { return first<=last; }
    // A still-running older SystemUI can return a split pill range until reload.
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
        shortcutTop=p.shortcutTop; notifyTop=p.notifyTop;
    }

    // Only share geometry. No song, notification or biometric data.
    public String encode() {
        return width+","+height+","+density+","+card+","+artTop+","+sensorTop+","+sensorBottom+","
                +automatic+","+first+","+last+","+belowFirst+","+belowLast+","+shortcutTop+","+notifyTop;
    }

    public static PlayerPlacement decode(String value) {
        try {
            String[] f=value.split(",");
            if (f.length!=12 && f.length!=14) return null;
            PlayerPlacement p=new PlayerPlacement();
            p.width=Integer.parseInt(f[0]); p.height=Integer.parseInt(f[1]); p.density=Float.parseFloat(f[2]);
            p.card=Integer.parseInt(f[3]); p.artTop=Integer.parseInt(f[4]);
            p.sensorTop=Integer.parseInt(f[5]); p.sensorBottom=Integer.parseInt(f[6]);
            p.automatic=Integer.parseInt(f[7]); p.first=Integer.parseInt(f[8]); p.last=Integer.parseInt(f[9]);
            p.belowFirst=Integer.parseInt(f[10]); p.belowLast=Integer.parseInt(f[11]);
            if (f.length==14) {
                p.shortcutTop=Integer.parseInt(f[12]); p.notifyTop=Integer.parseInt(f[13]);
            }
            if (p.width<=0 || p.height<=0 || !(p.density>0 && p.density<20)
                    || p.card<=0 || p.card>=p.height || p.automatic<0 || p.automatic+p.card>p.height) return null;
            return p;
        } catch (NumberFormatException ignored) { return null; }
    }
}
