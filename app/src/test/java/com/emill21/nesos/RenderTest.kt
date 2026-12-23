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
        repeat(60) { rule.mainClock.advanceTimeBy(50); Thread.sleep(8); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        rule.onRoot().captureRoboImage("out/$n.png")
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
