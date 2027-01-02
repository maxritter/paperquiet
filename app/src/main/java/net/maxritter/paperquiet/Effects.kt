package net.maxritter.paperquiet

import android.app.AutomaticZenRule
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.ComponentName
import android.net.Uri
import android.os.Build
import android.service.notification.Condition
import android.service.notification.ZenDeviceEffects
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import androidx.core.net.toUri
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun supportsSystemGrayscale(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

fun PaperApp.applyEffects(old: Choices, active: Choices, force: Boolean) {
    if (!supportsSystemGrayscale()) {
        issue = null
        return
    }
    val shouldRuleExist = active.hasGrayRules && purchase.available
    val locked = service<KeyguardManager>().isKeyguardLocked
    val grayNow =
        shouldRuleExist &&
            !locked &&
            active.shouldGray(
                visiblePackage,
                doomActive,
                visiblePackage.isEmpty() || protected(visiblePackage),
            )
    if (!force && !shouldRuleExist && !old.hasGrayRules && !prefs.contains("rule")) {
        issue = null
        return
    }
    issue =
        try {
            zen(shouldRuleExist, grayNow)
        } catch (e: RuntimeException) {
            android.util.Log.w("Paperquiet", "Android Modes unavailable", e)
            word(R.string.check_paperquiet_in_android_modes)
        }
}

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun PaperApp.zen(enabled: Boolean, gray: Boolean): String? {
    val manager = service<NotificationManager>()
    val saved = prefs.getString("rule", null)
    if (!enabled && saved == null) return null
    if (!manager.isNotificationPolicyAccessGranted) {
        if (enabled) error("Android Modes permission not granted")
        return null
    }
    val uri = "condition://$packageName/paper".toUri()
    val existing = saved?.let { manager.getAutomaticZenRule(it) }
    if (!enabled) {
        removeZenRule(manager, saved, uri, existing)
        return null
    }
    val id = ensureZenRule(manager, saved, uri, existing)
        ?: return word(R.string.check_paperquiet_in_android_modes)
    val state = if (gray) Condition.STATE_TRUE else Condition.STATE_FALSE
    manager.setAutomaticZenRuleState(id, Condition(uri, "Paperquiet", state))
    return null
}

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun PaperApp.removeZenRule(
    manager: NotificationManager,
    saved: String?,
    uri: Uri,
    existing: AutomaticZenRule?,
) {
    if (saved == null) return
    if (existing == null) {
        prefs.edit { remove("rule") }
        return
    }
    runCatching {
        manager.setAutomaticZenRuleState(
            saved,
            Condition(uri, word(R.string.off), Condition.STATE_FALSE),
        )
    }
    if (manager.removeAutomaticZenRule(saved)) prefs.edit { remove("rule") }
}

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun PaperApp.ensureZenRule(
    manager: NotificationManager,
    saved: String?,
    uri: Uri,
    existing: AutomaticZenRule?,
): String? {
    // Single rule for per-app & doom-scroll grayscale. Never suppress Always-On Display.
    val effects = ZenDeviceEffects.Builder().setShouldDisplayGrayscale(true).build()
    val filter = NotificationManager.INTERRUPTION_FILTER_ALL
    val rule =
        AutomaticZenRule.Builder("Paperquiet", uri)
            .setConfigurationActivity(ComponentName(this, MainActivity::class.java))
            .setManualInvocationAllowed(false)
            .setEnabled(true)
            .setDeviceEffects(effects)
            .setInterruptionFilter(filter)
            .build()
    if (existing == null) {
        return checkNotNull(manager.addAutomaticZenRule(rule)).also {
            prefs.edit { putString("rule", it) }
        }
    }
    if (!existing.isEnabled) return null
    val savedId = checkNotNull(saved)
    if (existing.interruptionFilter != filter || existing.deviceEffects != effects) {
        check(manager.updateAutomaticZenRule(savedId, rule))
    }
    return savedId
}

class PaperTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        paper.sync()
        display()
    }

    private fun display() {
        val paused = paper.focusPaused
        qsTile?.apply {
            if (!paper.hasFocusFeatures) {
                state = Tile.STATE_UNAVAILABLE
                subtitle = word(R.string.off)
                updateTile()
                return
            }
            state = if (paused) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            subtitle =
                if (paused) {
                    val until =
                        Instant.ofEpochMilli(paper.state.focusPausedUntil)
                            .atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("HH:mm"))
                    word(R.string.until_time, until)
                } else {
                    word(R.string.focus)
                }
            updateTile()
        }
    }

    override fun onClick() {
        if (!paper.hasFocusFeatures) {
            display()
            return
        }
        if (paper.focusPaused) paper.resumeFocus() else paper.pauseFocus(FOCUS_PAUSE_SHORT_MS)
        display()
    }
}
