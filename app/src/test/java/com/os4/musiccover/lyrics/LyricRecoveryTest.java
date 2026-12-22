package com.os4.musiccover.lyrics;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.os4.musiccover.lyrics.LyricSource.*;

public class LyricRecoveryTest {
    @Test public void fallbackDoesNotStopBridgeRetry() {
        for (int source:new int[]{SRC_NONE,SRC_DATABASE,SRC_HUB,SRC_NETEASE,SRC_LRCLIB,SRC_QQ})
            assertTrue(LyricPriority.needsProvider(source));
        for (int source:new int[]{SRC_LYRICON,SRC_LYRIC_INFO,SRC_SUPERLYRIC,SRC_LOCAL})
            assertFalse(LyricPriority.needsProvider(source));
    }

    @Test public void appleProviderAndExactIdBeatTitleSearch() {
        String apple="com.apple.android.music";
        assertTrue(LyricPriority.replace(apple,SRC_NETEASE,SRC_DATABASE));
        assertTrue(LyricPriority.replace(apple,SRC_HUB,SRC_LYRICON));
        assertTrue(LyricPriority.replace(apple,SRC_NETEASE,SRC_SUPERLYRIC));
        assertFalse(LyricPriority.replace(apple,SRC_DATABASE,SRC_NETEASE));
        assertFalse(LyricPriority.replace(apple,SRC_LYRICON,SRC_LYRIC_INFO));
        assertTrue(LyricPriority.replace(apple,SRC_LYRICON,SRC_LYRICON));
        assertTrue(LyricPriority.replace("other",SRC_DATABASE,SRC_NETEASE));
    }

    @Test public void bouncerAndReopeningPageAreNotDrawStalls() {
        LyricFrames frames=new LyricFrames();
        frames.sample(0,true,69420,1000);
        frames.reset();
        assertNull(frames.sample(0,true,69978,1558));
        frames.reset();
        frames.sample(0,true,71194,2774);
        frames.reset();
        assertNull(frames.sample(0,true,71591,3171));
        frames.sample(0,false,71600,3180);
        assertNull(frames.sample(0,true,71839,3180));
        assertTrue(frames.sample(1,true,71848,3189).contains("drawGap=9ms"));
        assertTrue(frames.sample(2,true,71948,3289).contains("drawGap=100ms"));
        assertTrue(frames.status().contains("changes=2 gaps80=1 maxGapMs=100"));
    }
}
