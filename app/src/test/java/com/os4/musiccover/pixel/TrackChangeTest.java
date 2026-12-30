package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class TrackChangeTest {
    private final TrackChange change=new TrackChange();

    @Test public void stopCanRecoverWithoutExtendingTheOriginalTitleWait() {
        assertTrue(change.hold(6342));
        assertTrue(change.hold(6850));
        assertTrue(change.waitForResume(6858));
        assertTrue(change.waitForResume(6881));
        change.resumed();
        assertFalse(change.confirmingStop());
        assertTrue(change.hold(7139));
        assertFalse(change.hold(6342+TrackChange.WAIT_MS));
    }

    @Test public void repeatedTerminalCallbacksCannotKeepAStoppedPlayerAlive() {
        assertTrue(change.waitForResume(8045));
        assertTrue(change.waitForResume(8045+TrackChange.STOP_GRACE_MS-1));
        assertFalse(change.waitForResume(8045+TrackChange.STOP_GRACE_MS));
        assertFalse(change.waitForResume(9999));
        change.reset();
        assertFalse(change.confirmingStop());
        assertTrue(change.waitForResume(10000));
        change.ready();
        assertFalse(change.confirmingStop());
    }

    @Test public void onlyTheSamePlayerCanBridgeAControllerReplacement() {
        assertTrue(TrackChange.continuesPlayer(true,true,"player","player"));
        assertTrue(TrackChange.continuesPlayer(false,false,"player","player"));
        assertFalse(TrackChange.continuesPlayer(false,true,"player","player"));
        assertFalse(TrackChange.continuesPlayer(false,false,"player","video"));
        assertFalse(TrackChange.continuesPlayer(false,false,"",""));
    }

    @Test public void cardIdentityUsesSceneTokenOrVisibleOwner() {
        assertTrue(TrackChange.ownsCard("player","",false,false)); // View without owner
        assertTrue(TrackChange.ownsCard("player","delegate",true,true));
        assertTrue(TrackChange.ownsCard("player","player",true,false));
        assertFalse(TrackChange.ownsCard("player","",true,false));
        assertFalse(TrackChange.ownsCard("player","video",true,false));
        assertFalse(TrackChange.ownsCard("player","video",false,false));
    }

    @Test public void selectionGapAndLateTitleShareOneDeadline() {
        assertTrue(change.hold(1916377));
        assertTrue(change.hold(1916886));
        assertTrue(change.hold(1916921));
        assertTrue(change.hold(1916948));
        assertFalse(change.hold(1916377+TrackChange.WAIT_MS));
        change.ready();
        assertFalse(change.pending());
    }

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

    @Test public void wallpaperKeepsLayoutAcrossRepeatedTrackLookups() {
        assertFalse(change.hadLyricLayout());
        assertFalse(change.updateLyricLayout(true,true,false,0));
        long now=100;
        for (int gap:new int[]{218,203,205}) {
            assertTrue(change.hadLyricLayout()); // Native title checked before the first blank frame.
            assertTrue(change.updateLyricLayout(true,false,true,now));
            assertTrue(change.hadLyricLayout());
            assertTrue(change.holdingLyricLayout());
            change.ready(); // SystemUI binds its title before the lyrics arrive.
            assertFalse(change.updateLyricLayout(true,false,true,now+gap-1));
            assertTrue(change.holdingLyricLayout());
            assertFalse(change.updateLyricLayout(true,true,false,now+gap));
            assertFalse(change.holdingLyricLayout());
            now+=1000;
        }
    }

    @Test public void initialLookupAndEmptyResultDoNotReserveTheLayout() {
        change.updateLyricLayout(true,false,true,5);
        assertFalse(change.holdingLyricLayout());
        change.updateLyricLayout(true,true,false,100);
        change.updateLyricLayout(true,false,true,200);
        assertTrue(change.holdingLyricLayout());
        change.updateLyricLayout(true,false,false,400);
        assertFalse(change.holdingLyricLayout());
        assertFalse(change.hadLyricLayout());
        change.updateLyricLayout(true,false,true,500);
        assertFalse(change.holdingLyricLayout());
    }

    @Test public void lyricTimeoutCannotBeExtendedByPlaybackCallbacks() {
        change.updateLyricLayout(true,true,false,10);
        assertTrue(change.updateLyricLayout(true,false,true,100));
        long end=100+TrackChange.WAIT_MS;
        assertFalse(change.updateLyricLayout(true,false,true,end-1));
        assertTrue(change.holdingLyricLayout());
        assertFalse(change.updateLyricLayout(true,false,true,end));
        assertFalse(change.holdingLyricLayout());
        assertFalse(change.updateLyricLayout(true,false,true,end+500));
        assertFalse(change.holdingLyricLayout());
    }

    @Test public void sessionPageAndVisibilityChangesDisarmLyricWait() {
        change.updateLyricLayout(true,true,false,10);
        change.reset();
        change.updateLyricLayout(true,false,true,20);
        assertFalse(change.holdingLyricLayout());
        change.updateLyricLayout(true,true,false,30);
        change.updateLyricLayout(true,false,true,40);
        assertTrue(change.holdingLyricLayout());
        change.reset();
        assertFalse(change.holdingLyricLayout());
        change.updateLyricLayout(true,true,false,50);
        change.updateLyricLayout(true,false,true,60);
        change.updateLyricLayout(false,false,true,70);
        assertFalse(change.holdingLyricLayout());
        change.updateLyricLayout(false,true,false,80);
        change.updateLyricLayout(true,false,true,90);
        assertFalse(change.holdingLyricLayout());
    }
}
