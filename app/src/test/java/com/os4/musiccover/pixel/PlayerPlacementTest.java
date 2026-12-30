package com.os4.musiccover.pixel;

import org.junit.Test;
import com.os4.musiccover.PlayerPlacement;

import static org.junit.Assert.*;

public class PlayerPlacementTest {
    private final PlayerPlacement layout = new PlayerPlacement();

    private static PlayerPlacement.Arrangement manual(PlayerPlacement p,int y) {
        PlayerPlacement.Arrangement result=new PlayerPlacement.Arrangement();
        result.resolve(p,y,p.notifyTop,true,false);
        return result;
    }

    @Test public void pixel1280ManualBottomClearsSensorAndLiftsControls() {
        forecast(96);
        layout.shortcutTop=2589;
        layout.notifyTop=2589;
        assertEquals(2232,layout.last);
        assertEquals(32,layout.margin(layout.last));
        assertEquals(2016,layout.top(104));
        assertEquals(-1,manual(layout,layout.top(104)).raised);
        int y=layout.top(0);
        assertTrue(y>layout.sensorBottom);
        int row=manual(layout,y).raised;
        assertEquals(1759,row);
        assertTrue(row+180<layout.sensorTop);
        assertTrue(manual(layout,y).artBottom<row);
        PlayerPlacement copy=PlayerPlacement.decode(layout.encode());
        assertNotNull(copy);
        assertEquals(row,manual(copy,copy.top(32)).raised);
        assertEquals(layout.last,copy.last);
    }

    @Test public void controlsMoveOnlyWhenNeededAndNeverThroughSensor() {
        layout.measure(1440,3200,3.75f,1130,690,643,2410,2594,2761,120,2071,true);
        assertEquals(2071,layout.top(-1));
        assertEquals(-1,manual(layout,layout.last).raised);
        layout.notifyTop=2878;
        for (int gap=0;gap<=200;gap++) {
            int y=layout.top(gap);
            int row=manual(layout,y).raised;
            assertTrue(y+layout.card<=3080);
            if (row<0) assertTrue(y+layout.card<=2840);
            else {
                assertTrue(row+225<=y-37);
                assertTrue(row+225<=layout.sensorTop-45 || row>=layout.sensorBottom+45);
            }
        }
        assertEquals(1f,DockGeometry.rowAlpha(0),0f);
        assertEquals(0f,DockGeometry.rowAlpha(.4f),0f);
        assertEquals(1f,DockGeometry.rowAlpha(1),0f);
    }

    @Test public void threeButtonNavigationAndOldReportsStillWork() {
        forecast(144);
        assertEquals(48,layout.margin(layout.top(0)));
        String old="1280,2856,3.0,528,1116,1975,2209,1417,1344,2016,0,-1";
        assertEquals(-1,manual(PlayerPlacement.decode(old),2016).raised);
    }

    private void forecast(int inset) {
        layout.measure(1280,2856,3,1116,528,1116,1975,2209,2544,inset,
                inset == 96 ? 2229 : 1417,true);
    }

    @Test public void automaticPreservesSceneAndViewPositions() {
        forecast(96);
        assertEquals(2229,layout.top(-1));
        assertEquals(2227,layout.belowTarget());
        forecast(-1);
        assertEquals(1417,layout.top(-1));
        assertEquals(2016,layout.belowTarget());
        assertEquals(1417,layout.aboveTarget());
        layout.measure(1080,2400,3,645,500,495,1790,2000,2049,-1,1549,true);
        assertEquals(1549,layout.top(-1));
        assertEquals(1549,layout.top(0));
        assertEquals(1260,layout.aboveTarget());
        assertEquals(723,layout.top(888));
    }

    @Test public void notificationTemporarilyDisplacesPreferredLowerCard() {
        forecast(96);
        int bottom = layout.margin(layout.last);
        assertEquals(2232,layout.top(bottom));
        forecast(-1);
        assertEquals(2016,layout.top(bottom));
        forecast(96);
        assertEquals(2232,layout.top(bottom));
        assertEquals(1945,layout.artEnd(2229));
        assertEquals(1381,layout.artEnd(1417));
    }

