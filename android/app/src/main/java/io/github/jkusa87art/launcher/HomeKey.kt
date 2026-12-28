package io.github.jkusa87art.launcher

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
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
        // fabryczny ekran bywa zgłoszony pod aliasem, a okno ma nazwę właściwej aktywności
        @Suppress("DEPRECATION")
        stock = stockHomes(this).flatMap { h -> listOfNotNull(h, runCatching { packageManager.getActivityInfo(h, 0).targetActivity }.getOrNull()?.let { ComponentName(h.packageName, it) }) }.toSet()
        on = true
        registerReceiver(screen, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON) })
        if (HomeActivity.seen == 0L && (SystemClock.elapsedRealtime() < 180_000 || Update.justDone(this))) open() // telewizor właśnie się włączył; pokazanego już ekranu nie wyciągamy na wierzch drugi raz
    }

    override fun onKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_HOME) return false
        if (e.action == KeyEvent.ACTION_UP) { Log.i("Launcher", "przycisk Home"); visiting = false; open() }
        return true
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        val cls = e.className?.toString() ?: return
        val home = stock.any { it.packageName == pkg && (it.className == cls || "Home" in cls.substringAfterLast('.')) }
        if (home) { if (!visiting) open() }
        else if (pkg != packageName && pkg != "com.android.systemui" && pkg != "android" && stock.none { it.packageName == pkg }) visiting = false
    }

    private val ui = Handler(Looper.getMainLooper())

    /** Starsze Androidy potrafią przez chwilę wstrzymać otwarcie ekranu, więc sprawdzamy skutek i ponawiamy. */
    private fun open(woke: Boolean = false) {
        ui.removeCallbacksAndMessages(null)
        val from = SystemClock.elapsedRealtime()
        start(woke)
        for (n in 1..6) ui.postDelayed({ if (HomeActivity.seen < from && !visiting) { Log.i("Launcher", "ponawiam $n"); start(woke) } }, n * 1000L)
    }

    private fun start(woke: Boolean) {
        runCatching { startActivity(Intent(this, HomeActivity::class.java).putExtra(HomeActivity.WOKE, woke).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)) }.onFailure { Log.w("Launcher", "Home: $it") }
    }

    override fun onInterrupt() {}
    override fun onDestroy() { on = false; ui.removeCallbacksAndMessages(null); runCatching { unregisterReceiver(screen) }; super.onDestroy() }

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
