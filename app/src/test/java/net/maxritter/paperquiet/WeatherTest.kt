package net.maxritter.paperquiet

import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest : WithAppStrings() {
    @Test
    fun coordinateRoundingUsesLocaleRootEvenUnderGermanDefaultLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("38.7", formatCoord(38.7223))
            assertEquals("-9.1", formatCoord(-9.1393))
            assertEquals("0.0", formatCoord(-0.04))
            assertEquals("52.5", formatCoord(52.52))
            val url = buildForecastUrl(38.7223, -9.1393)
            assertTrue(url.contains("latitude=38.7"))
            assertTrue(url.contains("longitude=-9.1"))
            assertTrue(
                url.contains("current=temperature_2m%2Cweather_code%2Cis_day") ||
                    url.contains("current=temperature_2m,weather_code,is_day")
            )
            assertFalse(url.contains("38,7"))
            assertFalse(url.contains("-9,1"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun wmoCodesMapToExpectedMonochromeMarksAndLabels() {
        assertEquals(
            WeatherCondition(Mark.Sun, R.string.weather_sunny),
            weatherCondition(0, isDay = true),
        )
        assertEquals(
            WeatherCondition(Mark.Quiet, R.string.weather_clear),
            weatherCondition(0, isDay = false),
        )
        assertEquals(
            WeatherCondition(Mark.SunCloud, R.string.weather_partly_cloudy),
            weatherCondition(1, isDay = true),
        )
        assertEquals(
            WeatherCondition(Mark.Quiet, R.string.weather_clear),
            weatherCondition(1, isDay = false),
        )
        assertEquals(
            WeatherCondition(Mark.Cloud, R.string.weather_partly_cloudy),
            weatherCondition(2, isDay = false),
        )
        assertEquals(
            WeatherCondition(Mark.Cloud, R.string.weather_cloudy),
            weatherCondition(3, isDay = true),
        )
        assertEquals(
            WeatherCondition(Mark.Fog, R.string.weather_fog),
            weatherCondition(45, isDay = true),
        )
        assertEquals(
            WeatherCondition(Mark.Fog, R.string.weather_fog),
            weatherCondition(48, isDay = false),
        )
        assertEquals(
            WeatherCondition(Mark.Rain, R.string.weather_drizzle),
            weatherCondition(53, isDay = true),
        )
        assertEquals(
            WeatherCondition(Mark.Rain, R.string.weather_rain),
            weatherCondition(61, isDay = true),
        )
        assertEquals(
            WeatherCondition(Mark.Rain, R.string.weather_rain),
            weatherCondition(80, isDay = false),
        )
        assertEquals(
            WeatherCondition(Mark.Snow, R.string.weather_snow),
            weatherCondition(75, isDay = true),
        )
        assertEquals(
            WeatherCondition(Mark.Storm, R.string.weather_storm),
            weatherCondition(95, isDay = true),
        )
        assertEquals(
            WeatherCondition(Mark.Cloud, R.string.weather_cloudy),
            weatherCondition(999, isDay = true),
        )
    }

    @Test
    fun unitFormattingSupportsRegionalPreferenceHalfUpRoundingAndSystemCountry() {
        assertEquals("18°", formatTempText(18.2, WeatherUnit.Celsius, Locale.US))
        assertEquals("64°", formatTempText(18.0, WeatherUnit.Fahrenheit, Locale.GERMANY))
        assertEquals("64°", formatTempText(18.0, WeatherUnit.Auto, Locale.US))
        assertEquals("18°", formatTempText(18.0, WeatherUnit.Auto, Locale.GERMANY))
        assertEquals("18°", formatTempText(18.0, WeatherUnit.Auto, Locale.UK))
        assertEquals("32°", formatTempText(0.0, WeatherUnit.Fahrenheit, Locale.US))
        assertEquals("0°", formatTempText(-0.2, WeatherUnit.Celsius, Locale.GERMANY))

        // Standard half-up rounding (not banker's rounding)
        assertEquals("18°", formatTempText(17.5, WeatherUnit.Celsius, Locale.GERMANY))
        assertEquals("19°", formatTempText(18.5, WeatherUnit.Celsius, Locale.GERMANY))

        // Android regional temperature preference extension (-u-mu-celsius / -u-mu-fahrenhe)
        val usCelsius = Locale.forLanguageTag("en-US-u-mu-celsius")
        val deFahrenheit = Locale.forLanguageTag("de-DE-u-mu-fahrenhe")
        assertFalse(usesFahrenheit(WeatherUnit.Auto, usCelsius))
        assertTrue(usesFahrenheit(WeatherUnit.Auto, deFahrenheit))
        assertEquals("18°", formatTempText(18.0, WeatherUnit.Auto, usCelsius))
        assertEquals("64°", formatTempText(18.0, WeatherUnit.Auto, deFahrenheit))
    }

    @Test
    fun cacheFreshnessRetryBackoffFutureClockAndThreeHourStaleExpiryWorkCleanly() {
        val fetched = 1_800_000_000_000L
        val nextDue = fetched + WEATHER_REFRESH_MS + 3 * 60_000L
        val reading = WeatherReading(18.0, 0, isDay = true, fetchedAt = fetched)

        // Fresh reading is visible and does not refresh before nextRefreshAt
        assertTrue(isWeatherDisplayable(reading, fetched))
        assertFalse(shouldRefreshWeather(fetched, nextDue, fetched, fetched + 30 * 60_000L))
        assertTrue(shouldRefreshWeather(fetched, nextDue, fetched, nextDue))

        // Failed attempt backs off for 15 minutes while stale reading stays visible
        val failedAt = nextDue
        assertFalse(shouldRefreshWeather(fetched, nextDue, failedAt, failedAt + 14 * 60_000L))
        assertTrue(shouldRefreshWeather(fetched, nextDue, failedAt, failedAt + WEATHER_RETRY_MS))

        // Stale reading remains displayable up to exactly 3 hours, then hides silently
        assertTrue(isWeatherDisplayable(reading, fetched + WEATHER_STALE_MS))
        assertFalse(isWeatherDisplayable(reading, fetched + WEATHER_STALE_MS + 1L))
        assertFalse(isWeatherDisplayable(null, fetched))

        // Moving the phone clock backwards treats future fetchedAt as due immediately
        assertTrue(shouldRefreshWeather(fetched, nextDue, fetched, fetched - 5 * 60_000L))
        assertFalse(isWeatherDisplayable(reading, fetched - 5 * 60_000L))

        // First fetch ever runs immediately unless recently failed
        assertTrue(shouldRefreshWeather(0L, 0L, 0L, fetched))
        assertFalse(shouldRefreshWeather(0L, 0L, fetched, fetched + 5 * 60_000L))
        assertTrue(shouldRefreshWeather(0L, 0L, fetched, fetched + WEATHER_RETRY_MS))
    }

    @Test
    fun refreshCoordinatorCancelsOldLocationAndNeverSendsCoordsAfterOptOut() = runBlocking {
        val cityA = WeatherTarget(true, WeatherSource.City, 38.7, -9.1)
        val cityB = WeatherTarget(true, WeatherSource.City, 52.5, 13.4)
        val area = WeatherTarget(true, WeatherSource.Area, null, null)
        val off = WeatherTarget(false, WeatherSource.Area, null, null)

        var activeTarget = cityA
        val gateA = CompletableDeferred<WeatherReading?>()
        val fetchedCoords = mutableListOf<Pair<Double, Double>>()
        val saved = mutableListOf<WeatherReading>()
        var failures = 0

        val coordinator =
            WeatherRefreshCoordinator(
                currentTarget = { activeTarget },
                resolveCoords = { t ->
                    when (t.source) {
                        WeatherSource.City -> t.lat!! to t.lon!!
                        WeatherSource.Area -> {
                            // Simulate slow area lookup while user switches off
                            activeTarget = off
                            48.1 to 11.6
                        }
                        WeatherSource.None -> null
                    }
                },
                fetch = { lat, lon, now ->
                    fetchedCoords.add(lat to lon)
                    if (lat == 38.7) gateA.await()
                    else WeatherReading(12.0, 3, isDay = true, fetchedAt = now)
                },
                clock = { 2_000_000L },
                onSuccess = { saved.add(it) },
                onFailure = { failures++ },
                onBusyChanged = {},
            )

        // 1. Start City A, switch to City B mid-flight -> City B wins, City A never overwrites
        coordinator.start(this, cityA)
        activeTarget = cityB
        coordinator.start(this, cityB)
        gateA.complete(WeatherReading(99.0, 0, isDay = true, fetchedAt = 1_999_000L))
        kotlinx.coroutines.yield()
        assertEquals(1, saved.size)
        assertEquals(12.0, saved.single().tempC, 0.001)
        assertEquals(0, failures)

        // 2. Opting out during slow area lookup must NEVER call fetch() with area coordinates
        fetchedCoords.clear()
        activeTarget = area
        coordinator.start(this, area)
        kotlinx.coroutines.yield()
        assertTrue(fetchedCoords.isEmpty())
        assertEquals(0, failures)
    }

    @Test
    fun openMeteoForecastAndGeocodingJsonParseCleanlyIncludingUnicode() {
        val forecastJson =
            """{"latitude":38.7,"longitude":-9.1,"current":{"time":"2026-05-11T14:00","temperature_2m":18.4,"weather_code":0,"is_day":1}}"""
        val reading = parseForecastJson(forecastJson, 123456L)
        assertNotNull(reading)
        assertEquals(18.4, reading!!.tempC, 0.001)
        assertEquals(0, reading.code)
        assertTrue(reading.isDay)
        assertEquals(123456L, reading.fetchedAt)

        val nightJson =
            """{"current":{"temperature_2m":-2.5,"weather_code":71,"is_day":0}}"""
        val night = parseForecastJson(nightJson, 555L)
        assertNotNull(night)
        assertEquals(-2.5, night!!.tempC, 0.001)
        assertEquals(71, night.code)
        assertFalse(night.isDay)

        assertNull(parseForecastJson("{}", 1L))
        assertNull(parseForecastJson("not json", 1L))

        val geoJson =
            """{"results":[
                {"name":"M\u00fcnchen","admin1":"Bayern","country":"Deutschland","latitude":48.137,"longitude":11.575},
                {"name":"Lisbon","admin1":"Lisbon","country":"Portugal","latitude":38.716,"longitude":-9.133},
                {"name":"Lisbon","admin1":"Lisbon","country":"Portugal","latitude":38.716,"longitude":-9.133}
            ]}"""
        val cities = parseGeocodingJson(geoJson)
        assertEquals(2, cities.size)
        assertEquals("München", cities[0].name)
        assertEquals("Bayern, Deutschland", cities[0].subtitle)
        assertEquals("Lisbon", cities[1].name)
        assertEquals("Portugal", cities[1].subtitle)
        assertTrue(parseGeocodingJson("""{"generationtime_ms":0.2}""").isEmpty())
    }

    @Test
    fun customTapAppResolutionPrefersInstalledPackageAndFallsBackGracefully() {
        val clock = Entry("com.deskclock/.Main", "Clock", "com.deskclock")
        val breezy = Entry("org.breezyweather/.Main", "Breezy Weather", "org.breezyweather")
        val apps = listOf(clock, breezy)

        assertNull(resolveTapApp(null, apps))
        assertNull(resolveTapApp("", apps))
        assertEquals(breezy, resolveTapApp("org.breezyweather", apps))
        assertEquals(clock, resolveTapApp("com.deskclock", apps))
        // Uninstalled package gracefully falls back to null (automatic default)
        assertNull(resolveTapApp("com.removed.weather", apps))
    }
}
