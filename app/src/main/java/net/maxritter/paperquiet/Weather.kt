package net.maxritter.paperquiet

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.location.LocationManagerCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

internal const val WEATHER_PREFS = "weather"
internal const val WEATHER_REFRESH_MS = 60L * 60_000L
internal const val WEATHER_JITTER_MAX_MS = 10L * 60_000L
internal const val WEATHER_RETRY_MS = 15L * 60_000L
internal const val WEATHER_STALE_MS = 3L * 60L * 60_000L
internal const val OPEN_METEO_FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
internal const val OPEN_METEO_GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search"
internal const val OPEN_METEO_HOME_URL = "https://open-meteo.com/"
internal const val CC_BY_4_URL = "https://creativecommons.org/licenses/by/4.0/"

private val FAHRENHEIT_COUNTRIES = setOf("US", "BS", "BZ", "KY", "LR", "FM", "MH", "PW")

enum class WeatherSource {
    None,
    Area,
    City,
}

enum class WeatherUnit(private val labelId: Int) {
    Auto(R.string.weather_unit_auto),
    Celsius(R.string.weather_unit_c),
    Fahrenheit(R.string.weather_unit_f);

    val label
        get() = word(labelId)
}

data class WeatherCondition(val mark: Mark, val labelId: Int) {
    val label
        get() = word(labelId)
}

data class WeatherReading(
    val tempC: Double,
    val code: Int,
    val isDay: Boolean,
    val fetchedAt: Long,
)

data class WeatherCity(
    val name: String,
    val admin: String,
    val country: String,
    val lat: Double,
    val lon: Double,
) {
    val subtitle: String
        get() = listOf(admin, country).filter { it.isNotBlank() && it != name }.joinToString(", ")
}

internal data class WeatherTarget(
    val enabled: Boolean,
    val source: WeatherSource,
    val lat: Double?,
    val lon: Double?,
)

data class WeatherConfig(
    val enabled: Boolean = false,
    val source: WeatherSource = WeatherSource.None,
    val unit: WeatherUnit = WeatherUnit.Auto,
    val cityName: String = "",
    val cityDetail: String = "",
    val lat: Double? = null,
    val lon: Double? = null,
) {
    val configured: Boolean
        get() =
            enabled &&
                (source == WeatherSource.Area ||
                    (source == WeatherSource.City && lat != null && lon != null))

    internal fun target(): WeatherTarget = WeatherTarget(enabled, source, lat, lon)
}

internal fun roundCoord(value: Double): Double {
    val rounded = round(value * 10.0) / 10.0
    return if (rounded == 0.0) 0.0 else rounded
}

internal fun formatCoord(value: Double): String =
    String.format(Locale.ROOT, "%.1f", roundCoord(value))

internal fun buildForecastUrl(lat: Double, lon: Double): String =
    OPEN_METEO_FORECAST_URL.toHttpUrl()
        .newBuilder()
        .addQueryParameter("latitude", formatCoord(lat))
        .addQueryParameter("longitude", formatCoord(lon))
        .addQueryParameter("current", "temperature_2m,weather_code,is_day")
        .build()
        .toString()

internal fun buildGeocodingUrl(query: String, language: String): HttpUrl =
    OPEN_METEO_GEOCODING_URL.toHttpUrl()
        .newBuilder()
        .addQueryParameter("name", query.trim())
        .addQueryParameter("count", "6")
        .addQueryParameter("language", language.ifBlank { "en" })
        .addQueryParameter("format", "json")
        .build()

