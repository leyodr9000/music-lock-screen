package com.os4.musiccover.pixel;

import com.os4.musiccover.PlayerPlacement;
import org.junit.Test;
import static org.junit.Assert.*;

public class PillSlotTest {
    private final DockGeometry.PillSlot slot = new DockGeometry.PillSlot();

    @Test public void pixel11ProManualTravelContinuesPast36DpAndAutoResets() {
        int inset=slot.bottomInset(2856,3,108,108);
        for (int gap : new int[]{-1,36,35,24,12,1,0,-1}) {
            slot.measure(1280,2856,3,2679,inset,523,1976,757,2210,1650,gap,0);
            PlayerPlacement preview=PlayerPlacement.decode(slot.range.encode());
            assertNotNull(preview);
            assertEquals(0,preview.margin(preview.last));
            int y=2856-180-(gap<0?36:gap)*3;
            assertEquals(y,preview.top(gap));
            assertEquals(y,slot.y(180,0),0);
            assertEquals(y+3,slot.y(174,0),0);
            assertFalse(slot.acceptsDown(2748));
            assertTrue(slot.acceptsDown(2747));
        }
    }

    @Test public void manualPillReservesRealButtonsAcrossDensities() {
        for (float dp : new float[]{2.625f,3,3.5f,4}) {
            int nav=Math.round(48*dp);
            int inset=slot.bottomInset(2856,dp,nav,Math.round(60*dp));
            slot.measure(1280,2856,dp,2679,inset,0,0,0,0,1600,0,nav);
            assertEquals(48,slot.range.margin(slot.range.last));
            assertEquals(2856-nav,slot.y(slot.range.card,90)+slot.range.card,0);
        }
    }

    @Test public void dadaAlignsToShortcutCentersWithGestureOnlyInset() {
        int inset=slot.bottomInset(2670,3.25f,0,104);
        assertEquals(75,inset);
        slot.measure(1200,2670,3.25f,2488,inset,518,1954,682,2118,1650,-1);
        assertEquals(2488,slot.center,0);
        assertEquals(2488,slot.y(195,0)+97.5f,0);
        assertEquals(2488,slot.y(189,0)+94.5f,0);
        assertEquals(26,slot.range.margin(slot.range.top(-1)));
        assertEquals(23,slot.range.margin(slot.range.last));
        assertTrue(slot.acceptsDown(2565));
        assertFalse(slot.acceptsDown(2566));
        slot.measure(1200,2670,3.25f,2488,inset,518,1954,682,2118,1650,23);
        assertTrue(slot.center>2488);
        assertEquals(2595,slot.y(195,0)+195,0);
        assertTrue(2566-slot.y(189,0)-2*3.25f>=48*3.25f);
    }

    @Test public void navigationIsAlwaysReservedEvenWhenGestureBandIsTaller() {
        for(int navigation : new int[]{72,96,144}) {
            int inset=slot.bottomInset(2400,3,navigation,96);
            assertEquals(navigation,inset);
            slot.measure(1080,2400,3,2330,inset,0,0,0,0,1500,0);
            assertEquals(2400-navigation,slot.y(180,0)+180,0);
            assertFalse(slot.acceptsDown(2400-Math.max(navigation,96)));
        }
    }

    @Test public void automaticGestureAllowanceNeverOverridesLowFingerprint() {
        int inset=slot.bottomInset(2640,3.5f,0,112);
        slot.measure(1216,2640,3.5f,2444,inset,509,2296,707,2494,1700,-1);
        assertTrue(slot.above);
        assertEquals(2296-42,slot.y(210,0)+210,0);
        slot.measure(1216,2640,3.5f,2444,inset,509,2296,707,2494,1700,0);
        assertEquals(2640-inset,slot.y(210,0)+210,0);
    }

    @Test public void pjd110DragUpAndResetKeepBothPillsTogether() {
        int min=1093+644+35;
        for (int gap : new int[]{-1,0,110,160,185,4096,-1}) {
            slot.measure(1216,2640,3.5f,2444,84,509,2296,707,2494,min,gap);
            PlayerPlacement preview=PlayerPlacement.decode(slot.range.encode());
            assertNotNull(preview);
            assertFalse(preview.below());
            assertTrue(preview.above());
            assertEquals(preview.top(gap),slot.y(210,0),0);
            assertEquals(slot.y(210,0)+105,slot.y(203,0)+101.5f,0);
            assertTrue(slot.cardLimit>=1093+644);
            assertTrue(slot.y(210,90)+210<=2640-84);
            if (gap<0) assertTrue(slot.y(210,90)+210<=2296-42);
            if (gap<0) assertEquals(2149,slot.center,0);
            if (gap==160) assertEquals(2640-560-210,slot.y(210,0),0);
        }
    }

