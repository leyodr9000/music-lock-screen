package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class LyricTimerTest {
    @Test public void framesAndTrackChangesNeverRenewExpiredHold() {
        LyricTimer t=new LyricTimer();
        assertEquals(0,t.update(0,true,false,15));
        assertEquals(15000,t.update(500,true,true,15));
        assertEquals(0,t.update(700,true,false,15));
        assertEquals(100,t.update(15400,true,true,15));
        assertEquals(0,t.update(15500,true,true,15));
        assertEquals(0,t.update(17000,true,true,15));
        t.touch();
        assertEquals(15000,t.update(18000,true,true,15));
    }
    @Test public void leavingPageOrChangingDurationResetsDeadline() {
        LyricTimer t=new LyricTimer();
        assertEquals(Long.MAX_VALUE,t.update(1,true,true,0));
        assertEquals(0,t.update(2,true,false,0));
        assertEquals(30000,t.update(3,true,true,30));
        assertEquals(0,t.update(4,false,true,30));
        assertEquals(30000,t.update(55000,true,true,30));
        assertEquals(15000,t.update(55010,true,true,15));
        assertEquals(Long.MAX_VALUE,t.update(58000,true,true,0));
    }
}
