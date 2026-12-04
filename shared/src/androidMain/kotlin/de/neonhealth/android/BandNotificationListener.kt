package de.neonhealth.android

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import de.neonhealth.AppContainer

/**
 * Leitet Handy-Benachrichtigungen ans Band weiter.
 * Anrufe werden an der Benachrichtigungs-Kategorie „call“ erkannt (keine Telefon-Berechtigung nötig).
 */
class BandNotificationListener : NotificationListenerService() {

    private val activeCalls = HashSet<String>()

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!AppContainer.isReady) return
        val app = AppContainer.instance
        val hooks = app.hooks as? AndroidHooks ?: return
        if (!hooks.isHuaweiBand() || !hooks.huawei.isReady) return
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        val s = app.store.settings.value
        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()

        if (n.category == Notification.CATEGORY_CALL) {
            if (s.notifyCalls && activeCalls.add(sbn.key)) hooks.huawei.sendCall(title, text, incoming = true)
            return
        }
        if (sbn.isOngoing || (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (sbn.packageName !in s.notifyApps) return
        val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }
            .getOrDefault(sbn.packageName)
        hooks.huawei.sendNotification(sbn.packageName, label, title, text)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (activeCalls.remove(sbn.key) && AppContainer.isReady) {
            (AppContainer.instance.hooks as? AndroidHooks)?.huawei?.sendCall(null, null, incoming = false)
        }
    }
}
