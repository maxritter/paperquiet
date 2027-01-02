package net.maxritter.paperquiet

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.edit

val Context.paper
    get() = applicationContext as PaperApp

inline fun <reified T> Context.service() = getSystemService(T::class.java)!!

fun Context.tell(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

data class Entry(
    val id: String,
    val label: String,
    val pkg: String,
    val component: ComponentName? = null,
)

fun Context.catalog(): List<Entry> =
    service<LauncherApps>()
        .getActivityList(null, Process.myUserHandle())
        .filter { !it.componentName.packageName.startsWith("net.maxritter.paperquiet") }
        .map {
            Entry(
                it.componentName.flattenToString(),
                it.label.toString(),
                it.componentName.packageName,
                it.componentName,
            )
        }
        .distinctBy { it.id }
        .sortedBy { it.label.lowercase() }

fun Context.defaults(apps: List<Entry>): List<Entry> {
    val preferred =
        listOf(
            "dialer",
            "messaging",
            "whatsapp",
            "calendar",
            "maps",
            "camera",
            "clock",
            "deskclock",
            "contacts",
            "calculator",
        )
    return preferred
        .mapNotNull { name ->
            apps.firstOrNull { it.pkg.substringAfterLast('.').lowercase().contains(name) }
        }
        .distinctBy { it.pkg }
        .take(6)
        .ifEmpty { apps.take(5) }
}

data class PendingOpen(
    val app: Entry,
    val shortcut: android.content.pm.ShortcutInfo? = null,
    val destination: Intent? = null,
)

internal val PROTECTED_PACKAGES =
    setOf(
        "com.android.settings",
        "com.android.systemui",
        "com.android.phone",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.emergency",
        "com.android.apps.safetyhub",
        "com.android.server.telecom",
        "com.android.gms",
        "com.android.apps.walletnfcrel",
        "com.android.apps.authenticator2",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.android.documentsui",
        "com.android.providers.media.module",
        "com.android.vpndialogs",
        "com.android.captiveportallogin",
        "com.google.android.captiveportallogin",
        "com.android.intentresolver",
    )

private val LEGACY_GLOBAL_SETTINGS =
    setOf(
        Settings.Global.WINDOW_ANIMATION_SCALE,
        Settings.Global.TRANSITION_ANIMATION_SCALE,
        Settings.Global.ANIMATOR_DURATION_SCALE,
    )

// Safe one-time cleanup if an upgrading installation still has legacy USB-bridge prefs.
internal fun PaperApp.restoreLegacySecureSettings() {
    val legacyKeys = prefs.all.keys.filter { it.startsWith("before.") }
    if (legacyKeys.isEmpty()) return
    val canWrite =
        checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") ==
            PackageManager.PERMISSION_GRANTED
    prefs.edit {
        for (key in legacyKeys) {
            if (canWrite) restoreLegacyKey(key)
            remove(key)
        }
    }
}

private fun PaperApp.restoreLegacyKey(key: String) {
    val name = key.removePrefix("before.")
    val original = prefs.getString(key, null)?.takeUnless { it == "unset" }
    runCatching {
        if (name in LEGACY_GLOBAL_SETTINGS) {
            Settings.Global.putString(contentResolver, name, original)
        } else {
            Settings.Secure.putString(contentResolver, name, original)
        }
    }
}

class Wake : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.paper.purchase.refresh()
        context.paper.clockVersion++
        context.paper.sync(true)
        if (
            context.paper.reminderSeconds > 0 &&
                intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            context.paper.updateBuzzService()
        }
    }
}

internal fun migrateLegacyBuzzOverrides(
    quietAdded: Set<String>,
    quietRemoved: Set<String>,
    buzzOn: Set<String>,
    buzzOff: Set<String>,
): Pair<Set<String>, Set<String>> = (buzzOn + quietRemoved) to (buzzOff + quietAdded)

