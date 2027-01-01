package net.maxritter.paperquiet

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class ExperienceTest : WithAppStrings() {

    @Test
    fun fastVerticalBurstTriggersAndAlternatingStreamsDoNotDoubleCount() {
        val detector = DoomScrollDetector()
        // Alternating coordinate + delta reports for the same scroll must not double-count.
        repeat(3) { n ->
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "web",
                        at = n * 500L,
                        scrollY = n * 1000,
                        deltaY = -1,
                        windowHeight = 2000,
                    )
                )
            )
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "web",
                        at = n * 500L + 30L,
                        scrollY = 0,
                        deltaY = 1000,
                        windowHeight = 2000,
                    )
                )
            )
        }
        // Reaching 3.5 screens stays calm; reaching 4.0 vertical screens in < 20s triggers grayscale.
        repeat(5) { n ->
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "web",
                        at = 1600L + n * 400L,
                        scrollY = (n + 3) * 1000,
                        deltaY = -1,
                        windowHeight = 2000,
                    )
                )
            )
        }
        assertTrue(
            detector.onScroll(
                ScrollEvent(
                    pkg = "web",
                    at = 3600L,
                    scrollY = 8000,
                    deltaY = -1,
                    windowHeight = 2000,
                )
            )
        )
        assertTrue(detector.active)
    }

    @Test
    fun slowReelsCadenceWithViewingPausesTriggersSustainedRegime() {
        val detector = DoomScrollDetector()
        // 8 swipes spaced by 5 seconds (viewing pauses between clips) = 40 s total (< 45 s window).
        var triggered = false
        for (i in 0..8) {
            triggered =
                detector.onScroll(
                    ScrollEvent(
                        pkg = "reels",
                        at = i * 5_000L,
                        deltaY = 1800,
                        windowHeight = 2000,
                    )
                )
        }
        assertTrue(triggered)
        assertTrue(detector.active)
    }

    @Test
    fun slowClipViewingWithTenSecondPausesStillAccumulatesOverFortyFiveSeconds() {
        val detector = DoomScrollDetector()
        // 7 full-screen swipes spaced every 7 seconds (42 s total) -> >= 6.0 screens in 45 s.
        var triggered = false
        for (i in 0..6) {
            triggered =
                detector.onScroll(
                    ScrollEvent(
                        pkg = "tiktok",
                        at = i * 7_000L,
                        deltaY = 2000,
                        windowHeight = 2000,
                    )
                )
        }
        assertTrue(triggered)
    }

    @Test
    fun horizontalSwipesAndTinyFiniteListsAreIgnored() {
        val detector = DoomScrollDetector()
        // Horizontal carousel deltas
        repeat(20) { i ->
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "photos",
                        at = i * 300L,
                        deltaX = 1200,
                        deltaY = 100,
                        windowHeight = 2000,
                    )
                )
            )
        }
        // HorizontalScrollView / ViewPager class names
        repeat(20) { i ->
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "photos",
                        at = 10_000L + i * 300L,
                        deltaY = 1500,
                        className = "androidx.viewpager2.widget.ViewPager2",
                        windowHeight = 2000,
                    )
                )
            )
        }
        // Tiny finite list (itemCount = 4)
        repeat(20) { i ->
            assertFalse(
                detector.onScroll(
                    ScrollEvent(
                        pkg = "picker",
                        at = 20_000L + i * 300L,
                        deltaY = 1500,
                        itemCount = 4,
                        windowHeight = 2000,
                    )
                )
            )
        }
        assertFalse(detector.active)
    }

    @Test
    fun calmResetAndMinimumHoldHysteresisWorkCleanly() {
        val detector = DoomScrollDetector()
        // Trigger fast burst at t = 1_000 .. 3_000
        for (i in 0..5) {
            detector.onScroll(
                ScrollEvent(
                    pkg = "feed",
                    at = 1_000L + i * 400L,
                    deltaY = 1800,
                    windowHeight = 2000,
                )
            )
        }
        assertTrue(detector.active)
        // Within 15 s hold -> stays active
        assertTrue(detector.checkCalm(10_000L))
        // 20 s after trigger (< 25 s calm reset) -> still active
        assertTrue(detector.checkCalm(23_000L))
        // Additional meaningful scroll at t = 23_000 extends calm window
        assertTrue(
            detector.onScroll(
                ScrollEvent(pkg = "feed", at = 23_000L, deltaY = 1000, windowHeight = 2000)
            )
        )
        assertTrue(detector.checkCalm(40_000L))
        // 25 s after last scroll (t = 48_000) -> restores Color!
        assertFalse(detector.checkCalm(48_000L))
        assertFalse(detector.active)

        // Leaving app / screen lock calls reset() immediately
        for (i in 0..5) {
            detector.onScroll(
                ScrollEvent(
                    pkg = "feed",
                    at = 50_000L + i * 400L,
                    deltaY = 1800,
                    windowHeight = 2000,
                )
            )
        }
        assertTrue(detector.active)
        detector.reset()
        assertFalse(detector.active)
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
