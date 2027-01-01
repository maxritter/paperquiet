package net.maxritter.paperquiet

import android.app.AutomaticZenRule
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.ComponentName
import android.net.Uri
import android.service.notification.Condition
import android.service.notification.ZenDeviceEffects
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.edit
import androidx.core.net.toUri

fun PaperApp.applyEffects(old: Choices, active: Choices, force: Boolean) {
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
        val c = paper.state
        qsTile?.apply {
            state =
                when {
                    !c.hasGrayRules -> Tile.STATE_INACTIVE
                    c.colorPaused -> Tile.STATE_INACTIVE
                    else -> Tile.STATE_ACTIVE
                }
            subtitle =
                when {
                    !c.hasGrayRules -> word(R.string.off)
                    c.colorPaused -> word(R.string.color)
                    else -> word(R.string.grayscale)
                }
            updateTile()
        }
    }

    override fun onClick() {
        val c = paper.state
        if (!c.hasGrayRules) {
            display()
            return
        }
        paper.change(
            c.copy(colorUntil = if (c.colorPaused) 0L else System.currentTimeMillis() + 900_000L),
            force = true,
        )
        display()
    }
}