internal fun weatherCondition(code: Int, isDay: Boolean): WeatherCondition =
    when (code) {
        0 ->
            if (isDay) WeatherCondition(Mark.Sun, R.string.weather_sunny)
            else WeatherCondition(Mark.Quiet, R.string.weather_clear)
        1 ->
            if (isDay) WeatherCondition(Mark.SunCloud, R.string.weather_partly_cloudy)
            else WeatherCondition(Mark.Quiet, R.string.weather_clear)
        2 ->
            WeatherCondition(
                if (isDay) Mark.SunCloud else Mark.Cloud,
                R.string.weather_partly_cloudy,
            )
        3 -> WeatherCondition(Mark.Cloud, R.string.weather_cloudy)
        45,
        48 -> WeatherCondition(Mark.Fog, R.string.weather_fog)
        51,
        53,
        55,
        56,
        57 -> WeatherCondition(Mark.Rain, R.string.weather_drizzle)
        61,
        63,
        65,
        66,
        67,
        80,
        81,
        82 -> WeatherCondition(Mark.Rain, R.string.weather_rain)
        71,
        73,
        75,
        77,
        85,
        86 -> WeatherCondition(Mark.Snow, R.string.weather_snow)
        95,
        96,
        99 -> WeatherCondition(Mark.Storm, R.string.weather_storm)
        else -> WeatherCondition(Mark.Cloud, R.string.weather_cloudy)
    }

internal fun usesFahrenheit(
    unit: WeatherUnit,
    systemLocale: Locale = Locale.getDefault(),
): Boolean =
    when (unit) {
        WeatherUnit.Fahrenheit -> true
        WeatherUnit.Celsius -> false
        WeatherUnit.Auto -> {
            when (systemLocale.getUnicodeLocaleType("mu")) {
                "fahrenhe" -> true
                "celsius" -> false
                else -> systemLocale.country.uppercase(Locale.ROOT) in FAHRENHEIT_COUNTRIES
            }
        }
    }

internal fun displayTempValue(
    tempC: Double,
    unit: WeatherUnit,
    systemLocale: Locale = Locale.getDefault(),
): Int {
    val value = if (usesFahrenheit(unit, systemLocale)) tempC * 9.0 / 5.0 + 32.0 else tempC
    val rounded = value.roundToInt()
    return if (rounded == 0) 0 else rounded
}

internal fun formatTempText(
    tempC: Double,
    unit: WeatherUnit,
    systemLocale: Locale = Locale.getDefault(),
): String = "${displayTempValue(tempC, unit, systemLocale)}°"

internal fun isWeatherDisplayable(reading: WeatherReading?, nowMs: Long): Boolean {
    if (reading == null || reading.fetchedAt <= 0L) return false
    val age = nowMs - reading.fetchedAt
    return age in -60_000L..WEATHER_STALE_MS
}

internal fun shouldRefreshWeather(
    fetchedAt: Long,
    nextRefreshAt: Long,
    lastAttemptAt: Long,
    nowMs: Long,
): Boolean {
    if (fetchedAt > nowMs + 60_000L) return true
    val inRetryCooldown =
        lastAttemptAt > fetchedAt && lastAttemptAt <= nowMs && nowMs - lastAttemptAt < WEATHER_RETRY_MS
    if (inRetryCooldown) return false
    if (fetchedAt <= 0L) return true
    val due = if (nextRefreshAt > fetchedAt) nextRefreshAt else fetchedAt + WEATHER_REFRESH_MS
    return nowMs >= due
}

internal fun nextWeatherRefreshDelay(
    fetchedAt: Long,
    nextRefreshAt: Long,
    lastAttemptAt: Long,
    nowMs: Long,
): Long {
    if (fetchedAt > nowMs + 60_000L) return 60_000L
    if (lastAttemptAt > fetchedAt && lastAttemptAt <= nowMs) {
        val retryIn = (lastAttemptAt + WEATHER_RETRY_MS - nowMs).coerceAtLeast(1_000L)
        if (nowMs - lastAttemptAt < WEATHER_RETRY_MS) return retryIn
    }
    if (fetchedAt <= 0L) return WEATHER_RETRY_MS
    val due = if (nextRefreshAt > fetchedAt) nextRefreshAt else fetchedAt + WEATHER_REFRESH_MS
    return (due - nowMs).coerceIn(60_000L, WEATHER_REFRESH_MS + WEATHER_JITTER_MAX_MS)
}