    @Test public void manualPillPassesThroughEntryContinuouslyAcrossDensities() {
        for (float dp : new float[]{2.5f,2.625f,3,3.5f,4}) {
            int h=Math.round(900*dp),inset=Math.round(34*dp);
            int top=Math.round(640*dp),bottom=Math.round(716*dp);
            int min=Math.round(526*dp),gap=Math.round(12*dp);
            int size=Math.round(60*dp);
            int last=h-inset-size;
            boolean overlaps=false;
            for(int n=0;n<500;n++) {
                slot.measure(1280,h,dp,h-60*dp,inset,525,top,755,bottom,min,n);
                assertTrue(slot.range.above() && !slot.range.below());
                int y=slot.range.top(n);
                assertTrue(y<=last && last-y<=Math.ceil(dp)+1);
                assertEquals(y,slot.y(size,0),0);
                assertEquals(y,slot.range.top(slot.range.margin(y)));
                assertTrue(y>=min && y+size<=h-inset);
                overlaps|=y<bottom && y+size>top;
                assertTrue(slot.y(size,90)+size<=h-inset);
                last=y;
            }
            assertTrue(overlaps);
            slot.measure(1280,h,dp,h-60*dp,inset,525,top,755,bottom,min,-1);
            assertTrue(slot.y(size,0)+size<=top-gap || slot.y(size,0)>=bottom+gap);
        }
    }

    @Test public void lineageEntryAllowsManualOverlapWhileAutomaticStillAvoidsIt() {
        int inset=slot.bottomInset(2460,2.75f,66,88);
        for (int gap : new int[]{-1,229,186,132,80,50,24,0,-1}) {
            slot.measure(1080,2460,2.75f,2298,inset,441,2058,639,2256,1227,gap);
            float y=slot.y(165,0);
            if (gap<0) assertTrue(y+165<=2058-33);
            if (gap==80) assertTrue(y<2256 && y+165>2058);
            if (gap==0) assertEquals(2394,y+165,0f);
            assertEquals(y,PlayerPlacement.decode(slot.range.encode()).top(gap),0f);
            assertEquals(y+82.5f,slot.y(159,0)+79.5f,0f);
        }
        assertFalse(slot.acceptsDown(2372));
        assertTrue(slot.acceptsDown(2371));
    }

    @Test public void noSensorPillStillRespectsNavigationAndPlayer() {
        slot.measure(1080,2400,3,2220,96,0,0,0,0,1520,0);
        assertEquals(2400-96-180,slot.y(180,0),0);
        assertFalse(slot.range.below());
        assertEquals(1520,slot.range.top(999));
        // The shortcut row at 2220 would put the bottom 6px inside navigation.
        assertEquals(2400-96-180,slot.range.top(-1));
    }

    @Test public void pjd110BothControlsClearEntryEvenDuringReveal() {
        slot.measure(1216,2640,3.5f,2444,84,509,2296,707,2494);
        assertTrue(slot.above);
        assertEquals(2149,slot.center,0);
        assertEquals(2009,slot.cardLimit);
        for (int height : new int[]{203,210}) {
            assertTrue(slot.y(height,0)>=slot.cardLimit+35);
            assertTrue(slot.y(height,95)+height<=2296-42);
        }
        PlayerPlacement p=new PlayerPlacement();
        p.measure(1216,2640,3.5f,866,644,827,2296,2494,slot.cardLimit,-1,slot.cardLimit-644,true);
        assertTrue(p.above());
        for (int gap=-1;gap<400;gap++)
            assertTrue(p.top(gap)+644<=slot.cardLimit);
    }

    @Test public void sceneConstrainsCardAndArtworkAsWell() {
        SceneLayout layout=new SceneLayout();
        assertTrue(layout.prepare(2640,3.5f,866,1510,2296,2494,true));
        layout.reservePill(2640,3.5f,866,1510,2296,2494,2009);
        assertEquals(2009,1510+layout.travel);
        assertEquals(2009-644-42,layout.bottom);
        assertTrue(layout.top<layout.bottom);
    }

    @Test public void originalShortcutRowRetainedWhenSafe() {
        slot.measure(1280,2856,3,2680,72,523,1975,757,2209);
        assertFalse(slot.above);
        assertEquals(2680,slot.center,0);
        slot.measure(1080,2400,3,2230,72,0,0,0,0);
        assertEquals(2230,slot.center,0);
        slot.measure(2208,1840,3,1680,64,142,1560,302,1720);
        assertEquals(1680,slot.center,0);
    }

    @Test public void lowSensorsAndNavigationInsetsAtDifferentScales() {
        for (float dp : new float[]{2.5f,2.75f,3,3.5f,4}) {
            int h=Math.round(800*dp), gap=Math.round(12*dp), size=Math.round(60*dp);
            for(int navDp : new int[]{0,24,48}) {
                int inset=Math.round(navDp*dp);
                for (int pct=68;pct<=98;pct++) {
                    int mid=h*pct/100, top=mid-size/2, bottom=top+size;
                    slot.measure(1280,h,dp,h-56*dp,inset,540,top,740,bottom);
                    for (float lift : new float[]{0,10*dp,26*dp}) {
                        float y=slot.y(size,lift);
                        assertTrue(y+size<=h-inset);
                        assertTrue(y+size<=top-gap || y>=bottom+gap);
                        assertTrue(slot.cardLimit+10*dp<=y);
                    }
                }
            }
        }
    }
}
