package com.os4.musiccover.lyrics;

import org.junit.Test;
import static org.junit.Assert.*;

public class SessionProbeTest {
    @Test public void reportsMirrorShapeWithoutValues() {
        String line="sensitive | private";
        String report=SessionProbe.shape(line,"singer",line,"singer","private","album",true);
        assertTrue(report.contains("mirror=suffix"));
        for (String value:new String[]{"sensitive","private","singer"}) assertFalse(report.contains(value));
        assertTrue(SessionProbe.shape("a","b","x","b",null,null,true).contains("display-mismatch"));
        assertTrue(SessionProbe.shape("a","b","a","d",null,null,true).contains("subtitle-mismatch"));
        assertTrue(SessionProbe.shape("a","b","a","b","x","y",true).contains("album-mismatch"));
        assertTrue(SessionProbe.shape("a","b","a","b",null,null,true).contains("no-identity"));
        assertFalse(SessionProbe.shape(line,"b",line,"b","private",null,false).contains("mirror="));
    }
    @Test public void neverDumpsIdentifiers() {
        assertEquals("BV-like",SessionProbe.idShape("BV1234567890"));
        assertEquals("av-like",SessionProbe.idShape("av432"));
        assertEquals("mixed",SessionProbe.idShape("content://personal/123"));
        assertEquals("Neri-variant",LyricTrace.player("moe.ouom.neriplayer.debug"));
        assertEquals("other",LyricTrace.player("moe.ouom.neriplayer2"));
    }
    @Test public void neriSurvivesOtherPlayerAndLateResult() {
        LyricTrace trace=new LyricTrace();
        trace.begin("0/0/0");
        trace.metadata("player=Neri",true);
        trace.path(1,false,"file=0 super=0");
        trace.beforeSwitch(()->" providers=0");
        trace.begin("0/0/0");
        trace.metadata("player=other",false);
        trace.path(1,false,"incorrect");
        String report=trace.digest();
        assertTrue(report.contains("lastNeri #1"));
        assertTrue(report.contains("file=0 super=0 providers=0"));
        assertTrue(report.contains("discarded=1"));
        assertFalse(report.contains("incorrect"));
        assertTrue(report.contains("current #2"));
    }
}
