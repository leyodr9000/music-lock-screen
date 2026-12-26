package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class SceneHandoffTest {
    @Test public void carouselReplacementsAreNotAuthTransitions() {
        for (String gate:new String[]{"media-hidden","no-carousel","no-layout","detached","no-bounds",
                "no-page","no-identity","layer","layout","session"}) assertTrue(gate,SceneFade.rebinding(gate));
        for (String gate:new String[]{"disabled","settling","occluded","bar-state-0","going-away",
                "fading-away","bouncer","bouncer-guard","dreaming","shade","read-failed"})
            assertFalse(gate,SceneFade.rebinding(gate));
    }

    @Test public void compactWakeHasOneDeadlineAcrossSlotChanges() {
        SceneFade.MiniWake m=new SceneFade.MiniWake();
        assertFalse(m.frame(true,false,"no-layout",0));
        assertFalse(m.frame(true,true,"session",2));
        assertFalse(m.frame(true,false,"display-off",20));
        assertFalse(m.frame(true,false,"dreaming",50000));
        assertTrue(m.frame(true,false,"no-bounds",50100));
        assertTrue(m.frame(true,false,"layer",50399));
        assertFalse(m.frame(true,false,"session",50400));
        assertFalse(m.frame(true,false,"no-layout",50401));
    }

    @Test public void compactStackKeepsOffsetFromSleepThroughTheFirstViewFrames() {
        SceneFade.MiniWake m=new SceneFade.MiniWake();
        assertFalse(m.frame(true,false,"display-off",0));
        assertFalse(m.holdStack());
        for (String gate:new String[]{"display-off","dozing","dreaming"}) {
            assertFalse(m.frame(true,true,"session",1));
            assertFalse(m.holdStack());
            assertFalse(m.frame(true,false,gate,10));
            assertTrue(m.holdStack());
            assertFalse(m.frame(true,false,gate,60000));
            assertTrue(m.holdStack());
            assertTrue(m.frame(true,false,"native-card",60020));
            assertTrue(m.holdStack());
            assertFalse(m.frame(true,true,"session",60040));
            assertFalse(m.holdStack());
        }
    }

    @Test public void missingPlayerAndLostEligibilityReleaseTheStack() {
        for (boolean active:new boolean[]{true,false}) {
            SceneFade.MiniWake m=new SceneFade.MiniWake();
            m.frame(true,true,"session",1);
            m.frame(true,false,"display-off",2);
            assertTrue(m.holdStack());
            assertEquals(active,m.frame(active,false,"native-card",10));
            assertEquals(active,m.holdStack());
            assertFalse(m.frame(true,false,"native-card",310));
            assertFalse(m.holdStack());
        }
    }

    @Test public void cancelledCompactWakeNeverOutlivesTheLock() {
        for (String reason:new String[]{"going-away","occluded","bar-state-0","bouncer","disabled"}) {
            SceneFade.MiniWake m=new SceneFade.MiniWake();
            m.frame(true,true,"session",1);
            m.frame(true,false,"dozing",2);
            assertFalse(m.frame(true,false,reason,3));
            assertFalse(m.holdStack());
            assertFalse(m.frame(true,false,"no-carousel",4));
        }
    }

    @Test public void requiresRealExitThenStableReturn() {
        SceneFade.CancelledExit e=new SceneFade.CancelledExit();
        assertFalse(e.sample(true,"going-away","transition",0));
        assertFalse(e.sample(false,"going-away","lock",100));
        assertFalse(e.sample(false,"fading-away","lock",130));
        assertFalse(e.sample(false,"fading-away","lock",225));
        assertTrue(e.sample(false,"fading-away","lock",226));
        assertFalse(e.waiting());
    }

    @Test public void cannotResumeFreshFadeOrUnlockOrShade() {
        for (String scene:new String[]{"overlay","other","unavailable",null}) {
            SceneFade.CancelledExit e=new SceneFade.CancelledExit();
            assertFalse(e.sample(true,"fading-away","transition",0));
            assertFalse(e.sample(false,"fading-away","lock",120));
            assertFalse(e.sample(true,"going-away","transition",130));
            assertFalse(e.sample(false,"fading-away",scene,140));
            assertFalse(e.sample(false,"fading-away","lock",150));
            assertFalse(e.sample(false,"fading-away","lock",280));
        }
    }

    @Test public void noReturnWithoutTransitionOrAfterDeadline() {
        SceneFade.CancelledExit e=new SceneFade.CancelledExit();
        e.sample(true,"going-away","lock",100);
        assertFalse(e.sample(false,"fading-away","lock",200));
        assertFalse(e.sample(false,"fading-away","lock",320));
        assertFalse(e.sample(false,"fading-away","transition",450));
        assertFalse(e.sample(false,"fading-away","lock",950));
        assertFalse(e.sample(false,"fading-away","lock",1100));
    }

    @Test public void shadeReturnIsOneFadeEvenWithASecondSlot() {
        ShadeMotion.CompactReturn m=new ShadeMotion.CompactReturn();
        m.frame(true,true,false,0,0);
        m.frame(true,false,true,1,100);
        assertTrue(m.frame(true,false,false,0,5000));
        assertEquals(0f,m.alpha(0,-1,5000),0f);
        float first=m.alpha(0,-1,5040);
        assertTrue(first>0);
        assertFalse(m.frame(true,true,false,0,5050));
        assertTrue(m.frame(true,false,false,0,5060));
        assertTrue(m.alpha(0,-1,5070)>=first);
    }

    @Test public void fingerAndCardStaySeparatedDuringDrag() {
        assertEquals(1416-72,SceneLayout.liftOnExit(1416,739,2000,3,1));
        assertEquals(1416-5,SceneLayout.liftOnExit(1416,739,2120,3,1));
        assertEquals(1416,SceneLayout.liftOnExit(1416,739,2120,3,0));
        assertEquals(0,SceneLayout.liftOnExit(0,739,2400,3,1));
    }
}
