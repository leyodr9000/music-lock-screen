package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class PixelCoverTest {
    @Test public void pixel10ProReclaimsEmptyFooterAndRestoresSpaceForIncomingPill() {
        SceneLayout layout=new SceneLayout();
        for (int n=0;n<100;n++) {
            assertTrue(layout.dock(2856,3f,744,1272,1975,2209));
            assertEquals(637,layout.bottom-layout.top);
            assertTrue(layout.useFreeFooter(2856,3f,744,1272,1975,2209,72));
            assertEquals(1201,layout.bottom-layout.top);
            assertTrue(744+layout.travel>=2209+30);
            assertTrue(1272+layout.travel<=2856-72);
            assertTrue(layout.dock(2856,3f,744,1272,1975,2209));
            assertFalse(layout.useFreeFooter(2856,3f,744,1272,1975,2209,-1));
            assertEquals(1945,1272+layout.travel);
        }
    }

    @Test public void pixel10ProWeatherLeavesNoContentInClockOrForecast() {
        SceneLayout layout=new SceneLayout();
        for (int inset:new int[]{-1,144,72}) {
            assertTrue(layout.prepare(2856,3f,1116,1644,1975,2209,true));
            assertEquals(inset==72,layout.useFreeFooter(2856,3f,1116,1644,1975,2209,inset));
            assertEquals(1116,layout.top);
            assertEquals(inset==72 ? 1945 : 1381,layout.bottom);
            assertEquals(inset==72 ? 2246 : 1417,1116+layout.travel);
            assertTrue(layout.bottom+36<=1116+layout.travel);
        }
        assertTrue(layout.prepare(2856,3f,1116,1644,1975,2209,false));
        assertEquals(0,layout.travel);
        assertEquals(1680,layout.top);
        assertEquals(1945,layout.bottom);
    }

    @Test public void tallForecastCanWaitForFooterWithoutKeepingPreviousStage() {
        SceneLayout layout=new SceneLayout();
        assertTrue(layout.prepare(2856,3,744,1272,1975,2209,true));
        assertTrue(layout.prepare(2856,3,1250,1778,1975,2209,true));
        assertEquals(0,layout.travel);
        assertEquals(0,layout.bottom-layout.top);
        assertFalse(layout.useFreeFooter(2856,3,1250,1778,1975,2209,-1));
        assertTrue(layout.useFreeFooter(2856,3,1250,1778,1975,2209,72));
        assertEquals(1250,layout.top);
        assertEquals(1945,layout.bottom);
        assertFalse(layout.prepare(2856,3,1250,1778,1975,2209,false));
        assertFalse(layout.prepare(2856,3,-1,527,1975,2209,true));
    }

    @Test public void forecastReflowDoesNotFeedTranslationBackIntoMeasuredTop() {
        SceneLayout.Anchor anchor=new SceneLayout.Anchor();
        SceneLayout layout=new SceneLayout();
        assertEquals(1116,anchor.read(1116,0));
        assertEquals(1116,anchor.read(1116,301));
        assertEquals(1116,anchor.read(1417,301));
        int applied=301;
        for (int n=0;n<100;n++) {
            int base=n%2==0 ? 744 : 1116;
            assertEquals(base,anchor.read(base+applied,applied));
            assertTrue(layout.prepare(2856,3,base,base+528,1975,2209,true));
            assertEquals(base,layout.top);
            applied=layout.travel;
            assertEquals(1417,base+applied);
            assertEquals(base,anchor.read(1417,applied));
        }
        assertEquals(744,anchor.read(744,0));
        assertEquals(744,anchor.read(744,673));
    }

    @Test public void highGestureAreaAndShorterPixel7ProSlotStayAbove() {
        SceneLayout layout=new SceneLayout();
        assertTrue(layout.dock(2856,3f,744,1272,1975,2209));
        assertFalse(layout.useFreeFooter(2856,3f,744,1272,1975,2209,144));
        assertEquals(673,layout.travel);
        assertTrue(layout.dock(3120,3.5f,606,1222,2239,2481));
        assertFalse(layout.useFreeFooter(3120,3.5f,606,1222,2239,2481,84));
        assertEquals(2204,1222+layout.travel);
    }

    @Test public void pixel9ProXLRespectsInsetAndSensorEvenAtTightFit() {
        SceneLayout layout=new SceneLayout();
        for (int inset=0;inset<=150;inset++) {
            assertTrue(layout.dock(2992,3f,739,1267,2118,2348));
            boolean below=layout.useFreeFooter(2992,3f,739,1267,2118,2348,inset);
            if (inset==72) assertTrue(below);
            if (below) {
                assertTrue(739+layout.travel>=2348+18);
                assertTrue(1267+layout.travel<=2992-inset-3);
                assertEquals(2088,layout.bottom);
            } else assertEquals(2088,1267+layout.travel);
        }
    }

    @Test public void occupiedLowerSlotAndAbsentSensorNeverForceAnUnsafeMove() {
        SceneLayout layout=new SceneLayout();
        assertTrue(layout.dock(2992,3f,739,1267,1800,2040));
        int original=layout.travel;
        assertFalse(layout.useFreeFooter(2992,3f,739,1267,1800,2040,72));
        assertEquals(original,layout.travel);
        assertFalse(layout.useFreeFooter(2992,3f,739,1267,0,0,72));
        assertEquals(original,layout.travel);
    }

    @Test public void cropAlwaysStaysInsidePhotoAndStageAtPixelResolutions() {
        // Spec resolutions, with synthetic available heights for different display scales.
        CoverWindow c=new CoverWindow();
        for (int[] display:new int[][]{{1080,2400},{1280,2856},{1344,2992},{1440,3120}}) {
            for (float fraction:new float[]{.22f,.42f,.58f}) {
                float room=display[1]*fraction;
                for (float scale:new float[]{.5f,.75f,1f}) {
                    float last=-Float.MAX_VALUE;
                    for (float bias:new float[]{0,.1f,.34f,.55932f,.75f,1}) {
                        c.fit(display[0],400,400+room,false,scale,bias);
                        assertEquals(Math.min(room,display[0])*scale,c.end-c.start,.001f);
                        assertTrue(c.start>=399.999f && c.end<=400+room+.001f);
                        assertTrue(c.top<=c.start+.001f && c.top+c.edge>=c.end-.001f);
                        assertTrue(c.top>=last);
                        last=c.top;
                    }
                }
            }
        }
    }

    @Test public void squareCoverShrinksWithoutStretchingAndInvalidSettingsReset() {
        CoverWindow c=new CoverWindow();
        c.fit(1280,744,1945,true,1f,0);
        float full=c.edge;
        c.fit(1280,744,1945,true,.5f,1);
        assertEquals(full*.5f,c.edge,0);
        assertEquals(c.edge,c.end-c.start,.001f);
        assertEquals(1f,CoverWindow.height(Float.NaN),0);
        assertEquals(.5f,CoverWindow.height(-1f),0);
        assertEquals(1f,CoverWindow.height(3f),0);
    }
}
