package io.github.jkusa87art.launcher

import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import java.util.Locale

/** To, co wspólne dla ekranu na telewizor, do samochodu i na telefon. */
abstract class Base : Activity() {
    lateinit var prefs: Prefs
    lateinit var update: Update

    /** Nic innego się nie dzieje, więc można o coś zapytać. */
    abstract fun calm(): Boolean

    @Suppress("DEPRECATION")
    open fun online(): Boolean = (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetworkInfo?.isConnected == true

    open fun restart() { intent = Intent(this, HomeActivity::class.java); recreate() }

    /** Język wybrany w ustawieniach albo język systemu. */
    override fun attachBaseContext(c: Context) {
        val l = Prefs(c).lang?.let { Locale(it) }
        @Suppress("DEPRECATION") Locale.setDefault(l ?: android.content.res.Resources.getSystem().configuration.locale)
        super.attachBaseContext(if (l == null) c else c.createConfigurationContext(Configuration(c.resources.configuration).apply { setLocale(l) }))
    }

    /** Okno Androida „ekran główny”. false, gdy to urządzenie go nie ma. */
    fun askHome(code: Int): Boolean {
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 29) {
            val r = getSystemService(RoleManager::class.java)
            if (r != null && r.isRoleAvailable(RoleManager.ROLE_HOME) && !r.isRoleHeld(RoleManager.ROLE_HOME) && runCatching { startActivityForResult(r.createRequestRoleIntent(RoleManager.ROLE_HOME), code) }.isSuccess) return true
        }
        @Suppress("DEPRECATION") return runCatching { startActivityForResult(Intent(Settings.ACTION_HOME_SETTINGS), code) }.isSuccess
    }

    private fun pick(title: Int, names: List<String>, now: Int, done: (Int) -> Unit) { Win(this).setTitle(title).setSingleChoiceItems(names.toTypedArray(), now) { w, i -> w.dismiss(); done(i) }.show() }

    /** Motyw, kolor i rodzaj urządzenia: te same pozycje na telewizorze i w samochodzie. */
    fun lookRows(): List<Pair<String, () -> Unit>> {
        val l = ArrayList<Pair<String, () -> Unit>>()
        val skins = Look.NAMES.map(::getString); val colors = Look.COLORS.map(::getString)
        l += "${getString(R.string.theme)}: ${skins[prefs.skin]}" to { pick(R.string.theme, skins, prefs.skin) { prefs.skin = it; restart() } }
        if (prefs.skin == 0) l += "${getString(R.string.color)}: ${colors[prefs.color]}" to { pick(R.string.color, colors, prefs.color) { prefs.color = it; restart() } }
        if (Device.all) l += "${getString(R.string.kind)}: ${getString(KINDS[Device.kind(this).ordinal])}" to { kindMenu() }
        return l
    }
    /** Wspólne menu Paker: wygląd (gdy ekran ma jasny i ciemny), język, ustawienia launchera, instrukcja i strona. */
    fun quick(modes: Boolean, program: () -> Unit) {
        val l = Locale.getDefault().language
        PakerSettings(this, Look.dark, l, Look.tile to Look.accent, this is io.github.jkusa87art.launcher.car.CarActivity).show(getString(R.string.app_name), getString(android.R.string.cancel),
            if (modes) listOf(R.string.m_system, R.string.m_light, R.string.m_dark).map(::getString) else emptyList(), if (modes) prefs.mode else 0, getString(R.string.language), getString(R.string.language_system),
            LANGS.map { c -> c to Locale(c).let { x -> x.getDisplayLanguage(x).replaceFirstChar { it.titlecase(x) } } }, prefs.lang,
            listOf(getString(R.string.launcher_settings) to program, PakerSettings.guide(this, "launcher", l, Look.dark), getString(R.string.site) to { runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://pakersoft.com/?app=launcher"))) }; Unit }),
            onTheme = { prefs.mode = it; restart() }, onLanguage = { prefs.lang = it; restart() })
    }
    fun kindMenu() = pick(R.string.kind, KINDS.map(::getString), Device.kind(this).ordinal) { Device.save(this, Kind.entries[it]); restart() }

    companion object {
        val LANGS = listOf("pl", "en", "de", "fr", "es", "it", "pt", "nl", "cs", "sk", "uk", "ru", "tr", "zh")
        val KINDS = listOf(R.string.k_tv, R.string.k_car, R.string.k_phone)
    }
}

/** Okienko w kolorach motywu. */
class Win(a: Activity) : AlertDialog.Builder(a, if (Look.dark) R.style.Box else R.style.BoxLight) {
    private val d = a.resources.displayMetrics.density
    override fun create(): AlertDialog = super.create().also { w ->
        val m = (16 * d).toInt()
        w.window?.setBackgroundDrawable(InsetDrawable(GradientDrawable().apply { setColor(Look.tile); cornerRadius = 20 * d; setStroke(maxOf(1, d.toInt()), 0x26808080) }, m, m, m, m))
        w.setOnShowListener { for (b in intArrayOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) w.getButton(b)?.setTextColor(Look.accent) }
    }
}
