package io.github.jkusa87art.launcher

import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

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
        if (at > 0) { l += a.getString(R.string.move_left) to { shift(-1) }; l += a.getString(R.string.move_first) to { shift(-keys.size) } }
        if (at < keys.size - 1) l += a.getString(R.string.move_right) to { shift(1) }
        for (r in arrayOf(Row.WATCH, Row.TOOLS, Row.GAMES)) if (r != row)
            l += a.getString(R.string.move_to, a.getString(HomeActivity.TITLES.getValue(r))) to { p.rowOf(item.key, r); a.follow(item.key, r); a.reload() }
        l += a.getString(R.string.hide) to { p.hidden = p.hidden + item.key; a.reload() }
        val pkg = Uri.parse("package:${item.pkg}")
        l += a.getString(R.string.app_info) to { a.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) }
        l += a.getString(R.string.uninstall) to { @Suppress("DEPRECATION") a.launch(Intent(Intent.ACTION_DELETE, pkg)) }
        menu(a, item.title, l)
    }

    fun settings(a: HomeActivity) {
        val p = a.prefs
        val modes = listOf(a.getString(R.string.wall_photos), a.getString(R.string.wall_drawn), a.getString(R.string.wall_black))
        val sizes = listOf(120, 144, 176)
        val sizeNames = listOf(a.getString(R.string.small), a.getString(R.string.medium), a.getString(R.string.large))
        val times = listOf(5, 15, 60, 1440)
        val timeNames = listOf(a.getString(R.string.min_5), a.getString(R.string.min_15), a.getString(R.string.hour_1), a.getString(R.string.day_1))
        val l = ArrayList<Pair<String, () -> Unit>>()
        l += "${a.getString(R.string.wallpaper)}: ${modes[p.wall]}" to { choose(a, R.string.wallpaper, modes, p.wall) { p.wall = it; a.walls.changed() } }
        if (p.wall != 2) {
            l += "${a.getString(R.string.wall_every)}: ${timeNames.getOrElse(times.indexOf(p.minutes)) { "" }}" to { choose(a, R.string.wall_every, timeNames, times.indexOf(p.minutes)) { p.minutes = times[it]; a.walls.changed() } }
            l += a.getString(R.string.wall_next) to { a.walls.next() }
        }
        l += "${a.getString(R.string.tile_size)}: ${sizeNames.getOrElse(sizes.indexOf(p.tile)) { "" }}" to { choose(a, R.string.tile_size, sizeNames, sizes.indexOf(p.tile)) { p.tile = sizes[it]; a.reload() } }
        val hidden = Items.hiddenNames(a, p)
        if (hidden.isNotEmpty()) l += "${a.getString(R.string.hidden)}: ${hidden.size}" to {
            menu(a, a.getString(R.string.hidden_pick), hidden.map { (k, n) -> n to { p.hidden = p.hidden - k; a.reload() } })
        }
        l += a.getString(R.string.home_button) to { homeButton(a) }
        l += a.getString(R.string.reset) to {
            AlertDialog.Builder(a).setMessage(R.string.reset_ask).setPositiveButton(R.string.reset) { _, _ -> p.resetLayout(); a.reload() }.setNegativeButton(android.R.string.cancel, null).show()
        }
        l += a.getString(R.string.about) to {
            AlertDialog.Builder(a).setTitle("${a.getString(R.string.app_name)} ${BuildConfig.VERSION_NAME}").setMessage(a.getString(R.string.about_text)).setPositiveButton(android.R.string.ok, null).show()
        }
        menu(a, a.getString(R.string.launcher_settings), l)
    }

    /** Dwa sposoby na przycisk Home: zwykły (ekran główny Androida) i przez usługę ułatwień dostępu, gdy telewizor nie pozwala na pierwszy. */
    fun homeButton(a: HomeActivity, refused: Boolean = false) {
        val home = HomeActivity.isHome(a); val key = HomeKey.enabled(a)
        val b = AlertDialog.Builder(a).setTitle(R.string.home_button)
        if (home || key) b.setMessage(R.string.home_ok).setPositiveButton(android.R.string.ok, null)
        else if (refused) {
            b.setMessage(R.string.home_refused).setPositiveButton(R.string.home_access) { _, _ -> a.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }.setNegativeButton(R.string.later, null).show()
            return
        } else b.setMessage(R.string.home_text).setPositiveButton(R.string.home_default) { _, _ -> askDefault(a) }.setNegativeButton(R.string.later, null)
        if (!home && !key) b.setNeutralButton(R.string.home_access) { _, _ -> a.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        b.show()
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
