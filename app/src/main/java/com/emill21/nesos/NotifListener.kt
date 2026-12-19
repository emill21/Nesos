package com.emill21.nesos

import android.app.Notification
import android.app.NotificationManager
import android.graphics.Bitmap
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Receives notifications (for the pop-down cards and live activities) and gives
 * the island permission to see what's playing (MediaSessionManager requires a listener).
 */
class NotifListener : NotificationListenerService() {

    private val alerted = HashSet<String>()
    private val liveKeys = HashSet<String>()

    override fun onListenerConnected() {
        IslandBus.listenerConnected()
        // Pick up timers / calls / downloads that were already running.
        try {
            activeNotifications?.forEach { if (it.isOngoing) handleLive(it) }
        } catch (_: Exception) {
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        alerted.remove(sbn.key)
        if (liveKeys.remove(sbn.key)) IslandBus.liveRemoved(sbn.key)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        try {
            if (sbn.isOngoing) handleLive(sbn) else handle(sbn, rankingMap)
        } catch (_: Throwable) {
            // Never let one odd notification crash the listener.
        }
    }

    private fun iconSize() = (resources.displayMetrics.density * 48).toInt()

    private fun appInfo(pkg: String): Pair<String, Bitmap?> {
        val pm = packageManager
        val name = try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            pkg
        }
        val icon = try {
            pm.getApplicationIcon(pkg).toSquareBitmap(iconSize())
        } catch (_: Exception) {
            null
        }
        return name to icon
    }

    private fun handleLive(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        val ex = n.extras
        if (ex.containsKey(Notification.EXTRA_MEDIA_SESSION)) return

        val chrono = ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
        val max = ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val prog = ex.getInt(Notification.EXTRA_PROGRESS, 0)
        val indeterminate = ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
        val wantTimer = chrono && Prefs.bool(this, Prefs.LIVE_TIMERS)
        val wantProgress = !chrono && (max > 0 || indeterminate) && Prefs.bool(this, Prefs.LIVE_PROGRESS)

        if (!wantTimer && !wantProgress) {
            if (liveKeys.remove(sbn.key)) IslandBus.liveRemoved(sbn.key)
            return
        }
        if (sbn.packageName in Prefs.set(this, Prefs.EXCLUDED)) return

        val (appName, icon) = appInfo(sbn.packageName)
        val title = (ex.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim().orEmpty()
        liveKeys.add(sbn.key)
        IslandBus.postLive(
            LiveActivity(
                key = sbn.key,
                pkg = sbn.packageName,
                appName = appName,
                title = title.ifEmpty { appName },
                icon = icon,
                base = n.`when`,
                countDown = ex.getBoolean("android.chronometerCountDown"),
                isTimer = wantTimer,
                isCall = n.category == Notification.CATEGORY_CALL,
                progress = prog,
                progressMax = max,
                indeterminate = indeterminate,
                intent = n.contentIntent,
            )
        )
    }

    private fun handle(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        if (!Prefs.bool(this, Prefs.NOTIFICATIONS) || !Prefs.bool(this, Prefs.ENABLED)) return
        if (sbn.packageName == packageName) return
        if (sbn.packageName in Prefs.set(this, Prefs.EXCLUDED)) return
        val n = sbn.notification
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
                val minImportance = if (Prefs.bool(this, Prefs.NOTIF_SILENT))
                    NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_DEFAULT
                if (ranking.importance < minImportance) return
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

        val (appName, appIcon) = appInfo(sbn.packageName)
        val large: Bitmap? = if (!Prefs.bool(this, Prefs.NOTIF_AVATARS)) null else try {
            n.getLargeIcon()?.loadDrawable(this)?.toSquareBitmap(iconSize())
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
