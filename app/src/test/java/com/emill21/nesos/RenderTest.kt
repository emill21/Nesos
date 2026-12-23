package com.emill21.nesos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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

    @Test fun island() {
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
    private fun page2(h: String, n: String, body: @androidx.compose.runtime.Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(h); IconLibrary.start(RuntimeEnvironment.getApplication())
        rule.mainClock.autoAdvance = false; rule.setContent { NesosTheme { body() } }
        repeat(60) { rule.mainClock.advanceTimeBy(50) }; rule.onRoot().captureRoboImage("out/$n.png")
    }
    @Test fun editor() = page2("w393dp-h600dp-night-xhdpi", "editor") { ItemScreen(Prefs.LIVE_PROGRESS) {} }
}
