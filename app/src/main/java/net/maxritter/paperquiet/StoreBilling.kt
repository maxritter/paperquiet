package net.maxritter.paperquiet

import android.app.Activity

internal const val PLAY_SUB = "paperquiet_pro"
internal const val PLAY_LIFETIME = "paperquiet_lifetime"
internal const val PLAY_EDITION = BuildConfig.EDITION == "play"

internal interface StoreBilling {
    val prices: Map<String, String>
    val status: String?

    fun refresh(restore: Boolean = false)

    fun buy(activity: Activity, plan: String)
}

internal fun verifiedAccess(
    previous: String?,
    subscriptions: Set<String>?,
    purchases: Set<String>?,
): String? =
    when {
        PLAY_LIFETIME in purchases.orEmpty() -> PLAY_LIFETIME
        previous == PLAY_LIFETIME && purchases == null -> previous
        PLAY_SUB in subscriptions.orEmpty() -> PLAY_SUB
        previous == PLAY_SUB && subscriptions == null -> previous
        else -> null
    }
