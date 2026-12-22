package com.os4.musiccover.pixel;

/** Continuous keyguard-to-shade handoff, driven by the actual panel height. */
final class ShadeMotion {
    static final float HANDOFF=.42f;

    private ShadeMotion() {}
    private static final float MINI_FADE=.16f;

    // SystemUI can stop drawing for an arbitrary time while the shade is
    // stationary. Only start the timeout as the lockscreen returns.
    static final class TintHandoff {
        private long returning=-1;

        boolean keep(boolean lockedShade,boolean locked,long now) {
            if (lockedShade) {
                returning=-1;
                return true;
            }
            if (!locked) return false;
            if (returning<0) returning=now;
            return now-returning<200;
        }

        void reset() { returning=-1; }
    }

    // The shade can give the carousel back to keyguard, take it away for a
    // few frames, then attach it again. Keep only the rear wash in the gap.
    static final class Return {
        private boolean armed,away;
        private long since=-1,stable=-1,missing=-1;
        boolean maskRows,animating;
        float wash,content=1;
        int gaps;

        private void reset() {
            armed=away=false;
            since=stable=missing=-1;
            wash=0;
            maskRows=animating=false;
            content=1;
        }

        boolean frame(boolean eligible,boolean ready,boolean lockedShade,float pull,long now) {
            maskRows=animating=false;
            if (!eligible) { reset(); return false; }
            if (ready && pull<.05f) armed=true;
            if (!armed) return false;
            // The notification list can be scrolled with QS height zero. SystemUI
            // may then fade the whole list before reporting a lock screen again.
            // Keep a solid blurred base under its scrim even on a stationary shade.
            if (lockedShade || pull>=HANDOFF) {
                away=true;
                stable=since=missing=-1;
                wash=1;
                content=0;
                return true;
            }
            if (!away) return false;
            if (pull>0 || since<0) since=now;
            if (now-since>=300) { reset(); armed=ready; return false; }
            wash=1;
            if (ready || pull>=.33f) missing=-1;
            else if (missing<0) missing=now;
            maskRows=missing>=0 && now-missing<300;
            animating=maskRows || pull==0;
            if (!ready) {
                if (stable>=0) gaps++;
                stable=-1;
                content=0;
            } else {
                if (stable<0) stable=now;
                content=curve(now-stable,32,115);
                if (content>=1 && pull<.05f) { reset(); armed=true; return false; }
            }
            return true;
        }
    }

    // Keep the previous compact layout throughout a credential transition. The
    // grace period starts only AFTER the guard clears, if media is still rebinding.
    static final class CompactCredential {
        private boolean armed;
        boolean holding;
        int transitions;
        private long missing=-1;

        boolean frame(boolean eligible,boolean ready,boolean guarded,boolean rebinding,long now) {
            if (eligible && armed && !ready) {
                if (guarded) {
                    if (!holding) transitions++;
                    missing=-1;
                    holding=true;
                    return true;
                }
                if (holding && rebinding) {
                    if (missing<0) missing=now;
                    if (now-missing<500) return true;
                }
            }
            armed=eligible && ready;
            holding=false;
            missing=-1;
            return false;
        }

        // Only follow visible lock shortcuts. No pill over the password surface.
        static float alpha(boolean passwordVisible,float shortcut) {
            return passwordVisible || !(shortcut>0) ? 0 : Math.min(1,shortcut);
        }
    }

    // A fast QS fling can jump from the shade to zero pull while the carousel
    // is still being reparented. This gap belongs to the previously shown pill,
    // not the independent screen-on timer. Never hold a stock page on first bind.
    static final class CompactReturn {
        private boolean armed;
        private long missing=-1;
        int gaps,expired,early;
        private boolean fromShade,painted,fromCredential,following;
        private long start=-1,last;
        private float opacity;

