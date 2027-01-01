package net.maxritter.paperquiet

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

private val PLAY_PLAN_TITLES =
    listOf(
        "yearly" to R.string.yearly,
        "lifetime" to R.string.lifetime,
        "monthly" to R.string.monthly,
    )

@Composable
fun MainActivity.PurchasePage() {
    val access = paper.purchase
    var editor by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var revealStatus by remember { mutableStateOf(false) }
    val playActive = access.playProduct != null
    if (editor && !playActive) {
        KeyPage {
            editor = false
            access.clearMessage()
        }
        return
    }
    if (confirm) BackHandler { confirm = false }

    val homeOnly = !access.available
    val ui =
        PurchaseUiState(
            access = access,
            confirm = confirm,
            revealStatus = revealStatus,
            onConfirmChange = { confirm = it },
            onRevealStatus = { revealStatus = true },
            onOpenKeyEditor = {
                access.clearMessage()
                editor = true
            },
        )
    if (homeOnly) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 10.dp)
        ) {
            PurchaseBody(ui)
        }
    } else {
        Page(word(R.string.trial_and_license), { showLicense = false }) { PurchaseBody(ui) }
    }
}

private data class PurchaseUiState(
    val access: Purchase,
    val confirm: Boolean,
    val revealStatus: Boolean,
    val onConfirmChange: (Boolean) -> Unit,
    val onRevealStatus: () -> Unit,
    val onOpenKeyEditor: () -> Unit,
)

@Composable
private fun MainActivity.PurchaseBody(ui: PurchaseUiState) {
    val access = ui.access
    val playActive = access.playProduct != null
    PurchaseHeader(access, playActive)
    if (!access.available && isHome()) HomeOnlyLinks()
    when {
        playActive -> PlayActiveSection(access)
        access.licensed -> LicensedSection(access, ui.confirm, ui.onConfirmChange)
        else -> UnlicensedSection(access, ui.onRevealStatus, ui.onOpenKeyEditor)
    }
    access.message?.let { Hint(it) }
    PurchaseTrialFooter(access, ui.revealStatus)
    Spacer(Modifier.height(30.dp))
}

@Composable
private fun PurchaseHeader(access: Purchase, playActive: Boolean) {
    val introductory = access.first
    val title =
        when {
            introductory -> "Paperquiet"
            access.licensed || playActive -> word(R.string.license_active)
            else -> access.label
        }
    val subtitle =
        when {
            introductory -> word(R.string.trial_explanation)
            playActive ->
                word(
                    if (access.playProduct == PLAY_LIFETIME) R.string.play_lifetime
                    else R.string.play_sub
                )
            access.licensed -> word(R.string.to_switch_phones_release_this_one_first)
            !access.available -> word(R.string.choose_a_plan_or_enter_a_key)
            else -> word(R.string.you_won_t_be_charged_when_the)
        }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(if (introductory) 40.dp else 12.dp))
        if (introductory) Horizon(9, 15, Modifier.width(232.dp).height(131.dp))
        else Sign(if (access.licensed || playActive) Mark.Check else Mark.Paper, 33)
        Type(
            title,
            38,
            TypeSpec(font = face, align = TextAlign.Center),
            Modifier.fillMaxWidth().padding(top = 25.dp, bottom = 10.dp),
        )
        Type(
            subtitle,
            17,
            TypeSpec(align = TextAlign.Center),
            Modifier.padding(bottom = 18.dp),
        )
    }
}

