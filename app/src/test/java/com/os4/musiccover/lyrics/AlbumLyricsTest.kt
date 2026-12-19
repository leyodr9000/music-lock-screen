package com.os4.musiccover.lyrics

import io.github.proify.lyricon.lyric.model.LyricWord
import io.github.proify.lyricon.lyric.model.RichLyricLine
import org.junit.Assert.assertEquals
import org.junit.Test

class AlbumLyricsTest {
    @Test fun enhancedSessionLyricsRetainNonuniformWordTimes() {
        val rows = LyricParse.parse("""
            [00:01.000]<00:01.000>星<00:01.200>光<00:04.000>
            [00:05.000]<00:05.000>落<00:06.000>下<00:08.000>
        """.trimIndent())
        assertEquals(2, rows.size)
        assertEquals("星光", rows.first().text)
        assertEquals(.5f, LiveLyrics.highlight(rows.first(), 1100, 5000), .001f)
        assertEquals(1.5f, LiveLyrics.highlight(rows.first(), 2600, 5000), .001f)
    }

    @Test fun bridgeTimingWinsOverEstimatedProgressEvenWithALongPause() {
        val source = RichLyricLine(begin = 1000, end = 5000, text = "星光", words = listOf(
            LyricWord(text = "星", begin = 1000, end = 1200),
            LyricWord(text = "光", begin = 4000, end = 5000)
        ))
        val row = requireNotNull(LyriconSource.convert(source, 5500))
        assertEquals(.5f, LiveLyrics.highlight(row, 1100, 5500), .001f)
        assertEquals(1f, LiveLyrics.highlight(row, 1300, 5500), .001f)
        assertEquals(1f, LiveLyrics.highlight(row, 3950, 5500), .001f)
        assertEquals(1.5f, LiveLyrics.highlight(row, 4500, 5500), .001f)
    }
}
