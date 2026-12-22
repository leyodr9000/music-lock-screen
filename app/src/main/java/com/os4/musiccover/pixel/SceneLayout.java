package com.os4.musiccover.pixel;

/** Reserve the native clock, player, unlock target and bottom shortcuts. All units are px. */
final class SceneLayout {
    int top, bottom;
    int travel;

    // Compose applies a graphics-layer update on a later traversal. Never
    // hold SystemUI past two draws or 48 ms, even on a broken binding.
    static final class FirstFrame {
        private boolean armed=true;
        private int skipped;
        private long deadline;

        void arm() { armed=true; skipped=0; }

        boolean waitForLayer(long now,boolean pending,boolean ready) {
            if (!armed) return false;
            if (!pending) {
                if (ready) armed=false;
                return false;
            }
            if (skipped==0) deadline=now+48;
            if (skipped>=2 || now>=deadline) { armed=false; return false; }
            skipped++;
            return true;
        }
    }

    // During a layer change Compose may report either the previous layout
    // position or the transformed one. Do not feed the previous shift back in.
    static int origin(int top,int anchor,int applied) {
        return Math.abs(top-anchor)<Math.abs(top-applied-anchor) ? top : top-applied;
    }

    // Once this binding has reported the translated position, a large
    // Smartspace resize is a change of origin, even if the new coordinate
    // happens to be closer to the old unshifted row.
    static final class Anchor {
        private int base;
        private boolean translated;

        int read(int top,int applied) {
            if (applied==0) {
                translated=false;
                return base=top;
            }
            if (applied>4 && Math.abs(top-applied-base)<=2) translated=true;
            if (translated) return base=top-applied;
            return origin(top,base,applied);
        }
    }

    static String check(int target,int applied,int baseTop,int actualTop,int height,int visible) {
        if (height<=0 || visible<=0) return "no-visible-card";
        if (Math.abs(target-applied)>2) return "shift-pending";
        if (Math.abs(actualTop-baseTop-applied)>2) return "shift-mismatch";
        if (height-visible>2) return "card-clipped";
        return applied==0 ? "native-position" : "shift-confirmed";
    }

    // One active lyric and its translation can still fit a short band.
    private static final int MIN_STAGE_DP=64;

    // Anchor the top of the art at the original media row, below the actual
    // clock/date. Reserve a separate band for the fingerprint sensor.
    boolean dock(int height,float dp,int cardTop,int cardBottom,int sensorTop,int sensorBottom) {
        return dock(height,dp,cardTop,cardBottom,sensorTop,sensorBottom,height-Math.round(104*dp));
    }

    private boolean dock(int height,float dp,int cardTop,int cardBottom,int sensorTop,int sensorBottom,int limit) {
        travel=0;
        int card=cardBottom-cardTop;
        if (cardTop<0 || cardBottom>height || card<112*dp || sensorTop<=cardBottom
                || sensorBottom<=sensorTop || sensorBottom>=height) return false;
        int gap=Math.round(10*dp);
        int lowest=limit-card;
        // Keep the full touch rectangle clear of UDFPS, including the title
        // and header. When the lower slot is too short use the slot above it.
        int target=lowest>=sensorBottom+gap ? lowest : Math.min(lowest,sensorTop-gap-card);
        int start=Math.max(cardTop,Math.round(.22f*height));
        int end=Math.min(sensorTop-gap,target-Math.round(12*dp));
        if (target<=cardTop || target>lowest || end-start<MIN_STAGE_DP*dp) return false;
        top=start;
        bottom=end;
        travel=target-cardTop;
        return true;
    }

    // Only after the notification pass do we know if a raised pill needs room.
    // Retry the dock with the new ceiling, or retain the inline system card.
    void reservePill(int height,float dp,int cardTop,int cardBottom,int sensorTop,int sensorBottom,int limit) {
        if (limit<=0 || limit>=height-Math.round(104*dp)) return;
        if (cardBottom+travel>limit && travel>0 &&
                !dock(height,dp,cardTop,cardBottom,sensorTop,sensorBottom,limit))
            place(height,dp,cardTop,cardBottom,sensorTop);
        bottom=Math.min(bottom,limit);
    }