internal fun parseForecastJson(body: String, fetchedAt: Long): WeatherReading? {
    val root = JsonReader(body).readObject() ?: return null
    val current = root["current"] as? Map<*, *> ?: return null
    val tempC = (current["temperature_2m"] as? Number)?.toDouble() ?: return null
    val code = (current["weather_code"] as? Number)?.toInt() ?: return null
    val isDayNum = (current["is_day"] as? Number)?.toInt() ?: 1
    return WeatherReading(tempC, code, isDayNum != 0, fetchedAt)
}

internal fun parseGeocodingJson(body: String): List<WeatherCity> {
    val root = JsonReader(body).readObject() ?: return emptyList()
    val results = root["results"] as? List<*> ?: return emptyList()
    val seen = HashSet<String>()
    return results.mapNotNull { item ->
        val obj = item as? Map<*, *> ?: return@mapNotNull null
        val name = (obj["name"] as? String)?.trim().orEmpty()
        val lat = (obj["latitude"] as? Number)?.toDouble() ?: return@mapNotNull null
        val lon = (obj["longitude"] as? Number)?.toDouble() ?: return@mapNotNull null
        if (name.isEmpty()) return@mapNotNull null
        val admin = (obj["admin1"] as? String)?.trim().orEmpty()
        val country = (obj["country"] as? String)?.trim().orEmpty()
        val key = "$name|$admin|$country"
        if (!seen.add(key)) return@mapNotNull null
        WeatherCity(name, admin, country, lat, lon)
    }
}

// Guards async weather refreshes against races when the user changes location or turns weather off
// mid-request, so coordinates are never sent after opting out and old responses never overwrite new cities.
internal class WeatherRefreshCoordinator(
    private val currentTarget: () -> WeatherTarget,
    private val resolveCoords: suspend (WeatherTarget) -> Pair<Double, Double>?,
    private val fetch: suspend (Double, Double, Long) -> WeatherReading?,
    private val clock: () -> Long,
    private val onSuccess: (WeatherReading) -> Unit,
    private val onFailure: (Long) -> Unit,
    private val onBusyChanged: (Boolean) -> Unit,
) {
    private var activeJob: Job? = null
    private var activeTarget: WeatherTarget? = null
    private var generation = 0L

    fun cancelActive() {
        generation++
        activeJob?.cancel()
        activeJob = null
        activeTarget = null
        onBusyChanged(false)
    }

    fun start(scope: CoroutineScope, target: WeatherTarget) {
        if (!target.enabled || target.source == WeatherSource.None) return
        if (activeJob?.isActive == true && activeTarget == target) return
        cancelActive()
        val myGen = generation
        activeTarget = target
        onBusyChanged(true)
        activeJob =
            scope.launch {
                try {
                    val coords = resolveCoords(target)
                    if (myGen != generation || currentTarget() != target) return@launch
                    val now = clock()
                    if (coords == null) {
                        onFailure(now)
                        return@launch
                    }
                    val fetched = fetch(coords.first, coords.second, now)
                    if (myGen != generation || currentTarget() != target) return@launch
                    if (fetched != null) onSuccess(fetched) else onFailure(now)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (myGen == generation && currentTarget() == target) {
                        onFailure(clock())
                    }
                } finally {
                    if (myGen == generation) {
                        activeJob = null
                        activeTarget = null
                        onBusyChanged(false)
                    }
                }
            }
    }
}

val Context.hasCoarseLocation: Boolean
    get() =
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

