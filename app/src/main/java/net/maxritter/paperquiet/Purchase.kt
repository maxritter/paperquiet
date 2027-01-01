package net.maxritter.paperquiet

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class Purchase(private val app: PaperApp) {
    val direct = !BuildConfig.FREE_BETA && BuildConfig.EDITION != "personal"
    private val prefs = app.getSharedPreferences("access", Context.MODE_PRIVATE)
    val store by lazy { PaperStore(app) }
    private val vault by lazy { KeyVault() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val deadline = Runnable { refresh() }
    private var start = prefs.getLong("start", 0L)
    // Keep previously granted trial dates intact for upgrades out of beta.
    private val duration = if (prefs.getBoolean("betaTrial", false)) BETA_MS else TRIAL_MS

    var days by mutableIntStateOf(daysLeft(start, System.currentTimeMillis(), duration))
        private set

    var licensed by mutableStateOf(direct && prefs.contains("receipt"))
        private set

    val billing: StoreBilling? by lazy { if (direct) storeBilling(app, this) else null }
    var playProduct by
        mutableStateOf(if (PLAY_EDITION) prefs.getString("playProduct", null) else null)
        private set

    fun updatePlay(product: String?) {
        if (!direct || !PLAY_EDITION || product == playProduct) return
        val before = available
        playProduct = product
        if (product != null && start == 0L) start = System.currentTimeMillis() - duration
        prefs.edit {
            putString("playProduct", product)
            putLong("start", start)
        }
        if (before != available) app.accessChanged()
        refresh()
    }

    val available
        get() = !direct || licensed || playProduct != null || days > 0

    val first
        get() = start == 0L && !licensed && playProduct == null

    var working by mutableStateOf(false)
        private set

    var message by mutableStateOf<String?>(null)
        private set

    private var retryAt = 0L
    val label
        get() = purchaseStatusLabel(licensed || playProduct != null, first, days)

    fun clearMessage() {
        message = null
    }

    fun begin() {
        if (!direct || !first) return
        val now = System.currentTimeMillis()
        if (!prefs.commitTrialStart(now, duration == BETA_MS)) {
            message = word(R.string.couldn_t_save_the_trial_check_available)
            return
        }
        start = now
        refresh()
    }

    private fun forget() {
        prefs.edit {
            remove("receipt")
            remove("verified")
        }
        licensed = false
        app.accessChanged()
    }

    fun refresh() {
        if (!direct) return
        val now = System.currentTimeMillis()
        val before = available
        days = daysLeft(start, now, duration)
        if (before != available) app.accessChanged()
        handler.removeCallbacks(deadline)
        if (licensed) scheduleLicenseVerification(now)
        else if (days > 0) {
            handler.postDelayed(deadline, nextTrialDayDelay(start, duration, now, days))
        }
    }

    private fun scheduleLicenseVerification(now: Long) {
        val age = now - prefs.getLong("verified", 0L)
        if (shouldVerifyStoredReceipt(working, now, retryAt, age)) {
            retryAt = now + 15 * 60 * 1000
            checkStored(false)
        }
        handler.postDelayed(deadline, nextLicenseCheckDelay(age))
    }

    fun activate(key: String, done: () -> Unit) {
        if (!direct || working || licensed || playProduct != null) return
        if (!isValidLicenseInput(key)) {
            message = word(R.string.paste_your_paperquiet_license_key)
            return
        }
        val clean = key.trim()
        val savedStart = if (start == 0L) System.currentTimeMillis() - duration else start
        working = true
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    store.activateAndSeal(clean, vault, prefs, savedStart)
                }
                completeActivation(done)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message = activationErrorMessage(e)
            } finally {
                working = false
            }
        }
    }

    private fun completeActivation(done: () -> Unit) {
        start = prefs.getLong("start", start)
        days = daysLeft(start, System.currentTimeMillis(), duration)
        licensed = true
        message = null
        app.accessChanged()
        refresh()
        done()
    }

    private fun checkStored(release: Boolean) {
        if (!direct || working || !licensed) return
        working = true
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store.verifyOrRelease(vault, prefs, release) }
                finishStoredCheck(release)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                handleStoredFailure(e, release)
            } finally {
                working = false
            }
        }
    }

    private fun finishStoredCheck(release: Boolean) {
        if (release) {
            forget()
            message = word(R.string.phone_released_you_can_use_the_key)
        } else {
            prefs.edit { putLong("verified", System.currentTimeMillis()) }
        }
    }

    private fun handleStoredFailure(e: Exception, release: Boolean) {
        // A network outage or rate limit never invalidates a verified installation.
        if (isInvalidStoredReceipt(e)) {
            forget()
            message = word(R.string.this_phone_is_no_longer_active_check)
        } else if (release) {
            message = licenseFailureMessage(e)
        }
    }

    fun release() = checkStored(true)
}
