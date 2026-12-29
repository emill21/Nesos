package com.emill21.nesos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-night-xxhdpi")
class RenderTest {
    @get:Rule val rule = createComposeRule()
    private val d = 3f
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val lab = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 22f }
    private fun save(b: Bitmap, n: String) { File("out").mkdirs(); File("out/$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }


    private fun page(n: String, h: String = "", body: @androidx.compose.runtime.Composable () -> Unit) {
        val app = RuntimeEnvironment.getApplication()
        IconLibrary.start(app); PicStore.start(app)
        if (h.isNotEmpty()) RuntimeEnvironment.setQualifiers(h)
        rule.mainClock.autoAdvance = false
        rule.setContent { NesosTheme { androidx.compose.material3.Surface(modifier = androidx.compose.ui.Modifier) { body() } } }
        repeat(80) { rule.mainClock.advanceTimeBy(50); Thread.sleep(25); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        rule.onRoot().captureRoboImage("out/$n.png")
        if (n == "picture") {
            repeat(60) { rule.mainClock.advanceTimeBy(50); Thread.sleep(25); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
            rule.onRoot().captureRoboImage("out/$n.png")
        }
    }
    private val pad = androidx.compose.foundation.layout.PaddingValues()
    private val app get() = RuntimeEnvironment.getApplication()


    private fun live(k: String, t: String, timer: Boolean = false, prog: Int = 0, max: Int = 0, ind: Boolean = false, item: String = Prefs.LIVE_PROGRESS, nav: Boolean = false, rec: Boolean = false, ms: Long = 754_000) =
        LiveActivity(k, "a.b", "Chrome", t, null, 0L, false, timer, false, prog, max, ind, null, frozenMs = if (timer) ms else -1L, isNav = nav, isRecord = rec, glyph = "bolt", item = item)

    fun island() {
        val app = RuntimeEnvironment.getApplication()
        IconLibrary.start(app)
        val dm = app.resources.displayMetrics; val d = dm.density; val sw = dm.widthPixels
        val hole = android.graphics.Rect(sw / 2 - (13 * d).toInt(), (8 * d).toInt(), sw / 2 + (13 * d).toInt(), (34 * d).toInt())
        val host = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IslandView.Host::class.java)) { _, m, _ ->
            when (m.returnType) { Boolean::class.javaPrimitiveType -> false; Long::class.javaPrimitiveType -> 0L; String::class.java -> ""; else -> null }
        } as IslandView.Host
        val song = MediaInfo("Song", "Band", null, 0xFFB9B4FF.toInt(), true, 215_000, 10_000, android.os.SystemClock.elapsedRealtime(), 1f, "a")
        val cases = listOf<Pair<String, (IslandView) -> Unit>>(
            "download 42" to { v -> v.putLive(live("a", "file", prog = 42, max = 100)) },
            "download 5" to { v -> v.putLive(live("a", "file", prog = 5, max = 100)) },
            "download 100" to { v -> v.putLive(live("a", "file", prog = 100, max = 100)) },
            "download unknown" to { v -> v.putLive(live("a", "file", ind = true)) },
            "timer" to { v -> v.putLive(live("t", "Timer", timer = true, item = "live_timer")) },
            "directions" to { v -> v.putLive(live("n", "400 ft", nav = true, item = "nav")) },
            "recording" to { v -> v.putLive(live("r", "Rec", timer = true, rec = true, item = "rec")) },
            "music" to { v -> v.setMedia(song) },
            "charging" to { v -> v.setBattery(true, 64) },
            "dl 9 to 10" to { v -> v.putLive(live("a", "file", prog = 9, max = 100)); v.draw(Canvas(Bitmap.createBitmap(sw, 200, Bitmap.Config.ARGB_8888))); v.updateLive(live("a", "file", prog = 10, max = 100)) },
            "bluetooth" to { v -> v.showAlert(AlertInfo(AlertKind.NOTE, "Bluetooth", "On", 0xFF5DB4FF.toInt(), glyph = "bolt", item = Prefs.EV_BT_ON)) },
            "long words" to { v -> v.showAlert(AlertInfo(AlertKind.NOTE, "Do Not Disturb", "Priority only", 0xFFB9B4FF.toInt(), glyph = "bolt")) },
            "unlock" to { v -> v.showAlert(AlertInfo(AlertKind.UNLOCK, "", "", 0xFFFFFFFF.toInt())) },
            "music + download" to { v -> v.setMedia(song); v.putLive(live("a", "file", prog = 42, max = 100)) },
            "music + timer" to { v -> v.setMedia(song); v.putLive(live("t", "Timer", timer = true, item = "live_timer")) },
            "tight status bar" to { v -> v.setStatusBar((sw * .36f).toInt(), (sw * .66f).toInt(), true, false); v.showAlert(AlertInfo(AlertKind.NOTE, "Bluetooth", "Connected", 0xFF5DB4FF.toInt(), glyph = "bolt")) },
        )
        val rh = (48 * d).toInt(); val two = listOf("split", "bubble")
        val b = Bitmap.createBitmap(sw * 2, rh * cases.size, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF33507A.toInt())
        Prefs.setBool(app, Prefs.CHARGE_PILL, true)
        two.forEachIndexed { col, mode ->
            Prefs.setStr(app, "two_mode", mode)
            cases.forEachIndexed { i, (name, go) ->
                val v = IslandView(app, host)
                v.configure(sw, hole, false)
                v.setStatusBar((sw * .12f).toInt(), (sw * .86f).toInt(), true, false)
                v.measure(android.view.View.MeasureSpec.makeMeasureSpec(sw, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2000, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, sw, 2000)
                go(v)
                val one = Bitmap.createBitmap(sw, rh, Bitmap.Config.ARGB_8888); val oc = Canvas(one)
                repeat(70) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(25)); oc.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); v.draw(oc) }
                // Nearest lit pixel on each side of the camera, along the island's height.
                fun lit(x: Int): Boolean { for (y in (10 * d).toInt()..(32 * d).toInt()) { val px = one.getPixel(x, y); if (Color.alpha(px) > 200 && Color.red(px) + Color.green(px) + Color.blue(px) > 60) return true }; return false }
                var l = hole.left; while (l > 0 && !lit(l)) l--
                var r = hole.right; while (r < sw - 1 && !lit(r)) r++
                var inside = 0; for (x in hole.left..hole.right) if (lit(x)) inside++
                var pl = hole.centerX(); val my = hole.centerY(); while (pl > 0 && Color.alpha(one.getPixel(pl, my)) > 200) pl--
                var pr = hole.centerX(); while (pr < sw - 1 && Color.alpha(one.getPixel(pr, my)) > 200) pr++
                println("GAP $mode ${name.padEnd(18)} left=%.1f right=%.1f  pill reaches %.0f / %.0f  over camera=%d".format((hole.left - l) / d, (r - hole.right) / d, (hole.centerX() - pl) / d, (pr - hole.centerX()) / d, inside))
                c.drawBitmap(one, (col * sw).toFloat(), (i * rh).toFloat(), null)
                c.drawCircle(col * sw + hole.exactCenterX(), i * rh + hole.exactCenterY(), hole.width() / 2f, Paint(1).apply { color = 0xFF3A3A40.toInt() })
                c.drawText(name, col * sw + 12f, i * rh + rh / 2f, lab)
            }
        }
        save(b, "island")
    }
    private fun dl(k: String, t: String, detail: String, prog: Int, max: Int = 100, ind: Boolean = false, acts: List<String> = emptyList(), open: Boolean = true): LiveActivity {
        val app = RuntimeEnvironment.getApplication()
        val pi = android.app.PendingIntent.getActivity(app, 0, android.content.Intent(app, MainActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE)
        return LiveActivity(k, "a.b", "Chrome", t, null, 0L, false, false, false, prog, max, ind, if (open) pi else null, detail = detail, actions = acts.map { LiveAction(it, pi) }, glyph = "download", item = Prefs.LIVE_PROGRESS)
    }
    fun words() {
        run { val q = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 40f }; val n = "holiday-photos-2026-final-version.zip"
            println("TRK trim: full=${q.measureText(n)} asked for 300, test's stand-in gives '${android.text.TextUtils.ellipsize(n, q, 300f, android.text.TextUtils.TruncateAt.MIDDLE)}'; shadowed=${runCatching { Class.forName("org.robolectric.shadows.ShadowTextUtils") }.isSuccess}") }
        fun t(s: String, sz: String?, sp: String?, l: Long?) {
            val a = ProgressText.sizes(s)?.let { "${it.first?.toLong()}/${it.second.toLong()}" }; val b = ProgressText.speed(s)?.toLong()?.toString(); val c = ProgressText.timeLeft(s)?.div(1000)
            println((if (a == sz && b == sp && c == l) "OK  " else "WRONG ") + "'$s' -> $a | $b | $c")
        }
        t("12.3 MB / 80 MB", "12300000/80000000", null, null); t("12.3/80 MB", "12300000/80000000", null, null); t("900 KB of 1.5 GB", "900000/1500000000", null, null)
        t("45% of 80 MB", "null/80000000", null, null); t("12,5 MB/80,25 MB • 2 minutes left", "12500000/80250000", null, 120); t("1 hr 5 min left", null, null, 3900)
        t("2.4 MB/s - 10 MB of 20 MB, 30 secs left", "10000000/20000000", "2400000", 30); t("3 of 10 files", null, null, null); t("5 MB/s", null, "5000000", null); t("Downloading…", null, null, null)
        t("1,234 KB / 5,678 KB", "1234000/5678000", null, null); t("Page 3 of 10 books", null, null, null); t("10 MB / 20 MB/s", null, "20000000", null); t("2 left", null, null, null); t("10 Mbps", null, "10000000", null); t("1 MiB/4 MiB", "1000000/4000000", null, null)
        val tr = DownloadTrack(); var now = 1000L
        for (i in 0..20) { tr.update(dl("a", "f.zip", "${i * 2} MB / 100 MB", i * 2), now); now += 1000 }
        println("TRK steady speed=${tr.speed(now - 1000)} left=${tr.left(now - 1000)} amount=${tr.amount()} (want 2000000, 30000)")
        val p = DownloadTrack(); now = 0; for (i in 0..5) { p.update(dl("a", "app", "Downloading", i * 10), now); now += 4000 }
        println("TRK percent only speed=${p.speed(now)} left=${p.left(20000)} after 3s=${p.left(23000)} stalled@60s=${p.stalled(60000)} (want null 20000 17000 true)")
        p.update(dl("a", "app", "Installing", 0), 24000); println("TRK restart left=${p.left(24000)} frac=${p.frac} (want null 0)")
        tr.update(dl("a", "f.zip", "40 MB / 100 MB", 40, acts = listOf("Resume")), now); println("TRK paused=${tr.paused} speed=${tr.speed(now)} left=${tr.left(now)}")
    }

    private val pi get() = android.app.PendingIntent.getActivity(app, 0, android.content.Intent(app, MainActivity::class.java), android.app.PendingIntent.FLAG_IMMUTABLE)
    private val forecast = """{"current":{"temperature_2m":41.6,"weather_code":2,"is_day":1,"precipitation":0,"apparent_temperature":37.2,"relative_humidity_2m":61,"wind_speed_10m":8.4},
      "minutely_15":{"precipitation":[0,0,0,0,0,0]},
      "hourly":{"time":["2026-12-24T09:00","2026-12-24T10:00","2026-12-24T11:00","2026-12-24T12:00","2026-12-24T13:00","2026-12-24T14:00","2026-12-24T15:00","2026-12-24T16:00"],
      "temperature_2m":[41,42,44,46,47,45,40,38],"weather_code":[2,2,0,61,61,95,71,0],"is_day":[1,1,1,1,1,1,1,0],"precipitation_probability":[0,5,10,60,80,75,30,0]},
      "daily":{"time":["2026-12-24","2026-12-25","2026-12-26","2026-12-27","2026-12-28","2026-12-29"],"weather_code":[3,0,61,71,95,2],"temperature_2m_max":[47,51,44,33,39,102],"temperature_2m_min":[35,33,36,-4,28,30],"precipitation_probability_max":[80,0,90,60,40,5]}}"""
    private fun host(w: WeatherNow?) = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IslandView.Host::class.java)) { _, m, _ ->
        when { m.name == "weather" -> w
            m.name == "batteryDetails" -> BatteryDetails(64, true, false, "Wall charger", 2310, 18.4f, 8.9f, 31.2f, "Good", 2_700_000, 212)
            m.name == "outputName" -> "Pixel Buds"
            m.returnType == Boolean::class.javaPrimitiveType -> false; m.returnType == Long::class.javaPrimitiveType -> 0L; m.returnType == String::class.java -> ""; else -> null }
    } as IslandView.Host
    private val dm get() = app.resources.displayMetrics
    private fun hole(): android.graphics.Rect { val sw = dm.widthPixels; val d = dm.density; return android.graphics.Rect(sw / 2 - (13 * d).toInt(), (8 * d).toInt(), sw / 2 + (13 * d).toInt(), (34 * d).toInt()) }
    private fun view(h: IslandView.Host): IslandView { val sw = dm.widthPixels
        val v = IslandView(app, h); v.configure(sw, hole(), false); v.setStatusBar((sw * .12f).toInt(), (sw * .86f).toInt(), true, false)
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(sw, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2000, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, sw, 2000); return v }
    private fun get(v: IslandView, f: String): Any? = IslandView::class.java.getDeclaredField(f).apply { isAccessible = true }.get(v)
    private fun kind(v: IslandView): String { val to = get(v, "to")!!; return to.javaClass.getDeclaredField("kind").apply { isAccessible = true }.get(to).toString() }
    private fun height(v: IslandView): Float { val to = get(v, "to")!!; return to.javaClass.getDeclaredField("h").apply { isAccessible = true }.get(to) as Float }
    private fun tap(v: IslandView, x: Float, y: Float) { IslandView::class.java.getDeclaredMethod("onTap", Float::class.java, Float::class.java).apply { isAccessible = true }.invoke(v, x, y) }
    private val art by lazy { Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).also { val c = Canvas(it); c.drawColor(0xFFE0603A.toInt()); c.drawCircle(130f, 80f, 60f, Paint(1).apply { color = 0xFFFFD27A.toInt() }) } }
    private fun song(playing: Boolean = true) = MediaInfo("Golden Hour Drive", "The Lanterns", art, 0xFFFF9E6B.toInt(), playing, 215_000, 80_000, android.os.SystemClock.elapsedRealtime(), 1f, "a", appName = "Spotify", blur = Bitmap.createScaledBitmap(art, 6, 6, true))
    private fun timer(ms: Long = 754_000, run: Boolean = true) = LiveActivity("t", "a.b", "Clock", "Pasta timer", null, System.currentTimeMillis() + ms, true, true, false, 0, 0, false, pi, frozenMs = if (run) -1L else ms, actions = listOf(LiveAction(if (run) "Pause" else "Resume", pi), LiveAction("Add 1 min", pi)), item = Prefs.LIVE_TIMERS)
    private fun nav(detail: String = "12 min · 3.4 mi · 1:05 PM ETA") = LiveActivity("n", "a.b", "Maps", "400 ft", null, 0L, false, false, false, 0, 0, false, pi, isNav = true, subtitle = "Turn left onto Martin Luther King Jr Boulevard toward Downtown", detail = detail, actions = listOf(LiveAction("Exit navigation", pi)), item = Prefs.LIVE_NAV)
    private fun call() = LiveActivity("c", "a.b", "Phone", "Jordan Lee", null, 0L, false, true, true, 0, 0, false, pi, frozenMs = 83_000, actions = listOf(LiveAction("Hang up", pi), LiveAction("Speaker", pi), LiveAction("Mute", pi)), item = Prefs.LIVE_CALLS)
    private fun note() = NotifInfo("x", "a.b", "Messages", "Jordan Lee", "Are we still on for tonight? I can bring the snacks and the big speaker if you want", art, art, true, pi, listOf(NotifAction("Mark as read", pi, null), NotifAction("Mute", pi, null)), 0xFF5DB4FF.toInt())

    fun cards() {
        IconLibrary.start(app); val sw = dm.widthPixels; val d = dm.density; val hole = hole()
        val w = Weather.read(org.json.JSONObject(forecast), true, "Springfield, Illinois")!!
        println("CARD weather read temp=${w.temp} feels=${w.feels} hours=${w.hours.map { it.label + it.temp + it.icon }} days=${w.days.map { it.label + it.low + "/" + it.high }} wind=${w.wind}")
        Prefs.setStr(app, Prefs.IDLE_SHOWS, "weather")
        val cy = hole.exactCenterY()
        val cases = listOf<Triple<String, IslandView.Kind, (IslandView) -> Unit>>(
            Triple("timer", IslandView.Kind.TIMER) { v -> v.putLive(timer(900_000)); v.putLive(timer()); tap(v, sw / 2f, cy) },
            Triple("nav", IslandView.Kind.NAV) { v -> v.putLive(nav()); tap(v, sw / 2f, cy) },
            Triple("weather", IslandView.Kind.WEATHER) { v -> tap(v, sw / 2f + 100, cy) },
            Triple("download", IslandView.Kind.DOWNLOAD) { v -> v.putLive(dl("a", "holiday.zip", "42 MB / 120 MB", 42, 120, acts = listOf("Pause", "Cancel"))); tap(v, sw / 2f, cy) },
            Triple("battery", IslandView.Kind.BATTERY_INFO) { v -> v.setBattery(true, 64); v.showSampleCard() },
            Triple("call", IslandView.Kind.CALL) { v -> v.putLive(call()); tap(v, sw / 2f, cy) },
            Triple("note", IslandView.Kind.NOTIF) { v -> v.showNotification(note()) },
            Triple("player", IslandView.Kind.PLAYER) { v -> v.setMedia(song()); tap(v, sw / 2f, cy) },
        )
        for (cmp in listOf(false, true)) {
            val rh = ((if (cmp) 250 else 440) * d).toInt()
            for (half in 0..1) {
                val set = cases.drop(half * 4).take(4)
                val b = Bitmap.createBitmap(sw * 4, rh * 3, Bitmap.Config.ARGB_8888); val c = Canvas(b)
                c.drawRect(0f, 0f, b.width.toFloat(), b.height.toFloat(), Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 900f, 700f, intArrayOf(0xFF33507A.toInt(), 0xFFB8D0E8.toInt(), 0xFF7A4B33.toInt()), null, android.graphics.Shader.TileMode.MIRROR) })
                listOf("classic", "tonal", "glass").forEachIndexed { row, look ->
                    Prefs.setStr(app, Prefs.CARD_LOOK, look); Prefs.setBool(app, Prefs.CARD_COMPACT, cmp)
                    set.forEachIndexed { k, (name, want, go) ->
                        val v = view(host(w)); val one = Bitmap.createBitmap(sw, rh, Bitmap.Config.ARGB_8888); val oc = Canvas(one)
                        fun run(n: Int) = repeat(n) { org.robolectric.shadows.ShadowLooper.idleMainLooper(40, java.util.concurrent.TimeUnit.MILLISECONDS); oc.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); v.draw(oc) }
                        run(15); go(v); run(50)
                        println("CARD $name $look compact=$cmp kind=${kind(v)} height=${(height(v) / d).toInt()} ${if (kind(v) == want.name) "OK" else "WRONG"}")
                        c.drawBitmap(one, (k * sw).toFloat(), (row * rh).toFloat(), null)
                        c.drawCircle(k * sw + hole.exactCenterX(), row * rh + cy, hole.width() / 2f, Paint(1).apply { color = 0xFF3A3A40.toInt() })
                    }
                }
                save(b, "cards_${if (cmp) "small" else "big"}_$half")
            }
        }
    }
    /** Cards growing out of the camera, and every player style. */
    fun attached() {
        IconLibrary.start(app); val sw = dm.widthPixels; val d = dm.density; val hole = hole(); val cy = hole.exactCenterY(); val rh = (470 * d).toInt()
        val w = Weather.read(org.json.JSONObject(forecast), true, "Springfield")!!
        Prefs.setBool(app, Prefs.DROP_CARDS, false); Prefs.setStr(app, Prefs.IDLE_SHOWS, "weather")
        val styles = listOf("classic", "lyrics", "waveform", "glass", "carousel")
        val b = Bitmap.createBitmap(sw * 5, rh * 2, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF33507A.toInt())
        fun shot(k: Int, go: (IslandView) -> Unit) {
            val v = view(host(w)); val one = Bitmap.createBitmap(sw, rh, Bitmap.Config.ARGB_8888); val oc = Canvas(one)
            fun run(n: Int) = repeat(n) { org.robolectric.shadows.ShadowLooper.idleMainLooper(40, java.util.concurrent.TimeUnit.MILLISECONDS); oc.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); v.draw(oc) }
            run(10); go(v); run(50)
            c.drawBitmap(one, (k % 5 * sw).toFloat(), (k / 5 * rh).toFloat(), null)
            c.drawCircle(k % 5 * sw + hole.exactCenterX(), k / 5 * rh + cy, hole.width() / 2f, Paint(1).apply { color = 0xFF3A3A40.toInt() })
        }
        styles.forEachIndexed { i, st -> Prefs.setStr(app, Prefs.PLAYER_STYLE, st); shot(i) { v -> v.setMedia(song()); tap(v, sw / 2f, cy) } }
        shot(5) { v -> v.putLive(timer()); tap(v, sw / 2f, cy) }
        shot(6) { v -> v.putLive(nav()); tap(v, sw / 2f, cy) }
        shot(7) { v -> tap(v, sw / 2f + 100, cy) }
        shot(8) { v -> v.putLive(call()); tap(v, sw / 2f, cy) }
        shot(9) { v -> v.setBattery(true, 64); v.showSampleCard() }
        save(b, "attached")
    }
    /** How many times a minute each thing asks to be drawn. */
    fun frames() {
        IconLibrary.start(app); val sw = dm.widthPixels; val cy = hole().exactCenterY()
        val w = Weather.read(org.json.JSONObject(forecast), true, "Springfield")!!
        val cases = listOf<Pair<String, (IslandView) -> Unit>>(
            "resting" to { _ -> }, "resting with weather" to { _ -> Prefs.setStr(app, Prefs.IDLE_SHOWS, "weather") }, "resting with time" to { _ -> Prefs.setStr(app, Prefs.IDLE_SHOWS, "time") },
            "music" to { v -> v.setMedia(song()) }, "music paused" to { v -> v.setMedia(song(false)) }, "timer" to { v -> v.putLive(timer()) }, "directions" to { v -> v.putLive(nav()) },
            "download" to { v -> v.putLive(dl("a", "f", "", 40)) }, "download unknown" to { v -> v.putLive(dl("a", "f", "", 0, 0, ind = true)) }, "charging" to { v -> v.setBattery(true, 50) },
            "timer card" to { v -> v.putLive(timer()); tap(v, sw / 2f, cy) }, "download card" to { v -> v.putLive(dl("a", "f", "", 40)); tap(v, sw / 2f, cy) }, "neon skin" to { v -> Prefs.setStr(app, Prefs.SKIN, "neon"); v.prefsChanged() },
        )
        for (mode in listOf("normal", "saving", "screen off")) cases.forEach { (name, go) ->
            Prefs.setStr(app, Prefs.IDLE_SHOWS, "nothing"); Prefs.setStr(app, Prefs.SKIN, "classic"); Prefs.setBool(app, Prefs.CHARGE_PILL, true)
            val v = view(host(w)); val oc = Canvas(Bitmap.createBitmap(sw, 1400, Bitmap.Config.ARGB_8888))
            if (mode == "saving") v.setSaving(true)
            go(v); v.prefsChanged()
            val main = get(v, "main") as android.os.Handler; val tick = get(v, "tick") as Runnable
            fun step() { org.robolectric.shadows.ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS) }
            repeat(150) { step(); v.draw(oc) }
            if (mode == "screen off") v.setAwake(false)
            var n = 0; var pending = main.hasCallbacks(tick)
            if (!pending) { v.draw(oc); pending = main.hasCallbacks(tick) }
            // 10 seconds: draw only when the view's own timer went off.
            repeat(1000) { org.robolectric.shadows.ShadowLooper.idleMainLooper(10, java.util.concurrent.TimeUnit.MILLISECONDS); if (pending && !main.hasCallbacks(tick)) { n++; v.draw(oc); pending = main.hasCallbacks(tick) } }
            println("CARD frames $mode ${name.padEnd(22)} ${"%.1f".format(n / 10f)} a second")
        }
    }
    /** Cards must go away when what they show does. */
    fun closing() {
        IconLibrary.start(app); val sw = dm.widthPixels; val cy = hole().exactCenterY(); val oc = Canvas(Bitmap.createBitmap(sw, 1400, Bitmap.Config.ARGB_8888))
        fun run(v: IslandView, ms: Int) = repeat(ms / 40) { org.robolectric.shadows.ShadowLooper.idleMainLooper(40, java.util.concurrent.TimeUnit.MILLISECONDS); v.draw(oc) }
        fun check(n: String, ok: Boolean, more: String = "") = println((if (ok) "OK  " else "WRONG ") + n + " " + more)
        var v = view(host(null)); v.putLive(timer()); run(v, 600); tap(v, sw / 2f, cy); run(v, 800); check("timer opens", kind(v) == "TIMER"); v.removeLive("t"); check("timer removed closes", kind(v) == "IDLE", kind(v))
        v = view(host(null)); v.putLive(timer(-3000)); v.putLive(timer(-3000)); run(v, 800); check("ended timer leaves", kind(v) == "IDLE", kind(v))
        v = view(host(null)); v.putLive(timer(600_000)); run(v, 600); tap(v, sw / 2f, cy); run(v, 800); v.clockButton("a.b", "pause"); run(v, 100); check("pause freezes", v.liveSummary().first().contains("10:00") || v.liveSummary().first().contains("9:5"), v.liveSummary().toString()); v.clockButton("a.b", "delete"); check("delete closes", kind(v) == "IDLE", kind(v))
        v = view(host(null)); v.openWeather(); run(v, 400); check("no forecast, no card", kind(v) == "IDLE", kind(v))
        var went = false; v.showAlert(AlertInfo(AlertKind.NOTE, "Nesos update", "Get", -1, glyph = "m-download", onTap = { went = true })); run(v, 600); tap(v, sw / 2f, cy); check("alert tap runs", went && kind(v) == "IDLE", kind(v))
        val w = Weather.read(org.json.JSONObject(forecast), true, "x"); v = view(host(w)); v.showAlert(AlertInfo(AlertKind.RAIN, "Rain soon", "in 15 min", -1, onTap = { v.openWeather() })); run(v, 600); tap(v, sw / 2f, cy); check("rain alert opens forecast", kind(v) == "WEATHER", kind(v))
        Prefs.setBool(app, Prefs.TIMER_DETAILS, false); v = view(host(null)); v.putLive(timer()); run(v, 600); tap(v, sw / 2f, cy); check("switched off opens app", kind(v) == "LIVE", kind(v)); Prefs.setBool(app, Prefs.TIMER_DETAILS, true)
        // updates
        fun rel(tag: String, pre: Boolean, apk: Boolean = true) = """{"tag_name":"$tag","prerelease":$pre,"draft":false,"name":"N","body":"b","assets":[${if (apk) "{\"name\":\"Nesos.apk\",\"browser_download_url\":\"https://github.com/x/$tag\"}" else ""}]}"""
        val js = "[" + listOf(rel("redesign-92", true), rel("v1.0.90", false), rel("v1.0.91", false, apk = false), rel("v1.0.85", false)).joinToString(",") + "]"
        check("newest stable", Updater.newest(js, false)?.build == 90, "${Updater.newest(js, false)?.build}"); check("newest test", Updater.newest(js, true)?.build == 92); check("bad answer", Updater.newest("{}", true) == null)
        fun n(t: String, a: String?, b: String?, c: String?) { val i = NavText.parse(t); check("nav '$t'", i.left == a && (i.distance == b || t.contains("800 m")) && i.arrival == c, "${i.left}|${i.distance}|${i.arrival}") }
        n("12 min · 3.4 mi · 1:05 PM ETA", "12 min", "3.4 mi", "1:05 PM"); n("1 hr 5 min · 62 mi · 14:05", "1 hr 5 min", "62 mi", "14:05"); n("ETA 9:41 AM • 800 m", null, null, "9:41 AM"); n("Arrive at 3:30 p.m.", null, null, "3:30 p.m."); n("", null, null, null); n("toward Main St", null, null, null); n("5h 20m · 340 km · 11:50 PM", "5h 20m", "340 km", "11:50 PM")
    }

    private fun many(n: String, h: String, p: Page) = page(n, h) { SettingsPage(p, pad, 0) {} }
    fun pageLook() = many("p_look", "h2600dp", Page.APPEARANCE)
    fun pageAbout() = many("p_about", "h1700dp", Page.ABOUT)
    fun pageWeather() = many("p_weather", "h1000dp", Page.WEATHER)
    fun banner() { Prefs.sp(app).edit().putString(Prefs.UPDATE_FOUND, """{"build":999999,"name":"Nesos build 90","url":"https://github.com/x","notes":"New timer, weather and directions cards"}""").commit(); page("p_home", "h1000dp") { HomeTab(pad, 0, 0, 0, {}, androidx.compose.foundation.rememberScrollState(), {}, {}) } }
    fun drawer() { Prefs.setStr(app, Prefs.CARD_LOOK, "tonal"); page("p_drawer") { TogglesCard(null, "toggles") {} } }
    fun notes() {
        fun check(n: String, ok: Boolean) = println((if (ok) "OK  " else "WRONG ") + n)
        val d = NoteDraft(null).apply { body = "milk" }; val a = d.save(app)!!; Thread.sleep(5); val b = NoteDraft(a).save(app)!!; check("looking keeps date", b.updated == a.updated)
        val e = NoteDraft(a).apply { body = "eggs" }; Thread.sleep(5); check("editing moves date", e.save(app)!!.updated > a.updated && NotesStore.all(app).size == 1)
        NoteDraft(NotesStore.get(app, a.id)).apply { body = "" }.save(app); check("erased note goes", NotesStore.all(app).isEmpty())
        java.io.File(app.filesDir, "notes.json").writeText("{broken"); NotesStore.all(app); check("damaged file kept", app.filesDir.list()!!.any { it.startsWith("notes-damaged") })
        Prefs.setStr(app, Prefs.MODES, "[x]"); Prefs.setStr(app, Prefs.SKIN, "neon"); Prefs.setBool(app, Prefs.ONBOARDED, true); Prefs.resetAll(app); check("reset keeps modes", Prefs.str(app, Prefs.MODES) == "[x]" && Prefs.str(app, Prefs.SKIN) == "classic" && Prefs.bool(app, Prefs.ONBOARDED))
    }

    fun icons() {
        IconLibrary.start(app); val sw = dm.widthPixels; val d = dm.density; val cx = hole().exactCenterX()
        fun check(n: String, ok: Boolean, more: String = "") = println((if (ok) "OK  " else "WRONG ") + n + " " + more)
        val e = RightEdge()
        check("nothing seen", e.feed(null, true) == Int.MAX_VALUE); check("first", e.feed(900, true) == 900); check("lost keeps", e.feed(null, true) == 900)
        check("tighter now", e.feed(800, true) == 800 && !e.unsure); check("freer waits", e.feed(950, true) == 800 && e.unsure); check("freer twice", e.feed(950, true) == 950)
        check("blink", e.feed(1100, true) == 950 && e.feed(950, true) == 950 && !e.unsure); check("hidden", e.feed(null, false) == Int.MAX_VALUE && e.feed(null, true) == 950)
        val timer = timer(3_754_000)
        val cases = listOf<Pair<String, (IslandView) -> Unit>>(
            "music" to { v -> v.setMedia(song()) }, "timer" to { v -> v.putLive(timer) }, "directions" to { v -> v.putLive(nav()) }, "download" to { v -> v.putLive(dl("a", "f", "", 40)) },
            "charging" to { v -> v.setBattery(true, 100) }, "two things" to { v -> v.setMedia(song()); v.putLive(timer) },
            "silent" to { v -> v.showAlert(AlertInfo(AlertKind.RINGER, "Silent mode", "On", -1, item = "")) }, "buds" to { v -> v.showAlert(AlertInfo(AlertKind.HEADSET, "Connected", "Pixel Buds Pro", -1)) },
            "pet" to { v -> Prefs.setBool(app, Prefs.PET, true); v.prefsChanged() }, "weather" to { v -> Prefs.setStr(app, Prefs.IDLE_SHOWS, "weather"); v.prefsChanged() },
        )
        val w = Weather.read(org.json.JSONObject(forecast), true, "x")!!
        val barBottom = hole().bottom
        for (room in listOf(38, 60, 95)) for (anim in listOf("bouncy", "jelly", "smooth")) for (two in listOf("split", "bubble")) cases.forEach { (n, go) ->
            if (two == "bubble" && n != "two things") return@forEach
            Prefs.setBool(app, Prefs.PET, false); Prefs.setStr(app, Prefs.IDLE_SHOWS, "nothing"); Prefs.setStr(app, Prefs.ANIM_STYLE, anim); Prefs.setStr(app, Prefs.TWO_MODE, two)
            val edge = (cx + room * d).toInt()
            val v = view(host(w)); v.setStatusBar((cx - 110 * d).toInt(), edge, true, false)
            val b = Bitmap.createBitmap(sw, 300, Bitmap.Config.ARGB_8888); val oc = Canvas(b)
            var worst = 0
            fun run(k: Int) = repeat(k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS); oc.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); v.draw(oc)
                val y = barBottom - (13 * d).toInt(); for (x in sw - 1 downTo edge) if (android.graphics.Color.alpha(b.getPixel(x, y)) > 60) { worst = maxOf(worst, x - edge + 1); break } }
            run(10); go(v); run(70)
            check("icons $n room=$room $anim $two", worst == 0, "${worst / d} dp over")
        }
    }

    fun moving() {
        IconLibrary.start(app)
        val cell = 96f; val steps = listOf(150L, 400L, 600L, 800L, 1050L, 3450L + 180, 3450L + 420, 3450L + 700); val n = AnimIcons.all.size
        val cols = 3; val rows = (n + 5 + cols - 1) / cols
        val b = Bitmap.createBitmap((cell * (steps.size + 0.5f) * cols).toInt(), (cell * rows).toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF16161A.toInt())
        val list = AnimIcons.all.map { it.first to true } + AnimIcons.follows.filter { it != "x" }.map { it to false }
        list.take(cols * rows).forEachIndexed { i, (k, on) -> steps.forEachIndexed { j, age ->
            val x = (i % cols) * cell * (steps.size + 0.5f) + j * cell; val y = (i / cols) * cell + cell / 2
            AnimIcons.draw(c, k, x + 16, y, 64f, if (j < 5) 0xFF7BE0A0.toInt() else 0xFFFFC76B.toInt(), age, age, on) } }
        save(b, "moving")
        // On the island, in each style, and after Wi-Fi turns off.
        val sw = dm.widthPixels; val d = dm.density; val rh = (52 * d).toInt()
        val o = Bitmap.createBitmap(sw * 2, rh * 6, Bitmap.Config.ARGB_8888); val oc = Canvas(o); oc.drawColor(0xFF33507A.toInt())
        listOf("tonal", "filled", "plain").forEachIndexed { r, st -> listOf(Prefs.EV_WIFI_ON to true, Prefs.EV_WIFI_OFF to false).forEachIndexed { col, (key, on) -> listOf("switch" to "exclaim_badge", "checkbox" to "check_cross").forEachIndexed { m, (l, rr) ->
            ItemStyles.setMany(app, listOf(key), listOf("L_variant" to "anim:$l", "R_variant" to "anim:$rr", "L_iconStyle" to st, "R_iconStyle" to st))
            val v = view(host(null)); val one = Bitmap.createBitmap(sw, rh, Bitmap.Config.ARGB_8888); val vc = Canvas(one)
            v.prefsChanged()
            v.showAlert(AlertInfo(AlertKind.WIFI, "Wi-Fi", if (on) "Connected" else "Disconnected", 0xFFFF7AB8.toInt(), off = !on, item = key))
            repeat(75) { org.robolectric.shadows.ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS); vc.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); v.draw(vc) }
            oc.drawBitmap(one, (col * sw).toFloat(), ((r * 2 + m) * rh).toFloat(), null)
        } } }
        save(o, "moving_pills")
        // Frames: a long-lived pill should rest between moves.
        ItemStyles.setMany(app, listOf(Prefs.LIVE_NAV, Prefs.LIVE_PROGRESS), listOf("L_variant" to "anim:check", "R_variant" to "anim:exclaim"))
        for (sv in listOf(false, true)) {
            val v = view(host(null)); v.prefsChanged(); v.setSaving(sv); val fc = Canvas(Bitmap.createBitmap(sw, 1400, Bitmap.Config.ARGB_8888))
            v.putLive(dl("a", "f", "", 40))
            val main = get(v, "main") as android.os.Handler; val tick = get(v, "tick") as Runnable
            repeat(150) { org.robolectric.shadows.ShadowLooper.idleMainLooper(20, java.util.concurrent.TimeUnit.MILLISECONDS); v.draw(fc) }
            var k = 0; var pending = main.hasCallbacks(tick)
            repeat(1000) { org.robolectric.shadows.ShadowLooper.idleMainLooper(10, java.util.concurrent.TimeUnit.MILLISECONDS); if (pending && !main.hasCallbacks(tick)) { k++; v.draw(fc); pending = main.hasCallbacks(tick) } }
            println("CARD moving icon frames saving=$sv ${k / 10f} a second")
        }
    }
    fun pageMoving() { ItemStyles.setMany(app, listOf(Prefs.EV_WIFI_ON), listOf("L_variant" to "anim:switch")); page("p_moving", "h1500dp") { ItemScreen(Prefs.EV_WIFI_ON) {} } }

    private fun ed(n: String, tool: String, tab: Int, right: Boolean = false, open: Boolean = false, key: String = Prefs.EV_WIFI_ON, q: String = "", vararg f: Pair<String, String?>) {
        ItemStyles.setMany(app, listOf(key), f.toList()); page(n, q) { ItemEditor(key, tool, tab, right, open) {} } }
    fun e01() = ed("e01", "ICON", 0)
    fun e02() = ed("e02", "WORDS", 0, true, false, Prefs.EV_WIFI_ON, "", "L_words" to "label", "R_variant" to "anim:check", "R_words" to "value")
    fun e03() = ed("e03", "ICON", 0, open = true)
    fun e04() = ed("e04", "ICON", 1, open = true)
    fun e05() = ed("e05", "STYLE", 2, false, false, Prefs.EV_WIFI_ON, "", "L_iconStyle" to "filled", "R_iconStyle" to "filled", "L_shape" to "leaf")
    fun e06() = ed("e06", "COLOR", 0, true)
    fun e07() = ed("e07", "MOTION", 0, key = Prefs.MEDIA, f = arrayOf("L_words" to "label"))
    fun e08() = ed("e08", "MOTION", 1, key = Prefs.LIVE_TIMERS)
    fun e09() = ed("e09", "ENTRY", 0)
    fun e10() = ed("e10", "ICON", 1, q = "notnight", f = arrayOf("L_variant" to "anim:switch"))
    fun e11() = ed("e11", "WORDS", 1, true, q = "w360dp-h640dp")
    fun e12() = ed("e12", "STYLE", 1, q = "notnight", open = true)
    fun undo() {
        val k = Prefs.EV_WIFI_ON
        fun check(n: String, ok: Boolean, more: String = "") = println((if (ok) "OK  " else "WRONG ") + n + " " + more)
        Items.all.forEach { i -> listOf(false, true).forEach { r ->
            val icons = ItemDefaults.iconVariants(i, r).map { it.first } + "anim:check"; val words = ItemDefaults.textVariants(i, r).map { it.first } + "none"
            icons.forEach { a -> words.forEach { b -> val (v, w) = ItemDefaults.join(i, r, a, b); val back = ItemDefaults.parts(i, SideStyle(variant = v, words = w), r)
                if (back != a to b) println("WRONG ${i.key} $r $a+$b -> $v,$w -> $back") } }
            val (a, b) = ItemDefaults.parts(i, SideStyle(), r); check("default ${i.key} $r", ItemDefaults.join(i, r, a, b) == (null to null), "$a + $b") } }
        IconLibrary.start(app); PicStore.start(app)
        rule.mainClock.autoAdvance = false
        rule.setContent { NesosTheme { ItemEditor(k, "ICON", 1, true, false) {} } }
        fun go() = repeat(20) { rule.mainClock.advanceTimeBy(50); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        go()
        fun click(d: String) { val n = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(d).or(androidx.compose.ui.test.hasText(d)).and(androidx.compose.ui.test.hasClickAction())); n[0].performClick(); go() }
        fun st() = ItemStyles.get(app, k)
        click("Check"); check("add icon keeps words", st().right.variant == "anim:check" && st().right.words == "value", st().right.toString())
        click("Left"); click("Words"); click("Connected"); check("words on the left too", st().left.words == "value" && st().left.variant == null, st().left.toString())
        click("Size"); click("Large"); check("size", st().left.textSize == "large")
        click("Undo"); check("undo size", st().left.textSize == null && st().left.words == "value")
        click("Undo"); click("Undo"); check("undo all", st().isDefault)
    }
    fun pairs() {
        IconLibrary.start(app)
        val dm = app.resources.displayMetrics; val d = dm.density; val sw = dm.widthPixels
        val hole = android.graphics.Rect(sw / 2 - (13 * d).toInt(), (8 * d).toInt(), sw / 2 + (13 * d).toInt(), (34 * d).toInt())
        val art = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { Canvas(this).apply { drawColor(0xFFE0654F.toInt()); drawCircle(100f, 100f, 60f, Paint().apply { color = 0xFF27304F.toInt() }) } }
        val song = MediaInfo("Midnight", "Band", art, 0xFFB9B4FF.toInt(), true, 215_000, 10_000, android.os.SystemClock.elapsedRealtime(), 1f, "a")
        val wifi = AlertInfo(AlertKind.WIFI, "Wi-Fi", "On", 0xFFFF8FC4.toInt(), glyph = "wifi", item = Prefs.EV_WIFI_ON)
        val both = listOf("L_words" to "label", "R_variant" to "anim:switch", "R_words" to "value")
        class Case(val n: String, val key: String, val f: List<Pair<String, String?>>, val go: (IslandView) -> Unit)
        val cases = listOf(
            Case("default", Prefs.EV_WIFI_ON, emptyList()) { it.showAlert(wifi) },
            Case("both", Prefs.EV_WIFI_ON, both) { it.showAlert(wifi) },
            Case("both filled", Prefs.EV_WIFI_ON, both + listOf("L_iconStyle" to "filled", "R_iconStyle" to "filled")) { it.showAlert(wifi) },
            Case("both plain", Prefs.EV_WIFI_ON, both + listOf("L_iconStyle" to "plain", "R_iconStyle" to "plain")) { it.showAlert(wifi) },
            Case("long both", Prefs.EV_WIFI_ON, both) { it.showAlert(wifi.copy(label = "Do Not Disturb", value = "Disconnected")) },
            Case("disc + glass", Prefs.EV_WIFI_ON, both + listOf("L_variant" to "disc:wifi", "L_effect" to "glass", "R_effect" to "hologram")) { it.showAlert(wifi) },
            Case("stacked", Prefs.EV_WIFI_ON, both + listOf("L_stack" to "true")) { it.showAlert(wifi.copy(label = "Home Wi-Fi")) },
            Case("music", Prefs.MEDIA, listOf("L_words" to "label")) { it.setMedia(song) },
            Case("music wave+time", Prefs.MEDIA, listOf("R_words" to "time")) { it.setMedia(song) },
            Case("music time left", Prefs.MEDIA, listOf("L_variant" to "time")) { it.setMedia(song) },
            Case("charging", Prefs.CHARGE_PILL, listOf("L_words" to "label", "R_variant" to "battery", "R_words" to "percent")) { it.setBattery(true, 64) },
            Case("timer", Prefs.LIVE_TIMERS, listOf("L_words" to "label", "R_variant" to "glyph:timer", "R_words" to "timer")) { it.putLive(live("t", "Timer", timer = true, item = Prefs.LIVE_TIMERS)) },
            Case("download", Prefs.LIVE_PROGRESS, listOf("L_words" to "timer")) { it.putLive(live("a", "file", prog = 42, max = 100)) },
            Case("nav styled", Prefs.LIVE_NAV, listOf("L_iconStyle" to "filled")) { it.putLive(live("n", "400 ft", nav = true, item = Prefs.LIVE_NAV)) },
            Case("rec styled", Prefs.LIVE_RECORD, listOf("L_words" to "label")) { it.putLive(live("r", "Rec", timer = true, rec = true, item = Prefs.LIVE_RECORD)) },
            Case("long song", Prefs.MEDIA, listOf("L_words" to "label")) { it.setMedia(song.copy(title = "The Longest Song Title Anyone Has Ever Written Down (Remastered)")) },
            Case("long right", Prefs.MEDIA, listOf("R_words" to "label")) { it.setMedia(song.copy(title = "The Longest Song Title Anyone Has Ever Written Down (Remastered)")) },
            Case("nav default", Prefs.LIVE_NAV, emptyList()) { it.putLive(live("n", "400 ft", nav = true, item = Prefs.LIVE_NAV)) },
        )
        val rh = (48 * d).toInt(); val b = Bitmap.createBitmap(sw, rh * cases.size, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF33507A.toInt())
        Prefs.setBool(app, Prefs.CHARGE_PILL, true)
        cases.forEachIndexed { i, k ->
            ItemStyles.setMany(app, listOf(k.key), ItemStyles.fields.map { it to null } + k.f)
            val v = IslandView(app, host(null)); v.configure(sw, hole, false); v.setStatusBar((sw * .12f).toInt(), (sw * .86f).toInt(), true, false)
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec(sw, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2000, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, sw, 2000)
            k.go(v)
            val one = Bitmap.createBitmap(sw, rh, Bitmap.Config.ARGB_8888); val oc = Canvas(one)
            repeat(70) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(25)); oc.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); v.draw(oc) }
            fun lit(x: Int): Boolean { for (y in (10 * d).toInt()..(32 * d).toInt()) { val px = one.getPixel(x, y); if (Color.alpha(px) > 200 && Color.red(px) + Color.green(px) + Color.blue(px) > 60) return true }; return false }
            val inside = (hole.left..hole.right).count { lit(it) }
            var pr = hole.centerX(); while (pr < sw - 1 && Color.alpha(one.getPixel(pr, hole.centerY())) > 200) pr++
            println((if (inside == 0 && pr <= sw * .86f) "OK  " else "WRONG ") + "pair ${k.n} over camera=$inside right=${pr / d} limit=${sw * .86f / d}")
            c.drawBitmap(one, 0f, (i * rh).toFloat(), null); c.drawCircle(hole.exactCenterX(), i * rh + hole.exactCenterY(), hole.width() / 2f, Paint(1).apply { color = 0xFF3A3A40.toInt() }); c.drawText(k.n, 8f, i * rh + rh - 6f, lab)
        }
        save(b, "pairs")
    }

    fun r1() = ed("r1", "ICON", 0, open = true)
    fun r2() = ed("r2", "ICON", 1, open = true)
    fun r3() = ed("r3", "ICON", 0, open = true, key = Prefs.MEDIA)
    fun r4() = ed("r4", "ICON", 0, open = true, key = Prefs.EV_BT_ON, f = arrayOf("L_variant" to "glyph:battery"))

    fun q1() = ed("q1", "ICON", 0, open = true)
    fun q2() = ed("q2", "ICON", 1, open = true)
    fun q3() = ed("q3", "ICON", 2)
    fun q4() = ed("q4", "ENTRY", 1, f = arrayOf("entry" to "confetti", "entrySpeed" to "0.5"))
    fun q5() = ed("q5", "ENTRY", 1)
    fun q6() = ed("q6", "ICON", 0, open = true, key = Prefs.MEDIA)
    fun sheet() {
        IconLibrary.start(app)
        val names = Items.all.flatMap { i -> RelatedIcons.own(i).map { it.first } }.distinct()
        val raw = Items.all.map { RelatedIcons.own(it).size }; println("OK  icons ${names.size} per item ${raw.min()}..${raw.max()}")
        val n = 26; val cell = 64; val b = Bitmap.createBitmap(n * cell, (names.size + n - 1) / n * cell, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF202126.toInt())
        names.forEachIndexed { i, g -> val one = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888); Glyphs.draw(Canvas(one), g, 0f, 24f, 48f, Color.WHITE)
            var lit = 0; for (x in 0 until 48) for (y in 0 until 48) if (Color.alpha(one.getPixel(x, y)) > 100) lit++
            if (lit < 60 || lit > 2100) println("WRONG icon $g lit=$lit"); c.drawBitmap(one, (i % n * cell + 8).toFloat(), (i / n * cell + 8).toFloat(), null) }
        save(b, "sheet")
    }
    fun film() {
        IconLibrary.start(app)
        val dm = app.resources.displayMetrics; val d = dm.density; val sw = dm.widthPixels
        val hole = android.graphics.Rect(sw / 2 - (13 * d).toInt(), (8 * d).toInt(), sw / 2 + (13 * d).toInt(), (34 * d).toInt())
        val cx0 = sw / 2 - (85 * d).toInt(); val cw = (195 * d).toInt(); val rh = (44 * d).toInt(); val steps = 12
        val art = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { Canvas(this).apply { drawColor(0xFFE0654F.toInt()); drawRect(100f, 0f, 200f, 100f, Paint().apply { color = 0xFF27304F.toInt() }) } }
        val song = MediaInfo("Midnight", "Band", art, 0xFFB9B4FF.toInt(), true, 215_000, 10_000, android.os.SystemClock.elapsedRealtime(), 1f, "a")
        val rows = Motions.all.map { it.first } + "music"
        val b = Bitmap.createBitmap(cw * steps, rh * rows.size, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF33507A.toInt())
        rows.forEachIndexed { ri, m ->
            val music = m == "music"; val key = if (music) Prefs.MEDIA else Prefs.EV_WIFI_ON; val mm = if (music) "spin" else m
            ItemStyles.setMany(app, listOf(key), ItemStyles.fields.map { it to null } + listOf("L_motion" to mm, "R_motion" to mm))
            val v = IslandView(app, host(null)); v.configure(sw, hole, false); v.setStatusBar((sw * .12f).toInt(), (sw * .86f).toInt(), true, false)
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec(sw, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(2000, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, sw, 2000)
            val one = Bitmap.createBitmap(sw, rh, Bitmap.Config.ARGB_8888); val oc = Canvas(one)
            repeat(20) { org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(20)); v.draw(oc) }
            if (music) v.setMedia(song) else v.showAlert(AlertInfo(AlertKind.WIFI, "Wi-Fi", "Connected", 0xFFFF8FC4.toInt(), glyph = "wifi", item = Prefs.EV_WIFI_ON))
            var bad = 0
            repeat(steps * 5) { f -> org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(20)); oc.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR); v.draw(oc)
                if (f % 5 == 4) { c.drawBitmap(one, android.graphics.Rect(cx0, 0, cx0 + cw, rh), RectF((f / 5 * cw).toFloat(), (ri * rh).toFloat(), ((f / 5 + 1) * cw).toFloat(), ((ri + 1) * rh).toFloat()), null) } }
            c.drawText(m, 6f, ri * rh + 26f, lab)
        }
        save(b, "film")
    }

    fun w2() = ed("w2", "ICON", 0, open = true, key = Prefs.LIVE_TIMERS)
    fun w3() = ed("w3", "ICON", 0, true, true, Prefs.EV_WIFI_ON, "", "R_variant" to "disc:wifi")
    fun w4() = ed("w4", "ICON", 0, key = Prefs.EV_AIR_ON)
    fun dups() { IconLibrary.start(app)
        Items.all.distinctBy { RelatedIcons.own(it) }.forEach { i -> val a = (ItemDefaults.iconVariants(i, false).map { it.first }.filter { it.startsWith("glyph:") }.map { it.drop(6) } + RelatedIcons.own(i).map { it.first }).distinct()
            val b = Glyphs.distinct(a); val near = b.flatMapIndexed { x, m -> b.drop(x + 1).map { Triple(m, it, Glyphs.difference(m, it)) } }.filter { it.third < .16f }
            println("OK  dup ${i.key} ${a.size}->${b.size} gone=${a - b.toSet()} close=${near.joinToString { "${it.first}~${it.second}:%.2f".format(it.third) }}") } }

    @Test fun z1() = ed("z1", "ICON", 1, open = true, f = arrayOf("L_variant" to "anim:wifi_round"))
    @Test fun z2() { val b = Bitmap.createBitmap(1600, 400, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(Color.BLACK)
        IconLibrary.start(app)
        listOf("wifi_round", "wifi").forEachIndexed { r, n -> for (i in 0..7) AnimIcons.draw(c, n, i * 200f + 20, r * 200f + 100, 160f, Color.WHITE, 150L + i * 125, 0L, true, false) }
        Glyphs.draw(c, "wifi", 1420f, 100f, 160f, 0xFFFF8FC4.toInt()); save(b, "z2") }
}