    @Test public void previewAndHostAgreeForEveryMarginAcrossTheSensor() {
        for (int inset : new int[]{-1,0,72,96,144}) {
            forecast(inset);
            PlayerPlacement copy = PlayerPlacement.decode(layout.encode());
            assertNotNull(copy);
            int last = Integer.MAX_VALUE;
            for (int gap=0;gap<=1000;gap++) {
                int y=layout.top(gap);
                assertEquals(y,copy.top(gap));
                assertTrue(y<=last);
                assertTrue(y+528<=(inset<0 ? 2544 : 2856-inset));
                if (gap>0) assertTrue(last-y<=4);
                assertTrue(layout.artEnd(y)-1116>=192);
                assertTrue(layout.artEnd(y)<=1945);
                assertEquals(y,copy.top(layout.margin(y)));
                last=y;
            }
        }
    }

    @Test public void pixel9ProXlCanMoveBelowTheOld301DpStop() {
        layout.measure(1344,2992,3,739,528,739,2118,2348,2680,-1,1560,true);
        assertEquals(1560,layout.top(-1));
        assertEquals(1560,layout.aboveTarget());
        assertEquals(2152,layout.belowTarget());
        assertEquals(104,layout.margin(layout.last));
        assertEquals(2152,layout.top(104));
        assertEquals(2088,layout.artEnd(2152));
        assertEquals(1524,layout.artEnd(1560));
        for (int margin=104;margin<=301;margin++)
            assertEquals(2464-margin*3,layout.top(margin));
    }

    @Test public void noSpaceOrBindingUsesOriginalPosition() {
        layout.measure(1280,2856,3,1250,528,1250,1975,2209,2544,-1,1250,true);
        assertEquals(1250,layout.top(-1));
        assertEquals(2016,layout.top(40));
        layout.measure(1280,2856,3,1250,528,1250,1975,2209,1900,-1,1250,true);
        assertEquals(1250,layout.top(40));
        layout.measure(1280,2856,3,744,528,744,1975,2209,2544,72,744,false);
        assertEquals(744,layout.top(72));
        assertNull(PlayerPlacement.decode(""));
        assertNull(PlayerPlacement.decode("not,geometry"));
    }

    @Test public void cardCrosses229DpPillAndReleasesItWithoutLosingTheOriginalAnchor() {
        float dp=2.75f;
        layout.measure(1080,2460,dp,715,484,500,2058,2256,2138,88,1654,true);
        PlayerPlacement pill=new PlayerPlacement();
        pill.measurePill(1080,2460,dp,2058,2256,66,1227,1860);
        PlayerPlacement.Arrangement a=new PlayerPlacement.Arrangement();
        int anchor=pill.top(229);
        for (int gap : new int[]{309,300,299,298,233,230,186,130,32,130,230,299,300,309}) {
            int y=layout.top(gap);
            a.resolve(layout,y,anchor,true,false);
            assertEquals(y,a.player);
            // At 299 dp the separately rounded anchors leave 27 px, short of 28.
            if (gap>=300) {
                assertEquals(anchor,a.pill);
                assertTrue(y+layout.card<=a.pill-27);
            } else {
                assertTrue(a.pill+pill.card<=y-27);
                assertTrue(a.artBottom<a.pill);
            }
            assertTrue(a.artBottom>layout.artTop);
            assertEquals(229,pill.margin(pill.top(229)));
        }
        assertEquals(2460-88,layout.top(0)+layout.card);
    }

    @Test public void draggingPillPushesManualPlayerThenReleasesItOnBothPages() {
        float dp=2.75f;
        layout.measure(1080,2460,dp,715,484,500,2058,2256,2138,88,1654,true);
        PlayerPlacement pill=new PlayerPlacement();
        pill.measurePill(1080,2460,dp,2058,2256,66,1227,1860);
        PlayerPlacement.Arrangement a=new PlayerPlacement.Arrangement();
        PlayerPlacement.Arrangement b=new PlayerPlacement.Arrangement();
        PlayerPlacement preview=PlayerPlacement.decode(layout.encode());
        int preferred=layout.top(309);
        for (int gap:new int[]{229,230,240,280,329,4096,329,186,229}) {
            int anchor=pill.top(gap);
            a.resolve(layout,preferred,anchor,true,true);
            b.resolve(preview,preferred,anchor,true,true);
            assertEquals(anchor,a.pill);
            assertEquals(Math.min(preferred,anchor-484-28),a.player);
            assertTrue(a.player>=layout.first);
            assertTrue(a.artBottom>=layout.artTop+Math.round(64*dp));
            assertEquals(a.player,b.player);
            assertEquals(a.artBottom,b.artBottom);
            assertEquals(a.pill,b.pill);
        }
        a.resolve(layout,preferred,-1,true,true);
        assertEquals(preferred,a.player);
        assertEquals(-1,a.pill);
    }