@Composable
private fun MainActivity.HomeOnlyLinks() {
    PaperCard(Modifier.padding(bottom = 16.dp)) {
        Line(word(R.string.change_home_app), RowStyle(icon = Mark.Home)) {
            system(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        Line(word(R.string.phone), RowStyle(icon = Mark.Phone)) { system(Intent(Intent.ACTION_DIAL)) }
        Line(
            word(R.string.android_settings),
            RowStyle(icon = Mark.Settings, external = true, divider = false),
        ) {
            system(Intent(Settings.ACTION_SETTINGS))
        }
    }
}

@Composable
private fun MainActivity.PlayActiveSection(access: Purchase) {
    if (access.playProduct != PLAY_SUB) return
    PaperCard {
        Line(word(R.string.play_manage), RowStyle(icon = Mark.Card, external = true, divider = false)) {
            val url =
                "https://play.google.com/store/account/subscriptions?sku=$PLAY_SUB&package=$packageName"
            system(Intent(Intent.ACTION_VIEW, url.toUri()))
        }
    }
}

@Composable
private fun MainActivity.LicensedSection(
    access: Purchase,
    confirm: Boolean,
    onConfirmChange: (Boolean) -> Unit,
) {
    if (!PLAY_EDITION) {
        PaperCard(Modifier.padding(bottom = 12.dp)) {
            Line(
                word(R.string.manage_purchase_in_polar),
                RowStyle(icon = Mark.Card, external = true, divider = false),
            ) {
                system(Intent(Intent.ACTION_VIEW, access.store.portal.toUri()))
            }
        }
    }
    when {
        confirm -> ReleaseConfirmation(access) { onConfirmChange(false) }
        !access.working ->
            PaperCard {
                Line(
                    word(R.string.move_to_another_phone),
                    RowStyle(icon = Mark.Device, divider = false),
                ) {
                    onConfirmChange(true)
                }
            }
        else -> Hint(word(R.string.checking_license))
    }
}

@Composable
private fun ReleaseConfirmation(access: Purchase, dismiss: () -> Unit) {
    Hint(word(R.string.release_this_phone_to_use_the_key))
    if (access.working) return
    MainAction(word(R.string.release_this_phone)) {
        access.release()
        dismiss()
    }
    Action(word(R.string.keep_using_this_phone), onTap = dismiss)
}

@Composable
private fun MainActivity.UnlicensedSection(
    access: Purchase,
    onRevealStatus: () -> Unit,
    onOpenKeyEditor: () -> Unit,
) {
    val billing = access.billing
    when {
        access.first -> {
            MainAction(word(R.string.start_trial)) {
                access.begin()
                if (access.available) home()
            }
            Spacer(Modifier.height(16.dp))
        }
        billing != null -> PlayPlanList(billing)
        else -> DirectPlanList(access.store)
    }
    PaperCard(Modifier.padding(top = 8.dp)) {
        if (billing != null) {
            Line(word(R.string.play_restore), RowStyle(icon = Mark.Reset)) {
                onRevealStatus()
                billing.refresh(true)
            }
        }
        val showPolar = !access.first && !PLAY_EDITION
        Line(
            word(R.string.enter_license_key),
            RowStyle(icon = Mark.Key, divider = showPolar),
            onTap = onOpenKeyEditor,
        )
        if (showPolar) {
            Line(
                word(R.string.manage_purchase_in_polar),
                RowStyle(icon = Mark.Card, external = true, divider = false),
            ) {
                system(Intent(Intent.ACTION_VIEW, access.store.portal.toUri()))
            }
        }
    }
    if (billing != null && !access.first) billing.status?.let { Hint(it) }
}

@Composable
private fun MainActivity.PlayPlanList(billing: StoreBilling) {
    val plans = billing.prices
    val available = PLAY_PLAN_TITLES.filter { it.first in plans }
    if (available.isNotEmpty()) {
        PaperCard {
            available.forEachIndexed { idx, (id, title) ->
                val price = plans.getValue(id)
                val display = if (id == "lifetime") word(R.string.one_time_price, price) else price
                Line(
                    word(title),
                    RowStyle(
                        icon = Mark.Card,
                        caption = display,
                        divider = idx < available.lastIndex,
                    ),
                ) {
                    billing.buy(this@PlayPlanList, id)
                }
            }
        }
        Hint(word(R.string.play_terms))
    }
}

@Composable
private fun MainActivity.DirectPlanList(store: PaperStore) {
    fun buy(plan: String) = system(Intent(Intent.ACTION_VIEW, store.links.getString(plan).toUri()))
    PaperCard {
        Line(word(R.string.yearly), RowStyle(icon = Mark.Card, caption = formatPlanMoney("14.99"))) {
            buy("yearly")
        }
        Line(
            word(R.string.lifetime),
            RowStyle(
                icon = Mark.Card,
                caption = word(R.string.one_time_price, formatPlanMoney("29.99")),
            ),
        ) {
            buy("lifetime")
        }
        Line(
            word(R.string.monthly),
            RowStyle(icon = Mark.Card, caption = formatPlanMoney("1.99"), divider = false),
        ) {
            buy("monthly")
        }
    }
    Hint(word(R.string.license_handoff))
}

@Composable
private fun PurchaseTrialFooter(access: Purchase, revealStatus: Boolean) {
    if (!access.first) return
    val billing = access.billing
    if (billing != null) {
        Hint(word(R.string.play_trial))
        billing.status?.let { if (revealStatus || it == word(R.string.play_pending)) Hint(it) }
    } else {
        Hint(
            word(
                R.string.trial_prices,
                formatPlanMoney("1.99"),
                formatPlanMoney("14.99"),
                formatPlanMoney("29.99"),
            )
        )
    }
}
