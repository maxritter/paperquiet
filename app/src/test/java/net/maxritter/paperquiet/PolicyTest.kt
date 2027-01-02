package net.maxritter.paperquiet

import android.content.pm.ApplicationInfo
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyTest : WithAppStrings() {
    private val now = ZonedDateTime.parse("2026-12-12T21:59:00+01:00[Europe/Berlin]")
    private val ms = now.toInstant().toEpochMilli()

    private fun entry(pkg: String, label: String): Entry = Entry("$pkg/.Main", label, pkg)

    @Test
    fun directoryLettersJumpToTheFirstMatch() {
        val letters =
            lettersFor(listOf("7 Steps", "Äpfel", "Another", "Bahn", "Öffis", "Übersetzer", "東京"))
        assertEquals(mapOf("#" to 0, "A" to 1, "B" to 3, "O" to 4, "U" to 5, "東" to 6), letters)
        assertEquals(emptyMap<String, Int>(), lettersFor(emptyList()))
    }

    @Test
    fun indexDragIsContinuousAndClampsAtBothEdges() {
        assertEquals(-1, indexAt(55f, 300, 0))
        assertEquals(-1, indexAt(3f, 0, 9))
        assertEquals(0, indexAt(-2f, 930, 31))
        assertEquals(30, indexAt(930f, 930, 31))
        assertEquals(30, indexAt(1240f, 930, 31))
        for (i in 0..30) assertEquals(i, indexAt(15f + 30f * i, 930, 31))
    }

    @Test
    fun externalAppsDefaultToColorAndSwitchBetweenThreeGrayscaleModes() {
        var c = Choices()
        assertFalse(c.hasGrayRules)
        assertFalse(c.icons)
        assertEquals(Stock.Book, c.stock)
        assertEquals(AppGray.Color, c.grayMode("com.instagram.android"))
        assertFalse(c.shouldGray("com.instagram.android", doomActive = true, isProtected = false))

        c = c.withGrayMode("com.instagram.android", AppGray.Always)
        assertTrue(c.hasGrayRules)
        assertEquals(AppGray.Always, c.grayMode("com.instagram.android"))
        assertEquals(1, c.grayAppCount)
        assertTrue(c.shouldGray("com.instagram.android", doomActive = false, isProtected = false))
        assertFalse(c.shouldGray("com.instagram.android", doomActive = false, isProtected = true))
        assertFalse(c.shouldGray("", doomActive = false, isProtected = false))

        c = c.withGrayMode("com.instagram.android", AppGray.DoomScroll)
        assertEquals(AppGray.DoomScroll, c.grayMode("com.instagram.android"))
        assertTrue(c.grayAlways.isEmpty())
        assertFalse(c.shouldGray("com.instagram.android", doomActive = false, isProtected = false))
        assertTrue(c.shouldGray("com.instagram.android", doomActive = true, isProtected = false))

        c = c.withGrayMode("com.instagram.android", AppGray.Color)
        assertFalse(c.hasGrayRules)
        assertEquals(0, c.grayAppCount)
        assertTrue("com.instagram.android" in c.grayExplicitColor)
    }

    @Test
    fun applySuggestedGraySkipsExplicitColorAndAlwaysGrayAndIsIdempotent() {
        var c =
            Choices()
                .withGrayMode("com.instagram.android", AppGray.Always)
                .withGrayMode("com.reddit.frontpage", AppGray.Color)
        val suggested = setOf("com.instagram.android", "com.reddit.frontpage", "com.android.chrome")
        c = c.applySuggestedGray(suggested)
        assertEquals(AppGray.Always, c.grayMode("com.instagram.android"))
        assertEquals(AppGray.Color, c.grayMode("com.reddit.frontpage"))
        assertEquals(AppGray.DoomScroll, c.grayMode("com.android.chrome"))
        assertEquals(c, c.applySuggestedGray(suggested))
    }

    @Test
    fun fifteenMinuteFocusPauseOverridesGrayscaleAndExpiresCleanly() {
        val paused =
            Choices(
                grayAlways = setOf("feed"),
                grayDoom = setOf("reels"),
                focusPausedUntil = ms + 900_000L,
            )
        assertTrue(paused.focusPaused)
        assertEquals(ms + 900_000L, paused.deadline())
        assertFalse(paused.shouldGray("feed", doomActive = false, isProtected = false))
        assertFalse(paused.shouldGray("reels", doomActive = true, isProtected = false))

        val stillPaused = paused.reconcile(now.plusMinutes(14))
        assertTrue(stillPaused.focusPaused)

        val resumed = paused.reconcile(now.plusMinutes(15))
        assertFalse(resumed.focusPaused)
        assertNull(resumed.deadline())
        assertTrue(resumed.shouldGray("feed", doomActive = false, isProtected = false))
    }

    @Test
    fun launcherOnlyPauseBeforeOpeningIsIndependentOfGrayscale() {
        val c = Choices(pausedOpen = setOf("com.reddit.frontpage"))
        assertTrue(c.pauseBeforeOpen("com.reddit.frontpage"))
        assertFalse(c.pauseBeforeOpen("com.whatsapp"))
        assertFalse(c.hasGrayRules)
    }

    @Test
    fun smartAppClassifierTargetsAttentionAppsAndKeepsUtilitiesAndMessengersQuiet() {
        // Browsers, feeds, news, games
        assertEquals(AppKind.Browser, classify(AppFacts("com.android.chrome", "Chrome", browser = true)))
        assertEquals(AppKind.Feed, classify(AppFacts("com.instagram.android", "Instagram")))
        assertEquals(AppKind.Feed, classify(AppFacts("com.google.android.youtube", "YouTube")))
        assertEquals(
            AppKind.News,
            classify(AppFacts("com.example.paper", "Daily", category = ApplicationInfo.CATEGORY_NEWS)),
        )
        val game =
            classify(AppFacts("com.example.chess", "Chess", category = ApplicationInfo.CATEGORY_GAME))
        assertEquals(AppKind.Game, game)
        assertTrue(game.buzz)
        assertFalse(game.fade)

        // Messenger veto beats CATEGORY_SOCIAL
        assertEquals(
            AppKind.Other,
            classify(AppFacts("com.whatsapp", "WhatsApp", category = ApplicationInfo.CATEGORY_SOCIAL)),
        )
        assertEquals(
            AppKind.Other,
            classify(
                AppFacts(
                    "org.thoughtcrime.securesms",
                    "Signal",
                    category = ApplicationInfo.CATEGORY_SOCIAL,
                )
            ),
        )
        assertEquals(
            AppKind.Other,
            classify(
                AppFacts("org.telegram.messenger", "Telegram", category = ApplicationInfo.CATEGORY_SOCIAL)
            ),
        )

        // Streaming movies, YouTube Music, Maps, Banking, Unknown stay quiet
        assertEquals(
            AppKind.Other,
            classify(
                AppFacts("com.netflix.mediaclient", "Netflix", category = ApplicationInfo.CATEGORY_VIDEO)
            ),
        )
        assertEquals(
            AppKind.Other,
            classify(
                AppFacts(
                    "com.google.android.apps.youtube.music",
                    "YT Music",
                    category = ApplicationInfo.CATEGORY_UNDEFINED,
                )
            ),
        )
        assertEquals(
            AppKind.Other,
            classify(
                AppFacts("com.google.android.apps.maps", "Maps", category = ApplicationInfo.CATEGORY_MAPS)
            ),
        )
        assertEquals(
            AppKind.Other,
            classify(AppFacts("com.beeper.android", "Beeper", category = ApplicationInfo.CATEGORY_SOCIAL)),
        )
        assertEquals(
            AppKind.Other,
            classify(
                AppFacts(
                    "com.google.audio.hearing.visualization.accessibility.scribe",
                    "Automatische Transkription",
                    category = ApplicationInfo.CATEGORY_SOCIAL,
                )
            ),
        )
        assertEquals(AppKind.Other, classify(AppFacts("com.dropbox.android", "Dropbox")))
        assertEquals(
            AppKind.Other,
            classify(AppFacts("com.google.android.apps.chromecast.app", "Google Home")),
        )
    }

    @Test
    fun sparseBuzzOverridesRespectDefaultsProtectedAppsAndLegacyMigration() {
        var c = Choices()
        assertTrue(c.buzzes("com.instagram.android", AppKind.Feed))
        assertFalse(c.buzzes("com.google.android.apps.maps", AppKind.Other))
        assertFalse(c.buzzIsCustom("com.instagram.android"))

        // Override feed to Quiet -> stored only in buzzOff
        c = c.withBuzz("com.instagram.android", on = false, kind = AppKind.Feed)
        assertFalse(c.buzzes("com.instagram.android", AppKind.Feed))
        assertTrue(c.buzzIsCustom("com.instagram.android"))
        assertTrue("com.instagram.android" in c.buzzOff)
        assertTrue(c.buzzOn.isEmpty())

        // Toggling back to default removes it from both sets
        c = c.withBuzz("com.instagram.android", on = true, kind = AppKind.Feed)
        assertFalse(c.buzzIsCustom("com.instagram.android"))
        assertFalse(c.hasCustomBuzz)

        // Override utility to Buzz -> stored in buzzOn, but protected still returns false
        c = c.withBuzz("com.example.tool", on = true, kind = AppKind.Other)
        assertTrue(c.buzzes("com.example.tool", AppKind.Other))
        assertFalse(c.buzzes("com.example.tool", AppKind.Other, isProtected = true))

        // Reset to smart defaults clears overrides
        c = c.smartBuzz()
        assertFalse(c.hasCustomBuzz)
        assertFalse(c.buzzes("com.example.tool", AppKind.Other))

        // Legacy migration maps quietAdded -> buzzOff, quietRemoved -> buzzOn
        val (migratedOn, migratedOff) =
            migrateLegacyBuzzOverrides(
                quietAdded = setOf("com.instagram.android"),
                quietRemoved = setOf("com.google.android.apps.maps"),
                buzzOn = emptySet(),
                buzzOff = emptySet(),
            )
        assertEquals(setOf("com.google.android.apps.maps"), migratedOn)
        assertEquals(setOf("com.instagram.android"), migratedOff)
    }

    @Test
    fun favoritesInvariantsPreserveHiddenStateAndUninstalledOrder() {
        val a = entry("app.a", "Alpha")
        val b = entry("app.b", "Beta")
        val cApp = entry("app.c", "Gamma")
        val apps = listOf(a, b, cApp)

        // Unpinning a hidden favorite must NOT unhide it
        val hiddenPinned = Choices(pinned = listOf(a.id, b.id), hidden = setOf(a.pkg))
        val afterUnpin = hiddenPinned.toggleFavorite(a)
        assertTrue(a.pkg in afterUnpin.hidden)
        assertEquals(listOf(b.id), afterUnpin.pinned)

        // Starring a hidden app unhides and appends it
        val afterPin = afterUnpin.toggleFavorite(a)
        assertFalse(a.pkg in afterPin.hidden)
        assertEquals(listOf(b.id, a.id), afterPin.pinned)

        // Visible reorder preserves uninstalled IDs in their slots
        val pinnedWithGhost = listOf(a.id, "uninstalled/.Main", b.id, cApp.id)
        val visibleIds = visibleFavorites(apps, Choices(pinned = pinnedWithGhost)).map { it.id }
        assertEquals(listOf(a.id, b.id, cApp.id), visibleIds)
        val reordered = reorderVisibleFavorites(pinnedWithGhost, visibleIds, fromIndex = 2, toIndex = 0)
        assertEquals(listOf(cApp.id, "uninstalled/.Main", a.id, b.id), reordered)

        // Replacing a favorite keeps exact slot, preserves ghosts, and unhides the replacement
        val d = entry("app.d", "Delta")
        val withHiddenD = Choices(pinned = pinnedWithGhost, hidden = setOf(d.pkg))
        val replaced = withHiddenD.replacePinned(b.id, d)
        assertEquals(listOf(a.id, "uninstalled/.Main", d.id, cApp.id), replaced.pinned)
        assertFalse(d.pkg in replaced.hidden)

        // Replacing with an already-pinned app swaps slots cleanly
        val swapped = replaced.replacePinned(a.id, cApp)
        assertEquals(listOf(cApp.id, "uninstalled/.Main", d.id, a.id), swapped.pinned)

        // Replacing an unpinned ID is a safe no-op
        assertEquals(swapped, swapped.replacePinned(b.id, a))
    }

    @Test
    fun homeAlignmentDefaultsByStockAndCanBeCustomizedIndependently() {
        var c = Choices()
        assertEquals(Stock.Book, c.stock)
        assertEquals(HomeAlign.Left, c.align)

        // Switching to Bare defaults to Center; switching back to Book defaults to Left
        c = c.withStock(Stock.Bare)
        assertEquals(HomeAlign.Center, c.align)
        c = c.withStock(Stock.Book)
        assertEquals(HomeAlign.Left, c.align)

        // Independent override works for both Book + Center and Bare + Left
        val bookCentered = c.copy(align = HomeAlign.Center)
        assertEquals(Stock.Book, bookCentered.stock)
        assertEquals(HomeAlign.Center, bookCentered.align)

        val bareLeft = c.withStock(Stock.Bare).copy(align = HomeAlign.Left)
        assertEquals(Stock.Bare, bareLeft.stock)
        assertEquals(HomeAlign.Left, bareLeft.align)
    }
}