    @Test public void movingShortcutsDoesNotPullThePillOffItsBottomStop() {
        layout.measure(1080,2460,2.75f,715,484,500,2058,2256,2138,88,1654,true);
        layout.shortcutTop=2215;
        PlayerPlacement.Arrangement a=new PlayerPlacement.Arrangement();
        a.resolve(layout,layout.top(32),2229,true,true);
        assertEquals(2229,a.pill);
        assertEquals(2229-28-484,a.player);
        assertTrue(a.raised>=0 && a.raised+165<a.player);
    }

    @Test public void cardPreviewUsesLastNotificationStateButPillEditorAlwaysShowsThePill() {
        layout.measure(1080,2460,2.75f,715,484,500,2058,2256,2138,88,1654,true);
        PlayerPlacement capsule=new PlayerPlacement();
        capsule.measurePill(1080,2460,2.75f,2058,2256,66,1227,1860);
        int anchor=capsule.top(229);
        PlayerPlacement.Arrangement a=new PlayerPlacement.Arrangement();
        for (int notification:new int[]{-1,anchor,-1}) {
            layout.notifyTop=notification;
            PlayerPlacement preview=PlayerPlacement.decode(layout.encode());
            assertEquals(anchor,preview.previewPillTop(capsule,229,true));
            a.resolve(preview,preview.top(32),preview.previewPillTop(capsule,229,false),true,true);
            assertEquals(notification,a.pill);
            assertEquals(notification<0 ? 32 : 299,preview.margin(a.player));
        }
    }

    @Test public void displacedNotificationAvoidsSensorOrStopsPlayerAtTheLastSafeStep() {
        layout.measure(1280,2856,3,744,528,744,1740,1974,2544,96,1417,true);
        layout.notifyTop=1530;
        PlayerPlacement.Arrangement a=manual(layout,layout.top(400));
        assertEquals(layout.top(400),a.player);
        assertEquals(2004,a.pill);
        assertTrue(a.artBottom-layout.artTop>=192);

        layout.measure(1280,2200,3,744,528,744,1740,1974,1888,96,1417,true);
        layout.notifyTop=1530;
        a=manual(layout,1128);
        assertEquals(1530,a.pill);
        assertEquals(972,a.player);
        assertEquals(192,a.artBottom-layout.artTop);
    }

    @Test public void highNotificationPillNeverCollapsesTheLyricsBand() {
        layout.measure(1280,2856,3,744,528,744,1975,2209,2544,96,1417,true);
        layout.shortcutTop=2589;
        layout.notifyTop=1530;
        PlayerPlacement.Arrangement a=new PlayerPlacement.Arrangement();
        for (int gap=452;gap>=32;gap--) {
            int target=layout.top(gap);
            a.resolve(layout,target,layout.notifyTop,true,false);
            assertEquals(target,a.player);
            assertTrue("gap="+gap,a.artBottom>=layout.artTop+192);
            assertTrue(a.pill+180+30<=a.player || a.player+528+30<=a.pill);
            if (gap==451) {
                assertEquals(1533,a.pill);
                assertEquals(-1,a.raised);
            }
        }
        a.resolve(layout,layout.top(452),layout.notifyTop,true,false);
        assertEquals(1530,a.pill);
    }

    @Test public void automaticPlacementAndImmovableRowsRetainTheirLimits() {
        forecast(96);
        PlayerPlacement.Arrangement a=new PlayerPlacement.Arrangement();
        a.resolve(layout,layout.automatic,2589,false,false);
        assertTrue(a.player+layout.card<=2589-30);
        assertEquals(-1,a.raised);
        layout.measure(1080,2460,2.75f,715,484,500,2058,2256,2138,88,715,false);
        a.resolve(layout,715,800,false,true);
        assertEquals(715,a.player);
    }
}
