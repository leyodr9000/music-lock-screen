package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class LyricLayoutTest {
    @Test public void bothCoversConvergeOnTheSameLyricBackdrop() {
        assertEquals(.36f,LyricLayout.backdropWeight(true,0),.00001f);
        assertEquals(.82f,LyricLayout.backdropWeight(false,0),.00001f);
        assertEquals(LyricLayout.backdropWeight(false,1),LyricLayout.backdropWeight(true,1),0);
        for (int i=0;i<=100;i++) {
            float t=i/100f;
            assertEquals(.82f*(1-.58f*t),LyricLayout.backdropWeight(false,t),.00001f);
            assertEquals(.36f*(1-t)+.3444f*t,LyricLayout.backdropWeight(true,t),.00001f);
        }
    }

    @Test public void sizesFollowFocusOnly() {
        assertEquals(30,LyricLayout.size(30,18,LyricLayout.focus(0)),.001f);
        assertEquals(24,LyricLayout.size(30,18,LyricLayout.focus(-.5f)),.001f);
        assertEquals(18,LyricLayout.size(30,18,LyricLayout.focus(2)),.001f);
        assertEquals(26,LyricLayout.size(26,26,LyricLayout.focus(.35f)),.001f);
    }

    @Test public void adjacentRowsKeepGapThroughoutScroll() {
        for (float height:new float[]{1.18f,1.95f}) for (float current:new float[]{18,36})
            for (float other:new float[]{14,36}) for (float gap:new float[]{4,48})
                for (int n=-30;n<=20;n++) {
                    float a=n*.1f,b=a+1;
                    float end=LyricLayout.distance(a,current,other,gap,height)
                            +LyricLayout.size(current,other,LyricLayout.focus(a))*height/2;
                    float start=LyricLayout.distance(b,current,other,gap,height)
                            -LyricLayout.size(current,other,LyricLayout.focus(b))*height/2;
                    assertEquals(gap,start-end,.001f);
                }
    }

    @Test public void longLinePansOnlyWithinItsBounds() {
        assertEquals(0,LyricLayout.scroll(20,90,100),.001f);
        assertEquals(0,LyricLayout.scroll(0,240,100),.001f);
        assertEquals(45,LyricLayout.scroll(100,240,100),.001f);
        assertEquals(140,LyricLayout.scroll(240,240,100),.001f);
    }
}
