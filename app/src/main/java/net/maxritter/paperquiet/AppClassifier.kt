package net.maxritter.paperquiet

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.provider.Telephony

enum class AppKind(val buzz: Boolean, val fade: Boolean) {
    Browser(buzz = true, fade = true),
    Feed(buzz = true, fade = true),
    News(buzz = true, fade = true),
    Game(buzz = true, fade = false),
    Other(buzz = false, fade = false),
}

data class AppFacts(
    val pkg: String,
    val label: String = "",
    val category: Int = ApplicationInfo.CATEGORY_UNDEFINED,
    val browser: Boolean = false,
    val messaging: Boolean = false,
    val isProtected: Boolean = false,
)

private val KNOWN_MESSENGERS =
    setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.thoughtcrime.securesms",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "ch.threema.app",
        "com.facebook.orca",
        "com.facebook.mlite",
        "com.viber.voip",
        "jp.naver.line.android",
        "com.kakao.talk",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.discord",
        "com.Slack",
        "com.microsoft.teams",
        "com.beeper.android",
        "com.beeper.chat",
        "com.google.android.apps.dynamite",
        "im.vector.app",
        "com.tencent.mm",
    )

private val QUIET_UTILITY_MARKS =
    setOf(
        Mark.Call,
        Mark.Message,
        Mark.Phone,
        Mark.Mail,
        Mark.Meet,
        Mark.Mic,
        Mark.Camera,
        Mark.Map,
        Mark.Bank,
        Mark.Card,
        Mark.Key,
        Mark.Shield,
        Mark.Calendar,
        Mark.Clock,
        Mark.Calc,
        Mark.Translate,
        Mark.Heart,
        Mark.Train,
        Mark.Car,
        Mark.Home,
        Mark.Folder,
        Mark.Settings,
    )

private val FEED_PACKAGES =
    setOf(
        "com.instagram.android",
        "com.instagram.barcelona",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.google.android.youtube",
        "com.reddit.frontpage",
        "com.twitter.android",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.snapchat.android",
        "com.pinterest",
        "com.linkedin.android",
        "xyz.blueskyweb.app",
        "tv.twitch.android.app",
        "com.tumblr",
        "com.ninegag.android.app",
        "com.google.android.apps.magazines",
        "de.spiegel.android.app.spon",
        "de.ndr.tagesschau",
        "de.zeit.online",
        "com.einnovation.temu",
        "com.zzkko",
        "com.alibaba.aliexpresshd",
        "fr.vinted",
    )

private val FEED_SEGMENTS =
    setOf("tiktok", "instagram", "youtube", "reddit", "twitter", "mastodon", "bluesky", "bsky", "twitch")

private fun isQuietUtilityOrMessenger(app: AppFacts): Boolean {
    if (app.messaging || app.pkg in KNOWN_MESSENGERS) return true
    if (".accessibility." in app.pkg.lowercase()) return true
    return automaticIcon(app.pkg, app.label) in QUIET_UTILITY_MARKS
}

private fun isFallbackFeedPackage(pkg: String): Boolean {
    val parts = pkg.lowercase().split('.')
    if ("music" in parts) return false
    return parts.any { it in FEED_SEGMENTS }
}

fun classify(app: AppFacts): AppKind {
    if (app.isProtected || app.pkg.isEmpty() || isQuietUtilityOrMessenger(app)) return AppKind.Other
    if (app.browser) return AppKind.Browser
    if (app.pkg.lowercase() in FEED_PACKAGES) return AppKind.Feed
    return when (app.category) {
        ApplicationInfo.CATEGORY_GAME -> AppKind.Game
        ApplicationInfo.CATEGORY_NEWS -> AppKind.News
        ApplicationInfo.CATEGORY_SOCIAL -> AppKind.Feed
        ApplicationInfo.CATEGORY_UNDEFINED ->
            if (isFallbackFeedPackage(app.pkg)) AppKind.Feed else AppKind.Other
        else -> AppKind.Other
    }
}

private val KNOWN_BROWSERS =
    setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.mozilla.firefox",
        "org.mozilla.fenix",
        "org.mozilla.focus",
        "com.brave.browser",
        "com.duckduckgo.mobile.android",
        "com.microsoft.emmx",
        "com.sec.android.app.sbrowser",
        "com.vivaldi.browser",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.kiwibrowser.browser",
        "org.cromite.cromite",
        "app.vanadium.browser",
    )

internal fun Context.queryBrowserPackages(): Set<String> {
    val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
    val mainPkgs =
        runCatching { packageManager.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL) }
            .getOrDefault(emptyList())
            .mapNotNull { it.activityInfo?.packageName }
    return mainPkgs.toSet() + KNOWN_BROWSERS
}

internal fun PaperApp.classifyInstalledApps(entries: List<Entry>): Map<String, AppKind> {
    val browsers = queryBrowserPackages()
    val defaultSms = runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()
    return entries
        .distinctBy { it.pkg }
        .associate { entry ->
            val category =
                runCatching { packageManager.getApplicationInfo(entry.pkg, 0).category }
                    .getOrDefault(ApplicationInfo.CATEGORY_UNDEFINED)
            val facts =
                AppFacts(
                    pkg = entry.pkg,
                    label = entry.label,
                    category = category,
                    browser = entry.pkg in browsers,
                    messaging = entry.pkg == defaultSms,
                    isProtected = protected(entry.pkg),
                )
            entry.pkg to classify(facts)
        }
}
