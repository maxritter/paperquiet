package net.maxritter.paperquiet

import android.content.Intent
import android.content.res.Resources
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri

private val EURO_COUNTRIES =
    setOf(
        "AT",
        "BE",
        "BG",
        "CY",
        "DE",
        "EE",
        "ES",
        "FI",
        "FR",
        "GR",
        "HR",
        "IE",
        "IT",
        "LT",
        "LU",
        "LV",
        "MT",
        "NL",
        "PT",
        "SI",
        "SK",
    )

internal fun formatPlanMoney(amount: String): String {
    val country = Resources.getSystem().configuration.locales[0].country
    val currency = if (country in EURO_COUNTRIES && BuildConfig.EDITION != "sandbox") "€" else "$"
    return if (german) amount.replace('.', ',') + " " + currency else currency + amount
}

@Composable
internal fun MainActivity.KeyPage(close: () -> Unit) {
    val plan = paper.purchase
    var value by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    BackHandler { if (!plan.working) close() }
    SecureWindowEffect()
    Page(word(R.string.license_key), { if (!plan.working) close() }) {
        Spacer(Modifier.height(32.dp))
        Sign(Mark.Key, 40)
        Type(
            word(R.string.activate_this_phone),
            32,
            face,
            Modifier.padding(top = 22.dp, bottom = 12.dp),
        )
        Hint(word(R.string.copy_the_key_from_your_polar_purchase))
        Spacer(Modifier.height(12.dp))
        LicenseKeyField(value, enabled = !plan.working) {
            if (it.length <= 256) {
                value = it
                plan.clearMessage()
            }
        }
        Spacer(Modifier.height(15.dp))
        if (plan.working) Hint(word(R.string.checking_your_key))
        else {
            MainAction(word(R.string.activate)) {
                focus.clearFocus()
                plan.activate(value) {
                    value = ""
                    home()
                }
            }
        }
        plan.message?.let { Hint(it) }
        Spacer(Modifier.height(18.dp))
        PaperCard {
            Line(
                word(R.string.find_my_key_in_polar),
                RowStyle(icon = Mark.Key, external = true, divider = false),
            ) {
                system(Intent(Intent.ACTION_VIEW, plan.store.portal.toUri()))
            }
        }
        Hint(word(R.string.you_can_release_an_old_phone_in))
    }
}

@Composable
private fun MainActivity.SecureWindowEffect() {
    DisposableEffect(window) {
        // Protect the whole editing session, including the first pasted frame.
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        val secure = window.attributes.flags and flag != 0
        val view = window.decorView
        val previous = view.filterTouchesWhenObscured
        window.addFlags(flag)
        view.filterTouchesWhenObscured = true
        onDispose {
            if (!secure) window.clearFlags(flag)
            view.filterTouchesWhenObscured = previous
        }
    }
}

@Composable
private fun LicenseKeyField(value: String, enabled: Boolean, onValueChange: (String) -> Unit) {
    val color = ink
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.Password,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
        visualTransformation = PasswordVisualTransformation(),
        cursorBrush = SolidColor(color),
        textStyle = TextStyle(color = color, fontSize = 18.sp, fontFamily = Sans),
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .border(1.dp, ink)
                .padding(14.dp)
                .semantics { contentDescription = word(R.string.license_key) },
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Type(word(R.string.paste_license_key), 17, TypeSpec(color = color.copy(alpha = .74f)))
                }
                field()
            }
        },
    )
}
