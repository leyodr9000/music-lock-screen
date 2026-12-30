package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class LyricLayoutTest {
    @Test public void liveWindowAccountsForFocusBelowCenterAndPreservesTimelineRadius() {
        for(int height=90;height<=850;height+=10) for(float step:new float[]{34,49,65,92}) {
            int previous=Math.min(10,2+(int)Math.ceil((height*.5f+25)/step));
            assertEquals(previous,LyricLayout.radius(height,25,step,false,10));
            int radius=LyricLayout.radius(height,25,step,true,10);
            org.junit.Assert.assertTrue(radius>=previous && radius<=10);
            float center=height*.5f+LyricLayout.liveOffset(height,step*10,25);
            org.junit.Assert.assertTrue(radius==10 || radius*step>center+25);
        }
    }

    @Test public void liveHistoryCentersWithItsCurrentLine() {
        // Bilingual lines at 25/22 dp with a 22 dp gap, as in the lock screen.
        float active=25*1.95f, prior=22*1.95f, gap=22;
        assertEquals(0,LyricLayout.liveOffset(400,0,active),.001f);
        for (int rows=1;rows<=2;rows++) for (float wrap:new float[]{0,25*1.14f}) {
            float history=rows*(prior+gap)+wrap;
            float offset=LyricLayout.liveOffset(440,history,active);
            float top=offset+LyricLayout.distance(-rows,25,22,gap,1.95f)-prior/2-wrap;
            assertEquals(-top,offset+active/2,.001f);
        }
    }

    @Test public void compactStageProtectsCurrentLineAndWrappedTranslation() {
        float active=25*(1.95f+1.14f);
        for (int height=80;height<=460;height++) {
            float offset=LyricLayout.liveOffset(height,160,active);
            float bottom=height*.5f+offset+active*.5f;
            assertEquals(Math.max(0,Math.min(80,height*.285f-active*.5f)),offset,.001f);
            org.junit.Assert.assertTrue(bottom<=height);
            if (offset>0) org.junit.Assert.assertTrue(bottom<=height*.785f+.001f);
        }
    }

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

    @Test public void duetBalancesBothRowsAndKeepsSpacingDuringMotion() {
        for (float current:new float[]{18,36}) for (float h:new float[]{1.18f,1.95f}) {
            float gap=22, other=25;
            float radius=(current*h+gap)/2;
            assertEquals(-radius,LyricLayout.distance(-1,1,current,other,gap,h),.001f);
            assertEquals(radius,LyricLayout.distance(0,1,current,other,gap,h),.001f);
            for (int k=0;k<=10;k++) for (int i=-35;i<=25;i++) {
                float spread=k*.1f, x=i*.1f;
                float first=LyricLayout.distance(x,spread,current,other,gap,h);
                float second=LyricLayout.distance(x+1,spread,current,other,gap,h);
                float a=LyricLayout.size(current,other,LyricLayout.focus(x,spread));
                float b=LyricLayout.size(current,other,LyricLayout.focus(x+1,spread));
                assertEquals(gap+(a+b)*h*.5f,second-first,.001f);
            }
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
