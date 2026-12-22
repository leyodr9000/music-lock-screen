package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class TitleScrollTest {
    @Test public void holdsThenLoopsWithGap() {
        TitleScroll scroll=new TitleScroll();
        assertEquals(1200,scroll.frame(100,180,90));
        assertEquals(-1,scroll.frame(900,180,90));
        assertEquals(0,scroll.offset,0);
        assertEquals(0,scroll.frame(2300,180,90));
        assertEquals(30,scroll.offset,.001f);
        assertEquals(210,scroll.stride,0);
        assertEquals(1200,scroll.frame(8300,180,90));
        assertEquals(0,scroll.offset,0);
    }

    @Test public void compactTitlesStopAndTrackChangeRestartsAtBeginning() {
        TitleScroll scroll=new TitleScroll();
        assertEquals(-1,scroll.frame(100,90,90));
        assertEquals(-1,scroll.frame(200,80,90));
        assertEquals(1200,scroll.frame(300,130,90));
        assertEquals(0,scroll.frame(2000,130,90));
        scroll.reset();
        assertEquals(1200,scroll.frame(2010,150,90));
        assertEquals(0,scroll.offset,0);
        assertEquals(-1,scroll.frame(2040,150,200));
        assertEquals(1200,scroll.frame(2050,150,90));
    }
}
