package com.os4.musiccover.ui.expressive

import org.junit.Assert.*
import org.junit.Test

class LockOptionsTest {
    @Test fun freshInstallKeepsNetworkingOff() {
        assertFalse(LockOptions().online)
        assertTrue(LockOptions().clock)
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

    @Test fun displayResetPreservesMasterAndConsent() {
        for (enabled in listOf(true,false)) for (network in listOf(true,false)) {
            val altered = LockOptions(enabled = enabled, online = network, keep = false, gap = 48, seconds = 120, sweep = false, duet = false,
                cover = false, lyrics = false, clock = false, size = 36f, align = 2, style = 1)
            assertEquals(LockOptions(enabled = enabled, online = network), altered.resetDisplay())
        }
    }
}
