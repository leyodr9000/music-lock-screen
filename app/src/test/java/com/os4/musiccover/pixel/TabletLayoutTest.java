package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class TabletLayoutTest {
    private final TabletLayout layout=new TabletLayout();

    @Test public void cloverKeepsClockMediaAndNotificationInTheirOwnAreas() {
        assertTrue(layout.bind(1920,1200,1.67f,67,392,893,697));
        layout.fit(1200,1.67f,40,950,1030,970);
        assertEquals(480,layout.center(1920));
        assertEquals(717,layout.top);
        assertEquals(1046,layout.bottom);
        CoverWindow art=new CoverWindow();
        art.column(1920,layout.left,layout.right,1.67f);
        assertTrue(art.hit(480));
        assertFalse(art.hit(1000));
        assertFalse(art.hit(1440));
    }

    @Test public void mirroredColumnRespectsLocalSensorAndStopsOnRotation() {
        assertTrue(layout.bind(2560,1600,2,1344,480,2496,870));
        layout.fit(1600,2,48,1860,1280,1980);
        assertEquals(1256,layout.bottom);
        assertEquals(1920,layout.center(2560));
        layout.fit(1600,2,48,1860,970,1980);
        assertEquals(layout.top,layout.bottom);
        assertFalse(layout.bind(1600,2560,2,48,480,1552,870));
        assertEquals(800,layout.center(1600));
    }

    @Test public void singlePanePhoneAndInvalidTransitionsStayOut() {
        assertFalse(layout.bind(2400,1080,3,40,300,1100,700));
        assertFalse(layout.bind(1920,1200,2,100,400,1820,700));
        assertFalse(layout.bind(1920,1200,2,560,400,1360,700));
        assertFalse(layout.bind(1920,1200,2,-20,300,800,650));
        assertFalse(layout.bind(1920,1200,2,50,1000,850,1350));
        assertTrue(layout.bind(1920,1200,2,50,300,850,650));
        layout.fit(1200,2,240,0,0,0);
        assertEquals(936,layout.bottom);
    }
}
