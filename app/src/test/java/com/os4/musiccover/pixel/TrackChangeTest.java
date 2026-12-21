package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class TrackChangeTest {
    private final TrackChange change=new TrackChange();

    @Test public void bufferCallbacksDoNotExtendDeadline() {
        assertTrue(change.hold(100));
        assertTrue(change.hold(1040));
        assertFalse(change.hold(100+TrackChange.WAIT_MS));
        assertFalse(change.hold(9000));
        change.ready();
        assertTrue(change.hold(9100));
    }

    @Test public void placeholderRequiresABoundTitleAndYieldsToAnyRealCover() {
        assertTrue(TrackChange.useTile(true,true,false));
        assertFalse(TrackChange.useTile(true,true,true));
        assertFalse(TrackChange.useTile(false,true,false));
        assertFalse(TrackChange.useTile(true,false,false));
    }

    @Test public void artlessTrackChangesNeverHoldThePreviousTrack() {
        assertFalse(TrackChange.waitForArt(false,true,false));
        assertFalse(TrackChange.waitForArt(true,false,false));
        assertFalse(TrackChange.waitForArt(true,false,true));
        assertTrue(TrackChange.waitForArt(true,true,false));
    }

    @Test public void latestTapWinsOnce() {
        change.tap(1,100);
        change.tap(-1,230);
        change.hold(240);
        change.ready();
        assertEquals(-1,change.takeDirection(1130));
        assertEquals(0,change.takeDirection(1131));
        change.tap(1,1500);
        assertEquals(0,change.takeDirection(1500+TrackChange.WAIT_MS));
    }

    @Test public void pageExitDropsPendingTrack() {
        change.tap(1,1);
        change.hold(50);
        change.reset();
        assertFalse(change.pending());
        assertEquals(0,change.takeDirection(150));
    }
}