        boolean frame(boolean eligible,boolean ready,boolean shade,float pull,long now) {
            if (!eligible || shade || pull>=MINI_FADE) {
                fromShade=eligible && (armed || ready);
                fromCredential=following=false;
                start=-1;
            } else if (fromShade) {
                fromShade=false;
                start=last=now;
                opacity=0;
                painted=false;
            }
            if (!eligible || ready) {
                armed=eligible && ready;
                missing=-1;
                return false;
            }
            if (!armed) return false;
            if (shade || pull>=.33f) {
                missing=-1;
                return false;
            }
            if (missing<0) {
                missing=now;
                gaps++;
            }
            if (now-missing<500) return true;
            armed=false;
            start=missing=-1;
            expired++;
            return false;
        }

        void resumeCredential(float current,long now) {
            following=false;
            start=current<1 ? now : -1;
            fromCredential=start>=0;
            last=now;
            opacity=current;
            painted=true;
        }

        boolean fading() { return start>=0; }

        // One fade spans both the waiting and the interactive frames. Some
        // devices have no shortcuts, or reattach them already fully opaque.
        float alpha(float pull,float shortcut,long now) {
            float limit=miniShadeAlpha(pull);
            // Shortcut animation can start before the bouncer flag and finish
            // after it clears. Follow intermediate values in both directions.
            // An idle zero can also mean both shortcuts are disabled.
            if (pull==0 && shortcut>0 && shortcut<1 && (start<0 || fromCredential)) {
                following=true;
                start=-1;
                return shortcut;
            }
            // Do not jump from the last fractional frame back to 100% when
            // SystemUI hides the row a frame before the password handoff.
            if (following && pull==0 && shortcut<=0) resumeCredential(0,now);
            following=false;
            if (start<0) return limit;
            long elapsed=now-start;
            float target=shortcut<0 ? curve(elapsed,0,110)
                    : Math.max(shortcut,curve(elapsed,140,250));
            opacity=Math.max(opacity,Math.min(target,opacity+(now-last)/72f));
            last=now;
            float value=Math.min(limit,opacity);
            if (!painted && missing>=0 && value>0) {
                early++;
                painted=true;
            }
            if (opacity>=1) start=-1;
            return value;
        }
    }

    static boolean waitForHeight(boolean open,boolean touching,boolean visible,boolean measured) {
        return open && !touching && (!visible || !measured);
    }

    static boolean keepRows(boolean touching,long missingMs) {
        return missingMs < (touching ? 900 : 180);
    }

    static float curve(float x,float a,float b) {
        float t=Math.min(1,Math.max(0,(x-a)/(b-a)));
        return t*t*(3-2*t);
    }

    // A short swipe can report a credential transition for half a second
    // without ever leaving KEYGUARD. Animate only the lock artwork, never
    // the password surface. Reverse from the last rendered alpha on cancel.
    static final class AlbumCredential {
        private long start, missing=-1;
        private boolean leaving, returning;
        private float initial;
        float alpha=1;

        boolean bridge(boolean eligible,long now) {
            if (!eligible || !leaving) { missing=-1; return false; }
            if (missing<0) missing=now;
            return now-missing<180;
        }

        boolean frame(boolean hold,boolean ready,long now) {
            if (hold) {
                if (!leaving) { start=now; initial=alpha; }
                returning=false;
                leaving=true;
                alpha=initial*(1-curve(now-start,0,150));
                return alpha>0;
            }
            if (ready && (leaving || returning)) {
                if (leaving) { start=now; initial=alpha; }
                leaving=false;
                returning=true;
                alpha=initial+(1-initial)*curve(now-start,0,125);
                if (alpha<1) return true;
            }
            leaving=returning=false;
            missing=-1;
            alpha=1;
            return false;
        }
    }

    // The credential scrim starts blurring a few frames after its visibility flag.
    static float exitWash(long elapsed) {
        return 1-curve(elapsed,40,185);
    }

    // Motion ends at either the stock card or the bottom capsule. A capsule
    // transition keeps the player docked until the pill takes over.
    static float dockProgress(boolean mini,float open) {
        return mini ? 1f : open;
    }
    static float playerAlpha(float open) { return curve(open,.28f,.95f); }
    static float capsuleAlpha(float open) { return 1-curve(open,0,.56f); }