internal fun SharedPreferences.load(): Choices {
    fun list(key: String) = getString(key, "")!!.split('|').filter { it.isNotBlank() }
    fun on(key: String, default: Boolean = false) = getBoolean(key, default)
    val stockName = getString("stock", Stock.Book.name)
    val stock = Stock.entries.find { it.name == stockName } ?: Stock.Book
    val alignName = getString("align", null)
    val align = HomeAlign.entries.find { it.name == alignName } ?: stock.defaultAlign()
    var buzzOn = list("buzzOn").toSet()
    var buzzOff = list("buzzOff").toSet()
    // One-time migration from legacy quietAdded/quietRemoved preferences.
    if (contains("quietAdded") || contains("quietRemoved")) {
        val migrated =
            migrateLegacyBuzzOverrides(
                list("quietAdded").toSet(),
                list("quietRemoved").toSet(),
                buzzOn,
                buzzOff,
            )
        buzzOn = migrated.first
        buzzOff = migrated.second
        edit {
            putString("buzzOn", buzzOn.joinToString("|"))
            putString("buzzOff", buzzOff.joinToString("|"))
            remove("quietAdded")
            remove("quietRemoved")
            remove("quietMedia")
        }
    }
    val doomSeconds =
        if (contains("doomSeconds")) {
            getInt("doomSeconds", DEFAULT_DOOM_GRAY_SECONDS)
                .takeIf { it in DOOM_GRAY_SECONDS } ?: DEFAULT_DOOM_GRAY_SECONDS
        } else {
            // Migrate explicit non-default minute choices (1/5/10 min) from 0.7.1; adopt the new 30 s default otherwise.
            val legacyMin = getInt("doomMinutes", 0)
            if (legacyMin in listOf(1, 5, 10)) legacyMin * 60 else DEFAULT_DOOM_GRAY_SECONDS
        }
    val now = System.currentTimeMillis()
    val savedPause =
        if (contains("focusPausedUntil")) getLong("focusPausedUntil", 0L)
        else maxOf(getLong("colorUntil", 0L), getLong("buzzPausedUntil", 0L))
    val focusPausedUntil = if (savedPause > now) savedPause else 0L
    return Choices(
        stock = stock,
        align = align,
        inverted = on("inverted"),
        followSystem = on("system", true),
        pinned = list("pinned"),
        hidden = list("hidden").toSet(),
        grayAlways = list("grayAlways").toSet(),
        grayDoom = list("grayDoom").toSet(),
        grayExplicitColor = list("grayExplicitColor").toSet(),
        doomSeconds = doomSeconds,
        pausedOpen = list("pausedOpen").toSet(),
        buzzOn = buzzOn,
        buzzOff = buzzOff,
        focusPausedUntil = focusPausedUntil,
        icons = on("icons", false),
        ready = on("ready"),
    )
}

internal fun SharedPreferences.save(c: Choices) = edit {
    putString("stock", c.stock.name)
    putString("align", c.align.name)
    putBoolean("inverted", c.inverted)
    putBoolean("system", c.followSystem)
    putString("pinned", c.pinned.joinToString("|"))
    putString("hidden", c.hidden.joinToString("|"))
    putString("grayAlways", c.grayAlways.joinToString("|"))
    putString("grayDoom", c.grayDoom.joinToString("|"))
    putString("grayExplicitColor", c.grayExplicitColor.joinToString("|"))
    putInt("doomSeconds", c.doomSeconds)
    remove("doomMinutes")
    putString("pausedOpen", c.pausedOpen.joinToString("|"))
    putString("buzzOn", c.buzzOn.joinToString("|"))
    putString("buzzOff", c.buzzOff.joinToString("|"))
    putLong("focusPausedUntil", c.focusPausedUntil)
    remove("colorUntil")
    remove("buzzPausedUntil")
    putBoolean("icons", c.icons)
    putBoolean("ready", c.ready)
}
