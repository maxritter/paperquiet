package net.maxritter.paperquiet

data class IndexedApp(
    val entry: Entry,
    val key: String,
    val displayLabel: String,
    val originalLabel: String,
    val normalizedName: String,
    val normalizedAlias: String,
    val initial: String,
)

fun initial(label: String): String = sectionLetter(label.lookup())

private fun sectionLetter(normalized: String): String {
    val c = normalized.firstOrNull()
    return if (c != null && c.isLetter()) c.uppercaseChar().toString() else "#"
}

fun lettersFor(labels: List<String>): Map<String, Int> = buildMap {
    labels.forEachIndexed { i, name -> putIfAbsent(initial(name), i) }
}

internal fun buildAppIndex(
    entries: List<Entry>,
    aliasLookup: (String) -> String,
    byPackage: Boolean,
): List<IndexedApp> {
    val source = if (byPackage) entries.distinctBy { it.pkg } else entries
    return source
        .map { entry ->
            val alias = aliasLookup(entry.id)
            val display = alias.ifEmpty { entry.label }
            val normalizedName = entry.label.lookup()
            val normalizedDisplay = display.lookup()
            IndexedApp(
                entry = entry,
                key = if (byPackage) entry.pkg else entry.id,
                displayLabel = display,
                originalLabel = entry.label,
                normalizedName = normalizedName,
                normalizedAlias = normalizedDisplay,
                initial = sectionLetter(normalizedDisplay),
            )
        }
        .sortedWith(compareBy<IndexedApp>({ it.initial }, { it.normalizedAlias }, { it.normalizedName }))
}

internal fun filterIndexedApps(rows: List<IndexedApp>, rawQuery: String): List<IndexedApp> {
    val q = rawQuery.lookup()
    if (q.isEmpty()) return rows
    val prefix = mutableListOf<IndexedApp>()
    val other = mutableListOf<IndexedApp>()
    for (row in rows) {
        val starts = row.normalizedAlias.startsWith(q) || row.normalizedName.startsWith(q)
        val contains = row.normalizedAlias.contains(q) || row.normalizedName.contains(q)
        if (starts) prefix += row else if (contains) other += row
    }
    return prefix + other
}

internal fun filterByLetter(rows: List<IndexedApp>, letter: String?): List<IndexedApp> =
    if (letter.isNullOrEmpty()) rows else rows.filter { initial(it.originalLabel) == letter }

internal fun indexAt(y: Float, height: Int, count: Int): Int =
    if (count == 0 || height <= 0) -1 else (y * count / height).toInt().coerceIn(0, count - 1)

internal fun shouldShowRailSlot(index: Int, current: Int, stride: Int): Boolean =
    index == current || (index % stride == 0 && (current < 0 || kotlin.math.abs(index - current) >= stride))