internal class WeatherStore(private val app: PaperApp) {
    private val prefs: SharedPreferences = app.getSharedPreferences(WEATHER_PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val http =
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()

    var config by mutableStateOf(loadConfig())
        private set

    var reading by mutableStateOf(loadReading())
        private set

    var refreshing by mutableStateOf(false)
        private set

    var lastRefreshFailed by mutableStateOf(false)
        private set

    private val coordinator =
        WeatherRefreshCoordinator(
            currentTarget = { config.target() },
            resolveCoords = { target -> resolveCoordinates(target) },
            fetch = { lat, lon, now -> withContext(Dispatchers.IO) { fetchForecast(lat, lon, now) } },
            clock = { System.currentTimeMillis() },
            onSuccess = { fetched ->
                lastRefreshFailed = false
                saveReading(fetched)
            },
            onFailure = { now ->
                lastRefreshFailed = true
                recordAttempt(now)
            },
            onBusyChanged = { busy -> refreshing = busy },
        )

    val usesArea: Boolean
        get() = config.enabled && config.source == WeatherSource.Area

    private fun loadConfig(): WeatherConfig {
        val enabled = prefs.getBoolean("enabled", false)
        val source =
            WeatherSource.entries.find { it.name == prefs.getString("source", null) }
                ?: WeatherSource.None
        val unit =
            WeatherUnit.entries.find { it.name == prefs.getString("unit", null) }
                ?: WeatherUnit.Auto
        val cityName = prefs.getString("cityName", "").orEmpty()
        val cityDetail = prefs.getString("cityDetail", "").orEmpty()
        val lat = prefs.getString("lat", null)?.toDoubleOrNull()
        val lon = prefs.getString("lon", null)?.toDoubleOrNull()
        return WeatherConfig(enabled, source, unit, cityName, cityDetail, lat, lon)
    }

    private fun loadReading(): WeatherReading? {
        val fetchedAt = prefs.getLong("fetchedAt", 0L)
        if (fetchedAt <= 0L) return null
        val tempC = prefs.getFloat("tempC", Float.NaN)
        if (tempC.isNaN()) return null
        val code = prefs.getInt("weatherCode", 0)
        val isDay = prefs.getBoolean("isDay", true)
        return WeatherReading(tempC.toDouble(), code, isDay, fetchedAt)
    }

    private fun saveConfig(next: WeatherConfig) {
        config = next
        prefs.edit {
            putBoolean("enabled", next.enabled)
            putString("source", next.source.name)
            putString("unit", next.unit.name)
            putString("cityName", next.cityName)
            putString("cityDetail", next.cityDetail)
            if (next.lat != null && next.lon != null) {
                putString("lat", formatCoord(next.lat))
                putString("lon", formatCoord(next.lon))
            } else {
                remove("lat")
                remove("lon")
            }
        }
    }

    private fun clearReading() {
        reading = null
        prefs.edit {
            remove("tempC")
            remove("weatherCode")
            remove("isDay")
            remove("fetchedAt")
            remove("nextRefreshAt")
            remove("lastAttemptAt")
        }
    }

    fun visibleReading(nowMs: Long = System.currentTimeMillis()): WeatherReading? {
        if (!config.configured) return null
        if (config.source == WeatherSource.Area && !app.hasCoarseLocation) return null
        return reading?.takeIf { isWeatherDisplayable(it, nowMs) }
    }

    fun settingsCaption(nowMs: Long = System.currentTimeMillis()): String {
        if (!config.enabled) return word(R.string.off)
        val place =
            when (config.source) {
                WeatherSource.None -> return word(R.string.weather_choose_location)
                WeatherSource.City ->
                    config.cityName.ifBlank { word(R.string.weather_pick_city) }
                WeatherSource.Area -> word(R.string.weather_area_short)
            }
        val current = visibleReading(nowMs) ?: return place
        return "$place · ${formatTempText(current.tempC, config.unit)}"
    }

    fun setEnabled(enabled: Boolean) {
        if (config.enabled == enabled) return
        coordinator.cancelActive()
        lastRefreshFailed = false
        saveConfig(config.copy(enabled = enabled))
        if (enabled && config.configured) refreshIfDue()
    }

    fun setUnit(unit: WeatherUnit) {
        if (config.unit == unit) return
        saveConfig(config.copy(unit = unit))
    }

    fun selectCity(city: WeatherCity) {
        val lat = roundCoord(city.lat)
        val lon = roundCoord(city.lon)
        val changed =
            config.source != WeatherSource.City ||
                config.cityName != city.name ||
                config.lat != lat ||
                config.lon != lon
        coordinator.cancelActive()
        lastRefreshFailed = false
        saveConfig(
            config.copy(
                enabled = true,
                source = WeatherSource.City,
                cityName = city.name,
                cityDetail = city.subtitle,
                lat = lat,
                lon = lon,
            )
        )
        if (changed) clearReading()
        refresh()
    }

    fun selectArea() {
        val changed = config.source != WeatherSource.Area
        coordinator.cancelActive()
        lastRefreshFailed = false
        saveConfig(
            config.copy(
                enabled = true,
                source = WeatherSource.Area,
                cityName = "",
                cityDetail = "",
                lat = null,
                lon = null,
            )
        )
        if (changed) clearReading()
        if (app.hasCoarseLocation) refresh()
    }

    fun nextRefreshDelayMs(nowMs: Long = System.currentTimeMillis()): Long =
        nextWeatherRefreshDelay(
            fetchedAt = prefs.getLong("fetchedAt", 0L),
            nextRefreshAt = prefs.getLong("nextRefreshAt", 0L),
            lastAttemptAt = prefs.getLong("lastAttemptAt", 0L),
            nowMs = nowMs,
        )

    fun refreshIfDue() {
        if (!config.configured || refreshing) return
        if (config.source == WeatherSource.Area && !app.hasCoarseLocation) return
        val now = System.currentTimeMillis()
        val due =
            shouldRefreshWeather(
                fetchedAt = prefs.getLong("fetchedAt", 0L),
                nextRefreshAt = prefs.getLong("nextRefreshAt", 0L),
                lastAttemptAt = prefs.getLong("lastAttemptAt", 0L),
                nowMs = now,
            )
        if (due) refresh()
    }

    fun refresh() {
        if (!config.configured) return
        if (config.source == WeatherSource.Area && !app.hasCoarseLocation) return
        lastRefreshFailed = false
        coordinator.start(scope, config.target())
    }

    suspend fun searchCities(query: String): Result<List<WeatherCity>> {
        val clean = query.trim()
        if (clean.length < 3) return Result.success(emptyList())
        return withContext(Dispatchers.IO) {
            runCatching {
                val url = buildGeocodingUrl(clean, Words.locale.language)
                val request = Request.Builder().url(url).get().build()
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val body = response.body?.string().orEmpty()
                    parseGeocodingJson(body)
                }
            }
        }
    }

