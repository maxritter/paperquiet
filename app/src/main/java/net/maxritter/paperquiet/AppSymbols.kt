package net.maxritter.paperquiet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

private val TOKEN_SPLIT = Regex("[^\\p{L}\\p{N}]+")

// Short or ambiguous terms require whole package-segment or word matching so
// "AllTrails" does not match "rail" and "Compass" does not match "pass".
private val EXACT_TOKENS =
    setOf(
        "rail",
        "pass",
        "pay",
        "mail",
        "post",
        "auto",
        "car",
        "bag",
        "tag",
        "bank",
        "card",
        "note",
        "read",
        "book",
        "meet",
        "chat",
        "lens",
        "light",
        "line",
        "gm",
        "vw",
        "ups",
    )

// Match package segments as well as common names so labels can be localized.
// Unknown apps get a small typeset initial instead of the manufacturer's badge.
private val matches =
    listOf(
            Mark.Call to "whatsapp|signal|messenger|threema|viber|line|kakaotalk",
            Mark.Message to "messaging|messages|telegram|discord|slack|beeper",
            Mark.Phone to "dialer|telefon",
            Mark.Calendar to "calendar|kalender|morgen",
            Mark.Map to "maps|komoot|waze|citymapper|osmand|organicmaps",
            Mark.Camera to "camera|kamera|lens",
            Mark.Clock to "deskclock|wecker",
            Mark.Person to "contacts|kontakte|linkedin",
            Mark.Home to "homeassistant|home assistant|oneconnect|smartthings|smartlife",
            Mark.Plant to "fyta|smartgarden|garden|bionyx",
            Mark.Train to "bahn|navigator|trainline|mvv|rail",
            Mark.Bike to "bike|cycling",
            Mark.Portal to "chrome|firefox|browser|duckduckgo|brave|vivaldi|edge",
            Mark.Mail to "gmail|mail|outlook|gm",
            Mark.SunCloud to "weather|wetter|regen",
            Mark.Photo to "photos|fotos|gallery|galerie|snapseed|lightroom|instagram",
            Mark.Heart to "wiscale|health|fitbit|fitness|polar|strava|garmin|wellbeing",
            Mark.Cart to "shopping|amazon|bring!|mydealz|ebay|check24",
            Mark.Meal to "tgtg|cookidoo|kptncook|lieferando|kitchen|restaurant|lafourchette",
            Mark.Hotel to "airbnb|booking|hotel|travel",
            Mark.Card to "wallet|paypal|p2pmobile|klarna|pay",
            Mark.Bank to "bank|kontist|finance|savings|comdirect|sparkasse|revolut|pension",
            Mark.Key to "bitwarden|pass|auth|phototan|nuki|keychain",
            Mark.Tag to "ausweis|identity|passport",
            Mark.Parcel to "paket|parcel|post|dhl|ups",
            Mark.Read to "substack|feedflow|news|feedly|rss|zeitung",
            Mark.Book to "book|kindle|reader|read|inkos|audible",
            Mark.Music to "music|spotify|sonos|tidal|nowplaying",
            Mark.Mic to "granola|recorder|scribe|transcriber|dictaphone",
            Mark.Video to "youtube|video|netflix|mediaclient|vimeo|twitch|tiktok",
            Mark.Meet to "teams|meet|tachyon|zoom|skype",
            Mark.Folder to "files|filemanager|dateien|drive|dropbox",
            Mark.Light to "hue|lights|lighting",
            Mark.Thermo to "tado|thermo|climate|heating",
            Mark.Energy to "solar|power|energy|strom",
            Mark.CameraEye to "reolink|doorbird|webcam",
            Mark.Car to "auto|vw|weconnect|parken|volkswagen|tesla|telematik",
            Mark.Tasks to "tasks|todo|reminder|notion|calendar tasks",
            Mark.Calc to "calculator|rechner|sheets|excel",
            Mark.Translate to "translate|übersetzer|deepl|duolingo",
            Mark.Note to "keep|docs|word|notes|obsidian|notizen|journal|note",
            Mark.Spark to "chatgpt|gemini|claude|bard|assistant|copilot|perplexity",
            Mark.Terminal to "terminal|github|termux|console|gitlab",
            Mark.Shield to "safety|nextdns|security|vpn|blocker|schutz",
            Mark.Wifi to "fritz|wifi|network|speedtest|router",
            Mark.Printer to "brprint|print",
            Mark.Bag to "vending|store|bag",
            Mark.Settings to "settings|einstellungen",
            Mark.Search to "googlequicksearchbox",
        )
        .map { (mark, terms) -> mark to terms.split('|') }

private fun matchesTerm(key: String, tokens: Set<String>, term: String): Boolean =
    if (term in EXACT_TOKENS) term in tokens else key.contains(term)

fun automaticIcon(pkg: String, label: String): Mark? {
    val key = "${pkg.lowercase()} ${label.lowercase()}"
    val tokens = key.split(TOKEN_SPLIT).filter { it.isNotEmpty() }.toSet()
    return matches.firstOrNull { (_, terms) -> terms.any { matchesTerm(key, tokens, it) } }?.first
}

@Composable
fun AppIcon(app: Entry, size: Int) {
    val mark = remember(app.id) { automaticIcon(app.pkg, app.label) }
    if (mark != null) Sign(mark, size)
    else {
        Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
            // The monogram is decorative and must fit the same fixed box as each drawn icon.
            val fontSize = with(LocalDensity.current) { (size - 4).dp.toSp() }
            Text(
                app.label.firstOrNull()?.uppercaseChar()?.toString().orEmpty(),
                Modifier.clearAndSetSemantics {},
                color = ink,
                fontFamily = Roman,
                fontSize = fontSize,
                lineHeight = fontSize,
                maxLines = 1,
            )
        }
    }
}
