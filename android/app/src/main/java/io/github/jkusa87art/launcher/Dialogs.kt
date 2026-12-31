package io.github.jkusa87art.launcher

import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.Toast

/** Wszystkie okienka obsługuje się pilotem: góra, dół, OK, Wstecz. */
object Dialogs {
    private fun menu(a: HomeActivity, title: CharSequence, items: List<Pair<String, () -> Unit>>) {
        AlertDialog.Builder(a).setTitle(title).setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }.show()
    }

    private fun choose(a: HomeActivity, title: Int, names: List<String>, now: Int, done: (Int) -> Unit) {
        AlertDialog.Builder(a).setTitle(title).setSingleChoiceItems(names.toTypedArray(), now) { w, i -> w.dismiss(); done(i) }.show()
    }

    fun tile(a: HomeActivity, row: Row, item: Item) {
        val p = a.prefs
        val keys = a.apps[row].orEmpty().map { it.key }
        fun shift(by: Int) { p.order(row, Model.move(keys, item.key, by)); a.follow(item.key, row); a.reload() }
        val at = keys.indexOf(item.key)
        val l = ArrayList<Pair<String, () -> Unit>>()
        l += a.getString(R.string.open) to { item.open() }
        val auto = p.auto == item.key
        if (item.key != "inputs") l += a.getString(if (auto) R.string.auto_off else R.string.auto_on) to { p.auto = if (auto) null else item.key; p.autoName = item.title }
        if (item.locked || p.pin != null) l += a.getString(if (item.locked) R.string.unlock else R.string.lock) to { p.lock(item.key, !item.locked); a.reload() }
        if (row == Row.INPUTS && item.icon != 0 && item.key !in arrayOf("inputs", "tuner")) l += a.getString(R.string.name) to { rename(a, item) }
        if (at > 0) { l += a.getString(R.string.move_left) to { shift(-1) }; l += a.getString(R.string.move_first) to { shift(-keys.size) } }
        if (at < keys.size - 1) l += a.getString(R.string.move_right) to { shift(1) }
        if (item.pkg != null) for (r in arrayOf(Row.WATCH, Row.TOOLS, Row.GAMES)) if (r != row)
            l += a.getString(R.string.move_to, a.getString(HomeActivity.TITLES.getValue(r))) to { p.rowOf(item.key, r); a.follow(item.key, r); a.reload() }
        l += a.getString(R.string.hide) to { p.hide(item.key, item.title); a.reload() }
        if (item.pkg == null) return menu(a, item.title, l)
        val pkg = Uri.parse("package:${item.pkg}")
        l += a.getString(R.string.app_info) to { a.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) }
        l += a.getString(R.string.uninstall) to { @Suppress("DEPRECATION") a.launch(Intent(Intent.ACTION_DELETE, pkg)) }
        menu(a, item.title, l)
    }

    /** Gotowe nazwy zamiast pisania pilotem. */
    private fun rename(a: HomeActivity, item: Item) {
        val names = listOf(a.getString(R.string.n_box), "PlayStation", "Xbox", "Nintendo Switch", a.getString(R.string.n_console), a.getString(R.string.n_pc), a.getString(R.string.n_disc), "Apple TV", "Chromecast", "Fire TV", a.getString(R.string.n_audio))
        menu(a, a.getString(R.string.name), listOf(a.getString(R.string.name_tv) to { a.prefs.name(item.key, null); a.reload() }) + names.map { n -> n to { a.prefs.name(item.key, n); a.reload() } })
    }

    private fun pin(a: HomeActivity) {
        val b = AlertDialog.Builder(a).setTitle(R.string.pin_lock).setMessage(R.string.pin_note).setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.pin_set) { _, _ -> Pin.setNew(a) { a.reload() } }
        if (a.prefs.pin != null) b.setNeutralButton(R.string.pin_off) { _, _ -> a.prefs.pin = null; a.prefs.sp.edit().remove("locked").apply(); a.reload() }
        b.show()
    }

    fun ownPhotos(a: HomeActivity) {
        if (!Photos.allowed(a)) return a.ask(Photos.permission, 21)
        if (Photos.list(a).isEmpty()) { android.widget.Toast.makeText(a, R.string.no_photos, android.widget.Toast.LENGTH_LONG).show(); return }
        a.prefs.wall = 3; a.walls.changed()
    }

    fun watchNext(a: HomeActivity) {
        if (!WatchNext.allowed(a)) return a.ask(WatchNext.PERMISSION, 22)
        a.prefs.next = true
        if (WatchNext.items(a, a.prefs) {}.isEmpty()) android.widget.Toast.makeText(a, R.string.continue_none, android.widget.Toast.LENGTH_LONG).show()
        a.reload()
    }

    /** Suwak u góry ekranu, bez przyciemnienia, żeby od razu było widać kafelki. */
    private fun glass(a: HomeActivity) {
        fun title() = "${a.getString(R.string.glass)}: ${a.prefs.glass}%"
        val m = a.px(24)
        val bar = SeekBar(a).apply { max = 10; keyProgressIncrement = 1; progress = a.prefs.glass / 10; contentDescription = a.getString(R.string.glass); setPadding(m, m / 2, m, m / 2) }
        val w = AlertDialog.Builder(a).setTitle(title()).setView(bar).setPositiveButton(android.R.string.ok, null).create()
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, v: Int, user: Boolean) { a.prefs.glass = v * 10; a.glass(); w.setTitle(title()) }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        bar.setOnKeyListener { _, code, e -> if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) { if (e.action == KeyEvent.ACTION_UP) w.dismiss(); true } else false }
        w.window?.apply { setGravity(Gravity.TOP); clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND) }
        w.show(); bar.requestFocus()
    }

    private fun language(a: HomeActivity) {
        val codes = listOf(null, "pl", "en", "de", "fr", "es", "it", "pt", "nl", "cs", "sk", "uk", "ru", "tr", "zh")
        val names = codes.map { c -> if (c == null) a.getString(R.string.language_system) else java.util.Locale(c).let { l -> l.getDisplayLanguage(l).replaceFirstChar { it.titlecase(l) } } }
        choose(a, R.string.language, names, codes.indexOf(a.prefs.lang)) { a.prefs.lang = codes[it]; a.restart() }
    }

    /** Miasto wpisuje się klawiaturą telewizora, a potem wybiera z listy, bo nazwy się powtarzają. */
    private fun city(a: HomeActivity) {
        val m = a.px(24)
        val edit = EditText(a).apply { setSingleLine(); setText(a.prefs.placeName); setSelection(text.length); hint = a.getString(R.string.city); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS; imeOptions = EditorInfo.IME_ACTION_SEARCH }
        val box = FrameLayout(a).apply { setPadding(m, m / 2, m, 0); addView(edit) }
        fun find() {
            val q = edit.text.toString().trim(); if (q.isEmpty()) return
            Thread {
                val l = Weather.find(a, q)
                a.runOnUiThread {
                    if (a.isFinishing || a.isDestroyed) return@runOnUiThread
                    if (l.isNullOrEmpty()) Toast.makeText(a, R.string.city_none, Toast.LENGTH_LONG).show()
                    else menu(a, a.getString(R.string.city), l.map { c -> (if (c.about.isEmpty()) c.name else "${c.name} – ${c.about}") to { a.prefs.place(c); a.weather.changed() } })
                }
            }.start()
        }
        val w = AlertDialog.Builder(a).setTitle(R.string.city).setView(box).setPositiveButton(R.string.search) { _, _ -> find() }.setNegativeButton(android.R.string.cancel, null).create()
        edit.setOnEditorActionListener { _, _, e -> if (e == null || e.action == KeyEvent.ACTION_DOWN) { w.dismiss(); find() }; true }
        w.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        w.show(); edit.requestFocus()
    }

    fun settings(a: HomeActivity) {
        val p = a.prefs
        val modes = listOf(a.getString(R.string.wall_photos), a.getString(R.string.wall_drawn), a.getString(R.string.wall_black), a.getString(R.string.wall_own))
        val sizes = listOf(120, 144, 176)
        val sizeNames = listOf(a.getString(R.string.small), a.getString(R.string.medium), a.getString(R.string.large))
        val times = listOf(5, 15, 60, 1440)
        val timeNames = listOf(a.getString(R.string.min_5), a.getString(R.string.min_15), a.getString(R.string.hour_1), a.getString(R.string.day_1))
        val l = ArrayList<Pair<String, () -> Unit>>()
        l += "${a.getString(R.string.wallpaper)}: ${modes[p.wall]}" to { choose(a, R.string.wallpaper, modes, p.wall) { if (it == 3) ownPhotos(a) else { p.wall = it; a.walls.changed() } } }
        if (p.wall != 2) {
            l += "${a.getString(R.string.wall_every)}: ${timeNames.getOrElse(times.indexOf(p.minutes)) { "" }}" to { choose(a, R.string.wall_every, timeNames, times.indexOf(p.minutes)) { p.minutes = times[it]; a.walls.changed() } }
            l += a.getString(R.string.wall_next) to { a.walls.next() }
        }
        l += "${a.getString(R.string.tile_size)}: ${sizeNames.getOrElse(sizes.indexOf(p.tile)) { "" }}" to { choose(a, R.string.tile_size, sizeNames, sizes.indexOf(p.tile)) { p.tile = sizes[it]; a.reload() } }
        val looks = listOf(a.getString(R.string.look_banner), a.getString(R.string.look_icon))
        l += "${a.getString(R.string.look)}: ${looks[if (p.icons) 1 else 0]}" to { choose(a, R.string.look, looks, if (p.icons) 1 else 0) { p.icons = it == 1; a.reload() } }
        l += "${a.getString(R.string.glass)}: ${p.glass}%" to { glass(a) }
        l += "${a.getString(R.string.frost)}: ${a.getString(if (p.frost) R.string.on else R.string.off)}" to { p.frost = !p.frost; a.walls.again() }
        l += "${a.getString(R.string.auto_is)}: ${if (p.auto == null) a.getString(R.string.auto_none) else p.autoName}" to {
            val b = AlertDialog.Builder(a).setTitle(R.string.auto_is).setMessage(R.string.auto_how).setPositiveButton(android.R.string.ok, null)
            if (p.auto != null) b.setNeutralButton(R.string.auto_off) { _, _ -> p.auto = null }
            b.show()
        }
        l += "${a.getString(R.string.pin_lock)}: ${a.getString(if (p.pin != null) R.string.on else R.string.off)}" to { pin(a) }
        if (android.os.Build.VERSION.SDK_INT >= 26) l += "${a.getString(R.string.row_continue)}: ${a.getString(if (p.next) R.string.on else R.string.off)}" to { if (p.next) { p.next = false; a.reload() } else watchNext(a) }
        val rest = listOf(0, 3, 10); val restNames = listOf(a.getString(R.string.never), a.getString(R.string.min_3), a.getString(R.string.min_10))
        l += "${a.getString(R.string.idle)}: ${restNames.getOrElse(rest.indexOf(p.idle)) { "" }}" to { choose(a, R.string.idle, restNames, rest.indexOf(p.idle)) { p.idle = rest[it]; a.awake() } }
        l += "${a.getString(R.string.weather)}: ${if (p.spot == null) a.getString(R.string.off) else p.placeName}" to {
            if (p.spot == null) city(a) else menu(a, "${a.getString(R.string.weather)}: ${p.placeName}", listOf(a.getString(R.string.city) to { city(a) }, a.getString(R.string.weather_off) to { p.place(null); a.weather.changed() }))
        }
        l += "${a.getString(R.string.hello)}: ${a.getString(if (p.hello) R.string.on else R.string.off)}" to { p.hello = !p.hello }
        val hidden = p.hiddenNames()
        if (hidden.isNotEmpty()) l += "${a.getString(R.string.hidden)}: ${hidden.size}" to {
            menu(a, a.getString(R.string.hidden_pick), hidden.map { (k, n) -> n to { p.show(k); a.reload() } })
        }
        l += a.getString(R.string.home_button) to { homeButton(a) }
        l += a.getString(R.string.backup_save) to { Backup.save(a, p) }
        l += a.getString(R.string.backup_load) to { Backup.load(a, p) { a.restart() } }
        l += a.getString(R.string.language) to { language(a) }
        l += a.getString(R.string.feedback) to {
            val u = "https://pakersoft.com/feedback/index.html#app=launcher&version=${BuildConfig.VERSION_NAME}&platform=Android&lang=${if (java.util.Locale.getDefault().language == "pl") "pl" else "en"}"
            try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (e: Exception) { android.widget.Toast.makeText(a, "pakersoft@gmail.com", android.widget.Toast.LENGTH_LONG).show() }
        }
        l += a.getString(R.string.reset) to {
            AlertDialog.Builder(a).setMessage(R.string.reset_ask).setPositiveButton(R.string.reset) { _, _ -> p.resetLayout(); a.reload() }.setNegativeButton(android.R.string.cancel, null).show()
        }
        l += a.getString(R.string.up_check) to { a.update.check(true) }
        l += a.getString(R.string.about) to {
            AlertDialog.Builder(a).setTitle("${a.getString(R.string.app_name)} ${BuildConfig.VERSION_NAME}").setMessage(a.getString(R.string.about_text) + "\n\n${a.getString(R.string.weather)}: MET Norway (CC BY 4.0), Wikipedia").setPositiveButton(android.R.string.ok, null).show()
        }
        menu(a, a.getString(R.string.launcher_settings), l)
    }

    /** Dwa sposoby na przycisk Home: zwykły (ekran główny Androida) i przez usługę ułatwień dostępu, gdy telewizor nie pozwala na pierwszy. */
    fun homeButton(a: HomeActivity, refused: Boolean = false): AlertDialog {
        val home = HomeActivity.isHome(a); val key = HomeKey.enabled(a)
        val b = AlertDialog.Builder(a).setTitle(R.string.home_button)
        if (home || key) b.setMessage(R.string.home_ok).setPositiveButton(android.R.string.ok, null)
        else if (refused) {
            return b.setMessage(R.string.home_refused).setPositiveButton(R.string.home_access) { _, _ -> a.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }.setNegativeButton(R.string.later, null).show()
        } else b.setMessage(R.string.home_text).setPositiveButton(R.string.home_default) { _, _ -> askDefault(a) }.setNegativeButton(R.string.later, null)
        if (!home && !key) b.setNeutralButton(R.string.home_access) { _, _ -> a.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        return b.show()
    }

    @Suppress("DEPRECATION")
    private fun askDefault(a: HomeActivity) {
        if (Build.VERSION.SDK_INT >= 29) {
            val r = a.getSystemService(RoleManager::class.java)
            if (r != null && r.isRoleAvailable(RoleManager.ROLE_HOME)) {
                val i = r.createRequestRoleIntent(RoleManager.ROLE_HOME)
                if (runCatching { a.startActivityForResult(i, 1) }.isSuccess) return
            }
        }
        if (runCatching { a.startActivityForResult(Intent(Settings.ACTION_HOME_SETTINGS), 1) }.isFailure) homeButton(a, true)
    }
}
