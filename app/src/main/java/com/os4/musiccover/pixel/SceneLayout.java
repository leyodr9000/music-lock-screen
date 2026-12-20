package com.os4.musiccover.pixel;

/** Reserve the native clock, player, unlock target and bottom shortcuts. All units are px. */
final class SceneLayout {
    int top, bottom, switchTop;
    int travel;

    // During a layer change Compose may report either the previous layout
    // position or the transformed one. Do not feed the previous shift back in.
    static int origin(int top,int anchor,int applied) {
        return Math.abs(top-anchor)<Math.abs(top-applied-anchor) ? top : top-applied;
    }

    static String check(int target,int applied,int baseTop,int actualTop,int height,int visible) {
        if (height<=0 || visible<=0) return "no-visible-card";
        if (Math.abs(target-applied)>2) return "shift-pending";
        if (Math.abs(actualTop-baseTop-applied)>2) return "shift-mismatch";
        if (height-visible>2) return "card-clipped";
        return applied==0 ? "native-position" : "shift-confirmed";
    }

    // Anchor the top of the art at the original media row, below the actual
    // clock/date. Keep the sensor in the header, clear of the title and seek bar.
    boolean dock(int height,float dp,int cardTop,int cardBottom,int sensorTop,int sensorBottom) {
        travel=0;
        int card=cardBottom-cardTop;
        if (cardTop<0 || cardBottom>height || card<112*dp || sensorTop<=cardBottom
                || sensorBottom<=sensorTop || sensorBottom>=height) return false;
        int lowest=height-Math.round(96*dp)-card;
        int target=Math.max(height-Math.round(106*dp)-card,
                sensorBottom+Math.round(6*dp)-Math.round(.40f*card));
        int start=Math.max(cardTop,Math.round(.22f*height));
        int end=Math.min(sensorTop-Math.round(10*dp),target-Math.round(12*dp));
        if (target>lowest || target<=cardBottom || target-cardTop>height*.52f
                || end-start<150*dp) return false;
        top=start;
        bottom=end;
        travel=target-cardTop;
        return true;
    }

    // The native header starts with the app icon. Leave the device picker and
    // sensor free on compact screens by shrinking only the switch.
    static float switchScale(int width,float dp,int sensorLeft) {
        float end=Math.min(width*.46f,sensorLeft>0 ? sensorLeft-5*dp : width*.46f);
        return Math.max(.68f,Math.min(1f,(end/dp-60)/73));
    }

    boolean place(int height, float dp, int cardTop, int cardBottom, int sensorTop) {
        travel=0;
        int start=Math.round(height*.22f);
        int end=height-Math.round(117*dp);
        if (sensorTop>0) end=Math.min(end,sensorTop-Math.round(10*dp));
        else end=Math.min(end,Math.round(height*.77f));
        int button=Math.round(44*dp), gap=Math.round(6*dp);
        if (cardTop<0 || cardBottom>height || cardBottom-cardTop<72*dp) return false;
        int before=Math.min(end,cardTop-gap), after=Math.max(start,cardBottom+gap);
        if (end-after>=before-start) {
            switchTop=after;
            top=switchTop+button;
            bottom=end;
        } else {
            top=start;
            switchTop=before-button;
            bottom=switchTop;
        }
        return bottom-top>=64*dp;
    }
}
