package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerTransitionTest {
    private final PlayerTransition transition=new PlayerTransition();

    @Test public void draggingCoastingAndReboundingNeverChooseANewHeight() {
        for (int start=0;start<=1;start++) {
            transition.snap(start);
            for (long t:new long[]{0,16,90,360,1800,1850}) {
                assertFalse(transition.frame(true,t%3==0,t,1));
                assertEquals(start,transition.travel(),0);
                assertEquals(start,transition.foreground(),0);
                assertEquals(start,transition.pill(),0);
                assertEquals(1-start,transition.rows(),0);
            }
            assertFalse(transition.frame(false,start==1,2000,1));
            assertEquals(start,transition.travel(),0);
        }
    }

    @Test public void bothDirectionsUseTheNotificationSpringsFromTheLandingFrame() {
        for (int target=0;target<=1;target++) {
            transition.snap(1-target);
            MotionSpring expected=new MotionSpring();
            expected.start(1-target,0,target,target==1 ? MotionSpring.SHELF : MotionSpring.CARD,true);
            for (int ms:new int[]{0,16,43,80,120,170,240,800}) {
                boolean done=expected.sample(ms);
                assertEquals(!done,transition.frame(false,target==1,2750+ms,1));
                assertEquals(expected.value,transition.amount,1e-6f);
                assertTrue(transition.travel()>=0 && transition.travel()<=1);
            }
            assertEquals(target,transition.travel(),0);
            assertEquals(0,transition.rowFlex(),0);
        }
    }

    @Test public void visibleReboundAtBothEndsNeverOvershootsTheLayoutOrAlpha() {
        for (int target=0;target<=1;target++) {
            transition.snap(1-target);
            float previous=1-target,peak=0;
            for(int t=0;t<=800;t+=8) {
                transition.frame(false,target==1,t,1);
                float y=transition.travel();
                assertTrue(target==1 ? y>=previous : y<=previous);
                previous=y;
                assertTrue(transition.amount>=0 && transition.amount<=1);
                assertTrue(Math.abs(transition.rowFlex())<=.34f);
                float rendered=360*y-36*transition.rowFlex();
                peak=Math.max(peak,target==1 ? rendered-360 : -rendered);
            }
            assertTrue(peak>4 && peak<13);
            assertEquals(0,transition.rowFlex(),0);
        }
    }

    @Test public void regrabDuringOvershootFreezesTheMatrixAndDisabledAnimationClearsIt() {
        transition.frame(false,false,0,1);
        transition.frame(false,false,250,1);
        float flex=transition.rowFlex();
        assertTrue(flex>.1f);
        assertFalse(transition.frame(true,true,1000,1));
        assertEquals(flex,transition.rowFlex(),0);
        assertTrue(transition.frame(false,true,2000,1));
        assertEquals(flex,transition.rowFlex(),1e-6f);
        assertFalse(transition.frame(false,true,2016,0));
        assertEquals(0,transition.rowFlex(),0);
    }

    @Test public void regrabFreezesTheRenderedFrameAndRestartsWithoutElapsedTime() {
        for (boolean reverse:new boolean[]{false,true}) {
            transition.snap(1);
            assertTrue(transition.frame(false,false,0,1));
            assertTrue(transition.frame(false,false,100,1));
            float held=transition.travel();
            assertTrue(held>0 && held<1);
            assertFalse(transition.frame(true,true,120,1));
            assertFalse(transition.frame(true,false,1000,1));
            assertEquals(held,transition.travel(),0);
            assertTrue(transition.frame(false,reverse,1200,1));
            assertEquals(held,transition.travel(),0);
            assertTrue(transition.frame(false,reverse,1250,1));
            assertTrue(reverse ? transition.travel()>held : transition.travel()<held);
            assertFalse(transition.frame(false,reverse,2000,1));
            assertEquals(reverse?1:0,transition.travel(),0);
        }
    }

    @Test public void disabledAnimationsStillWaitForLandingAndScaleAppliesToElapsedTime() {
        assertFalse(transition.frame(true,false,0,0));
        assertEquals(1,transition.travel(),0);
        assertFalse(transition.frame(false,false,200,0));
        assertEquals(0,transition.travel(),0);
        assertTrue(transition.frame(false,true,300,2));
        assertTrue(transition.frame(false,true,460,2));
        float scaled=transition.travel();
        transition.snap(0);
        assertTrue(transition.frame(false,true,600,1));
        assertTrue(transition.frame(false,true,680,1));
        assertEquals(scaled,transition.travel(),0);
        assertFalse(transition.frame(false,true,681,0));
        assertEquals(1,transition.travel(),0);
    }
}
