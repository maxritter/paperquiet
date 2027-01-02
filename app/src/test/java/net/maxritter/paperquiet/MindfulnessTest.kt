package net.maxritter.paperquiet

import android.app.NotificationManager
import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MindfulnessTest : WithAppStrings() {
    @Test
    fun defaultGentleBuzzIntervalIsOneMinuteWithThirtySecondOption() {
        assertEquals(60, DEFAULT_BUZZ_SECONDS)
        assertTrue(DEFAULT_BUZZ_SECONDS in BUZZ_INTERVALS)
        assertTrue(30 in BUZZ_INTERVALS)
    }

    @Test
    fun smartFrontResolutionSuppressesHomeAndQuietAppsWithOrWithoutAccessibility() {
        val own = "net.maxritter.paperquiet"
        val buzzes: (String) -> Boolean = { it == "com.instagram.android" || it == "com.android.chrome" }

        // On Paperquiet Home: quiet both with and without Accessibility
        assertEquals(
            Front.Paperquiet,
            resolveFront(FrontContext(true, own, false, "", "com.instagram.android"), buzzes),
        )
        assertEquals(
            Front.Paperquiet,
            resolveFront(FrontContext(false, own, true, own, ""), buzzes),
        )

        // Without Accessibility: Home-launched Maps stays Quiet; Home-launched Instagram counts
        assertEquals(
            Front.Quiet,
            resolveFront(FrontContext(false, own, false, "", "com.google.android.apps.maps"), buzzes),
        )
        assertEquals(
            Front.Buzz,
            resolveFront(FrontContext(false, own, false, "", "com.instagram.android"), buzzes),
        )
        assertEquals(
            Front.Unknown,
            resolveFront(FrontContext(false, own, false, "", ""), buzzes),
        )

        // With Accessibility connected: blank visiblePackage stays Quiet (never buzzes on lock/transition)
        assertEquals(
            Front.Quiet,
            resolveFront(FrontContext(false, own, true, "", "com.instagram.android"), buzzes),
        )
        assertEquals(
            Front.Buzz,
            resolveFront(FrontContext(false, own, true, "com.android.chrome", ""), buzzes),
        )
    }

    @Test
    fun buzzQuietExemptionsAllowVideoAudioInBuzzAppsAndSilenceCallsDndRecording() {
        val normal = AudioManager.MODE_NORMAL
        for (filter in
            listOf(
                NotificationManager.INTERRUPTION_FILTER_ALL,
                NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            )) {
            assertTrue(allowsPulse(PulseConditions(filter, normal, currentUser = true, front = Front.Buzz)))
            assertFalse(allowsPulse(PulseConditions(filter, normal, currentUser = true, front = Front.Paperquiet)))
            assertFalse(allowsPulse(PulseConditions(filter, normal, currentUser = true, front = Front.Quiet)))
            assertFalse(allowsPulse(PulseConditions(filter, normal, currentUser = false)))
            assertFalse(allowsPulse(PulseConditions(filter, normal, currentUser = true, paused = true)))
            assertFalse(allowsPulse(PulseConditions(filter, AudioManager.MODE_IN_CALL, currentUser = true)))
            assertFalse(allowsPulse(PulseConditions(filter, AudioManager.MODE_IN_COMMUNICATION, currentUser = true)))
            assertFalse(allowsPulse(PulseConditions(filter, AudioManager.MODE_RINGTONE, currentUser = true)))
            assertFalse(allowsPulse(PulseConditions(filter, normal, currentUser = true, recordingActive = true)))
            // Reels/TikTok audio in a Buzz app STILL buzzes; Unknown app with music stays quiet
            assertTrue(
                allowsPulse(
                    PulseConditions(filter, normal, currentUser = true, front = Front.Buzz, musicActive = true)
                )
            )
            assertFalse(
                allowsPulse(
                    PulseConditions(filter, normal, currentUser = true, front = Front.Unknown, musicActive = true)
                )
            )
        }
        assertFalse(allowsPulse(PulseConditions(NotificationManager.INTERRUPTION_FILTER_ALARMS, normal, true)))
        assertFalse(allowsPulse(PulseConditions(NotificationManager.INTERRUPTION_FILTER_NONE, normal, true)))
        assertFalse(allowsPulse(PulseConditions(NotificationManager.INTERRUPTION_FILTER_UNKNOWN, normal, true)))
    }

    @Test
    fun reminderClockPausesOnQuietOrHomeAppliesSettleFloorAndResetsAfterTwoMinutesAway() {
        val timer = ReminderClock()
        // 4:50 in Instagram -> 10 s on Home -> return to Chrome gets 20 s settle floor (not 10 s!)
        assertFalse(timer.update(0L, 300, counting = true))
        assertFalse(timer.update(290_000L, 300, counting = false))
        assertEquals(0L, timer.next)
        assertFalse(timer.update(300_000L, 300, counting = true))
        assertEquals(300_000L + RESUME_SETTLE_MS, timer.next)
        assertFalse(timer.update(319_999L, 300, counting = true))
        assertTrue(timer.update(320_000L, 300, counting = true))

        // Continuous absence across Maps -> Home -> lock resets cleanly after 2 minutes (120_000 ms)
        assertFalse(timer.update(440_000L, 300, counting = false))
        assertFalse(timer.update(500_000L, 300, counting = false))
        assertFalse(timer.update(560_000L, 300, counting = true))
        assertEquals(560_000L + 300_000L, timer.next)
        assertFalse(timer.update(859_999L, 300, counting = true))
        assertTrue(timer.update(860_000L, 300, counting = true))
    }

    @Test
    fun leavingAtExactDeadlineDiscardsOverduePulseInsteadOfSurpriseBuzzOnReturn() {
        val timer = ReminderClock()
        assertFalse(timer.update(0L, 300, counting = true))
        // Leave right at 5:00 -> overdue pulse discarded, elapsed resets to 0
        assertFalse(timer.update(300_000L, 300, counting = false))
        assertEquals(0L, timer.next)
        // Return 5 seconds later -> full fresh 5-minute period
        assertFalse(timer.update(305_000L, 300, counting = true))
        assertEquals(305_000L + 300_000L, timer.next)
    }

    @Test
    fun onePulsePerPeriodForAllCadencesAndNeverCatchesUp() {
        for (s in listOf(30, 60, 120, 300, 600)) {
            val timer = ReminderClock()
            val interval = s * 1_000L
            assertFalse(timer.update(0L, s, true))
            assertFalse(timer.update(interval - 1L, s, true))
            assertTrue(timer.update(interval, s, true))
            assertFalse(timer.update(interval, s, true))
            // Jumping ahead 5x emits only once and schedules next full period
            assertTrue(timer.update(interval * 5L, s, true))
            assertEquals(interval * 6L, timer.next)
            assertFalse(timer.update(interval * 6L, 0, true))
            assertEquals(0L, timer.next)
        }
    }

    @Test
    fun changingIntervalStartsANewPeriod() {
        val timer = ReminderClock()
        timer.update(500L, 60, true)
        assertFalse(timer.update(60_499L, 300, true))
        assertEquals(360_499L, timer.next)
        assertFalse(timer.update(60_500L, 300, true))
        assertTrue(timer.update(360_499L, 300, true))
    }
}
