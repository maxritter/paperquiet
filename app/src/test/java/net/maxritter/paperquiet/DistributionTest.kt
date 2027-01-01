package net.maxritter.paperquiet

import org.junit.Assert.*
import org.junit.Test

class DistributionTest : WithAppStrings() {
    @Test
    fun closedTrialCoversTheFullTestAndExpiresWithoutChangingThePublicTrial() {
        val start = 1_800_000_000_000L
        assertEquals(30, daysLeft(start, start, BETA_MS))
        assertEquals(16, daysLeft(start, start + 14 * DAY_MS, BETA_MS))
        assertEquals(0, daysLeft(start, start + 14 * DAY_MS))
        assertEquals(1, daysLeft(start, start + 30 * DAY_MS - 1, BETA_MS))
        assertEquals(0, daysLeft(start, start + 30 * DAY_MS, BETA_MS))
    }

    @Test
    fun sevenDayTrialBeginsOnFirstTap() {
        val start = 1_800_000_000_000L
        assertEquals(0, daysLeft(0L, start))
        assertEquals(0, daysLeft(start, start - 1))
        assertEquals(7, daysLeft(start, start))
        assertEquals(7, daysLeft(start, start + DAY_MS - 1))
        assertEquals(6, daysLeft(start, start + DAY_MS))
        assertEquals(1, daysLeft(start, start + TRIAL_MS - 1))
        assertEquals(0, daysLeft(start, start + TRIAL_MS))
        assertEquals(0, daysLeft(start, Long.MAX_VALUE))
    }

    @Test
    fun softAndClearPulsesAreCrispAndDistinct() {
        assertEquals(listOf(Pulse.Soft, Pulse.Clear), Pulse.entries)
        assertEquals(140L, Pulse.Soft.durations().sum())
        assertEquals(260L, Pulse.Clear.durations().sum())
        for (pulse in Pulse.entries) {
            val durations = pulse.durations()
            val amplitudes = pulse.amplitudes()
            assertEquals(durations.size, amplitudes.size)
            assertTrue(durations.all { it > 0L })
            assertTrue(amplitudes.all { it in 1..255 })
            // Defensive copies
            durations[0] = 0L
            assertTrue(pulse.durations()[0] > 0L)
        }
        assertTrue(Pulse.Soft.amplitudes().max() < Pulse.Clear.amplitudes().max())
        assertTrue(Pulse.Soft.simple().sum() < Pulse.Clear.simple().sum())
        assertEquals(0L, Pulse.Soft.simple()[0])
        assertEquals(0L, Pulse.Clear.simple()[0])
    }
}
