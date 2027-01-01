package io.github.jkusa87art.launcher.car

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.lang.ref.WeakReference

/** Systemowy podział ekranu. Od Androida 12L flaga LAUNCH_ADJACENT sama go włącza. */
@android.annotation.TargetApi(28)
object Split {
    private val ui = Handler(Looper.getMainLooper())
    val works: Boolean get() = Build.VERSION.SDK_INT >= 32

    fun app(key: String): Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(ComponentName.unflattenFromString(key))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    fun beside(key: String): Intent = app(key).addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)

    fun blank(c: Context, p: Pair2, turn: Int): Intent = Intent(c, SplitActivity::class.java).putExtra("set", p.toString()).putExtra("turn", turn)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)

    fun open(c: Context, p: Pair2, way: Int) {
        Log.i("CarLauncher", "zestaw $p, sposób $way")
        ui.removeCallbacksAndMessages(null)
        when (way) {
            1 -> c.startActivity(blank(c, p, 1))
            2 -> c.startActivities(arrayOf(app(p.left), beside(p.right)))
            else -> { c.startActivity(app(p.left)); ui.postDelayed({ runCatching { c.startActivity(beside(p.right)) }.onFailure { Log.w("CarLauncher", "druga strona: $it") } }, 1200) }
        }
    }
}

/** Puste okno na cały ekran: obok niego system może otworzyć podział. Resztą zajmuje się [SideActivity]. */
@android.annotation.TargetApi(28)
class SplitActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val s = intent.getStringExtra("set")
        if (b != null || Pair2.of(s) == null) return finish()
        now = WeakReference(this)
        startActivity(Intent(this, SideActivity::class.java).putExtra("set", s).putExtra("turn", intent.getIntExtra("turn", 1))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        window.decorView.postDelayed({ finish() }, 8000)
    }
    companion object { private var now: WeakReference<SplitActivity>? = null; fun get() = now?.get(); fun close() { get()?.finish(); now = null } }
}

/**
 * Puste okno w prawej połowie. Android z prawej połowy otwiera „obok” zawsze w lewej, a z okna spoza niej zawsze w prawej,
 * więc obie aplikacje trafiają na swoje miejsca także wtedy, gdy były już w innym układzie. Bez okna jako źródła Android pomija „obok”.
 */
@android.annotation.TargetApi(28)
class SideActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private var step = 0

    override fun onResume() {
        super.onResume()
        if (step > 0) return
        step = 1
        ui.postDelayed({ if (!isInMultiWindowMode) Log.i("CarLauncher", "bez podziału"); left() }, if (isInMultiWindowMode) 450 else 2000)
    }
    @Deprecated("Deprecated in Java")
    override fun onMultiWindowModeChanged(on: Boolean) { @Suppress("DEPRECATION") super.onMultiWindowModeChanged(on); if (on && step == 1) ui.postDelayed({ left() }, 450) }

    // krótka przerwa przed lewą stroną: zaraz po zmianie Android potrafi otworzyć ją jeszcze poza podziałem
    private fun left() {
        if (step != 1) return
        step = 2; ui.removeCallbacksAndMessages(null); Log.i("CarLauncher", "w podziale: $isInMultiWindowMode")
        val p = Pair2.of(intent.getStringExtra("set")) ?: return finish()
        go(this, p.left)
        ui.postDelayed({
            go(SplitActivity.get() ?: this, p.right)
            ui.postDelayed({ SplitActivity.close(); ui.postDelayed({ end(p) }, 600) }, 600)
        }, 500)
    }
    /** To okno leży pod prawą aplikacją, więc widzi, czy podział przetrwał. Jeśli nie, zaczynamy od nowa. */
    private fun end(p: Pair2) {
        val turn = intent.getIntExtra("turn", 1)
        Log.i("CarLauncher", "próba $turn, podział: $isInMultiWindowMode")
        if (!isInMultiWindowMode && turn < 3 && Split.works) runCatching { startActivity(Split.blank(this, p, turn + 1)) }
        finish()
    }
    private fun go(c: Context, key: String) = runCatching { c.startActivity(Split.beside(key)) }.onFailure { Log.w("CarLauncher", "$key: $it") }
    override fun onDestroy() { ui.removeCallbacksAndMessages(null); super.onDestroy() }
}
