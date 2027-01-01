package io.github.jkusa87art.launcher.phone

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Kropki powiadomień: tylko liczba powiadomień każdej aplikacji. Treści nie czyta, niczego nie zapisuje ani nie wysyła. */
@android.annotation.TargetApi(28)
class Dots : NotificationListenerService() {
    override fun onListenerConnected() = count()
    override fun onListenerDisconnected() { now = emptyMap(); changed?.invoke() }
    override fun onNotificationPosted(n: StatusBarNotification?) = count()
    override fun onNotificationRemoved(n: StatusBarNotification?) = count()

    private fun count() {
        val l = runCatching { activeNotifications }.getOrNull() ?: return
        now = l.filter { it.isClearable && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }.groupingBy { it.packageName }.eachCount()
        changed?.invoke()
    }

    companion object {
        @Volatile var now: Map<String, Int> = emptyMap(); private set
        var changed: (() -> Unit)? = null
        fun name(c: Context) = ComponentName(c, Dots::class.java)
        fun on(c: Context) = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners").orEmpty().split(':').any { ComponentName.unflattenFromString(it) == name(c) }
        /** W manifeście usługa jest wyłączona: na telewizorze i w aucie nie ma jej wcale. */
        fun allow(c: Context) = c.packageManager.setComponentEnabledSetting(name(c), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
    }
}
