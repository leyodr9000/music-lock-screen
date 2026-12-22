package com.os4.musiccover.lyrics;

import org.junit.Test;
import static org.junit.Assert.*;

public class LyricBoundaryTest {
    @Test public void alignToVsyncNearNextLine() {
        assertEquals(40,LyricFrames.delay(100,400,1));
        assertEquals(8,LyricFrames.delay(100,140,1));
        assertEquals(0,LyricFrames.delay(100,132,1));
        assertEquals(0,LyricFrames.delay(100,150,2));
        assertEquals(28,LyricFrames.delay(100,130,.5f));
    }

    @Test public void avoidBusyLoopWithoutTimeProgress() {
        assertEquals(40,LyricFrames.delay(100,-1,1));
        assertEquals(40,LyricFrames.delay(100,110,0));
        assertEquals(40,LyricFrames.delay(100,110,Float.NaN));
    }
}
