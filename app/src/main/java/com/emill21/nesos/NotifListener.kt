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

    companion object {
        /** Shown in settings: whether hiding Android's timer chip worked. */
        @Volatile
        var chipStatus: String = "Start a timer to try it"

        /** The running listener, for Do Not Disturb from the toggles drawer. */
        @Volatile
        var instance: NotifListener? = null

        val CLOCK_APPS = setOf(
            "com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage",
            "com.oneplus.deskclock", "com.coloros.alarmclock", "com.android.alarmclock", "com.miui.clock",
        )
    }

    private val alerted = HashSet<String>()
    private val liveKeys = HashSet<String>()

    override fun onListenerDisconnected() {
        instance = null
        super.onListenerDisconnected()
    }

    override fun onListenerConnected() {
        instance = this
        IslandBus.onRefresh = { refresh(it) }
        IslandBus.listenerConnected()
        // Pick up timers / calls / downloads that were already running.
        try {
            activeNotifications?.forEach { if (it.isOngoing) handleLive(it) }
        } catch (_: Exception) {
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap?, reason: Int) {
        alerted.remove(sbn.key)
        if (reason == REASON_SNOOZED && sbn.key in snoozedByUs) return // still running, just tucked away
        snoozedByUs.remove(sbn.key)
        monoCache.remove(sbn.key)
        if (liveKeys.remove(sbn.key)) IslandBus.liveRemoved(sbn.key)
    }

    private val snoozedByUs = HashSet<String>()
    private val cantSnooze = HashSet<String>()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Android shows its own status-bar chip for running timers. Tucking the notification
     * away (snoozing it) until the timer ends hides that chip, so only the island shows it.
     */
    private fun tuckAway(key: String, untilWallMs: Long) {
        if (!Prefs.bool(this, Prefs.HIDE_SYSTEM_CHIP) || key in cantSnooze) return
        val dur = (untilWallMs - System.currentTimeMillis() + 2500L).coerceIn(5_000L, 6 * 3600_000L)
        try {
            snoozedByUs.add(key)
            snoozeNotification(key, dur)
            handler.postDelayed({
                val stillShowing = try {
                    activeNotifications?.any { it.key == key } == true
                } catch (_: Exception) {
                    false
                }
                if (stillShowing) {
                    cantSnooze.add(key)
                    snoozedByUs.remove(key)
                    chipStatus = "Android didn't let Nesos hide this app's timer chip"
                } else {
                    chipStatus = "Hiding Android's timer chip while a timer runs"
                }
            }, 600L)
        } catch (_: Exception) {
            snoozedByUs.remove(key)
            cantSnooze.add(key)
            chipStatus = "Android didn't let Nesos hide this app's timer chip"
        }
    }

    /**
     * After a button on a timer card: the clock app has changed its notification, but Android doesn't
     * announce changes to a tucked-away one, so look it up.
     */
    private fun refresh(key: String) {
        val since = System.currentTimeMillis()
        for (wait in longArrayOf(400L, 1300L)) handler.postDelayed({
            try {
                snoozedNotifications?.firstOrNull { it.key == key && it.postTime >= since - 200L }?.let { handleLive(it) }
            } catch (_: Throwable) {
            }
        }, wait)
    }

    /** What the app inside the custom notification layout is really showing. */
    private class ViewInfo(val chronoWallBase: Long, val chronoCountDown: Boolean, val texts: String)

    @Suppress("DEPRECATION")
    private fun inspectLayout(n: Notification): ViewInfo? {
        val candidates = ArrayList<android.widget.RemoteViews>()
        n.contentView?.let { candidates.add(it) }
        n.bigContentView?.let { candidates.add(it) }
        try {
            candidates.add(Notification.Builder.recoverBuilder(this, n).createContentView())
        } catch (_: Throwable) {
        }
        val texts = StringBuilder()
        for (rv in candidates) {
            val root = try {
                rv.apply(this, android.widget.FrameLayout(this))
            } catch (_: Throwable) {
                null
            } ?: continue
            var chrono: android.widget.Chronometer? = null
            val stack = ArrayDeque<android.view.View>()
            stack.add(root)
            while (stack.isNotEmpty()) {
                val v = stack.removeLast()
                if (v.visibility != android.view.View.VISIBLE) continue
                if (v is android.widget.Chronometer && chrono == null) chrono = v
                if (v is android.widget.TextView) texts.append(v.text).append("  ")
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) stack.add(v.getChildAt(i))
            }
            val ch = chrono
            if (ch != null) {
                val wall = System.currentTimeMillis() + (ch.base - android.os.SystemClock.elapsedRealtime())
                return ViewInfo(wall, ch.isCountDown, texts.toString())
            }
        }
        return ViewInfo(-1L, false, texts.toString())
    }

    private fun isPausedTimer(n: Notification, text: String): Boolean {
        if ("paused" in text) return true
        return n.actions?.any {
            val t = it.title?.toString()?.lowercase()?.trim() ?: ""
            t == "resume" || t == "start" || t == "continue"
        } == true
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        try {
            val ex = sbn.notification.extras
            val max = ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
            // Some apps don't mark a running download as ongoing, so look at the bar itself.
            val moving = max > 0 && ex.getInt(Notification.EXTRA_PROGRESS, 0) < max || ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
            if (sbn.isOngoing || moving || sbn.notification.category == Notification.CATEGORY_CALL) handleLive(sbn)
            else {
                // The same notification now says "done": its pill has nothing left to show.
                drop(sbn.key)
                handle(sbn, rankingMap)
            }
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

    private val clockApps = CLOCK_APPS
    private val timeRegex = Regex("""(?<![\d:])(\d{1,2}):(\d{2})(?::(\d{2}))?(?![\d:])""")

    /** Finds a time like 4:59 or 1:02:33 in the notification's text, in milliseconds. */
    private fun parseTime(text: String): Long? {
        val m = timeRegex.find(text) ?: return null
        val a = m.groupValues[1].toLong()
        val b = m.groupValues[2].toLong()
        val c = m.groupValues[3]
        val secs = if (c.isNotEmpty()) a * 3600 + b * 60 + c.toLong() else a * 60 + b
        return secs * 1000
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
        val clockish = sbn.packageName in clockApps || n.category == Notification.CATEGORY_ALARM ||
            n.category == "stopwatch" || n.category == Notification.CATEGORY_CALL

        val title = (ex.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim().orEmpty()
        if (handleSpecial(sbn, n, title, chrono)) return
        val allText = listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT, Notification.EXTRA_BIG_TEXT)
            .mapNotNull { ex.getCharSequence(it)?.toString() }
            .joinToString("  ")
        val lower = allText.lowercase()

        var isTimer = chrono
        var base = n.`when`
        var countDown = ex.getBoolean("android.chronometerCountDown")
        var frozen = -1L
        var unknown = false
        // "Upcoming alarm 7:00 AM" is a time of day, not a running timer.
        val timeOfDay = Regex("\\d\\s?(am|pm)\\b").containsMatchIn(lower) ||
            ("alarm" in lower && "timer" !in lower && "stopwatch" !in lower)
        if (!chrono && clockish && !timeOfDay && Prefs.bool(this, Prefs.LIVE_TIMERS)) {
            // Clock apps often draw their own countdown in a custom layout. Build that layout
            // here and read the real countdown out of it; fall back to the text.
            val info = inspectLayout(n)
            val texts = (allText + "  " + (info?.texts ?: "")).lowercase()
            val stopwatch = "stopwatch" in texts || n.category == "stopwatch"
            val paused = isPausedTimer(n, texts)
            isTimer = true
            val parsed = parseTime(texts)
            when {
                paused && parsed != null -> {
                    frozen = parsed
                    countDown = !stopwatch
                }
                info != null && info.chronoWallBase > 0 -> {
                    base = info.chronoWallBase
                    countDown = info.chronoCountDown || (!stopwatch && info.chronoWallBase > System.currentTimeMillis())
                }
                parsed != null -> {
                    countDown = !stopwatch && n.category != Notification.CATEGORY_CALL
                    val now = System.currentTimeMillis()
                    base = if (countDown) now + parsed else now - parsed
                }
                else -> unknown = true
            }
        }

        val wantTimer = isTimer && Prefs.bool(this, Prefs.LIVE_TIMERS)
        val wantProgress = !isTimer && (max > 0 || indeterminate) && Prefs.bool(this, Prefs.LIVE_PROGRESS)
        if (!wantTimer && !wantProgress) {
            if (liveKeys.remove(sbn.key)) IslandBus.liveRemoved(sbn.key)
            return
        }
        if (sbn.packageName in Prefs.set(this, Prefs.EXCLUDED)) return

        val (appName, icon) = appInfo(sbn.packageName)
        liveKeys.add(sbn.key)
        if (wantTimer && countDown && frozen < 0 && !unknown && base > System.currentTimeMillis() &&
            n.category != Notification.CATEGORY_CALL
        ) {
            tuckAway(sbn.key, base)
        }
        IslandBus.postLive(
            LiveActivity(
                key = sbn.key,
                pkg = sbn.packageName,
                appName = appName,
                title = when {
                    title.isNotEmpty() && title != appName -> title
                    "stopwatch" in lower -> "Stopwatch"
                    wantProgress -> appName
                    else -> "Timer"
                },
                icon = icon,
                mono = monoIcon(sbn.key, n),
                base = base,
                countDown = countDown,
                isTimer = wantTimer,
                isCall = n.category == Notification.CATEGORY_CALL,
                progress = prog,
                progressMax = max,
                indeterminate = indeterminate,
                intent = n.contentIntent,
                frozenMs = frozen,
                timeUnknown = unknown,
                detail = if (!wantProgress) "" else listOf(
                    Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT, Notification.EXTRA_BIG_TEXT, Notification.EXTRA_INFO_TEXT, Notification.EXTRA_TITLE,
                ).mapNotNull { ex.getCharSequence(it)?.toString()?.trim()?.ifEmpty { null } }.distinct().joinToString("  "),
                actions = actionsOf(n),
                item = if (wantTimer) Prefs.LIVE_TIMERS else Prefs.LIVE_PROGRESS,
            )
        )
    }

    private fun actionsOf(n: Notification): List<LiveAction> =
        n.actions?.mapNotNull { a -> a.actionIntent?.let { LiveAction(a.title?.toString() ?: "", it) } } ?: emptyList()

    private fun bigIcon(n: Notification): Bitmap? = try {
        n.getLargeIcon()?.loadDrawable(this)?.toSquareBitmap(iconSize())
    } catch (_: Exception) {
        null
    }

    private val monoCache = HashMap<String, Bitmap?>()

    /** The app's flat notification icon. The island tints it, so Tonal and Filled look like every other icon. */
    private fun monoIcon(key: String, n: Notification): Bitmap? = monoCache.getOrPut(key) {
        try {
            n.smallIcon?.loadDrawable(this)?.toSquareBitmap(iconSize())
        } catch (_: Exception) {
            null
        }
    }

    private fun drop(key: String) {
        monoCache.remove(key)
        if (liveKeys.remove(key)) IslandBus.liveRemoved(key)
    }

    /** Maps directions, phone calls and screen recordings. Returns true when handled. */
    private fun handleSpecial(sbn: StatusBarNotification, n: Notification, title: String, chrono: Boolean): Boolean {
        val ex = n.extras
        val text = (ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        val actions = actionsOf(n)
        val (appName, appIcon) = appInfo(sbn.packageName)

        // Turn-by-turn directions.
        if (sbn.packageName == "com.google.android.apps.maps" || n.category == "navigation") {
            if (!Prefs.bool(this, Prefs.LIVE_NAV)) {
                drop(sbn.key)
                return true
            }
            liveKeys.add(sbn.key)
            IslandBus.postLive(
                LiveActivity(
                    key = sbn.key, pkg = sbn.packageName, appName = appName,
                    title = title.ifEmpty { "Directions" }, icon = bigIcon(n) ?: appIcon,
                    base = 0L, countDown = false, isTimer = false, isCall = false,
                    progress = 0, progressMax = 0, indeterminate = false, intent = n.contentIntent,
                    isNav = true, subtitle = text, detail = listOf(Notification.EXTRA_SUB_TEXT, Notification.EXTRA_BIG_TEXT, Notification.EXTRA_INFO_TEXT, Notification.EXTRA_SUMMARY_TEXT)
                        .mapNotNull { ex.getCharSequence(it)?.toString()?.trim()?.ifEmpty { null } }.distinct().joinToString(" · "), actions = actions, item = Prefs.LIVE_NAV,
                )
            )
            return true
        }

        // Phone and video calls.
        if (n.category == Notification.CATEGORY_CALL) {
            if (!Prefs.bool(this, Prefs.LIVE_CALLS)) {
                drop(sbn.key)
                return true
            }
            val ringing = !chrono && actions.any {
                val t = it.title.lowercase()
                "answer" in t || "accept" in t
            }
            liveKeys.add(sbn.key)
            IslandBus.postLive(
                LiveActivity(
                    key = sbn.key, pkg = sbn.packageName, appName = appName,
                    title = title.ifEmpty { "Call" }, icon = bigIcon(n) ?: appIcon,
                    base = n.`when`, countDown = false, isTimer = chrono, isCall = true,
                    progress = 0, progressMax = 0, indeterminate = false, intent = n.contentIntent,
                    incoming = ringing, subtitle = text, actions = actions, item = Prefs.LIVE_CALLS,
                )
            )
            return true
        }

        // Screen recording (the system recorder or any app recording with a Stop button).
        val lower = (title + " " + text).lowercase()
        val hasStop = actions.any { it.title.lowercase().contains("stop") }
        if ("record" in lower && hasStop && "screen" in lower || (sbn.packageName == "com.android.systemui" && "record" in lower && hasStop)) {
            if (!Prefs.bool(this, Prefs.LIVE_RECORD)) {
                drop(sbn.key)
                return true
            }
            liveKeys.add(sbn.key)
            IslandBus.postLive(
                LiveActivity(
                    key = sbn.key, pkg = sbn.packageName, appName = appName,
                    title = "Recording", icon = appIcon,
                    base = n.`when`, countDown = false, isTimer = true, isCall = false,
                    progress = 0, progressMax = 0, indeterminate = false, intent = n.contentIntent,
                    isRecord = true, subtitle = text, actions = actions, item = Prefs.LIVE_RECORD,
                )
            )
            return true
        }
        return false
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
                actions = n.actions?.mapNotNull { act ->
                    val pi = act.actionIntent ?: return@mapNotNull null
                    val ri = act.remoteInputs?.firstOrNull { it.allowFreeFormInput }
                    NotifAction(act.title?.toString() ?: "", pi, ri)
                }?.take(3) ?: emptyList(),
                accent = accentFrom(appIcon),
            )
        )
    }
}
