package com.os4.musiccover.pixel;

import org.junit.Test;
import com.os4.musiccover.PlayerPlacement;

import static org.junit.Assert.*;

public class PlayerPlacementTest {
    private final PlayerPlacement layout = new PlayerPlacement();

    private void forecast(int inset) {
        layout.measure(1280,2856,3,1116,528,1116,1975,2209,2544,inset,
                inset == 96 ? 2229 : 1417,true);
    }

    @Test public void automaticPreservesSceneAndViewPositions() {
        forecast(96);
        assertEquals(2229,layout.top(-1));
        assertTrue(layout.below());
        forecast(-1);
        assertEquals(1417,layout.top(-1));
        assertFalse(layout.below());
        layout.measure(1080,2400,3,645,500,495,1790,2000,2049,-1,1549,true);
        assertEquals(1549,layout.top(-1));
        assertEquals(1260,layout.top(0));
        assertEquals(723,layout.top(888));
    }

    @Test public void notificationTemporarilyDisplacesPreferredLowerCard() {
        forecast(96);
        int bottom = layout.margin(layout.belowLast);
        assertEquals(2229,layout.top(bottom));
        forecast(-1);
        assertEquals(1417,layout.top(bottom));
        forecast(96);
        assertEquals(2229,layout.top(bottom));
        assertEquals(1945,layout.artEnd(2229));
        assertEquals(1381,layout.artEnd(1417));
    }

    @Test public void previewAndHostAgreeForEveryMarginAndKeepTouchTargetsFree() {
        for (int inset : new int[]{-1,0,72,96,144}) {
            forecast(inset);
            PlayerPlacement copy = PlayerPlacement.decode(layout.encode());
            assertNotNull(copy);
            int last = Integer.MAX_VALUE;
            for (int gap=0;gap<=1000;gap++) {
                int y=layout.top(gap);
                assertEquals(y,copy.top(gap));
                assertTrue(y<=last);
                assertTrue(y+528<=1945 || y>=2227 && inset>=0 && y+528<=2856-inset-3);
                assertTrue(layout.artEnd(y)-1116>=192);
                assertTrue(layout.artEnd(y)<=1945);
                assertEquals(y,copy.top(layout.margin(y)));
                last=y;
            }
        }
    }

    @Test public void noSpaceOrBindingUsesOriginalPosition() {
        layout.measure(1280,2856,3,1250,528,1250,1975,2209,2544,-1,1250,true);
        assertFalse(layout.above());
        assertFalse(layout.below());
        assertEquals(1250,layout.top(40));
        layout.measure(1280,2856,3,744,528,744,1975,2209,2544,72,744,false);
        assertEquals(744,layout.top(72));
        assertNull(PlayerPlacement.decode(""));
        assertNull(PlayerPlacement.decode("not,geometry"));
    }
}
