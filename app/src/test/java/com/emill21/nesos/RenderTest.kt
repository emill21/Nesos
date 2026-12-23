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

    @Test fun builder() {
        Mixes.put(app, Mix("a", "Launch", CustomMotion(0, 30, 90, 40, true, "spring").toString(), 1.2f, "sparkle", "comet"))
        page("builder", "w393dp-h1900dp-night-xhdpi") { SettingsPage(Page.BUILDER, pad, 0) {} }
    }
    @Test fun modes() {
        Modes.save(app, listOf(Mode("1", "Night", changes = mapOf("notifs" to "off")), Mode("2", "Work", trigger = "place", lat = 1.0, lon = 2.0, place = "123 Main St", changes = mapOf("words" to "off")), Mode("3", "Gaming", on = false, trigger = "app", apps = setOf("a.b", "c.d"))))
        page("modes") { SettingsPage(Page.MODES, pad, 0) {} }
    }
    @Test fun dock() { Dock.save(app, listOf(app.packageName)); page("dock") { SettingsPage(Page.DOCK, pad, 0) {} } }
    @Test fun drawerDock() { Dock.save(app, listOf(app.packageName)); page("drawer_dock") { TogglesCard(null, "dock") {} } }
    @Test fun drawerCalc() { Prefs.setStr(app, Prefs.CALC_LAST, "1250×(3+4)−10%"); page("drawer_calc") { TogglesCard(null, "calc") {} } }
    @Test fun drawerToggles() { page("drawer_toggles") { TogglesCard(null, "toggles") {} } }
    @Test fun picture() {
        PicStore.start(app)
        val b = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888); Canvas(b).apply { drawColor(0xFFFF7A59.toInt()); drawCircle(150f, 100f, 60f, Paint().apply { color = Color.YELLOW }) }
        val f = File(app.cacheDir, "x.png"); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val id = PicStore.add(app, android.net.Uri.fromFile(f)); println("PIC $id")
        if (id != null) ItemStyles.set(app, Prefs.EV_BT_ON, "L_variant", PicStore.PREFIX + id)
        page("picture", "w393dp-h1100dp-night-xhdpi") { ItemScreen(Prefs.EV_BT_ON) {} }
    }

    private fun waitFor(id: String): Bitmap? { repeat(200) { PicStore.frame(id, 0)?.let { return it }; Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper() }; return null }
    @Test fun pics() {
        PicStore.start(app)
        val b = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888); Canvas(b).apply { drawColor(0xFFFF7A59.toInt()); drawCircle(150f, 100f, 60f, Paint().apply { color = Color.YELLOW }) }
        val f = File(app.cacheDir, "x.png"); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val id = PicStore.add(app, android.net.Uri.fromFile(f))!!
        val got = waitFor(id); println("PIC still ${got?.width}x${got?.height} moving=${PicStore.moving(id)}")
        got?.let { save(it, "pic_still") }
        val g = File(File(app.filesDir, "pictures"), "p9.gif"); g.writeBytes(java.util.Base64.getDecoder().decode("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"))
        println("PIC direct " + runCatching { android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(g)).let { "${it.width}x${it.height}" } })
        waitFor("p9"); run { val sheet = Bitmap.createBitmap(144 * 6, 144, Bitmap.Config.ARGB_8888); val c = Canvas(sheet); for (i in 0..5) c.drawBitmap(PicStore.frame("p9", i * 160L)!!, i * 144f, 0f, null); save(sheet, "pic_gif") }
        val m = waitFor("p9"); println("PIC gif ${m?.width} moving=${PicStore.moving("p9")}")
        PicStore.delete(id); println("PIC deleted ${!PicStore.exists(id)}")
        println("PIC app " + runCatching { appEntry(app, app.packageName) }.map { it?.label + " " + it?.icon?.width })
    }

    private fun gif(name: String): ByteArray = File("src/test/gifs/$name.gif").readBytes()
    @Test fun gifs() {
        File("src/test/gifs/list.txt").readLines().filter { it.isNotBlank() }.forEach { l ->
            val (k, n, want) = l.split(" ")
            val crc = java.util.zip.CRC32(); var got = 0
            val r = runCatching { Gif(gif(k)).frames { px, _ -> got++; px.forEach { v -> if (v ushr 24 == 0) crc.update(ByteArray(4)) else crc.update(byteArrayOf((v shr 16).toByte(), (v shr 8).toByte(), v.toByte(), -1)) } } }
            println((if (got == n.toInt() && crc.value == want.toLong()) "OK  " else "WRONG ") + "gif $k frames=$got/$n crc=${crc.value == want.toLong()} ${r.exceptionOrNull() ?: ""}")
        }
        val cut = gif("noise").copyOf(9000); var n = 0; println("GIF cut " + runCatching { Gif(cut).frames { _, _ -> n++ } } + " frames=$n")
        println("GIF junk " + runCatching { Gif(ByteArray(50) { 7 }).frames { _, _ -> } })
    }
    @Test fun picDraw() {
        PicStore.start(app)
        File(File(app.filesDir, "pictures").apply { mkdirs() }, "p5.gif").writeBytes(File("src/test/gifs/ball.gif").readBytes()); waitFor("p5")
        val b = Bitmap.createBitmap(1100, 480, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(Color.BLACK)
        listOf("tonal", "filled", "plain").forEachIndexed { r, st -> listOf("none", "glass", "rainbow", "hologram", "fire", "sparkle", "swing").forEachIndexed { k, fx ->
            val sp = SideSpec().apply { kind = "image"; glyph = "p5"; iconStyle = st; effect = fx; shape = if (k % 2 == 0) "squircle" else "flower"; color = 0xFF86DE8A.toInt() }
            SideArt.draw(c, sp, 20f + k * 150f, 80f + r * 160f, 50f * d, d, tp, 13f * d, 1f, 100_160L * k)
        } }
        save(b, "pic_draw")
    }

    @Test fun calc() {
        fun t(s: String, want: String?) { val g = Calc.eval(s)?.let { Calc.show(it) }; println((if (g == want) "OK  " else "WRONG ") + s + " = " + g + " want " + want) }
        t("0.1+0.2", "0.3"); t("50−10%", "45"); t("200+15%", "230"); t("200×15%", "30"); t("2+3×4", "14"); t("(2+3)×4", "20"); t("2(3+1)", "8")
        t("−5+3", "−2"); t("6×−2", "−12"); t("10÷4", "2.5"); t("10÷3", "3.33333333333"); t("1000000×3", "3,000,000"); t("12+", "12"); t("(4+5", "9"); t("5+(", "5"); t("", null); t("7", "7"); t("100−10%−10%", "81"); t("99999999999×99999999999", "9.9999999998e21"); t("(50+10%)×2", "110")
        println("DIV " + runCatching { Calc.eval("5÷0") }.exceptionOrNull())
        var x = ""; for (k in listOf("5", "+", "×", "3", ".", ".", "2", "( )", "4", "+", "1", "( )", "%", "2")) x = Calc.press(x, k)
        println("PRESS $x = " + Calc.eval(x))
    }
    @Test fun times() {
        fun t(n: String, a: Boolean, w: Boolean) = println((if (a == w) "OK  " else "WRONG ") + n)
        val wk = (1..5).toSet()
        t("fri 11pm", Modes.timeFits(1320, 420, wk, 5, 1380), true); t("sat 3am from fri", Modes.timeFits(1320, 420, wk, 6, 180), true)
        t("sun 3am", Modes.timeFits(1320, 420, wk, 7, 180), false); t("mon 3am", Modes.timeFits(1320, 420, wk, 1, 180), false); t("sat 11pm", Modes.timeFits(1320, 420, wk, 6, 1380), false)
        t("day end", Modes.timeFits(540, 1020, wk, 1, 1020), false); t("day start", Modes.timeFits(540, 1020, wk, 1, 540), true)
        val m = listOf(Mode("1", "N", days = wk, lat = 1.5, lon = -2.5, apps = setOf("a"), changes = mapOf("skin" to "neon", "events" to "off")), Mode("2", "B", changes = mapOf("skin" to "glass", "pet" to "on")))
        t("round trip", Modes.parse(Modes.write(m)) == m, true)
        val o = Modes.overrides(m); t("top wins", o[Prefs.SKIN] == "neon" && o[Prefs.PET] == true && o[Prefs.EV_WIFI_ON] == false, true)
        Prefs.overrides = o
        val svc = org.robolectric.Robolectric.buildService(VoiceNoteService::class.java).get()
        t("app sees saved", Prefs.str(app, Prefs.SKIN) == "classic", true); t("service sees mode", Prefs.str(svc, Prefs.SKIN) == "neon" && !Prefs.bool(svc, Prefs.EV_WIFI_ON), true); Prefs.overrides = emptyMap()
        t("custom motion", CustomMotion.parse(CustomMotion(-5, 3, 90, 40, false, "over").toString()) == CustomMotion(-5, 3, 90, 40, false, "over"), true)
    }
}
