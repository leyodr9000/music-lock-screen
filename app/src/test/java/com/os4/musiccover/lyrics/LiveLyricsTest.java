package com.os4.musiccover.lyrics;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveLyricsTest {
    @Test public void neriFillsTheVisibleWindowWithoutInventingFutureRows() {
        LiveLyrics live=new LiveLyrics();
        live.bindPlayer("moe.ouom.neriplayer");
        for(int i=0;i<32;i++) {
            live.update("row"+i,"",i*2000L);
            live.update("row"+i,"sub"+i,i*2000L+50);
            assertEquals(i,live.index());
            assertEquals(Math.min(i+1,11),live.count());
            for(int j=Math.max(0,i-10);j<=i;j++) {
                assertEquals("row"+j,live.text(j));
                assertEquals("sub"+j,live.translation(j));
            }
            assertEquals("",live.text(i+1));
            assertEquals("",live.translation(i-11));
        }
        assertEquals("",live.text(20));
        live.update("after",0);
        assertEquals(1,live.count());
        assertFalse(live.translated());
        for(int i=1;i<=5;i++) live.update("new"+i,i*1000);
        assertEquals(6,live.count());
        live.bindPlayer("moe.ouom.neriplayer");
        assertEquals(0,live.count());
        assertEquals("",live.text(0));
        live.update("isolated","translated",1000);
        live.bindPlayer("another.player");
        for(int i=0;i<6;i++) live.update("other"+i,i*1000);
        assertEquals(3,live.count());
        assertFalse(live.translated());
        assertEquals("",live.text(2));
    }

    @Test public void sameLineDoesNotRestartAndHistoryIsBounded() {
        LiveLyrics live=new LiveLyrics();
        live.update("第一句歌词",100);
        live.update("第一句歌词",800);
        assertEquals(0,live.index());
        assertTrue(live.highlight(800)>0 && live.highlight(800)<5);
        live.update("第二句",1900);
        live.update("第三句",3500);
        live.update("第四句",5400);
        assertEquals("",live.text(0));
        assertEquals("第三句",live.text(2));
        assertEquals("第四句",live.text(3));
        assertEquals("",live.text(4));
        live.clear();
        live.update("另一首",100);
        assertEquals(0,live.index());
        assertEquals("",live.text(-1));
        assertEquals("另一首",live.text(0));
    }

    @Test public void lateTranslationKeepsTheLiveHistoryAndProgress() {
        LiveLyrics live=new LiveLyrics();
        live.update("first","one",0);
        live.update("next","",1100);
        live.update("next","two",1500);
        assertEquals(1,live.index());
        assertTrue(live.highlight(1500)>0);
        assertEquals("two",live.translation(1));
        assertEquals("one",live.translation(0));
        live.clear();
        assertFalse(live.translated());
        assertEquals("",live.translation(1));
    }

    @Test public void recordingChangesIgnorePartialMetadataButRejectNewIds() {
        assertFalse(PixelLyrics.differentRecording("123",null,180000,0));
        assertFalse(PixelLyrics.differentRecording("123","123",180000,180010));
        assertTrue(PixelLyrics.differentRecording("123","124",180000,180010));
        assertTrue(PixelLyrics.differentRecording(null,null,180000,185000));
    }

    @Test public void seekAndEmptyMetadataDiscardOldRows() {
        LiveLyrics live=new LiveLyrics();
        live.update("before seek",18000);
        live.update("after seek",1200);
        assertEquals(0,live.index());
        live.update(null,3000);
        assertEquals(-1,live.index());
        assertEquals("",live.text(0));
    }

    @Test public void realTimingPreservesPausesBetweenWords() {
        LyricLine line=new LyricLine("你好",null,500,5000,false,
                new int[]{500,3500},new int[]{1500,4500},new int[]{1,2});
        assertEquals(.5f,LiveLyrics.highlight(line,1000,5000),.001f);
        assertEquals(1f,LiveLyrics.highlight(line,3000,5000),.001f);
        assertEquals(1.5f,LiveLyrics.highlight(line,4000,5000),.001f);
        assertEquals(2f,LiveLyrics.highlight(line,4600,5000),.001f);
    }

    @Test public void estimateDoesNotCountASupplementaryCharacterTwice() {
        LyricLine line=new LyricLine("甲𠮷乙",null,0,3000,false,null,null,null);
        assertEquals(1f,LiveLyrics.highlight(line,1000,3000),.001f);
        assertEquals(2f,LiveLyrics.highlight(line,1500,3000),.001f);
        assertEquals(3f,LiveLyrics.highlight(line,2000,3000),.001f);
    }

    @Test public void lineTimingUsesTheNextLineAndClamps() {
        LyricLine line=new LyricLine("甲乙丙丁",null,1000,1000,false,null,null,null);
        assertEquals(0f,LiveLyrics.highlight(line,500,3000),0);
        assertEquals(2f,LiveLyrics.highlight(line,2000,3000),0);
        assertEquals(4f,LiveLyrics.highlight(line,7000,3000),0);
    }
}
