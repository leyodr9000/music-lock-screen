package com.os4.musiccover.lyrics;

import org.junit.Test;
import static org.junit.Assert.*;

public class NeriMetadataTest {
    @Test public void changingTitlesKeepOneTrack() {
        for (String line:new String[]{"first","second"}) {
            String card="Song | "+line+" | translated";
            for (NeriMetadata result:new NeriMetadata[]{
                    NeriMetadata.parse(card,"Singer",card,"Singer",line+" | translated","Album"),
                    NeriMetadata.parse(line,"translation",line,"translation","Song - Singer","Song - Singer"),
                    NeriMetadata.parse(line,"Song - Singer",line,"Song - Singer",null,null)}) {
                assertNotNull(result);
                assertEquals("Song",result.song);
                assertEquals("Singer",result.artist);
                assertEquals(line,result.line);
            }
        }
    }

    @Test public void normalAndInconsistentLabelsStayUnchanged() {
        assertNull(NeriMetadata.parse("Song","Singer","Song","Singer",null,null));
        assertNull(NeriMetadata.parse("Song","A - B","Song","A - B",null,"Album"));
        assertNull(NeriMetadata.parse("Song","Song - A","Song","Song - A",null,null));
        assertNull(NeriMetadata.parse("Song | lyric","A","Song | lyric","A","stale",null));
        assertNull(NeriMetadata.parse("line","translation","line","translation","Song - A","other"));
    }
}
