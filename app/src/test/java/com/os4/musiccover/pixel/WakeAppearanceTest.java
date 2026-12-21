package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class WakeAppearanceTest {
    @Test public void firstFrameIsStyledBeforeTheRowArrivesButCannotStick() {
        WakeAppearance a=new WakeAppearance();
        assertFalse(a.frame(true,false,false,900));
        assertTrue(a.frame(true,true,true,1000));
        assertTrue(a.frame(true,true,true,1219));
        assertFalse(a.frame(true,true,true,1220));
        assertFalse(a.frame(true,true,true,6000));
    }
    @Test public void panelLatencyDoesNotConsumeTheVisibleBudget() {
        WakeAppearance a=new WakeAppearance();
        assertTrue(a.frame(true,true,false,1000));
        assertTrue(a.frame(true,true,false,1298));
        assertTrue(a.frame(true,true,true,1299));
        assertTrue(a.frame(true,true,true,1339));
        assertFalse(a.frame(true,true,true,1519));
    }
    @Test public void lateDozeExitDoesNotRevealTheBackgroundBeforeThePlayer() {
        WakeAppearance a=new WakeAppearance();
        assertTrue(a.frame(true,true,false,1000));
        assertTrue(a.frame(true,true,false,1210)); // Display on, still dreaming.
        assertTrue(a.frame(true,true,false,1240));
        assertTrue(a.frame(true,true,true,1250));
        assertFalse(a.frame(false,true,true,1258)); // Player owns the frame.
    }
    @Test public void absentPanelOrFlappingDisplayCannotExtendTheHandoffForever() {
        WakeAppearance a=new WakeAppearance();
        assertTrue(a.frame(true,true,false,100));
        assertFalse(a.frame(true,true,false,1100));
        assertFalse(a.frame(true,true,true,1150));
        assertFalse(a.frame(true,false,false,1200));
        assertTrue(a.frame(true,true,true,1300));
        assertFalse(a.frame(true,true,false,1520));
    }
    @Test public void rapidOffOnStartsAnotherHandoffAndExitingReleasesImmediately() {
        WakeAppearance a=new WakeAppearance();
        assertTrue(a.frame(true,true,true,100));
        assertFalse(a.frame(true,false,false,180));
        assertTrue(a.frame(true,true,true,200));
        assertTrue(a.frame(true,true,true,350));
        assertFalse(a.frame(false,true,true,351));
        assertFalse(a.frame(false,false,false,352));
    }
}
