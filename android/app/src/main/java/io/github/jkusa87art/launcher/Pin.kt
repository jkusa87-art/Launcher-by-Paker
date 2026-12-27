package io.github.jkusa87art.launcher

import android.app.Dialog
import android.graphics.Color
import android.os.SystemClock
import android.util.Base64
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PIN do launchera. Zapisany jest tylko skrót z losową solą. */
object Pin {
    private var bad = 0
    private var until = 0L

    private fun hash(pin: String, salt: ByteArray): ByteArray = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 12_000, 160)).encoded
    fun make(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return Base64.encodeToString(salt, Base64.NO_WRAP) + ":" + Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP)
    }
    fun matches(pin: String, saved: String): Boolean {
        val p = saved.split(':'); if (p.size != 2) return false
        return runCatching { MessageDigest.isEqual(hash(pin, Base64.decode(p[0], Base64.NO_WRAP)), Base64.decode(p[1], Base64.NO_WRAP)) }.getOrDefault(false)
    }

    /** Wykonuje czynność od razu, gdy PIN nie jest ustawiony, a w przeciwnym razie dopiero po podaniu PIN-u. */
    fun guard(a: HomeActivity, then: () -> Unit) {
        val saved = a.prefs.pin ?: return then()
        pad(a, a.getString(R.string.pin_enter)) { p ->
            val now = SystemClock.elapsedRealtime()
            when {
                now < until -> a.getString(R.string.pin_wait)
                matches(p, saved) -> { bad = 0; then(); null }
                else -> { if (++bad >= 5) { bad = 0; until = now + 30_000 }; a.getString(if (now < until) R.string.pin_wait else R.string.pin_wrong) }
            }
        }
    }

    fun setNew(a: HomeActivity, done: () -> Unit) = pad(a, a.getString(R.string.pin_new)) { p ->
        pad(a, a.getString(R.string.pin_repeat)) { q -> if (p == q) { a.prefs.pin = make(p); done(); null } else a.getString(R.string.pin_wrong) }
        null
    }

    /** Klawiatura cyfr na pilota; przyciski z cyframi na pilocie też działają. check zwraca komunikat błędu albo null. */
    private fun pad(a: HomeActivity, title: String, check: (String) -> String?) {
        val dialog = Dialog(a, R.style.Box)
        var typed = ""
        val d = a.resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val head = TextView(a).apply { text = title; textSize = 18f; setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        val dots = TextView(a).apply { textSize = 26f; setTextColor(ORANGE); gravity = Gravity.CENTER; letterSpacing = .4f }
        fun paint() { dots.text = "●".repeat(typed.length) + "○".repeat(4 - typed.length) }
        fun digit(c: Char) {
            if (typed.length >= 4) return
            typed += c; paint()
            if (typed.length == 4) dots.post {
                val err = check(typed)
                if (err == null) dialog.dismiss() else { head.text = err; typed = ""; paint() }
            }
        }
        fun back() { typed = typed.dropLast(1); paint() }
        val grid = GridLayout(a).apply { columnCount = 3 }
        for (k in listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "✕", "0", "⌫")) grid.addView(Button(a).apply {
            text = k; textSize = 18f; setTextColor(Color.WHITE); isAllCaps = false; minWidth = 0; minimumWidth = 0
            if (k == "✕") contentDescription = a.getString(android.R.string.cancel)
            setOnClickListener { when (k) { "✕" -> dialog.dismiss(); "⌫" -> back(); else -> digit(k[0]) } }
            if (k == "5") tag = "start"
        }, px(76), px(52))
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(px(24), px(20), px(24), px(20)); addView(head); addView(dots); addView(grid, WRAP_CONTENT, WRAP_CONTENT) }
        dialog.setContentView(box); paint()
        dialog.setOnKeyListener { _, code, e ->
            val n = when (code) { in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0; in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0; else -> -1 }
            if (n >= 0) { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) digit('0' + n); true }
            else if (code == KeyEvent.KEYCODE_DEL) { if (e.action == KeyEvent.ACTION_DOWN) back(); true } else false
        }
        dialog.show()
        dialog.window?.setLayout(WRAP_CONTENT, WRAP_CONTENT)
        box.findViewWithTag<View>("start")?.requestFocus()
    }
}