    private suspend fun resolveCoordinates(target: WeatherTarget): Pair<Double, Double>? =
        when (target.source) {
            WeatherSource.None -> null
            WeatherSource.City -> {
                val lat = target.lat
                val lon = target.lon
                if (lat != null && lon != null) lat to lon else null
            }
            WeatherSource.Area -> app.coarseCoordinates()
        }

    private fun fetchForecast(lat: Double, lon: Double, nowMs: Long): WeatherReading? {
        val request = Request.Builder().url(buildForecastUrl(lat, lon)).get().build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            parseForecastJson(body, nowMs)
        }
    }

    private fun saveReading(next: WeatherReading) {
        reading = next
        val jitter = Random.nextLong(0L, WEATHER_JITTER_MAX_MS + 1L)
        prefs.edit {
            putFloat("tempC", next.tempC.toFloat())
            putInt("weatherCode", next.code)
            putBoolean("isDay", next.isDay)
            putLong("fetchedAt", next.fetchedAt)
            putLong("nextRefreshAt", next.fetchedAt + WEATHER_REFRESH_MS + jitter)
            putLong("lastAttemptAt", next.fetchedAt)
        }
    }

    private fun recordAttempt(nowMs: Long) {
        prefs.edit { putLong("lastAttemptAt", nowMs) }
    }
}

