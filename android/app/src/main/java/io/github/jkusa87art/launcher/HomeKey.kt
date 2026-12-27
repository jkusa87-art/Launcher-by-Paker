package io.github.jkusa87art.launcher

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Przycisk Home na telewizorach, które nie pozwalają zmienić ekranu głównego.
 * Reaguje tylko na przycisk Home i na nazwę okna fabrycznego ekranu głównego. Nie czyta treści okien, niczego nie zapisuje ani nie wysyła.
 */
class HomeKey : AccessibilityService() {
    private var stock: Set<ComponentName> = emptySet()
    private var slept = 0L
    /** Wybudzenie telewizora: tylko gdy użytkownik wybrał, co ma się wtedy uruchomić. */
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_OFF) slept = SystemClock.elapsedRealtime()
            else if (slept > 0 && SystemClock.elapsedRealtime() - slept > 5_000 && Prefs(c).auto != null) open(true)
        }
    }

    override fun onServiceConnected() {
        stock = stockHomes(this).toSet()
        on = true
        registerReceiver(screen, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) })
        if (SystemClock.elapsedRealtime() < 180_000) open() // telewizor właśnie się włączył
    }

    override fun onKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_HOME) return false
        if (e.action == KeyEvent.ACTION_UP) { visiting = false; open() }
        return true
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        val cls = e.className?.toString() ?: return
        val home = stock.any { it.packageName == pkg && (it.className == cls || cls.endsWith("HomeActivity")) }
        if (home) { if (!visiting) open() }
        else if (pkg != packageName && pkg != "com.android.systemui" && pkg != "android" && stock.none { it.packageName == pkg }) visiting = false
    }

    private fun open(woke: Boolean = false) {
        runCatching { startActivity(Intent(this, HomeActivity::class.java).putExtra(HomeActivity.WOKE, woke).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)) }
    }

    override fun onInterrupt() {}
    override fun onDestroy() { on = false; runCatching { unregisterReceiver(screen) }; super.onDestroy() }

    companion object {
        @Volatile private var on = false
        /** Użytkownik sam otworzył dotychczasowy ekran główny: nie zabieramy mu go. */
        @Volatile var visiting = false

        @Suppress("DEPRECATION")
        fun stockHomes(c: Context): List<ComponentName> = c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .mapNotNull { it.activityInfo }.filter { it.packageName != c.packageName && !it.packageName.endsWith(".settings") && !it.name.contains("Fallback") }
            .map { ComponentName(it.packageName, it.name) }

        fun enabled(c: Context): Boolean = on || (Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .split(':').any { ComponentName.unflattenFromString(it) == ComponentName(c, HomeKey::class.java) }
    }
}
