package com.os4.musiccover.pixel;

/** Bounded recovery for a stationary carousel left between pages after a list change. */
final class PageSettle {
    enum Action { WAIT, LAYOUT, ALIGN, RELEASE }

    private Object page;
    private int last;
    private long since;
    private boolean requested,aligned;

    void reset() {
        page=null;
        requested=aligned=false;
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
