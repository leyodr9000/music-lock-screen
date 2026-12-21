package com.os4.musiccover.lyrics

import io.github.proify.lyricon.lyric.model.LyricWord
import io.github.proify.lyricon.lyric.model.RichLyricLine
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class DuetTimingTest {
    private fun row(start: Int, end: Int, right: Boolean) =
        LyricLine("abcd", null, start, end, right, null, null, null)

    @Test fun lyriconRoundTripKeepsSidesTranslationsAndIndependentWords() {
        fun voice(right: Boolean, duration: Long): LyricLine {
            val line = RichLyricLine(begin = 1000, end = 5000, text = "AB",
                words = listOf(LyricWord(text = "A", begin = 1000, end = 1000 + duration),
                    LyricWord(text = "B", begin = 4000, end = 5000))).apply {
                isAlignedRight = right
                translation = if (right) "右" else "左"
            }
            val wire = Json.encodeToString(RichLyricLine.serializer(), line)
            return requireNotNull(LyriconSource.convert(Json.decodeFromString(RichLyricLine.serializer(), wire), 6000))
        }
        val rows = listOf(voice(false, 1000), voice(true, 2000))
        val duet = DuetTiming.of(rows)
        assertTrue(duet.enabled())
        assertEquals(0, duet.alignment(0, 1))
        assertEquals(2, duet.alignment(1, 1))
        assertEquals("右", rows[1].translation)
        assertEquals("左", rows[0].translation)
        assertEquals(0, duet.otherVoice(1, 1000))
        assertEquals(.5f, duet.highlight(0, 1500), .001f)
        assertEquals(.25f, duet.highlight(1, 1500), .001f)
    }

    @Test fun overlappingRepliesDoNotCutOffLeadAndCanSeekBack() {
        val duet = DuetTiming.of(listOf(row(1000, 5000, false), row(2000, 2500, true),
            row(3000, 4000, true), row(5000, 7000, true)))
        assertEquals(-1, duet.otherVoice(-1, 0))
        assertEquals(0, duet.otherVoice(2, 3500))
        assertTrue(duet.singing(2, 3500))
        assertEquals(0, duet.otherVoice(2, 4000))
        assertFalse(duet.singing(2, 4000))
        assertEquals(-1, duet.otherVoice(3, 5000))
        assertEquals(0, duet.otherVoice(1, 2000))
        assertEquals(1f, duet.highlight(0, 2000), .001f)
    }

    @Test fun backingAloneDoesNotCreateOrExtendADuet() {
        val lead = row(1000, 2000, false)
        lead.addBackground(row(1500, 4000, true))
        val solo = DuetTiming.of(listOf(lead))
        assertFalse(solo.enabled())
        for (align in 0..2) assertEquals(align, solo.alignment(0, align))
        val duet = DuetTiming.of(listOf(lead, row(2000, 3000, true)))
        assertEquals(-1, duet.otherVoice(1, 2100))
        assertEquals(2f, duet.highlight(0, 1500), .001f)
    }

    @Test fun missingEndsPairEqualStartsOnlyUntilNextDistinctStart() {
        val duet = DuetTiming.of(listOf(row(0, 0, true), row(0, 0, false), row(3000, 0, false)))
        assertEquals(0, duet.otherVoice(1, 2500))
        assertEquals(-1, duet.otherVoice(2, 3000))
        assertEquals(2f, duet.highlight(0, 1500), .001f)
    }
}
