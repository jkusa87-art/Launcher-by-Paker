package io.github.jkusa87art.launcher.phone

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlin.math.abs

/** Widżety innych aplikacji na ekranie głównym telefonu. */
@android.annotation.TargetApi(28)
class Widgets(private val a: PhoneActivity) {
    private class Host(c: Context) : AppWidgetHost(c, 7120) { override fun onCreateView(c: Context, id: Int, i: AppWidgetProviderInfo?): AppWidgetHostView = HostView(c) }
    private val host = Host(a.applicationContext)
    val manager: AppWidgetManager = AppWidgetManager.getInstance(a)
    private val dev = a.prefs.dev

    fun start() { runCatching { host.startListening() }.onFailure { Log.w("Launcher", "widżety: $it") } }
    fun stop() { runCatching { host.stopListening() } }

    fun all(): List<AppWidgetProviderInfo> = runCatching { manager.installedProviders }.getOrDefault(emptyList())

    /** Widok widżetu albo null, gdy jego aplikacji już nie ma. */
    fun view(id: Int, w: Int, h: Int): AppWidgetHostView? {
        val i = manager.getAppWidgetInfo(id) ?: return null
        return runCatching { host.createView(a, id, i).apply { setAppWidget(id, i); size(this, w, h) } }.onFailure { Log.w("Launcher", "widżet $id: $it") }.getOrNull()
    }
    @Suppress("DEPRECATION") fun size(v: AppWidgetHostView, w: Int, h: Int) = v.updateAppWidgetSize(null, w, h, w, h)
    fun drop(id: Int) = host.deleteAppWidgetId(id)

    fun add(i: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId(); dev.edit().putInt("newWidget", id).apply()
        if (manager.bindAppWidgetIdIfAllowed(id, i.provider)) return setUp(id)
        val ask = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, i.provider)
        @Suppress("DEPRECATION") if (runCatching { a.startActivityForResult(ask, BIND) }.isFailure) cancel()
    }

    private fun setUp(id: Int) {
        val i = manager.getAppWidgetInfo(id) ?: return cancel()
        val need = i.configure != null && !(Build.VERSION.SDK_INT >= 28 && i.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0 && i.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0)
        if (!need || runCatching { host.startAppWidgetConfigureActivityForResult(a, id, 0, SETUP, null) }.isFailure) done(id)
    }
    private fun done(id: Int) {
        dev.edit().remove("newWidget").apply()
        val i = manager.getAppWidgetInfo(id) ?: return
        val d = a.resources.displayMetrics.density
        a.prefs.widgets = a.prefs.widgets + (id to (i.minHeight / d).toInt().coerceIn(64, 420)); a.build()
    }
    private fun cancel() { val id = dev.getInt("newWidget", -1); dev.edit().remove("newWidget").apply(); if (id >= 0) host.deleteAppWidgetId(id) }

    fun result(code: Int, ok: Boolean) { val id = dev.getInt("newWidget", -1); if (id < 0) return; if (!ok) cancel() else if (code == BIND) setUp(id) else done(id) }

    companion object { const val BIND = 31; const val SETUP = 32 }
}

/** Widżet sam obsługuje dotyk, więc przytrzymanie wykrywamy, zanim do niego trafi. */
@android.annotation.TargetApi(28)
class HostView(c: Context) : AppWidgetHostView(c) {
    private var x = 0f; private var y = 0f; private var held = false
    private val slop = ViewConfiguration.get(c).scaledTouchSlop
    private val hold = Runnable { held = true; performLongClick() }
    private fun watch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { held = false; x = e.x; y = e.y; removeCallbacks(hold); postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong()) }
            MotionEvent.ACTION_MOVE -> if (abs(e.x - x) > slop || abs(e.y - y) > slop) removeCallbacks(hold)
            else -> removeCallbacks(hold)
        }
    }
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean { watch(e); return held }
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { if (e.actionMasked != MotionEvent.ACTION_DOWN) watch(e); return true }
    override fun onDetachedFromWindow() { removeCallbacks(hold); super.onDetachedFromWindow() }
}
