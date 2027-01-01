package net.maxritter.paperquiet

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

internal val german
    get() = Words.locale.language == "de"

@Composable
internal fun MainActivity.About(close: () -> Unit = ::back) {
    val site = if (german) "https://paperquiet.app/de/" else "https://paperquiet.app/"
    val listing = "https://play.google.com/store/apps/details?id=$packageName"
    fun visit(address: String) = system(Intent(Intent.ACTION_VIEW, address.toUri()))
    Page(word(R.string.about_paperquiet), close) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Horizon(9, 15, Modifier.size(171.dp, 99.dp))
            Type("Paperquiet", 39, face, Modifier.padding(top = 16.dp, bottom = 3.dp))
            Type(
                word(R.string.welcome_quiet_phone),
                19,
                TypeSpec(font = face, align = TextAlign.Center),
            )
            Hint("Version " + BuildConfig.VERSION_NAME + " · " + BuildConfig.VERSION_CODE)
        }
        PaperCard {
            Line(
                word(R.string.made_by),
                RowStyle(icon = Mark.Person, caption = "Max Ritter", external = true),
            ) {
                visit("https://maxritter.net/")
            }
            if (PLAY_EDITION) {
                Line("Google Play", RowStyle(icon = Mark.Portal, external = true)) { visit(listing) }
            } else {
                Line(
                    word(R.string.website),
                    RowStyle(icon = Mark.Portal, caption = "paperquiet.app", external = true),
                ) {
                    visit(site)
                }
            }
            Line(
                word(R.string.share_paperquiet),
                RowStyle(icon = Mark.Share, showChevron = false, divider = !PLAY_EDITION),
            ) {
                sharePaperquiet(if (PLAY_EDITION) listing else site)
            }
            if (!PLAY_EDITION) {
                Line(
                    word(R.string.what_s_new),
                    RowStyle(icon = Mark.Note, external = true, divider = false),
                ) {
                    visit(site + "changelog")
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        PaperCard {
            Line(word(R.string.privacy), RowStyle(icon = Mark.Shield, external = true)) {
                visit(site + "privacy")
            }
            Line(
                word(R.string.imprint),
                RowStyle(icon = Mark.Mail, external = true, divider = false),
            ) {
                visit(site + "imprint")
            }
        }
    }
}

private fun MainActivity.sharePaperquiet(url: String) {
    val share =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Paperquiet")
            .putExtra(
                Intent.EXTRA_TEXT,
                "Paperquiet\n" + word(R.string.welcome_quiet_phone) + "\n" + url,
            )
    system(Intent.createChooser(share, word(R.string.share_paperquiet)))
}
