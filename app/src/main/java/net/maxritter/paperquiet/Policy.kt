package net.maxritter.paperquiet

import java.time.ZonedDateTime

internal val DOOM_GRAY_SECONDS = listOf(30, 60, 120, 300, 600)
internal const val DEFAULT_DOOM_GRAY_SECONDS = 30

enum class Stock {
    Book,
    Bare;

    fun defaultAlign(): HomeAlign = if (this == Bare) HomeAlign.Center else HomeAlign.Left
}

enum class HomeAlign(private val labelId: Int, val icon: Mark) {
    Left(R.string.align_left, Mark.AlignLeft),
    Center(R.string.align_center, Mark.AlignCenter);

    val label
        get() = word(labelId)
}

enum class AppGray(private val labelId: Int) {
    Color(R.string.color),
    Always(R.string.always_gray),
    DoomScroll(R.string.on_doom_scroll);

    val label
        get() = word(labelId)
}

data class Choices(
    val stock: Stock = Stock.Book,
    val align: HomeAlign = stock.defaultAlign(),
    val inverted: Boolean = false,
    val followSystem: Boolean = true,
    val pinned: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val grayAlways: Set<String> = emptySet(),
    val grayDoom: Set<String> = emptySet(),
    val grayExplicitColor: Set<String> = emptySet(),
    val doomSeconds: Int = DEFAULT_DOOM_GRAY_SECONDS,
    val pausedOpen: Set<String> = emptySet(),
    val buzzOn: Set<String> = emptySet(),
    val buzzOff: Set<String> = emptySet(),
    val focusPausedUntil: Long = 0L,
    val icons: Boolean = false,
    val ready: Boolean = false,
) {
    val hasGrayRules
        get() = grayAlways.isNotEmpty() || grayDoom.isNotEmpty()

    val grayAppCount
        get() = (grayAlways + grayDoom).size

    val focusPaused
        get() = focusPausedUntil > 0L

    val hasCustomBuzz
        get() = buzzOn.isNotEmpty() || buzzOff.isNotEmpty()

    fun withStock(next: Stock): Choices = copy(stock = next, align = next.defaultAlign())

    fun grayMode(pkg: String): AppGray =
        when (pkg) {
            in grayAlways -> AppGray.Always
            in grayDoom -> AppGray.DoomScroll
            else -> AppGray.Color
        }

    fun withGrayMode(pkg: String, mode: AppGray) =
        copy(
            grayAlways = if (mode == AppGray.Always) grayAlways + pkg else grayAlways - pkg,
            grayDoom = if (mode == AppGray.DoomScroll) grayDoom + pkg else grayDoom - pkg,
            grayExplicitColor =
                if (mode == AppGray.Color) grayExplicitColor + pkg else grayExplicitColor - pkg,
        )

    fun withDoomSeconds(seconds: Int) =
        copy(doomSeconds = if (seconds in DOOM_GRAY_SECONDS) seconds else DEFAULT_DOOM_GRAY_SECONDS)

    fun applySuggestedGray(packages: Set<String>): Choices {
        val eligible = packages - grayAlways - grayDoom - grayExplicitColor
        return copy(grayDoom = grayDoom + eligible)
    }

    fun shouldGray(pkg: String, doomActive: Boolean, isProtected: Boolean): Boolean {
        if (focusPaused || pkg.isEmpty() || isProtected) return false
        return when (grayMode(pkg)) {
            AppGray.Always -> true
            AppGray.DoomScroll -> doomActive
            AppGray.Color -> false
        }
    }

    fun buzzes(pkg: String, kind: AppKind, isProtected: Boolean = false): Boolean {
        if (pkg.isEmpty() || isProtected) return false
        return pkg in buzzOn || (pkg !in buzzOff && kind.buzz)
    }

    fun buzzIsCustom(pkg: String): Boolean = pkg in buzzOn || pkg in buzzOff

    fun withBuzz(pkg: String, on: Boolean, kind: AppKind): Choices {
        val nextOn = if (on && !kind.buzz) buzzOn + pkg else buzzOn - pkg
        val nextOff = if (!on && kind.buzz) buzzOff + pkg else buzzOff - pkg
        return copy(buzzOn = nextOn, buzzOff = nextOff)
    }

    fun smartBuzz(): Choices = copy(buzzOn = emptySet(), buzzOff = emptySet())

    fun toggleFavorite(app: Entry): Choices {
        val removing = app.id in pinned
        return if (removing) copy(pinned = pinned - app.id)
        else copy(pinned = pinned + app.id, hidden = hidden - app.pkg)
    }

    fun replacePinned(oldId: String, replacement: Entry): Choices {
        val oldIndex = pinned.indexOf(oldId)
        if (oldIndex < 0 || replacement.id == oldId) return this
        val existingIndex = pinned.indexOf(replacement.id)
        val nextPinned = pinned.toMutableList()
        if (existingIndex >= 0) {
            nextPinned[oldIndex] = replacement.id
            nextPinned[existingIndex] = oldId
        } else {
            nextPinned[oldIndex] = replacement.id
        }
        return copy(pinned = nextPinned, hidden = hidden - replacement.pkg)
    }

    fun pauseBeforeOpen(pkg: String): Boolean = pkg in pausedOpen

    fun reconcile(now: ZonedDateTime): Choices {
        val ms = now.toInstant().toEpochMilli()
        return if (focusPausedUntil in 1L..ms) copy(focusPausedUntil = 0L) else this
    }

    fun deadline(): Long? = focusPausedUntil.takeIf { it > 0L }
}

fun visibleFavorites(apps: List<Entry>, c: Choices): List<Entry> {
    val byId = apps.associateBy { it.id }
    return c.pinned.mapNotNull { byId[it] }.filter { it.pkg !in c.hidden }
}

// Reorder only visible favorite IDs while preserving any hidden/uninstalled IDs at their slots.
fun reorderVisibleFavorites(
    pinned: List<String>,
    visibleIds: List<String>,
    fromIndex: Int,
    toIndex: Int,
): List<String> {
    if (fromIndex !in visibleIds.indices || toIndex !in visibleIds.indices || fromIndex == toIndex) {
        return pinned
    }
    val reordered = visibleIds.toMutableList()
    val moved = reordered.removeAt(fromIndex)
    reordered.add(toIndex, moved)
    val visibleSet = visibleIds.toSet()
    val next = reordered.iterator()
    return pinned.map { id -> if (id in visibleSet) next.next() else id }
}

fun Set<String>.flip(id: String) = if (id in this) this - id else this + id

// Reserve navigation space only when the collection actually needs a second page.
fun pageCapacity(height: Float, row: Float, total: Int): Int {
    val fit = (height / (row + 1f)).toInt().coerceIn(1, 8)
    return if (total <= fit) fit else ((height - 56f) / (row + 1f)).toInt().coerceIn(1, 8)
}
