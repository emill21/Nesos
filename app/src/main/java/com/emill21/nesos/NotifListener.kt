package com.emill21.nesos

import android.app.Notification
import android.app.NotificationManager
import android.graphics.Bitmap
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Receives notifications (for the pop-down cards) and gives the island
 * permission to see what's playing (MediaSessionManager requires a listener).
 */
class NotifListener : NotificationListenerService() {

    private val alerted = HashSet<String>()

    override fun onListenerConnected() {
        IslandBus.listenerConnected()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        alerted.remove(sbn.key)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        try {
            handle(sbn, rankingMap)
        } catch (_: Throwable) {
            // Never let one odd notification crash the listener.
        }
    }

    private fun handle(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        if (!Prefs.bool(this, Prefs.NOTIFICATIONS) || !Prefs.bool(this, Prefs.ENABLED)) return
        if (sbn.packageName == packageName) return
        if (sbn.packageName in Prefs.set(this, Prefs.EXCLUDED)) return
        val n = sbn.notification
        if (sbn.isOngoing) return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        when (n.category) {
            Notification.CATEGORY_TRANSPORT,
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_SYSTEM -> return
        }
        if (n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return

        if (rankingMap != null) {
            val ranking = Ranking()
            if (rankingMap.getRanking(sbn.key, ranking)) {
                if (ranking.importance < NotificationManager.IMPORTANCE_DEFAULT) return
                if (ranking.isSuspended) return
                if (Prefs.bool(this, Prefs.RESPECT_DND) && !ranking.matchesInterruptionFilter()) return
            }
        }

        val firstTime = alerted.add(sbn.key)
        if (!firstTime && n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0) return

        val ex = n.extras
        val title = (ex.getCharSequence(Notification.EXTRA_TITLE)
            ?: ex.getCharSequence(Notification.EXTRA_TITLE_BIG))?.toString()?.trim().orEmpty()
        val rawText = (ex.getCharSequence(Notification.EXTRA_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString()?.trim()
            ?.replace('\n', ' ').orEmpty()
        val text = if (Prefs.bool(this, Prefs.NOTIF_TEXT)) rawText else ""
        if (title.isEmpty() && rawText.isEmpty()) return

        val pm = packageManager
        val appName = try {
            pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (_: Exception) {
            sbn.packageName
        }
        val size = (resources.displayMetrics.density * 48).toInt()
        val appIcon: Bitmap? = try {
            pm.getApplicationIcon(sbn.packageName).toSquareBitmap(size)
        } catch (_: Exception) {
            null
        }
        val large: Bitmap? = try {
            n.getLargeIcon()?.loadDrawable(this)?.toSquareBitmap(size)
        } catch (_: Exception) {
            null
        }

        IslandBus.postNotification(
            NotifInfo(
                key = sbn.key,
                pkg = sbn.packageName,
                appName = appName,
                title = title.ifEmpty { appName },
                text = text,
                icon = large ?: appIcon,
                appIcon = appIcon,
                iconIsAvatar = large != null,
                intent = n.contentIntent,
            )
        )
    }
}
