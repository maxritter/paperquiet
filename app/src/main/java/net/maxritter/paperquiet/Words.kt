package net.maxritter.paperquiet

import androidx.annotation.StringRes
import java.util.Locale

// Services, notifications and non-Compose labels use the same Android resources as Home.
// Resolve on use, so changing the app language also changes long-lived labels.
internal object Words {
    @Volatile lateinit var lookup: (Int) -> String
    @Volatile
    var locale: Locale = Locale.ENGLISH
        private set

    // A service may create the process before the first activity has the app's locale.
    // Bind resource and date formatting to the same selection, even on a cold boot.
    fun configure(context: android.content.Context) {
        val manager = context.service<android.app.LocaleManager>()
        val selected =
            manager.applicationLocales.get(0) ?: manager.systemLocales.get(0) ?: Locale.ENGLISH
        val target = if (selected.language in listOf("de", "en")) selected else Locale.ENGLISH
        val config = android.content.res.Configuration().apply { setLocale(target) }
        val translated = context.applicationContext.createConfigurationContext(config).resources
        lookup = translated::getString
        locale = target
    }
}

internal fun word(@StringRes id: Int, vararg args: Any): String {
    val pattern = Words.lookup(id)
    return if (args.isEmpty()) pattern else String.format(Words.locale, pattern, *args)
}

internal val Stock.displayName
    get() =
        word(
            when (this) {
                Stock.Book -> R.string.book
                Stock.Bare -> R.string.bare
            }
        )
