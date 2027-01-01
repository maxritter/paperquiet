package net.maxritter.paperquiet

import android.app.AlertDialog
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.net.toUri
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

@Composable
fun MainActivity.WeatherScreen() {
    tick
    val weather = paper.weather
    val config = weather.config
    val reading = weather.visibleReading()
    val rawReading = weather.reading
    val hasLocation = hasCoarseLocation
    var denied by remember { mutableStateOf(false) }
    var searchingCity by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<WeatherCity>>(emptyList()) }
    var searchWorking by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(false) }
    var pickingWeatherApp by remember { mutableStateOf(false) }

    LaunchedEffect(hasLocation) {
        if (hasLocation) denied = false
    }

    if (pickingWeatherApp) {
        TapAppPicker(
            slot = TapSlot.Weather,
            onBack = { pickingWeatherApp = false },
            onSelect = { pkg ->
                setTapApp(TapSlot.Weather, pkg)
                pickingWeatherApp = false
            },
        )
        return
    }

    LaunchedEffect(query, searchingCity) {
        if (!searchingCity) {
            results = emptyList()
            searchWorking = false
            searchFailed = false
            return@LaunchedEffect
        }
        val clean = query.trim()
        if (clean.length < 3) {
            results = emptyList()
            searchWorking = false
            searchFailed = false
            return@LaunchedEffect
        }
        searchWorking = true
        searchFailed = false
        delay(350)
        val outcome = weather.searchCities(clean)
        searchWorking = false
        outcome
            .onSuccess { list ->
                results = list
                searchFailed = false
            }
            .onFailure {
                results = emptyList()
                searchFailed = true
            }
    }

    fun pickCurrentArea() {
        if (hasCoarseLocation) {
            denied = false
            searchingCity = false
            weather.selectArea()
            return
        }
        val state = accessState(Access.Location)
        AlertDialog.Builder(this)
            .setTitle(word(R.string.weather_use_area))
            .setMessage(word(R.string.weather_area_explain))
            .setNegativeButton(word(R.string.cancel), null)
            .setPositiveButton(word(R.string.label_continue)) { _, _ ->
                if (state == AccessState.Available) {
                    paper.prefs.edit { putBoolean("askedLocation", true) }
                    requestLocationPermission { granted ->
                        denied = !granted
                        if (granted) {
                            searchingCity = false
                            weather.selectArea()
                        }
                    }
                } else {
                    denied = true
                    openAppInfo()
                }
            }
            .show()
    }

    val showAreaDenied = denied || (config.source == WeatherSource.Area && !hasLocation)

    Page(word(R.string.weather), ::back) {
        Spacer(Modifier.height(14.dp))
        PaperCard {
            SwitchLine(
                word(R.string.weather_on_home),
                checked = config.enabled,
                style = RowStyle(icon = Mark.SunCloud, divider = false),
            ) { next ->
                weather.setEnabled(next)
                if (!next) searchingCity = false
            }
        }

        if (config.enabled) {
            WeatherLocationGroup(
                config = config,
                reading = reading,
                showAreaDenied = showAreaDenied,
                searchingCity = searchingCity,
                query = query,
                results = results,
                searchWorking = searchWorking,
                searchFailed = searchFailed,
                onPickArea = ::pickCurrentArea,
                onOpenAppInfo = ::openAppInfo,
                onToggleCitySearch = {
                    searchingCity = !searchingCity
                    if (!searchingCity) query = ""
                },
                onQueryChange = { query = it },
                onSelectCity = { city ->
                    weather.selectCity(city)
                    searchingCity = false
                    query = ""
                    denied = false
                },
            )

            Spacer(Modifier.height(18.dp))
            Type(
                word(R.string.weather_units),
                20,
                face,
                Modifier.padding(horizontal = 2.dp, vertical = 6.dp).semantics { heading() },
            )
            SegmentedControl(
                WeatherUnit.entries.map { Segment(it, it.label) },
                selected = config.unit,
            ) { unit ->
                weather.setUnit(unit)
            }

            Spacer(Modifier.height(12.dp))
            PaperCard {
                Line(
                    word(R.string.weather_app),
                    RowStyle(
                        icon = Mark.External,
                        caption = tapAppLabel(TapSlot.Weather),
                        divider = false,
                    ),
                ) {
                    pickingWeatherApp = true
                }
            }

            if (config.configured && (!weather.usesArea || hasLocation)) {
                WeatherStatusFooter(
                    reading = reading,
                    rawReading = rawReading,
                    refreshing = weather.refreshing,
                    failed = weather.lastRefreshFailed,
                    onRefresh = { weather.refresh() },
                )
            }
        }

        WeatherAttributionFooter(
            onVisit = { url -> system(Intent(Intent.ACTION_VIEW, url.toUri())) }
        )
    }
}

