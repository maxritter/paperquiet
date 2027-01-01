package net.maxritter.paperquiet

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.IOException
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

internal const val DAY_MS = 86_400_000L
internal const val TRIAL_MS = 7 * DAY_MS
internal const val BETA_MS = 30 * DAY_MS

internal fun daysLeft(start: Long, now: Long, duration: Long = TRIAL_MS): Int {
    if (start <= 0 || now < start) return 0
    return ((duration - (now - start)).coerceAtLeast(0) + DAY_MS - 1).div(DAY_MS).toInt()
}

internal fun licenseFailureMessage(e: Exception): String =
    when ((e as? LicenseProblem)?.status) {
        400,
        404,
        422 -> word(R.string.that_key_isn_t_valid_for_paperquiet)
        403 -> word(R.string.this_key_may_be_in_use_release)
        429 -> word(R.string.polar_is_busy_wait_a_minute_and)
        else -> word(R.string.couldn_t_reach_polar_check_your_connection)
    }

internal fun activationErrorMessage(e: Exception): String =
    if ((e as? LicenseProblem)?.status == -1) word(R.string.couldn_t_save_the_key_securely_check)
    else licenseFailureMessage(e)

internal fun isInvalidStoredReceipt(e: Exception): Boolean =
    (e as? LicenseProblem)?.status in listOf(404, -2)

@Suppress("UseKtx") // A failed commit must not begin a trial.
internal fun SharedPreferences.commitTrialStart(now: Long, isBeta: Boolean): Boolean =
    edit().putLong("start", now).putBoolean("betaTrial", isBeta).commit()

internal fun shouldVerifyStoredReceipt(
    working: Boolean,
    now: Long,
    retryAt: Long,
    age: Long,
): Boolean = !working && now >= retryAt && age !in 0L until DAY_MS

internal fun isValidLicenseInput(key: String): Boolean {
    val clean = key.trim()
    return clean.isNotEmpty() && clean.length <= 256
}

internal fun nextLicenseCheckDelay(age: Long): Long =
    if (age in 0L until DAY_MS) DAY_MS - age + 1 else 15 * 60 * 1000L

internal fun nextTrialDayDelay(start: Long, duration: Long, now: Long, days: Int): Long =
    (start + duration - now - (days - 1) * DAY_MS).coerceIn(1L, DAY_MS)

internal fun purchaseStatusLabel(
    hasAccess: Boolean,
    first: Boolean,
    days: Int,
): String =
    when {
        hasAccess -> word(R.string.active)
        first -> word(R.string.trial_length)
        days == 0 -> word(R.string.trial_ended)
        days == 1 -> word(R.string.one_day_left)
        else -> word(R.string.days_left, days)
    }

internal data class Receipt(val key: String, val activation: String, val installation: String)

internal class KeyVault {
    private val alias = "paperquiet-activation-v1"
    private val key: SecretKey by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey(alias, null) as? SecretKey
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(
                    KeyGenParameterSpec.Builder(
                            alias,
                            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                        )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .build()
                )
                generateKey()
            }
    }

    fun seal(receipt: Receipt): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val plain =
            JSONObject()
                .put("key", receipt.key)
                .put("activation", receipt.activation)
                .put("installation", receipt.installation)
        return Base64.encodeToString(
            cipher.iv + cipher.doFinal(plain.toString().encodeToByteArray()),
            Base64.NO_WRAP,
        )
    }

    fun open(value: String): Receipt {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
        val data = JSONObject(cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString())
        return Receipt(
            data.getString("key"),
            data.getString("activation"),
            data.getString("installation"),
        )
    }
}

internal class LicenseProblem(val status: Int) : IOException()

internal class PaperStore(app: Context) {
    private val info =
        app.assets.open("checkout.json").bufferedReader().use { JSONObject(it.readText()) }
    private val sandbox = BuildConfig.EDITION == "sandbox"
    private val host = if (sandbox) "sandbox-api.polar.sh" else "api.polar.sh"
    private val org = info.getString("organization")
    private val benefit = info.getString("benefit")
    val portal =
        if (sandbox) "https://sandbox.polar.sh/max-ritter/portal"
        else "https://polar.sh/max-ritter/portal"
    val links = info.getJSONObject("links")
    private val http =
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()

    // The customer endpoints need only the customer's key and public identifiers.
    // Never log a request or cache Polar's customer objects.
    private fun send(action: String, body: JSONObject): JSONObject {
        val request =
            Request.Builder()
                .url("https://" + host + "/v1/customer-portal/license-keys/" + action)
                .header("Polar-API-Version", "2026-10")
                .post(
                    body
                        .put("organization_id", org)
                        .toString()
                        .toRequestBody("application/json".toMediaType())
                )
                .build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw LicenseProblem(response.code)
            if (action == "deactivate") JSONObject() else JSONObject(response.body!!.string())
        }
    }

    private fun conditions(id: String) = JSONObject().put("installation", id)

    private fun validate(key: String, receipt: Receipt?) {
        val body = JSONObject().put("key", key).put("benefit_id", benefit)
        if (receipt != null) {
            body
                .put("activation_id", receipt.activation)
                .put("conditions", conditions(receipt.installation))
        }
        val valid = send("validate", body)
        val granted =
            valid.optString("status") == "granted" &&
                valid.optString("organization_id") == org &&
                valid.optString("benefit_id") == benefit
        if (!granted) throw LicenseProblem(404)
    }

    fun check(receipt: Receipt) = validate(receipt.key, receipt)

    fun activate(key: String): Receipt {
        validate(key, null)
        val id = UUID.randomUUID().toString()
        val result =
            send(
                "activate",
                JSONObject()
                    .put("key", key)
                    .put("label", Build.MODEL.take(64))
                    .put("conditions", conditions(id)),
            )
        return Receipt(key, result.getString("id"), id)
    }

    fun release(receipt: Receipt) {
        send(
            "deactivate",
            JSONObject().put("activation_id", receipt.activation).put("key", receipt.key),
        )
    }

    @Suppress("UseKtx") // Release the activation if the encrypted receipt cannot be committed.
    fun activateAndSeal(
        clean: String,
        vault: KeyVault,
        prefs: SharedPreferences,
        savedStart: Long,
    ) {
        val receipt = activate(clean)
        try {
            check(
                prefs
                    .edit()
                    .putString("receipt", vault.seal(receipt))
                    .putLong("verified", System.currentTimeMillis())
                    .putLong("start", savedStart)
                    .commit()
            )
        } catch (_: Exception) {
            runCatching { release(receipt) }
            throw LicenseProblem(-1)
        }
    }

    fun verifyOrRelease(vault: KeyVault, prefs: SharedPreferences, release: Boolean) {
        val receipt =
            try {
                vault.open(prefs.getString("receipt", null)!!)
            } catch (_: Exception) {
                throw LicenseProblem(-2)
            }
        if (release) release(receipt) else check(receipt)
    }
}
