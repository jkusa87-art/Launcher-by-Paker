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

    // Po ułożeniu pary puste okna zostają pod obiema aplikacjami. Dzięki nim następna para podmienia tylko to, co się zmienia:
    // wspólna aplikacja, na przykład mapa, stoi nietknięta (burzenie podziału zostawiało ją w niektórych radiach czarną).
    private var pair: Pair2? = null
    private val lefts = HashSet<String>(); private val rights = HashSet<String>()
    internal val kept get() = pair != null
    internal fun keep(p: Pair2) { pair = p; lefts.clear(); rights.clear(); lefts += p.left; rights += p.right; watch(p) }
    /** Koniec podziału: puste okna nie mogą po nim zostać. */
    fun drop(): Boolean { val had = pair != null; pair = null; mending = false; if (had) { SideActivity.close(); SplitActivity.close() }; return had }

    /** Przerywa też układanie, które jeszcze trwa. */
    fun cancel() { if (!drop()) { SideActivity.close(); SplitActivity.close() }; ui.removeCallbacksAndMessages(null) }
    /** Trwa dokładanie aplikacji do pustej połowy: wyjście naszego okna na wierzch nie kończy wtedy podziału. */
    internal var mending = false; private set
    /** Próba: lewa aplikacja celowo nie jest otwierana (tylko wersja debug, sposób 9). */
    internal var hole = false
    private val eye = Handler(Looper.getMainLooper())
    /** Android czasem nie wpuszcza aplikacji do podziału i zostaje nasze puste, czarne okno. Okno, nad którym coś jest, nie jest wznowione, więc widać, której strony brakuje. */
    private fun watch(p: Pair2, n: Int = 0) {
        if (n == 0) { eye.removeCallbacksAndMessages(null); mending = false }
        eye.postDelayed({
            val l = SplitActivity.get(); val r = SideActivity.get()
            if (pair != p || l == null || r == null || !l.isInMultiWindowMode) return@postDelayed
            if (!l.bare && !r.bare) { mending = false; return@postDelayed }
            Log.i("CarLauncher", "pusta połowa: ${if (l.bare) "lewa" else "prawa"}, próba ${n + 1}")
            if (n >= 3) { drop(); return@postDelayed }
            mending = true
            runCatching { if (l.bare) l.startActivity(app(p.left)); if (r.bare) r.startActivity(app(p.right)) }.onFailure { Log.w("CarLauncher", "pusta połowa: $it") }
            watch(p, n + 1)
        }, longArrayOf(1800, 2500, 4000, 7000)[n])
    }

    /** Następna para w tym samym podziale. false: trzeba ułożyć go od nowa. */
    fun swap(c: Context, p: Pair2, way: Int, again: () -> Unit): Boolean {
        val old = pair ?: return false; val l = SplitActivity.get() ?: return false; val r = SideActivity.get() ?: return false
        if (way != 1 || old == p || !l.isInMultiWindowMode || !r.isInMultiWindowMode || p.left in rights || p.right in lefts) return false
        Log.i("CarLauncher", "podmiana $old na $p")
        // aplikację, która już leży w tej połowie, wyciąga na wierzch tylko prośba spoza podziału; nowa trafia do połowy okna, które ją otwiera
        fun put(from: Activity, key: String, here: Set<String>) { if (key in here) c.applicationContext.startActivity(app(key)) else from.startActivity(app(key)) }
        if (runCatching { if (p.right != old.right) put(r, p.right, rights); if (p.left != old.left) put(l, p.left, lefts) }.onFailure { Log.w("CarLauncher", "podmiana: $it") }.isFailure) return false
        pair = p; lefts += p.left; rights += p.right; watch(p)
        ui.removeCallbacksAndMessages(null)
        ui.postDelayed({ if (pair == p && SideActivity.get()?.isInMultiWindowMode != true) { Log.i("CarLauncher", "podmiana bez podziału"); drop(); again() } }, 1500)
        return true
    }

    fun open(c: Context, p: Pair2, way: Int) {
        if (drop()) { ui.removeCallbacksAndMessages(null); ui.postDelayed({ runCatching { open(c, p, way) }.onFailure { Log.w("CarLauncher", "zestaw: $it") } }, 250); return }
        Log.i("CarLauncher", "zestaw $p, sposób $way")
        ui.removeCallbacksAndMessages(null); hole = way == 9 && c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        when (way) {
            1, 9 -> c.startActivity(blank(c, p, 1))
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
        window.decorView.postDelayed({ if (!Split.kept) finish() }, 8000)
    }
    /** Wyszło na wierzch, czyli aplikacja nad nim została zamknięta: podział nie ma już sensu. */
    override fun onResume() { super.onResume(); bare = true; if (Split.kept && !Split.mending && get() === this) Split.drop() }
    override fun onRestart() { super.onRestart(); if (Split.kept && !Split.mending && get() === this) Split.drop() }
    /** Jest na wierzchu swojej połowy, czyli nie ma nad nim żadnej aplikacji, nawet małego okna. */
    var bare = false; private set
    override fun onPause() { bare = false; super.onPause() }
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
        super.onResume(); bare = true
        if (step == 3 && Split.kept && !Split.mending && get() === this) Split.drop()
        if (step > 0) return
        step = 1; now = WeakReference(this)
        ui.postDelayed({ if (!isInMultiWindowMode) Log.i("CarLauncher", "bez podziału"); left() }, if (isInMultiWindowMode) 450 else 2000)
    }
    /** Aplikacja nad tym oknem została zamknięta. Android nie zawsze je wtedy wznawia, ale zawsze pokazuje. */
    override fun onRestart() { super.onRestart(); if (step == 3 && Split.kept && !Split.mending && get() === this) Split.drop() }
    var bare = false; private set
    override fun onPause() { bare = false; super.onPause() }
    @Deprecated("Deprecated in Java")
    override fun onMultiWindowModeChanged(on: Boolean) { @Suppress("DEPRECATION") super.onMultiWindowModeChanged(on); if (on && step == 1) ui.postDelayed({ left() }, 450) }

    // krótka przerwa przed lewą stroną: zaraz po zmianie Android potrafi otworzyć ją jeszcze poza podziałem
    private fun left() {
        if (step != 1) return
        step = 2; ui.removeCallbacksAndMessages(null); Log.i("CarLauncher", "w podziale: $isInMultiWindowMode")
        val p = Pair2.of(intent.getStringExtra("set")) ?: return finish()
        if (Split.hole) Split.hole = false else go(this, p.left)
        ui.postDelayed({
            go(SplitActivity.get() ?: this, p.right)
            ui.postDelayed({ end(p) }, 1200)
        }, 500)
    }
    /** To okno leży pod prawą aplikacją, więc widzi, czy podział przetrwał. Jeśli nie, zaczynamy od nowa. */
    private fun end(p: Pair2) {
        val turn = intent.getIntExtra("turn", 1)
        Log.i("CarLauncher", "próba $turn, podział: $isInMultiWindowMode")
        val l = SplitActivity.get()
        if (isInMultiWindowMode && l != null && l.isInMultiWindowMode && !l.isFinishing) { step = 3; Split.keep(p); return }
        SplitActivity.close()
        if (!isInMultiWindowMode && turn < 3 && Split.works) runCatching { startActivity(Split.blank(this, p, turn + 1)) }
        finish()
    }
    private fun go(c: Context, key: String) = runCatching { c.startActivity(Split.beside(key)) }.onFailure { Log.w("CarLauncher", "$key: $it") }
    override fun onDestroy() { ui.removeCallbacksAndMessages(null); super.onDestroy() }
    companion object { private var now: WeakReference<SideActivity>? = null; fun get() = now?.get(); fun close() { get()?.finish(); now = null } }
}
