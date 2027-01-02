package net.maxritter.paperquiet

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class ExperienceTest : WithAppStrings() {

    @Test
    fun shortScrollBurstDoesNotTriggerBeforeConfiguredMinutes() {
        val detector = DoomScrollDetector()
        // Scrolling 8 screens in 4 seconds must NOT trigger grayscale under the 2-minute default.
        repeat(9) { n ->
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "web",
                        at = n * 500L,
                        scrollY = n * 1800,
                        deltaY = -1,
                        windowHeight = 2000,
                    ),
                    triggerAfterMs = 120_000L,
                )
            )
        }
        assertFalse(detector.active)
    }

    @Test
    fun alternatingStreamsDoNotDoubleCountAndTriggerAfterConfiguredDelay() {
        val detector = DoomScrollDetector()
        val triggerAfterMs = 60_000L
        // Alternating coordinate + delta reports over 50 s stay below 60 s threshold.
        for (n in 0..5) {
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "web",
                        at = n * 10_000L,
                        scrollY = n * 1000,
                        deltaY = -1,
                        windowHeight = 2000,
                    ),
                    triggerAfterMs = triggerAfterMs,
                )
            )
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "web",
                        at = n * 10_000L + 30L,
                        scrollY = 0,
                        deltaY = 1000,
                        windowHeight = 2000,
                    ),
                    triggerAfterMs = triggerAfterMs,
                )
            )
        }
        assertFalse(detector.active)
        // Once scrolling continues past 60 s with >= 4 moves, grayscale triggers.
        assertTrue(
            detector.onScroll(
                ScrollEvent(
                    pkg = "web",
                    at = 70_000L,
                    scrollY = 6000,
                    deltaY = -1,
                    windowHeight = 2000,
                ),
                triggerAfterMs = triggerAfterMs,
            )
        )
        assertTrue(detector.active)
    }

    @Test
    fun pausingBeforeThresholdResetsScrollSession() {
        val detector = DoomScrollDetector()
        val triggerAfterMs = 60_000L
        // Scroll for 40 s, then pause 30 s (> 25 s calm reset) while reading an article.
        for (i in 0..4) {
            assertFalse(
                detector.onScroll(
                    ScrollEvent(pkg = "feed", at = i * 10_000L, deltaY = 1500, windowHeight = 2000),
                    triggerAfterMs = triggerAfterMs,
                )
            )
        }
        // Resuming at t = 70_000 starts a fresh session rather than triggering immediately.
        assertFalse(
            detector.onScroll(
                ScrollEvent(pkg = "feed", at = 70_000L, deltaY = 1500, windowHeight = 2000),
                triggerAfterMs = triggerAfterMs,
            )
        )
        assertFalse(detector.active)
    }

    @Test
    fun horizontalSwipesAndTinyFiniteListsAreIgnored() {
        val detector = DoomScrollDetector()
        // Horizontal carousel deltas over 2 minutes
        repeat(15) { i ->
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "photos",
                        at = i * 10_000L,
                        deltaX = 1200,
                        deltaY = 100,
                        windowHeight = 2000,
                    ),
                    triggerAfterMs = 60_000L,
                )
            )
        }
        // HorizontalScrollView / ViewPager class names
        repeat(15) { i ->
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "photos",
                        at = 200_000L + i * 10_000L,
                        deltaY = 1500,
                        className = "androidx.viewpager2.widget.ViewPager2",
                        windowHeight = 2000,
                    ),
                    triggerAfterMs = 60_000L,
                )
            )
        }
        // Tiny finite list (itemCount = 4)
        repeat(15) { i ->
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "picker",
                        at = 400_000L + i * 10_000L,
                        deltaY = 1500,
                        itemCount = 4,
                        windowHeight = 2000,
                    ),
                    triggerAfterMs = 60_000L,
                )
            )
        }
        assertFalse(detector.active)
    }

    @Test
    fun colorReturnsAfterStoppingScrollAndIgnoresSyntheticFallbackTicks() {
        val detector = DoomScrollDetector()
        val triggerAfterMs = 60_000L
        // Scroll steadily for 60 s -> triggers at t = 60_000
        for (i in 0..6) {
            detector.onScroll(
                ScrollEvent(
                    pkg = "feed",
                    at = i * 10_000L,
                    deltaY = 1600,
                    windowHeight = 2000,
                ),
                triggerAfterMs = triggerAfterMs,
            )
        }
        assertTrue(detector.active)
        // Within 10 s hold -> stays active
        assertTrue(detector.checkCalm(68_000L))
        // Synthetic fallback events (no coords/deltas) on an explicit-delta app must NOT keep grayscale stuck
        assertTrue(
            detector.onScroll(
                ScrollEvent(pkg = "feed", at = 80_000L, windowHeight = 2000),
                triggerAfterMs = triggerAfterMs,
            )
        )
        // 25 s after last REAL scroll (t = 85_000) -> restores Color!
        assertFalse(detector.checkCalm(85_000L))
        assertFalse(detector.active)

        // Real scroll extends calm window while active
        for (i in 0..6) {
            detector.onScroll(
                ScrollEvent(pkg = "feed", at = 100_000L + i * 10_000L, deltaY = 1600, windowHeight = 2000),
                triggerAfterMs = triggerAfterMs,
            )
        }
        assertTrue(detector.active)
        assertTrue(
            detector.onScroll(
                ScrollEvent(pkg = "feed", at = 180_000L, deltaY = 1200, windowHeight = 2000),
                triggerAfterMs = triggerAfterMs,
            )
        )
        assertTrue(detector.checkCalm(195_000L))
        assertFalse(detector.checkCalm(205_000L))
        assertFalse(detector.active)

        // Choices.withDoomSeconds defaults to 30 s and validates allowed intervals
        assertEquals(30, Choices().doomSeconds)
        assertEquals(300, Choices().withDoomSeconds(300).doomSeconds)
        assertEquals(DEFAULT_DOOM_GRAY_SECONDS, Choices().withDoomSeconds(99).doomSeconds)
    }

    @Test
    fun nextEventHonorsTheCalendarDateAndZone() {
        val night = ZonedDateTime.parse("2026-03-28T23:15:00-07:00[America/Los_Angeles]")
        val next = night.plusHours(1).toInstant().toEpochMilli()
        val midnight = Instant.parse("2026-03-29T00:00:00Z").toEpochMilli()
        assertEquals("Tomorrow 00:15  ·  Walk", AgendaItem(next, false, "Walk").label(night))
        assertEquals(
            "Tomorrow All day  ·  Day off",
            AgendaItem(midnight, true, "Day off").label(night, includeAllDay = true),
        )
        assertNull(AgendaItem(midnight, true, "Day off").label(night))
        assertNull(AgendaItem(next, false, "Ended").label(night.plusHours(3)))
        assertNull(AgendaItem(next + 86400000, false, "Later").label(night))
    }

    @Test
    fun localizedSearchAndAutoIconsAvoidFalseSubstringMatches() {
        assertTrue("Übersetzer".lookup().contains("ubers"))
        assertEquals("strasse", "Straße".lookup())
        assertEquals(Mark.Camera, automaticIcon("com.google.android.GoogleCamera", "Kamera"))
        assertEquals(Mark.Call, automaticIcon("com.whatsapp", "WhatsApp"))
        assertEquals(Mark.Call, automaticIcon("com.viber.voip", "Viber"))
        assertNotEquals(Mark.Train, automaticIcon("com.alltrails.alltrails", "AllTrails"))
        assertNotEquals(Mark.Key, automaticIcon("com.example.compass", "Compass"))

        val entries =
            listOf(
                Entry("a/.M", "MyCalendar", "a"),
                Entry("b/.M", "Calendar", "b"),
                Entry("c/.M", "Übersetzer", "c"),
            )
        val index = buildAppIndex(entries, aliasLookup = { "" }, byPackage = false)
        val calHits = filterIndexedApps(index, "cal").map { it.originalLabel }
        assertEquals(listOf("Calendar", "MyCalendar"), calHits)
        val germanHits = filterIndexedApps(index, "ubers").map { it.originalLabel }
        assertEquals(listOf("Übersetzer"), germanHits)

        assertEquals(listOf("Calendar"), filterByLetter(index, "C").map { it.originalLabel })
        assertEquals(listOf("Übersetzer"), filterByLetter(index, "U").map { it.originalLabel })
        assertEquals(3, filterByLetter(index, null).size)
        assertTrue(filterByLetter(index, "Z").isEmpty())
    }
}
