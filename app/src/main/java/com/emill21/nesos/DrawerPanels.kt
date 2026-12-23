@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.emill21.nesos

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The apps on the dock, in order. */
object Dock {
    const val MAX = 20
    fun load(c: Context): List<String> = Prefs.str(c, Prefs.DOCK_APPS).split('\n').filter { it.isNotBlank() }
    fun save(c: Context, apps: List<String>) = Prefs.setStr(c, Prefs.DOCK_APPS, apps.distinct().take(MAX).joinToString("\n"))
}

/** An app's name and icon, read off the main thread. Null if it isn't installed. */
fun appEntry(c: Context, pkg: String): AppEntry? = try {
    val pm = c.packageManager
    val px = (c.resources.displayMetrics.density * 56).toInt()
    val label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    // An icon that won't load shouldn't hide the app.
    AppEntry(pkg, label, runCatching { pm.getApplicationIcon(pkg).toBitmap(px, px).asImageBitmap() }.getOrNull())
} catch (_: Exception) {
    null
}

/** Opens a page of the Nesos app from anywhere. */
fun openNesosPage(c: Context, page: Page) {
    runCatching {
        c.startActivity(
            Intent(c, MainActivity::class.java).putExtra("page", page.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
    }
}

/** The switch between the drawer's three panels. */
@Composable
fun DrawerTabs(tab: String, onPick: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(scheme.surfaceContainerHigh).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        listOf(
            Triple("toggles", "Toggles", Icons.Rounded.ToggleOn),
            Triple("dock", "Apps", Icons.Rounded.Apps),
            Triple("calc", "Calculator", Icons.Rounded.Calculate),
        ).forEach { (id, name, icon) ->
            val on = id == tab
            val bg by animateColorAsState(if (on) scheme.primary else Color.Transparent, label = "tab")
            val fg = if (on) scheme.onPrimary else scheme.onSurfaceVariant
            Row(
                Modifier.weight(1f).height(44.dp).clip(CircleShape).background(bg).clickable { onPick(id) }.semantics { selected = on },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(19.dp))
                Text(name, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Favorite apps. Tap to open one, hold for its app info. */
@Composable
fun DockPanel(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val pkgs = remember { Dock.load(ctx) }
    val apps by produceState<List<AppEntry>?>(null) {
        value = withContext(Dispatchers.IO) { pkgs.mapNotNull { appEntry(ctx, it) } }
    }
    val list = apps
    if (pkgs.isEmpty()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("No apps here yet", color = scheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("Pick the ones you open most.", color = scheme.onSurfaceVariant, fontSize = 14.sp)
            Box(
                Modifier.padding(top = 10.dp).height(48.dp).clip(CircleShape).background(scheme.primary).clickable {
                    openNesosPage(ctx, Page.DOCK)
                    onDone()
                }.padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Pick apps", color = scheme.onPrimary, fontWeight = FontWeight.SemiBold) }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // The last spot is always the way to change the list.
        val cells: List<AppEntry?> = (list ?: emptyList()) + null
        cells.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { app ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).combinedClickable(
                            onClick = {
                                if (app == null) openNesosPage(ctx, Page.DOCK)
                                else ctx.packageManager.getLaunchIntentForPackage(app.pkg)?.let {
                                    runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                                onDone()
                            },
                            onLongClick = if (app == null) null else ({
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                                onDone()
                            }),
                        ).padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val icon = app?.icon
                        if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(52.dp))
                        else Box(Modifier.size(52.dp).background(scheme.surfaceContainerHigh, CircleShape), contentAlignment = Alignment.Center) {
                            if (app != null) Text(app.label.take(1).uppercase(), color = scheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            if (app == null) Icon(Icons.Rounded.Edit, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(22.dp))
                        }
                        Text(
                            app?.label ?: "Edit", color = scheme.onSurface, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
                        )
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A small calculator. The answer shows as you type; tap it to copy. */
@Composable
fun CalcPanel() {
    val ctx = LocalContext.current
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    var text by remember { mutableStateOf(Prefs.str(ctx, Prefs.CALC_LAST)) }
    // True right after =, so the next number starts a new sum.
    var done by remember { mutableStateOf(false) }
    val past = remember { mutableStateListOf<String>() }
    val answer = remember(text) {
        try {
            Calc.eval(text)?.let { Calc.show(it) } ?: ""
        } catch (_: Calc.DivideByZero) {
            "Can't divide by 0"
        }
    }
    val real = answer.isNotEmpty() && answer[0] != 'C'
    fun keep(t: String) {
        text = t.take(120)
        Prefs.setStr(ctx, Prefs.CALC_LAST, text)
    }
    fun press(k: String) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        when (k) {
            "C" -> keep("")
            "back" -> keep(text.dropLast(1))
            "=" -> if (real) {
                if (answer !in past) past.add(0, answer)
                while (past.size > 6) past.removeAt(past.size - 1)
                // Numbers too long to type back in stay as they are.
                val plain = answer.replace(",", "")
                if ('e' !in plain) keep(plain)
                done = true
                return
            }
            else -> keep(Calc.press(if (done && (k[0].isDigit() || k == "." || k == "( )")) "" else text, k))
        }
        done = false
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalAlignment = Alignment.End) {
            val scroll = rememberScrollState()
            androidx.compose.runtime.LaunchedEffect(text, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
            Row(Modifier.horizontalScroll(scroll)) {
                Text(text.ifEmpty { "0" }, color = if (text.isEmpty()) scheme.onSurfaceVariant else scheme.onSurface, fontSize = 34.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            Text(
                if (done || answer.isEmpty()) " " else if (real) "= $answer" else answer,
                color = if (real) scheme.primary else scheme.error, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = real, onClickLabel = "Copy the answer") {
                    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Answer", answer.replace(",", "").replace("−", "-")))
                    Toast.makeText(ctx, "Copied $answer", Toast.LENGTH_SHORT).show()
                }.padding(vertical = 6.dp),
            )
        }
        if (past.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                past.forEach { v ->
                    Box(
                        Modifier.height(36.dp).clip(CircleShape).background(scheme.surfaceContainerHigh).clickable {
                            // Drops an earlier answer into this sum.
                            val n = v.replace(",", "")
                            val last = text.lastOrNull()
                            if ('e' !in n) keep(if (done || text.isEmpty()) n else if (last != null && last in "+−×÷(") text + n else "$text×$n")
                            done = false
                        }.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(v, color = scheme.onSurface, fontSize = 13.sp, maxLines = 1) }
                }
            }
        }
        listOf(
            listOf("C", "( )", "%", "÷"), listOf("7", "8", "9", "×"), listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"), listOf("0", ".", "back", "="),
        ).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    val op = k in listOf("÷", "×", "−", "+")
                    val bg = when {
                        k == "=" -> scheme.primary
                        op -> scheme.secondaryContainer
                        k == "C" || k == "( )" || k == "%" -> scheme.surfaceContainerHighest
                        else -> scheme.surfaceContainerHigh
                    }
                    val fg = when {
                        k == "=" -> scheme.onPrimary
                        op -> scheme.onSecondaryContainer
                        k == "C" -> scheme.error
                        else -> scheme.onSurface
                    }
                    Box(
                        Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(if (op || k == "=") 20.dp else 28.dp)).background(bg)
                            .combinedClickable(onClick = { press(k) }, onLongClick = if (k == "back") ({ press("C") }) else null)
                            .semantics {
                                contentDescription = when (k) {
                                    "back" -> "Delete"
                                    "C" -> "Clear"
                                    "÷" -> "Divide"
                                    "×" -> "Times"
                                    "−" -> "Minus"
                                    "( )" -> "Brackets"
                                    else -> k
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (k == "back") Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
                        else Text(k, color = fg, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
