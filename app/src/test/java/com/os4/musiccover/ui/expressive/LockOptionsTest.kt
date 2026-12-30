package com.os4.musiccover.ui.expressive

import org.junit.Assert.*
import org.junit.Test
import com.os4.musiccover.SystemColors

class LockOptionsTest {
    @Test fun legacyClockAndAllColorCombinationsRoundTrip() {
        assertEquals(0, LockOptions().colorScope)
        assertEquals(SystemColors.CLOCK, LockOptions(clock = false).colorScope)
        for (mask in 0..SystemColors.ALL) {
            val choice = LockOptions(fingerprint = 1).withColorScope(mask)
            assertEquals(mask, choice.colorScope)
            assertEquals(mask and SystemColors.CLOCK == 0, choice.clock)
            assertEquals(0, choice.systemColors and SystemColors.CLOCK)
            assertEquals(1, choice.fingerprint)
            assertEquals(mask, choice.copy(compact = false, lyrics = false).colorScope)
            assertEquals(0, choice.resetDisplay().colorScope)
        }
    }

    @Test fun exclusionsStartEmptyAndSurviveDisplayChanges() {
        val fresh = LockOptions()
        assertTrue(fresh.excludedPlayers.isEmpty())
        val picked = setOf("tv.danmaku.bili", "org.example.video")
        val options = fresh.copy(excludedPlayers = picked, gap = 40)
        assertEquals(picked, options.copy(enabled = false).resetDisplay().excludedPlayers)
        assertTrue(options.copy(excludedPlayers = emptySet()).resetDisplay().excludedPlayers.isEmpty())
    }

    @Test fun pillPositionDefaultsToAutomaticAndKeepsPlayerPreferenceSeparate() {
        val fresh = LockOptions(playerGap = 182)
        assertEquals(-1, fresh.pillGap)
        val custom = fresh.copy(pillGap = 134)
        assertEquals(182, custom.playerGap)
        assertEquals(134, custom.copy(compact = false, playerGap = 120).pillGap)
        assertEquals(-1, custom.resetDisplay().pillGap)
    }

    @Test fun freshInstallKeepsNetworkingOff() {
        assertFalse(LockOptions().online)
        assertTrue(LockOptions().clock)
        assertTrue(LockOptions().scrollTitle)
        assertFalse(LockOptions(scrollTitle = false).copy(compact = true).scrollTitle)
        assertTrue(LockOptions(scrollTitle = false).resetDisplay().scrollTitle)
        assertTrue(LockOptions().sweep)
        assertTrue(LockOptions().duet)
        assertEquals(22, LockOptions().gap)
        assertEquals(0, LockOptions().seconds)
    }
    @Test fun oldSizeSeedsBothSlidersAndTheyThenChangeIndependently() {
        val previous = LockOptions(size = 30f)
        assertEquals(26f, previous.neighborSize, 0f)
        assertEquals(26f, previous.copy(size = 18f).neighborSize, 0f)
        assertEquals(30f, previous.copy(neighborSize = 36f).size, 0f)
        assertEquals(22f, previous.resetDisplay().neighborSize, 0f)
    }
    @Test fun notificationModeDefaultsToHalfAndResetsWithDisplay() {
        assertFalse(LockOptions().fullShade)
        val full = LockOptions(fullShade = true)
        assertTrue(full.copy(compact = false).fullShade)
        assertFalse(full.resetDisplay().fullShade)
    }

    @Test fun fingerprintModePersistsAcrossEditsAndResetsWithDisplay() {
        assertEquals(0, LockOptions().fingerprint)
        for (mode in 1..2) {
            val choice = LockOptions(fingerprint = mode).copy(clock = false)
            assertEquals(mode, choice.fingerprint)
            assertEquals(0, choice.resetDisplay().fingerprint)
        }
    }

    @Test fun coverHeightAndPositionAreIndependent() {
        val options = LockOptions(bias = .56f).copy(coverHeight = .62f)
        assertEquals(.56f, options.bias, 0f)
        assertEquals(.62f, options.copy(bias = 0f).coverHeight, 0f)
        assertEquals(1f, options.resetDisplay().coverHeight, 0f)
    }

    @Test fun displayResetPreservesMasterAndConsent() {
        for (enabled in listOf(true,false)) for (network in listOf(true,false)) {
            val altered = LockOptions(enabled = enabled, online = network, keep = false, gap = 48, seconds = 120, sweep = false, duet = false,
                cover = false, lyrics = false, clock = false, size = 36f, align = 2, style = 1)
            assertEquals(LockOptions(enabled = enabled, online = network), altered.resetDisplay())
        }
    }
}
