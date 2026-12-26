package com.os4.musiccover.pixel;

/** The Scene controller may carry the previous unlock's fade across screen-off.
 * Never write system flags. A cancelled exit needs independent confirmation of an idle lock. */
final class SceneFade {
    private boolean carried;

    void wake(boolean locked,boolean fading) { carried=locked && fading; }
    void clear() { carried=false; }
    boolean carried() { return carried; }

    // Applies only to the blurred rear layer, never to lockBlock or input.
    static boolean keepWash(String gate,boolean onLockSurface,long elapsed) {
        if (!onLockSurface || elapsed<0) return false;
        if ("bouncer".equals(gate) || "bouncer-guard".equals(gate)) return true;
        return elapsed<600 && ("going-away".equals(gate) || "fading-away".equals(gate));
    }

    // These decisions come only AFTER lock, display and credential checks pass.
    // A missing carousel must never be treated as permission to show a page.
    static boolean rebinding(String gate) {
        return switch (gate) {
            case "no-lock-media","media-hidden","no-carousel","no-layout","detached",
                 "no-bounds","no-page","no-identity","layout","layer","session" -> true;
            default -> false;
        };
    }

    static boolean sleep(String gate) {
        return "display-off".equals(gate) || "dozing".equals(gate) || "dreaming".equals(gate);
    }

    // Keep the native layer out of the first frames of a previously compact
    // lock. Do not paint old metadata before a fresh, validated session binds.
    static final class MiniWake {
        private boolean previous,slept;
        private long since=-1;

        // The stack is already offset when sleep starts. Keep only that
        // geometry until a fresh compact layout takes over. Never wake the
        // player, authorize touches or request animation frames during doze.
        boolean holdStack() { return slept; }

        boolean frame(boolean eligible,boolean ready,String gate,long now) {
            if (eligible && ready) {
                previous=true;
                slept=false;
                since=-1;
            } else if (eligible && previous && sleep(gate)) {
                slept=true;
                since=-1;
            } else if (eligible && slept && (rebinding(gate) || "native-card".equals(gate))) {
                if (since<0) since=now;
                if (now-since<300) return true;
                previous=slept=false;
            } else {
                previous=slept=false;
                since=-1;
            }
            return false;
        }
    }

    // Face unlock can start an exit and then settle back to the same lock.
    // Only consider a fade after both the exit and a real Scene transition.
    // The caller must separately verify KeyguardManager before accepting it.
    static final class CancelledExit {
        private long start=-1,idle=-1;
        private boolean transition;

        void clear() { start=idle=-1; transition=false; }
        boolean waiting() { return start>=0; }

        boolean sample(boolean wasVisible,String gate,String scene,long now) {
            boolean leaving="going-away".equals(gate);
            if (wasVisible && leaving) start=now;
            if (start<0 || now-start>=1000 || !(leaving || "fading-away".equals(gate))
                    || !("lock".equals(scene) || "transition".equals(scene))) {
                clear();
                return false;
            }
            if ("transition".equals(scene)) transition=true;
            if (leaving || !"lock".equals(scene) || !transition) idle=-1;
            else if (idle<0) idle=now;
            else if (now-idle>=96) {
                clear();
                return true;
            }
            return false;
        }
    }

    String block(boolean showing,boolean going,boolean fading,String scene) {
        if (!showing || going || !fading) clear();
        if (!showing) return "not-showing";
        if (going) return "going-away";
        if (fading && !(carried && "lock".equals(scene))) return "fading-away";
        return null;
    }
}
