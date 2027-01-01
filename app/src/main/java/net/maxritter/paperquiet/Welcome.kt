package net.maxritter.paperquiet

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

@Composable
fun MainActivity.Welcome() {
    tick
    val c = paper.state
    val reduced = rememberReducedMotion()
    var step by rememberSaveable { mutableIntStateOf(paper.prefs.getInt("setupStep", 0).coerceIn(0, 3)) }
    var subScreen by remember { mutableStateOf<Screen?>(null) }
    var editedFavorites by rememberSaveable { mutableStateOf(false) }

    fun move(index: Int) {
        step = index
        paper.prefs.edit { putInt("setupStep", index) }
    }

    fun finish() {
        completeWelcome(c.ready, editedFavorites)
        move(0)
        showWelcome = false
        home()
    }

    LaunchedEffect(Unit) { seedDefaultReminderIfNeeded(c.ready) }

    if (subScreen != null) {
        WelcomeNestedRoute(
            screen = checkNotNull(subScreen),
            onClose = { subScreen = null },
            onSetup = {
                subScreen = null
                move(2)
            },
            onFavoritesEdited = { editedFavorites = true },
        )
        return
    }

    BackHandler(step > 0) { move(step - 1) }
    Column(Modifier.fillMaxSize().padding(vertical = 14.dp)) {
        WelcomeTopBar(
            WelcomeBarState(step, 4, c.ready, reduced),
            onBack = { move(step - 1) },
            onFinish = ::finish,
        )
        AnimatedContent(
            targetState = step,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                if (reduced) EnterTransition.None togetherWith ExitTransition.None
                else {
                    val dir = if (targetState >= initialState) 1 else -1
                    (fadeIn(tween(180, easing = PaperEase)) +
                        slideInHorizontally(tween(180, easing = PaperEase)) { dir * it / 20 }) togetherWith
                        fadeOut(tween(90, easing = PaperEase))
                }
            },
            label = "welcomeStep",
        ) { targetStep ->
            val scroll = key(targetStep) { rememberScrollState() }
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(top = 20.dp, bottom = 18.dp)
            ) {
                Type(welcomeStepTitle(targetStep), 32, face)
                Spacer(Modifier.height(16.dp))
                WelcomeStepBody(targetStep, editedFavorites) { subScreen = it }
            }
        }
        Rule()
        Spacer(Modifier.height(14.dp))
        WelcomeFooter(step, onMove = ::move, onFinish = ::finish)
    }
}

private fun MainActivity.seedDefaultReminderIfNeeded(ready: Boolean) {
    if (!ready && !paper.prefs.contains("reminder") && paper.reminderMinutes == 0) {
        paper.setReminder(DEFAULT_BUZZ_MINUTES)
    }
}

private fun MainActivity.completeWelcome(ready: Boolean, editedFavorites: Boolean) {
    if (ready) return
    if (!paper.prefs.contains("reminder")) paper.setReminder(DEFAULT_BUZZ_MINUTES)
    val finalPinned =
        if (editedFavorites || paper.state.pinned.isNotEmpty()) paper.state.pinned
        else defaults(apps).map { it.id }
    paper.change(paper.state.copy(ready = true, pinned = finalPinned))
}

private fun welcomeStepTitle(step: Int): String =
    when (step) {
        0 -> word(R.string.welcome_quiet_phone)
        1 -> word(R.string.welcome_focus_title)
        2 -> word(R.string.permissions)
        else -> word(R.string.make_it_home)
    }

@Composable
private fun MainActivity.WelcomeNestedRoute(
    screen: Screen,
    onClose: () -> Unit,
    onSetup: () -> Unit,
    onFavoritesEdited: () -> Unit,
) {
    BackHandler(onBack = onClose)
    when (screen) {
        Screen.Grayscale -> GrayscaleScreen(onBack = onClose, onSetup = onSetup)
        Screen.Favorites -> FavoritesScreen(onBack = onClose, onChanged = onFavoritesEdited)
        else -> onClose()
    }
}

@Composable
private fun MainActivity.WelcomeStepBody(
    step: Int,
    editedFavorites: Boolean,
    openSubScreen: (Screen) -> Unit,
) {
    when (step) {
        0 -> WelcomeStyleStep()
        1 -> WelcomeFocusStep { openSubScreen(Screen.Grayscale) }
        2 -> WelcomePermissionsStep()
        else ->
            WelcomeHomeStep(editedFavorites) {
                if (!editedFavorites && paper.state.pinned.isEmpty()) {
                    paper.change(paper.state.copy(pinned = defaults(apps).map { it.id }))
                }
                openSubScreen(Screen.Favorites)
            }
    }
}

private data class WelcomeBarState(
    val step: Int,
    val total: Int,
    val ready: Boolean,
    val reduced: Boolean,
)

@Composable
private fun WelcomeTopBar(
    bar: WelcomeBarState,
    onBack: () -> Unit,
    onFinish: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (bar.step > 0) Action(word(R.string.back), Mark.Back, onTap = onBack)
        else Type("Paperquiet", 21, Roman)
        Spacer(Modifier.weight(1f))
        Action(word(if (bar.ready) R.string.done else R.string.preview_first), onTap = onFinish)
    }
    Spacer(Modifier.height(6.dp))
    val barShape = RoundedCornerShape(1.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(bar.total) { index ->
            val alpha by
                animateFloatAsState(
                    targetValue = if (index <= bar.step) 0.85f else 0.16f,
                    animationSpec = tween(motionMs(PAPER_MEDIUM_MS, bar.reduced), easing = PaperEase),
                    label = "stepBar$index",
                )
            Box(Modifier.weight(1f).height(2.dp).clip(barShape).background(ink.copy(alpha = alpha)))
        }
    }
}
