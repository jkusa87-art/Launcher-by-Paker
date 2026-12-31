package io.github.jkusa87art.carlauncher

import android.app.Activity
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
            1 -> c.startActivities(arrayOf(app(p.left), beside(p.right)))
            2 -> c.startActivity(Intent(c, SplitActivity::class.java).putExtra("set", p.toString()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            else -> { c.startActivity(app(p.left)); ui.postDelayed({ runCatching { c.startActivity(beside(p.right)) }.onFailure { Log.w("CarLauncher", "druga strona: $it") } }, 1200) }
        }
    }
}

/** Staje po lewej, otwiera prawą stronę obok siebie, a potem oddaje swoje miejsce lewej aplikacji. */
class SplitActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private var set: Pair2? = null
    private var step = 0

    override fun onCreate(b: Bundle?) { super.onCreate(b); set = Pair2.of(intent.getStringExtra("set")); if (set == null || b != null) finish() }
    override fun onResume() {
        super.onResume()
        if (step > 0) return
        step = 1
        val p = set ?: return finish()
        runCatching { startActivity(Split.beside(p.right)) }.onFailure { Log.w("CarLauncher", "druga strona: $it") }
        if (isInMultiWindowMode) left() else ui.postDelayed({ left() }, 2500)
    }
    @Deprecated("Deprecated in Java")
    override fun onMultiWindowModeChanged(on: Boolean) { @Suppress("DEPRECATION") super.onMultiWindowModeChanged(on); if (on && step == 1) ui.postDelayed({ left() }, 300) }
    private fun left() {
        if (step != 1) return
        step = 2; ui.removeCallbacksAndMessages(null)
        set?.let { p -> runCatching { startActivity(Split.app(p.left), ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()) } }
        finish()
    }
    override fun onDestroy() { ui.removeCallbacksAndMessages(null); super.onDestroy() }
}