    // The normal dock keeps a whole shortcut row free. Reclaim it only
    // after this frame's notification pass confirms there is no bottom UI.
    // A failed fit leaves the previously validated dock/inline layout intact.
    boolean useFreeFooter(int height,float dp,int cardTop,int cardBottom,int sensorTop,
                          int sensorBottom,int inset) {
        int target=lowerTarget(height,dp,cardTop,cardBottom,sensorTop,sensorBottom,inset);
        if (target<0 || cardTop+travel>=sensorBottom) return false;
        int start=Math.max(cardTop,Math.round(.22f*height));
        int end=Math.min(sensorTop-Math.round(10*dp),target-Math.round(12*dp));
        if (end-start<MIN_STAGE_DP*dp || end-start<=bottom-top) return false;
        travel=target-cardTop;
        top=start;
        bottom=end;
        return true;
    }

    // Shared by the Android 16 View host and Android 17 Scene host. All
    // coordinates come from the current window, including scaled resolutions.
    static int lowerTarget(int height,float dp,int cardTop,int cardBottom,int sensorTop,
                           int sensorBottom,int inset) {
        int card=cardBottom-cardTop;
        if (inset<0 || cardTop<0 || card<112*dp || sensorTop<=cardBottom
                || sensorBottom<=sensorTop || sensorBottom>=height) return -1;
        int reserve=Math.max(Math.round(24*dp),inset+Math.round(dp));
        int latest=height-reserve-card;
        // Leave at least 6 dp for the sensor, including its 4 dp touch guard.
        if (latest<sensorBottom+Math.round(6*dp)) return -1;
        int earliest=Math.min(latest,sensorBottom+Math.round(10*dp));
        return earliest+(latest-earliest)/2;
    }

    // Move the lock-only Compose layer below the viewport. Unlike alpha=0
    // this also removes the carousel's original hit area from the lockscreen.
    static int playerShift(int screen,int docked,float open,boolean compact) {
        if (!compact) return Math.round(docked*open);
        // Park only after the fade. A full-height translation would pass
        // through both the fingerprint and the notification pill.
        return open<=0 ? screen : docked;
    }

    // Keep a player docked below the sensor clear of the unlock target.
    static int liftOnExit(int shift,int top,int sensorBottom,float dp,float exit) {
        int available=shift;
        if (sensorBottom>0 && top+shift>=sensorBottom)
            available=Math.max(0,top+shift-sensorBottom-Math.round(10*dp));
        return shift-Math.min(available,Math.round(24*dp*Math.max(0,Math.min(1,exit))));
    }

    static int lift(int mediaTop,int mediaHeight,int firstRow,float dp,float open,float pull) {
        if (mediaHeight<=0 || mediaTop<0 || firstRow<mediaTop+mediaHeight-2*dp) return 0;
        int slot=Math.min(firstRow-mediaTop,mediaHeight+Math.round(16*dp));
        return Math.round(slot*(1-ShadeMotion.curve(open,.04f,.28f))*(1-ShadeMotion.curve(pull,0,ShadeMotion.HANDOFF)));
    }

    // The native header starts with the app icon. Leave the device picker and
    // sensor free on compact screens by shrinking only the switch.
    static float switchScale(int width,float dp,int sensorLeft) {
        float end=Math.min(width*.46f,sensorLeft>0 ? sensorLeft-5*dp : width*.46f);
        return Math.max(.68f,Math.min(1f,(end/dp-60)/73));
    }

    // A low carousel can mean that a forecast or another Smartspace row
    // occupies everything above it. The switch lives inside the card header.
    boolean place(int height,float dp,int cardTop,int cardBottom,int sensorTop) {
        travel=0;
        top=bottom=0;
        if (cardTop<0 || cardBottom>height || cardBottom-cardTop<72*dp) return false;
        int start=Math.max(Math.round(height*.22f),cardBottom+Math.round(12*dp));
        int end=Math.min(height-Math.round(117*dp),
                sensorTop>0 ? sensorTop-Math.round(10*dp) : Math.round(height*.77f));
        if (end-start<MIN_STAGE_DP*dp) return false;
        top=start;
        bottom=end;
        return true;
    }

    boolean prepare(int height,float dp,int cardTop,int cardBottom,int sensorTop,int sensorBottom,
                    boolean movable) {
        if (movable && dock(height,dp,cardTop,cardBottom,sensorTop,sensorBottom)) return true;
        if (place(height,dp,cardTop,cardBottom,sensorTop)) return true;
        // Keep the mini player and the notification pass alive. Only that
        // pass can confirm if a usable slot below the sensor is actually free.
        return movable && cardTop>=0 && cardBottom<=height && cardBottom-cardTop>=112*dp;
    }
}
