package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class MotionSpringTest {
    @Test public void rapidReversalPreservesMotionAndComesToRest() {
        MotionSpring s=new MotionSpring();
        s.start(0,0,1,MotionSpring.SHELF,true);
        s.sample(83);
        float position=s.value,velocity=s.velocity;
        assertTrue(velocity>0);
        s.start(position,velocity,0,MotionSpring.SLOW,true);
        s.sample(0);
        assertEquals(position,s.value,1e-6f);
        assertEquals(velocity,s.velocity,1e-6f);
        s.sample(8);
        assertTrue(s.value>position);
        for(int i=16;i<500;i+=8) {
            if (s.sample(i)) break;
            assertTrue(s.value>=0 && s.value<=1);
        }
        assertEquals(0,s.value,0);
        assertEquals(0,s.velocity,0);
    }

    @Test public void layoutAndAlphaReachExactEndpointsAtDifferentRefreshRates() {
        for (MotionSpring.Spec spec:new MotionSpring.Spec[]{MotionSpring.DEFAULT, MotionSpring.SLOW,
                MotionSpring.SHELF,MotionSpring.CARD,MotionSpring.EFFECT,MotionSpring.FADE}) {
            for (int hz:new int[]{30,60,90,120,144}) for(int goal=0;goal<=1;goal++) {
                MotionSpring s=new MotionSpring();
                s.start(1-goal,0,goal,spec,true);
                float previous=s.value;
                for (int frame=0;frame<=hz;frame++) {
                    boolean done=s.sample(frame*1000f/hz);
                    assertTrue(s.value>=0 && s.value<=1);
                    assertTrue(goal==1 ? previous<=s.value : previous>=s.value);
                    previous=s.value;
                    if(done) break;
                }
                assertEquals(goal,s.value,0);
                assertEquals(0,s.velocity,0);
            }
        }
    }

    @Test public void missedFramesDontChangeTheNextPosition() {
        MotionSpring a=new MotionSpring(),b=new MotionSpring();
        a.start(4.3f,2,5,MotionSpring.SLOW,false);
        b.start(4.3f,2,5,MotionSpring.SLOW,false);
        for(int i=0;i<180;i++) a.sample(i);
        a.sample(180);b.sample(180);
        assertEquals(a.value,b.value,0);
        assertEquals(a.velocity,b.velocity,0);
        assertTrue(a.value>4.8f);
    }

    @Test public void fastAccentCanBounceWithoutAffectingTheBoundedLayout() {
        MotionSpring s=new MotionSpring();
        s.start(1,0,0,MotionSpring.FAST,false);
        s.sample(140);
        assertTrue(s.value<0 && s.value>-.1f);
        assertTrue(s.sample(800));
        assertEquals(0,s.value,0);
    }

    @Test public void swipeCanBeRegrabbedFlickedOrCancelled() {
        assertFalse(ShadeMotion.snapPage(false,0,.15f,0,28));
        assertTrue(ShadeMotion.snapPage(false,0,.32f,0,60));
        assertFalse(ShadeMotion.snapPage(false,0,.12f,0,14));
        assertTrue(ShadeMotion.snapPage(false,0,.12f,3,14));
        assertFalse(ShadeMotion.snapPage(true,1,.9f,-2,14));
        assertTrue(ShadeMotion.snapPage(false,.75f,.6f,0,30));
        assertFalse(ShadeMotion.snapPage(true,.52f,.45f,0,10));
        assertFalse(ShadeMotion.snapPage(false,0,0,0,50));
    }

    @Test public void swipeEdgesResistAndReverseWithoutJumping() {
        assertEquals(.57f,ShadeMotion.dragPage(.34f,.23f),.0001f);
        assertEquals(.34f,ShadeMotion.dragPage(.34f,0),0);
        assertTrue(ShadeMotion.dragPage(0,-5)>-.056f);
        assertTrue(ShadeMotion.dragPage(1,5)<1.056f);
        assertFalse(ShadeMotion.snapPage(false,0,.54f,-3,95));
        assertTrue(ShadeMotion.snapPage(true,1,.86f,0,26));
        assertFalse(ShadeMotion.snapPage(true,1,.68f,0,60));
    }

    @Test public void capsuleArrivesWithOneClearReboundThenSettles() {
        MotionSpring s=new MotionSpring();
        s.start(0,0,1,MotionSpring.POP,false);
        s.sample(145);
        assertTrue(s.value>1.22f && s.value<1.30f);
        s.sample(460);
        assertEquals(1,s.value,.02);
    }

    @Test public void visualBounceHasRoomButNeverPullsLayoutBeyondTheEndpoint() {
        MotionSpring spring=new MotionSpring();
        spring.start(0,0,1,MotionSpring.ART,false);
        spring.sample(236);
        assertTrue(ShadeMotion.coverScale(spring.value,0,0,true)>1.04f);
        assertEquals(1.028f,ShadeMotion.coverScale(spring.value,0,0,false),.0001f);
        spring.start(0,0,1,MotionSpring.ROWS,false);
        spring.sample(258);
        assertEquals(.205f,ShadeMotion.rowFlex(spring.value,1),.01f);
        assertEquals(.34f,ShadeMotion.rowFlex(2,0),0);
        spring.start(7,0,8,MotionSpring.LYRIC,false);
        spring.sample(235);
        assertTrue(spring.value>8.09f && spring.value<8.12f);
        assertTrue(spring.sample(800));
        assertEquals(8,spring.value,0);
    }

    @Test public void largeArtMasksTheEntireStripUntilLyricsRowsOrShadeReplaceIt() {
        assertEquals(255,ShadeMotion.artMaskAlpha(1,0,0,0));
        assertEquals(0,ShadeMotion.artMaskAlpha(0,0,0,0));
        assertEquals(0,ShadeMotion.artMaskAlpha(1,1,0,0));
        assertEquals(0,ShadeMotion.artMaskAlpha(1,0,1,0));
        assertEquals(0,ShadeMotion.artMaskAlpha(1,0,0,1));
        assertEquals(128,ShadeMotion.artMaskAlpha(1,.5f,0,0));
    }

    @Test public void shortMediaTapCompressesThenRebounds() {
        MotionSpring s=new MotionSpring();
        s.start(0,30,0,MotionSpring.POP,false);
        assertFalse(s.sample(0));
        s.sample(54);
        assertTrue(s.value>.7f);
        s.sample(200);
        assertTrue(s.value<-.15f);
        assertTrue(s.sample(800));
    }

    @Test public void artAndColorsRespectAnimatorScaleWithoutOvershoot() {
        assertEquals(1,MotionSpring.blend(0,0),0);
        assertEquals(0,MotionSpring.blend(0,1),0);
        assertEquals(MotionSpring.blend(75,1),MotionSpring.blend(150,2),0);
        float last=0;
        for(int ms=0;ms<=500;ms++) {
            float v=MotionSpring.blend(ms,1);
            assertTrue(v>=last && v<=1);
            last=v;
        }
        assertEquals(1,last,0);
    }
}