    // On the wallpaper page the player starts hidden, so the shelf can follow
    // immediately instead of waiting for the cover player's long upward trip.
    // The pill is still the selected lock page during a pull. Only its opacity
    // follows QS. Restoring the parked player at the first nonzero pixel exposes
    // the stock card twice, once in each direction.
    static boolean compactPage(boolean enabled,boolean wallpaper,float open) {
        return enabled && wallpaper && open==0;
    }
    static float miniShadeAlpha(float pull) {
        return 1-curve(pull,0,MINI_FADE);
    }

    // Compact mode parks only the player. Crossfade the native list while the
    // cover is clear of the stack, independent of the media container offset.
    static float lockRowsAlpha(boolean compactEnabled,float open,float albumRows,float miniRows) {
        if (!compactEnabled) return albumRows;
        return Math.max(albumRows,miniRows*(1-curve(open,.04f,.34f)));
    }

    // Use the actual slot, including the stack divider. A pinned heads-up
    // notification above the media row must not be moved off screen.
    static int compactLift(float mediaTop,int height,float firstTop,float dp,float open,float pull) {
        if (height<=0 || mediaTop<0 || !Float.isFinite(firstTop) || firstTop<mediaTop+height-1)
            return 0;
        float slot=Math.min(height+16*dp,firstTop-mediaTop);
        return Math.round(slot*(1-curve(open,.04f,.28f))*(1-curve(pull,0,HANDOFF)));
    }

    static boolean maskReturningChild(String name,boolean mediaOnly) {
        return name.endsWith(".MediaContainerView") || !mediaOnly &&
                (name.endsWith("NotificationShelf") || name.endsWith("NotificationRow"));
    }

    // Velocity in pages/second. Commit a short fling, not a slow exploratory drag.
    static boolean snapPage(boolean current,float start,float page,float speed,float distanceDp) {
        if (Math.abs(speed)>1.75f && distanceDp>9) return speed>0;
        float projected=page+speed*.085f;
        if (start>.01f && start<.99f) return projected>=.5f;
        return current ? projected>.72f : projected>=.28f;
    }

    static float dragPage(float start,float delta) {
        float raw=start+delta;
        float edge=Math.max(0,Math.min(1,raw));
        float over=raw-edge;
        return edge+over/(1+Math.abs(over)*18);
    }

    // Only the presentation can overshoot. SystemUI's measured geometry
    // and notification visibility always use the bounded reveal.
    static float rowFlex(float spatial,float reveal) {
        return Math.max(-.34f,Math.min(.34f,spatial-reveal));
    }

    static float coverScale(float presence,float page,float touch,boolean square) {
        float delta=.22f*(presence-1)-.19f*page-.065f*touch;
        return 1+Math.max(-.32f,Math.min(square?.054f:.028f,delta));
    }

    static int artMaskAlpha(float open,float lyrics,float pull,float rows) {
        float amount=curve(open,.12f,.92f)*(1-lyrics)*(1-curve(pull,0,.15f))*(1-curve(rows,.08f,.70f));
        return Math.round(255*amount);
    }

    static float cardTravel(float reveal) {
        // Follow the original fast-out travel, easing only the last 12% so
        // the card doesn't hit its stop while the rows are fading in.
        if (reveal<=.65f) return 1-reveal/.75f;
        float tail=Math.max(0,.85f-reveal);
        return tail*tail/.30f;
    }

    static float rowsAlpha(float reveal) {
        return curve(reveal,.74f,1f);
    }

    static float background(float pull) {
        return 1-curve(pull,.055f,.285f);
    }

    static float offset(int remaining,int height,float pull) {
        // The notification stack is moving down at the same time. Retract
        // only the residual distance, then let the native card continue.
        float residual=Math.max(0,remaining-height*.076f*curve(pull,.01f,.36f));
        return residual*(1-curve(pull,.32f,HANDOFF));
    }
}
