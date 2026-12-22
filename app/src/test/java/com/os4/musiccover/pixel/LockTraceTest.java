package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class LockTraceTest {
    @Test public void preservesLastPagesAcrossBurstAndDeduplicatesMedia() {
        LockTrace trace=new LockTrace(10);
        trace.media(10,"selection",true);
        trace.media(11,"selection",false);
        assertFalse(trace.history().contains("+1ms"));
        trace.add(12,"mini",0);
        trace.add(13,"album",3);
        for (int i=0;i<LockTrace.LIMIT;i++) trace.add(14+i,"event"+i,-1);
        assertFalse(trace.history().contains("mini"));
        assertTrue(trace.digest().contains("last +2ms mini"));
        assertTrue(trace.digest().contains("last +3ms album"));
        assertTrue(trace.digest().contains("dropped=3"));
    }
    @Test public void capsBothOrdersAtLineBoundaries() {
        assertTrue(LockTrace.section("old","111\n222\n333",6,true).endsWith("\n333"));
        assertTrue(LockTrace.section("new","333\n222\n111",6,false).contains("\n333\n[older"));
        assertFalse(LockTrace.section("long","oversize",2,true).contains("oversize\n"));
        assertEquals("\nlog\nOK",LockTrace.section("log","OK",10,false));
    }
}
