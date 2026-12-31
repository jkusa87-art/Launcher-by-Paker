package io.github.jkusa87art.carlauncher

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log

/** Systemowy podział ekranu. Od Androida 12L flaga LAUNCH_ADJACENT sama go włącza. */
object Split {
    private val ui = Handler(Looper.getMainLooper())
    val works: Boolean get() = Build.VERSION.SDK_INT >= 32

    fun app(key: String): Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName.unflattenFromString(key))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    fun beside(key: String): Intent = app(key).addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)

    fun open(c: Context, p: Pair2, way: Int) {
        Log.i("CarLauncher", "zestaw $p, sposób $way")
        ui.removeCallbacksAndMessages(null)
        when (way) {
            1 -> c.startActivity(Intent(c, SplitActivity::class.java).putExtra("set", p.toString()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
            2 -> c.startActivities(arrayOf(app(p.left), beside(p.right)))
            else -> { c.startActivity(app(p.left)); ui.postDelayed({ runCatching { c.startActivity(beside(p.right)) }.onFailure { Log.w("CarLauncher", "druga strona: $it") } }, 1200) }
        }
    }
}

/**
 * Puste okno pod lewą aplikacją. Zostaje w lewej połowie, bo aplikacja otwarta z niego trafia właśnie tam,
 * także wtedy, gdy system pamięta poprzedni układ. Kiedy użytkownik zamknie lewą aplikację, znika razem z podziałem.
 */
class SplitActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private var set: Pair2? = null
    private var turn = 0
    private var done = 0L

    override fun onCreate(b: Bundle?) { super.onCreate(b); if (b == null) take(intent) }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (!i.getBooleanExtra("again", false)) take(i) }
    private fun take(i: Intent) { ui.removeCallbacksAndMessages(null); set = Pair2.of(i.getStringExtra("set")); turn = 0 }

    override fun onResume() {
        super.onResume()
        if (set != null) { if (turn == 0) right() }
        else if (SystemClock.elapsedRealtime() - done > 3000) finish()
    }

    private fun right() {
        val p = set ?: return
        turn++
        Log.i("CarLauncher", "próba $turn, w podziale: $isInMultiWindowMode")
        go(this, Split.beside(p.right)) // bez widocznego okna jako źródła Android pomija „obok”
        ui.postDelayed({ if (isInMultiWindowMode) left() else if (turn < 3) again() else left() }, if (isInMultiWindowMode) 450 else 1800)
    }
    /** System przywrócił stary układ zamiast otworzyć nowy: wracamy na wierzch i próbujemy jeszcze raz. */
    private fun again() { startActivity(Intent(this, SplitActivity::class.java).putExtra("set", set.toString()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra("again", true)); ui.postDelayed({ right() }, 400) }

    @Deprecated("Deprecated in Java")
    override fun onMultiWindowModeChanged(on: Boolean) {
        @Suppress("DEPRECATION") super.onMultiWindowModeChanged(on)
        if (on && set != null && turn > 0) { ui.removeCallbacksAndMessages(null); ui.postDelayed({ left() }, 300) }
    }

    private fun left() {
        val p = set ?: return
        ui.removeCallbacksAndMessages(null)
        set = null; done = SystemClock.elapsedRealtime()
        go(this, Split.app(p.left))
        if (!isInMultiWindowMode) finish()
    }
    private fun go(c: Context, i: Intent) = runCatching { c.startActivity(i) }.onFailure { Log.w("CarLauncher", "${i.component}: $it") }
    override fun onDestroy() { ui.removeCallbacksAndMessages(null); super.onDestroy() }
}