@Composable
private fun WeatherLocationGroup(
    config: WeatherConfig,
    reading: WeatherReading?,
    showAreaDenied: Boolean,
    searchingCity: Boolean,
    query: String,
    results: List<WeatherCity>,
    searchWorking: Boolean,
    searchFailed: Boolean,
    onPickArea: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onToggleCitySearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectCity: (WeatherCity) -> Unit,
) {
    val reduced = rememberReducedMotion()
    val areaSelected = config.source == WeatherSource.Area
    val citySelected = config.source == WeatherSource.City && config.cityName.isNotBlank()
    val areaCaption =
        when {
            showAreaDenied -> word(R.string.weather_area_denied)
            areaSelected && reading != null -> formatTempText(reading.tempC, config.unit)
            else -> word(R.string.weather_area_caption)
        }
    val cityCaption =
        when {
            citySelected && reading != null ->
                "${config.cityName} · ${formatTempText(reading.tempC, config.unit)}"
            citySelected -> config.cityName
            else -> ""
        }

    SettingsGroup(word(R.string.weather_location)) {
        Column(Modifier.fillMaxWidth().selectableGroup()) {
            SelectableLocationRow(
                label = word(R.string.weather_use_area),
                icon = Mark.Pin,
                caption = areaCaption,
                selected = areaSelected && !showAreaDenied,
                divider = true,
                onClick = onPickArea,
            )
            if (showAreaDenied) {
                Line(
                    word(R.string.app_permissions),
                    RowStyle(icon = Mark.Key, external = true, divider = true),
                    onTap = onOpenAppInfo,
                )
            }
            SelectableLocationRow(
                label = word(R.string.weather_pick_city),
                icon = Mark.Search,
                caption = cityCaption,
                selected = citySelected,
                divider = searchingCity,
                onClick = onToggleCitySearch,
            )
        }
        val expandMs = motionMs(160, reduced)
        AnimatedVisibility(
            visible = searchingCity,
            enter = fadeIn(tween(expandMs)) + expandVertically(tween(expandMs)),
            exit = fadeOut(tween(expandMs)) + shrinkVertically(tween(expandMs)),
        ) {
            CitySearchPanel(
                query = query,
                results = results,
                searchWorking = searchWorking,
                searchFailed = searchFailed,
                onQueryChange = onQueryChange,
                onSelectCity = onSelectCity,
            )
        }
    }
}

@Composable
private fun SelectableLocationRow(
    label: String,
    icon: Mark,
    caption: String,
    selected: Boolean,
    divider: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 58.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Sign(icon, 22)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Type(label, 17)
            if (caption.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Type(caption, 14, TypeSpec(color = ink.copy(alpha = 0.74f)))
            }
        }
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Sign(Mark.Check, 18)
        }
    }
    if (divider) CardDivider(52.dp)
}

@Composable
private fun CitySearchPanel(
    query: String,
    results: List<WeatherCity>,
    searchWorking: Boolean,
    searchFailed: Boolean,
    onQueryChange: (String) -> Unit,
    onSelectCity: (WeatherCity) -> Unit,
) {
    val clean = query.trim()
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        SearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = word(R.string.weather_search_placeholder),
        )
        when {
            clean.isNotEmpty() && clean.length < 3 -> Hint(word(R.string.weather_search_hint))
            searchWorking -> Hint(word(R.string.weather_searching))
            searchFailed -> Hint(word(R.string.weather_search_error))
            clean.length >= 3 && results.isEmpty() -> Hint(word(R.string.weather_no_cities))
            else ->
                results.forEachIndexed { idx, city ->
                    CityResultRow(city, divider = idx < results.lastIndex) { onSelectCity(city) }
                }
        }
    }
}

@Composable
private fun CityResultRow(city: WeatherCity, divider: Boolean, onTap: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClick = onTap)
                .padding(vertical = 10.dp)
        ) {
            Type(city.name, 16, TypeSpec(lines = 1))
            if (city.subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Type(city.subtitle, 13, TypeSpec(color = ink.copy(alpha = 0.72f), lines = 1))
            }
        }
        if (divider) CardDivider(0.dp)
    }
}

@Composable
private fun WeatherStatusFooter(
    reading: WeatherReading?,
    rawReading: WeatherReading?,
    refreshing: Boolean,
    failed: Boolean,
    onRefresh: () -> Unit,
) {
    val formatter = DateTimeFormatter.ofPattern("HH:mm")
    val updatedText =
        when {
            refreshing -> word(R.string.weather_updating)
            failed -> word(R.string.weather_update_failed)
            reading != null -> {
                val hhmm =
                    Instant.ofEpochMilli(reading.fetchedAt)
                        .atZone(ZoneId.systemDefault())
                        .format(formatter)
                word(R.string.weather_updated_at, hhmm)
            }
            rawReading != null -> {
                val hhmm =
                    Instant.ofEpochMilli(rawReading.fetchedAt)
                        .atZone(ZoneId.systemDefault())
                        .format(formatter)
                word(R.string.weather_last_updated_at, hhmm)
            }
            else -> word(R.string.weather_not_updated)
        }
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Type(
            updatedText,
            14,
            TypeSpec(color = ink.copy(alpha = 0.74f), lines = 1),
            Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Action(word(R.string.weather_refresh), Mark.Reset, onTap = onRefresh)
    }
}

@Composable
private fun WeatherAttributionFooter(onVisit: (String) -> Unit) {
    Spacer(Modifier.height(10.dp))
    PaperCard {
        Line(
            word(R.string.weather_attribution),
            RowStyle(icon = Mark.Portal, external = true),
        ) {
            onVisit(OPEN_METEO_HOME_URL)
        }
        Line(
            word(R.string.weather_license),
            RowStyle(
                icon = Mark.Info,
                caption = word(R.string.weather_license_sources),
                external = true,
                divider = false,
            ),
        ) {
            onVisit(CC_BY_4_URL)
        }
    }
    Spacer(Modifier.height(6.dp))
    Hint(word(R.string.weather_privacy_note))
}
