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

    @Test fun effects() {
        val kinds = listOf(
            "tonal", "filled", "plain", "ring", "disc", "battery_o", "text", "textplain", "app",
        )
        val app = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(0xFF1B6EF3.toInt()); drawCircle(48f, 48f, 26f, Paint().apply { color = Color.WHITE }) } }
        val b = Bitmap.createBitmap(1300, IconFx.all.size * 104, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(Color.BLACK)
        IconFx.all.forEachIndexed { i, (fx, name) ->
            val cy = i * 104f + 52f
            c.drawText(name, 10f, cy + 8, lab)
            kinds.forEachIndexed { k, kd ->
                val s = SideSpec().apply {
                    color = 0xFF86DE8A.toInt(); effect = fx; glyph = "bolt"; level = 60; iconStyle = if (kd == "filled") "filled" else if (kd in setOf("plain", "textplain")) "plain" else "tonal"
                    kind = when (kd) { "tonal", "filled", "plain" -> "glyph"; "text", "textplain" -> "text"; else -> kd }
                    text = "50%"; textBg = kd == "text"; this.app = app
                }
                SideArt.draw(c, s, 180f + k * 122f, cy, 34f * d, d, tp, 13f * d, 1f, 100_730L)
            }
        }
        save(b, "effects")
    }

    @Test fun entries() {
        val n = EntryArt.all.size
        val b = Bitmap.createBitmap(4 * 400, n * 230 / 2 + 230, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(0xFF1B2A44.toInt())
        EntryArt.all.forEachIndexed { i, (st, name) ->
            val row = i / 2; val x0 = (i % 2) * 800f
            listOf(0.3f, 0.6f).forEachIndexed { k, p ->
                val cx = x0 + 230f + k * 370f; val cy = row * 230f + 115f
                val r = RectF(cx - 130, cy - 45, cx + 130, cy + 45)
                EntryArt.draw(c, st, r, 45f, 0xFF86DE8A.toInt(), p, 1f, 2.4f, 5000L + (p * 900).toLong())
                c.drawRoundRect(r, 45f, 45f, Paint().apply { color = Color.BLACK })
                if (k == 0) c.drawText(name, cx - 70, cy + 8, lab)
            }
        }
        save(b, "entries")
    }

    @Test fun icons() {
        IconLibrary.start(RuntimeEnvironment.getApplication())
        val all = IconLibrary.entries
        println("LIB " + all.size + " " + IconLibrary.categories)
        val pick = all.filterIndexed { i, _ -> i % 20 == 0 }
        val b = Bitmap.createBitmap(1300, (pick.size / 24 + 1) * 54, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(Color.BLACK)
        pick.forEachIndexed { i, e -> Glyphs.draw(c, e.key, (i % 24) * 54f + 5, (i / 24) * 54f + 27, 44f, Color.WHITE) }
        save(b, "icons")
        val bad = all.filter { runCatching { Glyphs.draw(c, it.key, 0f, 0f, 24f, 0) }.isFailure }
        println("BAD " + bad.map { it.key })
    }

    private fun shot(n: String, key: String, layout: String) {
        val app = RuntimeEnvironment.getApplication()
        IconLibrary.start(app); IconLibrary.entries.size
        Prefs.setStr(app, Prefs.EDITOR_LAYOUT, layout)
        rule.mainClock.autoAdvance = false
        rule.setContent { NesosTheme { ItemScreen(key) {} } }
        repeat(60) { rule.mainClock.advanceTimeBy(50) }
        rule.onRoot().captureRoboImage("out/$n.png")
    }

    @Test fun editorTabs() = shot("editor_tabs", Prefs.LIVE_PROGRESS, "tabs")
    @Test fun editorMedia() = shot("editor_both", Prefs.MEDIA, "both")
    @Test fun tutorial() {
        rule.mainClock.autoAdvance = false
        rule.setContent { NesosTheme { Onboarding(0) {} } }
        repeat(20) { rule.mainClock.advanceTimeBy(50) }
        rule.onRoot().captureRoboImage("out/tutorial.png")
    }
}
