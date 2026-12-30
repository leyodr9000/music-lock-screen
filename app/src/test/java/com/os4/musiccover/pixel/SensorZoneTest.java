package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class SensorZoneTest {
    @Test public void overlappingPillsKeepUnlockCircleSeparateFromTheirSideControls() {
        assertTrue(SensorZone.contains(540,2157,540,2157,110));
        assertTrue(SensorZone.contains(650,2157,540,2157,110));
        assertFalse(SensorZone.contains(651,2157,540,2157,110));
        assertFalse(SensorZone.contains(760,2157,540,2157,110));
        assertFalse(SensorZone.contains(540,2157,540,2157,0));
    }
    @Test public void hiddenAndIconOnlyCanReturnTitleWidthWithoutChangingHitTarget() {
        int full=SensorZone.labelPadding(8,120,2370,845,60,630,2412,2592,3.75f,0);
        assertTrue(full>8);
        assertEquals(8,SensorZone.labelPadding(8,120,2370,845,60,630,2412,2592,3.75f,1));
        int icon=SensorZone.labelPadding(8,120,2470,845,60,630,2412,2592,3.75f,1);
        assertTrue(icon>8 && icon<full);
        assertEquals(8,SensorZone.labelPadding(8,120,2470,845,60,630,2412,2592,3.75f,2));
        SensorZone zone=new SensorZone();
        zone.set(720,2502,105,60,2070,1380,2760);
        assertTrue(zone.hit(720,2415));
    }
    @Test public void viewProtectsSensorAndPaddingButNotButtonsOrCardCorners() {
        SensorZone zone=new SensorZone();
        zone.set(600,2036,94,52,1700,1148,2298);
        assertTrue(zone.overlaps());
        assertTrue(zone.hit(600,2036));
        assertTrue(zone.hit(694,2036));
        assertFalse(zone.hit(695,2036));
        assertFalse(zone.hit(515,1954));
        assertFalse(zone.hit(982,2036));
        assertFalse(zone.hit(600,2220));
    }

    @Test public void sceneOnlyProtectsThePortionOfTheCircleOnTheTranslatedCard() {
        SensorZone zone=new SensorZone();
        zone.set(640,2092,129,48,2016,1232,2544);
        assertTrue(zone.hit(640,2092));
        assertTrue(zone.hit(640,2016));
        assertFalse(zone.hit(640,2015));
        zone.set(640,2092,129,48,744,1232,1272);
        assertFalse(zone.overlaps());
        assertFalse(zone.hit(640,2092));
    }

    @Test public void labelFollowsSensorHeightAndChangingPageWidth() {
        assertEquals(218,SensorZone.labelPadding(8,208,1950,498,69,518,1954,2118,3));
        assertEquals(92,SensorZone.labelPadding(8,208,1950,372,69,518,1954,2118,3));
        assertEquals(8,SensorZone.labelPadding(8,208,1950,260,69,518,1954,2118,3));
        assertEquals(8,SensorZone.labelPadding(8,208,1950,498,69,518,2110,2274,3));
        assertEquals(8,SensorZone.labelPadding(8,208,1950,498,69,518,1654,1818,3));
    }

    @Test public void sensorAtCardEdgeDoesNotCollapseLabelOrExpandTouchArea() {
        assertEquals(12,SensorZone.labelPadding(12,208,1950,498,69,265,1954,2118,3));
        SensorZone zone=new SensorZone();
        zone.set(335,1780,93,48,1840,1032,2380);
        assertTrue(zone.hit(335,1841));
        assertFalse(zone.hit(335,1839));
        assertFalse(zone.hit(540,1870));
    }

    @Test public void unboundOrCollapsedCardNeverConsumesATouch() {
        SensorZone zone=new SensorZone();
        assertFalse(zone.hit(0,0));
        zone.set(600,2036,94,52,1700,1148,2298);
        zone.radius=0;
        assertFalse(zone.hit(600,2036));
        assertFalse(zone.overlaps());
    }
}
