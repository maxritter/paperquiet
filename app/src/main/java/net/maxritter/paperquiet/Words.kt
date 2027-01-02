package net.maxritter.paperquiet

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.core.content.edit
import java.util.Locale

private const val LEGACY_LANGUAGE_KEY = "appLanguage"

// Services and non-Compose labels use the same Android resources as Home.
// Resolve on use, so changing the app language also changes long-lived labels.
internal object Words {
    @Volatile lateinit var lookup: (Int) -> String
    @Volatile
    var locale: Locale = Locale.ENGLISH
        private set

    fun selectedLanguageTag(context: Context): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.service<LocaleManager>().applicationLocales.get(0)?.language.orEmpty()
        } else {
            context.getSharedPreferences("paper", Context.MODE_PRIVATE)
                .getString(LEGACY_LANGUAGE_KEY, "")
                .orEmpty()
        }

    fun setLanguageTag(activity: MainActivity, tag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.service<LocaleManager>().applicationLocales = LocaleList.forLanguageTags(tag)
        } else {
            activity.paper.prefs.edit { putString(LEGACY_LANGUAGE_KEY, tag) }
            configure(activity)
            activity.recreate()
        }
    }

    // A service may create the process before the first activity has the app's locale.
    // Bind resource and date formatting to the same selection, even on a cold start.
    fun configure(context: Context) {
        val selected =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val manager = context.service<LocaleManager>()
                manager.applicationLocales.get(0) ?: manager.systemLocales.get(0) ?: Locale.ENGLISH
            } else {
                val saved = selectedLanguageTag(context)
                if (saved.isNotEmpty()) Locale.forLanguageTag(saved)
                else context.resources.configuration.locales.get(0) ?: Locale.ENGLISH
            }
        val target = if (selected.language in listOf("de", "en")) selected else Locale.ENGLISH
        val config = Configuration().apply { setLocale(target) }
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
