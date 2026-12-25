package com.os4.musiccover.pixel;

/** Bounded recovery for a stationary carousel left between pages after a list change. */
final class PageSettle {
    enum Action { WAIT, LAYOUT, ALIGN, RELEASE }

    private static final int CENTER_MS=48;
    private Object candidate;
    private int position;
    private long centeredAt;

    private Object page;
    private int last;
    private long since;
    private boolean requested,aligned;

    void reset() {
        interrupt();
        resetRecovery();
    }

    void interrupt() { candidate=null; }

    void resetRecovery() {
        page=null;
        requested=aligned=false;
    }

    // Count only uninterrupted, pointer-free frames at the same landing.
    // Even the last pixel of a fling resets this clock.
    boolean centered(Object nearest,int x,long now) {
        if (!nearest.equals(candidate) || position!=x) {
            candidate=nearest;
            position=x;
            centeredAt=now;
        }
        return now-centeredAt>=CENTER_MS;
    }

    Action check(Object nearest,int offset,int width,long now) {
        if (page!=nearest || Math.abs(offset-last)>1) {
            reset();
            page=nearest;
            last=offset;
            since=now;
        }
        long still=now-since;
        if (width>0 && Math.abs(offset)>=width*.9f) {
            if (!requested && still>=80) {
                requested=true;
                return Action.LAYOUT;
            }
            if (requested && !aligned && still>=180) {
                aligned=true;
                return Action.ALIGN;
            }
        }
        return still>=320 ? Action.RELEASE : Action.WAIT;
    }
}
