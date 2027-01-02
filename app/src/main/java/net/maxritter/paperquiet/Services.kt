package net.maxritter.paperquiet

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import kotlin.random.Random

private val TRANSIENT_SYSTEM_PACKAGES =
    setOf(
        "com.android.systemui",
        "com.android.intentresolver",
        "android",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.google.android.gms",
        "com.android.packageinstaller",
        "com.android.packageinstaller",
        "com.android.documentsui",
        "com.android.providers.media.module",
    )

// Strictly observes foreground package & vertical scroll cadence for per-app grayscale,
// doom-scroll grayscale, and Smart Gentle Buzz. Never intercepts launches, never
// reads screen text, and never locks the screen.
class Margin : AccessibilityService() {
    companion object {
        var current: Margin? = null
    }

    private var foreground = ""
    private val detector = DoomScrollDetector()
    private val handler = Handler(Looper.getMainLooper())
    private val calmCheck = Runnable {
        val now = SystemClock.uptimeMillis()
        if (!detector.checkCalm(now)) {
            paper.setDoomActive(false)
        } else {
            scheduleCalmCheck(now)
        }
    }

    private val screen =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        // Release grayscale immediately on screen lock and pause buzz cadence.
                        leave(immediate = true)
                        paper.usageTimer.pause()
                    }
                    Intent.ACTION_USER_BACKGROUND -> paper.usageTimer.stop()
                    Intent.ACTION_USER_FOREGROUND,
                    Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_USER_PRESENT -> paper.refreshReminder()
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            screen,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_USER_FOREGROUND)
                addAction(Intent.ACTION_USER_BACKGROUND)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onServiceConnected() {
        current = this
        paper.guarding = true
        paper.sync(true)
        paper.updateBuzzService()
    }

    private fun currentKeyboard() =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')
            .orEmpty()

    private fun windowHeight(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { service<WindowManager>().maximumWindowMetrics.bounds.height() }
                .getOrElse { resources.displayMetrics.heightPixels }
        } else {
            resources.displayMetrics.heightPixels
        }.coerceAtLeast(1)

    fun onLauncher() {
        if (foreground != packageName) atHome()
    }

    fun atHome() {
        handler.removeCallbacks(calmCheck)
        detector.reset()
        foreground = packageName
        paper.setDoomActive(false)
        paper.showing(packageName, immediate = true)
    }

    private fun leave(immediate: Boolean = true) {
        handler.removeCallbacks(calmCheck)
        foreground = ""
        detector.reset()
        paper.setDoomActive(false)
        paper.showing("", immediate = immediate)
    }

    private fun scheduleCalmCheck(now: Long) {
        handler.removeCallbacks(calmCheck)
        detector.nextCalmDelay(now)?.let { delay -> handler.postDelayed(calmCheck, delay) }
    }

    private fun canTrackDoomScroll(pkg: String, event: AccessibilityEvent): Boolean {
        if (!supportsSystemGrayscale()) return false
        val c = paper.state
        if (c.grayMode(pkg) != AppGray.DoomScroll || c.focusPaused) return false
        if (paper.protected(pkg) || event.isPassword) return false
        return foreground == pkg && !service<KeyguardManager>().isKeyguardLocked
    }

    private fun onScroll(pkg: String, e: AccessibilityEvent) {
        if (!canTrackDoomScroll(pkg, e)) return
        val now = SystemClock.uptimeMillis()
        val triggerAfterMs = paper.state.doomSeconds * 1_000L
        val active =
            detector.onScroll(
                ScrollEvent(
                    pkg = pkg,
                    at = now,
                    scrollX = e.scrollX,
                    scrollY = e.scrollY,
                    deltaX = e.scrollDeltaX,
                    deltaY = e.scrollDeltaY,
                    fromIndex = e.fromIndex,
                    toIndex = e.toIndex,
                    itemCount = e.itemCount,
                    className = e.className?.toString().orEmpty(),
                    windowHeight = windowHeight(),
                ),
                triggerAfterMs = triggerAfterMs,
            )
        paper.setDoomActive(active)
        if (active) scheduleCalmCheck(now) else handler.removeCallbacks(calmCheck)
    }

    override fun onDestroy() {
        if (current === this) {
            current = null
            paper.guarding = false
            leave(immediate = true)
            paper.updateBuzzService()
        }
        unregisterReceiver(screen)
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> handleScrollEvent(pkg, event)
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> handleWindowChange(pkg, event)
        }
    }

    private fun handleScrollEvent(pkg: String, event: AccessibilityEvent) {
        if (foreground.isEmpty() && pkg != packageName && !isIgnoredWindow(pkg, event)) {
            enter(pkg)
        }
        if (paper.state.grayMode(pkg) == AppGray.DoomScroll) onScroll(pkg, event)
    }

    private fun handleWindowChange(pkg: String, event: AccessibilityEvent) {
        if (!event.isFullScreen || pkg == foreground || isIgnoredWindow(pkg, event)) return
        if (pkg == packageName) atHome() else enter(pkg)
    }

    private fun isIgnoredWindow(pkg: String, event: AccessibilityEvent): Boolean {
        if (pkg in TRANSIENT_SYSTEM_PACKAGES || pkg == currentKeyboard()) return true
        return event.isPassword || service<KeyguardManager>().isKeyguardLocked
    }

    private fun enter(pkg: String) {
        if (pkg == foreground) return
        handler.removeCallbacks(calmCheck)
        detector.reset()
        foreground = pkg
        paper.setDoomActive(false)
        paper.showing(pkg, immediate = false)
    }
}

// Local paper grain used strictly inside Paperquiet's own Compose Paper(...) container.
fun grain(stock: Stock, inverted: Boolean, strength: Int): Bitmap {
    val rng = Random(213)
    val pixels =
        IntArray(128 * 128) {
            val shade =
                when (stock) {
                    Stock.Book ->
                        if (inverted) Color.rgb(242, 238, 228) else Color.rgb(106, 73, 21)
                    Stock.Bare -> if (inverted) Color.WHITE else Color.BLACK
                }
            val alpha =
                when (stock) {
                    Stock.Book -> rng.nextInt(if (inverted) 12 else 26)
                    Stock.Bare -> rng.nextInt(10)
                }
            ((alpha * strength / 3) shl 24) or (shade and 0xffffff)
        }
    return Bitmap.createBitmap(pixels, 128, 128, Bitmap.Config.ARGB_8888)
}
