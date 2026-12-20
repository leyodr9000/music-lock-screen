package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class ShadeMotionTest {
    @Test public void miniShelfFollowsThePlayerWithoutAnAbruptCut() {
        float oldCard=0,oldRows=0;
        for (int i=0;i<=100;i++) {
            float t=i/100f;
            float card=ShadeMotion.miniPlayerAlpha(t),rows=ShadeMotion.miniRowsAlpha(t);
            assertTrue(card>=oldCard && card-oldCard<.025f);
            assertTrue(rows>=oldRows && rows-oldRows<.025f);
            assertTrue(card>=rows);
            assertTrue(ShadeMotion.miniOffsetDp(t,true)>=ShadeMotion.miniOffsetDp(t,false));
            oldCard=card;
            oldRows=rows;
        }
        assertEquals(0f,ShadeMotion.miniPlayerAlpha(0),0);
        assertEquals(0f,ShadeMotion.miniRowsAlpha(0),0);
        assertEquals(1f,oldCard,0);
        assertEquals(1f,oldRows,0);
        assertEquals(0f,ShadeMotion.miniOffsetDp(1,true),0);
        assertEquals(0f,ShadeMotion.miniOffsetDp(1,false),0);
        assertTrue(ShadeMotion.miniRowsAlpha(.5f)>.25f);
    }
    @Test public void nativeCardOwnsTheEndOfTheGesture() {
        assertEquals(1057f,ShadeMotion.offset(1057,2670,0),0);
        assertEquals(0f,ShadeMotion.offset(1057,2670,ShadeMotion.HANDOFF),0);
        assertEquals(0f,ShadeMotion.offset(400,2670,1),0);
        assertEquals(1f,ShadeMotion.background(0),0);
        assertEquals(0f,ShadeMotion.background(ShadeMotion.HANDOFF),0);
    }
    @Test public void intermediateOffsetsStayWithinAvailableSpace() {
        float old=1,prev=1057;
        for (int i=0;i<=1000;i++) {
            float p=i/1000f;
            int room=Math.max(0,1057-2*i);
            float next=ShadeMotion.background(p);
            float move=ShadeMotion.offset(room,2670,p);
            assertTrue(next>=0 && next<=old);
            assertTrue(move>=0 && move<=room && move<=prev);
            assertTrue(prev-move<9);
            old=next;
            prev=move;
        }
    }
}
