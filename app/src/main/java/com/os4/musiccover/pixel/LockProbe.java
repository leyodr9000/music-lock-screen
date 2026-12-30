package com.os4.musiccover.pixel;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;

/** Observe pre-draw only. No layout requests, input interception, frame scheduling or bitmap copies. */
final class LockProbe {
    private final PixelHost h;
    private final Rect clip=new Rect();
    private long previous,settleAt,lastDetail;
    private String gate="";
    private int frames,errors,held,miniMissing,stockVisible,stageMissing;
    private int priorAlerts;
    private int previousBg,previousMini;
    private boolean checkMini;
    private int lastMiniLeft,lastMiniTop;
    private boolean settled;
    LockProbe(PixelHost host) { h=host; }

    static int opacity(View v) {
        if (v==null || !v.isAttachedToWindow() || v.getVisibility()!=View.VISIBLE) return -1;
        return Math.round(100*v.getAlpha()*v.getTransitionAlpha());
    }
    private String box(View v) {
        int a=opacity(v);
        if (a<0) return "-";
        return (v.getGlobalVisibleRect(clip)?clip.toShortString():"clipped")+"@"+a;
    }
    private static int bucket(float value) { return value<=.01f?0:value>=.99f?2:1; }
    String stats() {
        return "preDraw="+frames+" deferred="+held+" candidates(miniMissing/cardInMini/backdropMissing)="
                +miniMissing+"/"+stockVisible+"/"+stageMissing+" probeErrors="+errors
                +" draws(art/mini)="+h.backdrop.draws+"/"+h.mini.draws;
    }
    void frame(boolean show,boolean stage,boolean compact,boolean pending,boolean defer) {
        try {
            frames++;
            if (defer) held++;
            long now=SystemClock.elapsedRealtime();
            boolean scene=h.entry.scene!=null;
            int bg=opacity(h.backdrop),mini=opacity(h.mini);
            boolean quiet=show && !defer && !pending && h.pull==0 && h.motion.exit==0
                    && !h.motion.sliding && !h.changingPlayer();
            boolean resting=quiet && compact && h.motion.open<=.01f && !h.miniReturn.fading();
            boolean parked=scene ? compact && h.entry.scene.applied()>=h.root.getHeight() : h.mini.parked();
            int alerts=0;
            // The mini is a direct child of the shade root. Check clipping on entry, movement or loss.
            if (resting && (!checkMini || lastMiniLeft!=h.mini.getLeft() || lastMiniTop!=h.mini.getTop()
                    || mini<=0 || previousMini<=0 || (priorAlerts&1)!=0)) {
                lastMiniLeft=h.mini.getLeft();
                lastMiniTop=h.mini.getTop();
                if (mini<=0 || !h.mini.getGlobalVisibleRect(clip)) { alerts|=1; miniMissing++; }
            }
            if (checkMini && resting && previousMini>=95 && mini<65) alerts|=8;
            if (quiet && stage && h.motion.open>=.99f && previousBg>=95 && bg<65) alerts|=16;
            checkMini=resting;
            previousMini=mini;
            previousBg=bg;
            if (resting && !parked && (scene ? h.entry.scene.canMove() :
                    opacity(h.nativeCard)>0 && h.nativeCard.getGlobalVisibleRect(clip))) {
                alerts|=2; stockVisible++;
            }
            if (quiet && stage && h.motion.open>=.99f && bg<=0) { alerts|=4; stageMissing++; }
            int page=compact?0:h.dock.rowsOpen()?1:h.words()?2:3;
            long flags=page | (long)bucket(h.pull)<<2 | (long)bucket(h.motion.open)<<4
                    | (long)bucket(h.motion.exit)<<6 | (h.motion.sliding?256:0) | (defer?512:0)
                    | (h.wakeWash?1024:0) | (h.shadeWash?2048:0) | (h.credentialWash?4096:0)
                    | (parked?8192:0) | (mini>0?16384:0) | (bg>0?32768:0) | (pending?65536:0)
                    | (h.waitingForTrack?131072:0) | (long)h.mini.probeBits()<<18
                    | (long)h.dock.probeBits()<<22 | (long)h.guard.probeBits()<<44;
            boolean change=flags!=previous || !gate.equals(h.lastDecision) || alerts!=priorAlerts;
            if (change) {
                settleAt=now+180;
                settled=false;
            } else if (settled || now<settleAt) return;
            else settled=true;
            boolean detail=!gate.equals(h.lastDecision) || settled || (alerts!=0 && alerts!=priorAlerts)
                    || now-lastDetail>=120;
            previous=flags;
            gate=h.lastDecision;
            priorAlerts=alerts;
            String mode=!show?"off":compact?"mini":h.dock.rowsOpen()?"rows":h.words()?"lyrics":stage?"cover":"stock";
            boolean loss=gate.startsWith("native-card/") || gate.equals("session") || gate.equals("no-content");
            if (alerts!=0) h.entry.journal.expand(now);
            h.entry.journal.frame(now,stage || compact,loss,mode+" "+gate+" bg="+bg+" mini="+mini
                    +" y="+(scene?h.sceneBounds.top+h.entry.scene.applied():
                    h.mediaContainer==null?-1:h.mediaContainer.getTop())+" hold="+h.waitingForTrack
                    +" alerts="+alerts+" deferred="+defer);
            String line=mode+" "+gate+(defer?" defer":"")+(pending?" pending":"")+(settled?" stable":"")
                    +" pull/open/exit="+Math.round(100*h.pull)+"/"+Math.round(100*h.motion.open)+"/"+Math.round(100*h.motion.exit)
                    +" bg="+bg+" mini="+mini+" park="+parked+" wash="+(h.credentialWash?"pin":h.wakeWash?"wake":h.shadeWash?"shade":"-")
                    +" shortcutAlpha="+Math.round(h.dock.shortcutAlpha()*100)
                    +" albumSwipe="+Math.round(h.albumSwipe.alpha*100)+" forecastFolded="+h.shiftedSmart
                    +" slide="+h.motion.sliding+"/"+Math.round(h.motion.offset)+" alerts="+alerts
                    +" clockTint="+h.dock.palette.clockTinted()+" fpTint="+h.dock.palette.fingerprintTinted()
                    +" flags="+Long.toHexString(flags);
            if (detail) {
                lastDetail=now;
                line+=" root="+h.root.getWidth()+"x"+h.root.getHeight()+" stage="+(stage?h.stageTop+".."+h.stageBottom:"off")
                        +" card="+(scene ? h.sceneBounds.toShortString()+" shift="+h.entry.scene.applied() : box(h.nativeCard))
                        +" switch="+box(h.coverSwitch)+" miniBox="+box(h.mini)+" "+h.mini.probe()
                        +" "+h.dock.probe()+" "+h.guard.probe()+" "+h.dock.palette.diagnostics()
                        +" "+h.entry.lockFlags()
                        +(scene && h.entry.probe!=null ? " scene="+h.entry.probe.currentScene() : "");
            }
            h.entry.trace.add(now,line,detail && quiet && (stage || compact) ? page : -1);
        } catch (Throwable ignored) { errors++; }
    }
}
