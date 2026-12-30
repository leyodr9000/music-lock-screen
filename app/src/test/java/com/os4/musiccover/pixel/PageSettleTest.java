package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.os4.musiccover.pixel.PageSettle.Action.*;

public class PageSettleTest {
    private final PageSettle guard=new PageSettle();
    private final Object card=new Object();

    @Test public void waitsForTheLastPixelAndSamePageAcrossFrames() {
        assertFalse(guard.centered(card,2,0));
        assertFalse(guard.centered(card,1,35));
        assertFalse(guard.centered(card,0,70));
        assertFalse(guard.centered(card,0,117));
        assertTrue(guard.centered(card,0,118));
        Object replacement=new Object();
        assertFalse(guard.centered(replacement,0,119));
        assertTrue(guard.centered(replacement,0,167));
    }

    @Test public void touchOrAnotherFlingCancelsThePreviousLanding() {
        assertFalse(guard.centered(card,0,10));
        guard.interrupt();
        assertFalse(guard.centered(card,0,250));
        guard.reset();
        assertFalse(guard.centered(card,0,500));
        assertTrue(guard.centered(card,0,548));
    }

    @Test public void sceneWaitsForStableSelectionAndIndex() {
        assertFalse(guard.centered("music",0,0));
        assertFalse(guard.centered("music",1,44));
        assertFalse(guard.centered("video",1,80));
        assertFalse(guard.centered("music",0,112));
        assertTrue(guard.centered(new String("music"),0,160));
    }

    @Test public void deletedFirstPageRequestsFreshLayoutBeforeAligning() {
        assertEquals(WAIT,guard.check(card,1148,1096,0));
        assertEquals(LAYOUT,guard.check(card,1148,1096,80));
        assertEquals(WAIT,guard.check(card,1148,1096,130));
        assertEquals(ALIGN,guard.check(card,1148,1096,181));
        assertEquals(RELEASE,guard.check(card,1148,1096,350));
        assertEquals(RELEASE,guard.check(card,1148,1096,700));
    }

    @Test public void ongoingFlingOrNewPageRestartsTheTimer() {
        for (int i=0;i<20;i++) assertEquals(WAIT,guard.check(card,1400-i*16,1096,50*i));
        assertEquals(WAIT,guard.check(new Object(),1096,1096,2000));
    }

    @Test public void minorOffsetsOnlyReleaseTheSensor() {
        assertEquals(WAIT,guard.check(card,14,1096,0));
        assertEquals(WAIT,guard.check(card,14,1096,200));
        assertEquals(RELEASE,guard.check(card,14,1096,321));
        guard.reset();
        assertEquals(WAIT,guard.check(card,14,1096,1000));
    }
}
