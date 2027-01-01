package net.maxritter.paperquiet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalTime

@Composable
fun MainActivity.Break(request: PendingOpen) {
    val app = request.app
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app, 28)
            Spacer(Modifier.width(12.dp))
            Type(app.label, 21)
        }
        Spacer(Modifier.weight(1f))
        Horizon(LocalTime.now().hour, LocalTime.now().minute, Modifier.width(142.dp).height(78.dp))
        Type(word(R.string.label_open, app.label), 39, face, Modifier.padding(vertical = 26.dp))
        Spacer(Modifier.weight(1f))
        PaperCard {
            Line(
                word(R.string.open_once),
                RowStyle(icon = Mark.Play, divider = false),
            ) {
                launch(
                    app,
                    request.shortcut,
                    confirmed = true,
                    destination = request.destination,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        MainAction(word(R.string.go_back), ::home)
    }
}