private fun LocationManager.enabledCoarseProviders(): List<String> = buildList {
    if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            isProviderEnabled(LocationManager.FUSED_PROVIDER)
    ) {
        add(LocationManager.FUSED_PROVIDER)
    }
    if (isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
    if (isProviderEnabled(LocationManager.PASSIVE_PROVIDER)) add(LocationManager.PASSIVE_PROVIDER)
}

@SuppressLint("MissingPermission")
private suspend fun Context.coarseCoordinates(): Pair<Double, Double>? {
    if (!hasCoarseLocation) return null
    val lm = getSystemService(LocationManager::class.java) ?: return null
    val providers = lm.enabledCoarseProviders()
    val now = System.currentTimeMillis()
    val fresh =
        providers
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { now - it.time <= 30L * 60_000L }
            .maxByOrNull { it.time }
    if (fresh != null) return fresh.latitude to fresh.longitude
    val active = providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER } ?: return null
    return withTimeoutOrNull(8_000L) {
        suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            runCatching {
                LocationManagerCompat.getCurrentLocation(lm, active, signal, mainExecutor) { loc ->
                    if (cont.isActive) cont.resume(loc?.let { it.latitude to it.longitude })
                }
            }.onFailure { if (cont.isActive) cont.resume(null) }
        }
    }
}

// Small pure-Kotlin RFC-8259 JSON parser so Open-Meteo parsing runs identically in JVM unit tests
// without Android org.json stubs or extra dependencies.
private class JsonReader(private val input: String) {
    private var pos = 0

    fun readObject(): Map<String, Any?>? {
        skipWs()
        return parseObject()
    }

    private fun skipWs() {
        while (pos < input.length && input[pos] in " \t\r\n") pos++
    }

    private fun parseValue(): Any? {
        skipWs()
        if (pos >= input.length) return null
        return when (input[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> if (input.startsWith("true", pos)) { pos += 4; true } else null
            'f' -> if (input.startsWith("false", pos)) { pos += 5; false } else null
            'n' -> if (input.startsWith("null", pos)) { pos += 4; null } else null
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?>? {
        if (pos >= input.length || input[pos] != '{') return null
        pos++
        val map = LinkedHashMap<String, Any?>()
        skipWs()
        if (pos < input.length && input[pos] == '}') {
            pos++
            return map
        }
        while (pos < input.length) {
            skipWs()
            val key = parseString() ?: return null
            skipWs()
            if (pos >= input.length || input[pos] != ':') return null
            pos++
            map[key] = parseValue()
            skipWs()
            if (pos >= input.length) return null
            when (input[pos]) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return map
                }
                else -> return null
            }
        }
        return null
    }

    private fun parseArray(): List<Any?>? {
        if (pos >= input.length || input[pos] != '[') return null
        pos++
        val list = ArrayList<Any?>()
        skipWs()
        if (pos < input.length && input[pos] == ']') {
            pos++
            return list
        }
        while (pos < input.length) {
            list.add(parseValue())
            skipWs()
            if (pos >= input.length) return null
            when (input[pos]) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return list
                }
                else -> return null
            }
        }
        return null
    }

    private fun parseString(): String? {
        if (pos >= input.length || input[pos] != '"') return null
        pos++
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= input.length) return null
                    when (val esc = input[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > input.length) return null
                            val hex = input.substring(pos, pos + 4).toIntOrNull(16) ?: return null
                            sb.append(hex.toChar())
                            pos += 4
                        }
                        else -> return null
                    }
                }
                else -> sb.append(ch)
            }
        }
        return null
    }

    private fun parseNumber(): Double? {
        val start = pos
        if (pos < input.length && input[pos] == '-') pos++
        while (pos < input.length && input[pos] in "0123456789.eE+-") pos++
        if (pos == start) return null
        return input.substring(start, pos).toDoubleOrNull()
    }
}
