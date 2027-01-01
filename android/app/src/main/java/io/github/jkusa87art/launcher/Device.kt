package io.github.jkusa87art.launcher

import android.annotation.TargetApi
import android.app.Activity
import android.app.AppComponentFactory
import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.view.Display
import android.view.Surface
import io.github.jkusa87art.launcher.car.CarActivity
import io.github.jkusa87art.launcher.phone.PhoneActivity

/** Rodzaj urządzenia: od niego zależy, który ekran główny się pokaże. */
enum class Kind { TV, CAR, PHONE }

object Device {
    const val OLD_CAR = "io.github.jkusa87art.carlauncher"
    lateinit var app: Context

    private fun sp(c: Context) = Prefs(c).dev
    fun saved(c: Context): Kind? = sp(c).getString("kind", null)?.let { n -> Kind.entries.firstOrNull { it.name == n } } ?: if (sp(c).getBoolean("tv", false)) Kind.TV else null
    fun save(c: Context, k: Kind) { sp(c).edit().putString("kind", k.name).commit() }

    /** Ekran telefonu i samochodu powstaje w [Factory], a ta działa od Androida 9. */
    val all: Boolean get() = Build.VERSION.SDK_INT >= 28
    fun kind(c: Context): Kind = if (!all) Kind.TV else saved(c) ?: guess(c)

    fun isTv(c: Context): Boolean {
        val p = c.packageManager
        return (c.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            p.hasSystemFeature(PackageManager.FEATURE_LEANBACK) || !p.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    }

    /** Tak samo rozpoznaje Menedżer Paker: telefon i tablet mają baterię i czujnik ruchu, a radio i przystawka do radia zwykle nie. */
    private fun guess(c: Context): Kind {
        val p = c.packageManager
        if (isTv(c)) return Kind.TV
        if (p.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE) || oldCar(c) || (c.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).currentModeType == Configuration.UI_MODE_TYPE_CAR) return Kind.CAR
        if (p.hasSystemFeature("org.chromium.arc")) return Kind.PHONE
        if (wide(c) && c.resources.configuration.smallestScreenWidthDp < 600) return Kind.CAR // niski ekran ułożony na stałe poziomo ma radio, nie telefon
        val battery = runCatching { c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) }.getOrNull() ?: true
        return if (battery && p.hasSystemFeature(PackageManager.FEATURE_SENSOR_ACCELEROMETER)) Kind.PHONE else Kind.CAR
    }

    /** Czy ekran tego urządzenia jest z natury poziomy (bez względu na to, jak teraz jest obrócony). */
    fun wide(c: Context): Boolean {
        val v = (c.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY) ?: return false
        @Suppress("DEPRECATION") val p = Point().also(v::getRealSize)
        return (p.x > p.y) == (v.rotation == Surface.ROTATION_0 || v.rotation == Surface.ROTATION_180)
    }

    /** Poprzedni, osobny Launcher do samochodu. */
    fun oldCar(c: Context) = runCatching { c.packageManager.getPackageInfo(OLD_CAR, 0) }.isSuccess
}

class App : Application() {
    override fun attachBaseContext(c: Context) { super.attachBaseContext(c); Device.app = this }
}

/** Jedna nazwa ekranu głównego dla Androida, a w środku ekran właściwy dla urządzenia. Dzięki temu po zmianie rodzaju urządzenia program zostaje domyślny. */
@TargetApi(28)
class Factory : AppComponentFactory() {
    override fun instantiateActivity(cl: ClassLoader, name: String, intent: Intent?): Activity {
        if (name != "io.github.jkusa87art.launcher.HomeActivity") return super.instantiateActivity(cl, name, intent)
        if (BuildConfig.DEBUG) intent?.getStringExtra("kind")?.let { Device.save(Device.app, Kind.valueOf(it)) } // próby na emulatorze
        return when (Device.kind(Device.app)) { Kind.PHONE -> PhoneActivity(); Kind.CAR -> CarActivity(); Kind.TV -> HomeActivity() }
    }
}
