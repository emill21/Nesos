@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.emill21.nesos

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A titled group of settings on a rounded card. */
@Composable
fun Section(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 20.dp, bottom = 8.dp, top = 6.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 6.dp), content = content)
        }
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
fun RowDivider() {
    HorizontalDivider(
        Modifier.padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
    )
}

/** Coloured round icon used for categories. */
@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Int = 40) {
    Box(
        Modifier
            .size(size.dp)
            .background(color.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size((size * 0.55f).dp))
    }
}

@Composable
fun NavRow(icon: ImageVector, color: Color, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, color)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Hint(subtitle, Modifier.padding(top = 1.dp))
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun PrefSwitch(
    title: String,
    desc: String?,
    key: String,
    onChanged: ((Boolean) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Prefs.bool(ctx, key)) }
    val set: (Boolean) -> Unit = {
        on = it
        Prefs.setBool(ctx, key, it)
        onChanged?.invoke(it)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { set(!on) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (desc != null) Hint(desc, Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(14.dp))
        CheckSwitch(checked = on, onCheckedChange = set)
    }
}

/** A Material 3 switch with a tick or cross in its thumb. */
@Composable
fun CheckSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        thumbContent = {
            Icon(
                if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize),
            )
        },
    )
}

/** Opens an item's own settings page (set by the app's top level). */
val LocalOpenItem = androidx.compose.runtime.staticCompositionLocalOf<((String) -> Unit)?> { null }

/**
 * One event or live activity: a pastel icon tile, a title and when it shows, and a switch,
 * on its own rounded card. Tap the row for its own look; turned-off rows fade back.
 */
@Composable
fun EventRow(
    icon: ImageVector,
    tile: Color,
    title: String,
    desc: String,
    key: String,
    onChanged: ((Boolean) -> Unit)? = null,
    onOpen: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Prefs.bool(ctx, key)) }
    val set: (Boolean) -> Unit = {
        on = it
        Prefs.setBool(ctx, key, it)
        onChanged?.invoke(it)
    }
    val fade = if (on) 1f else 0.55f
    val openItem = LocalOpenItem.current
    Surface(
        onClick = { if (onOpen != null) onOpen() else if (openItem != null) openItem(key) else set(!on) },
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(46.dp)
                    .alpha(fade)
                    .background(tile, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Color(0xFF1C1B22), modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).alpha(fade)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .width(1.dp)
                    .height(34.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            Spacer(Modifier.width(12.dp))
            CheckSwitch(checked = on, onCheckedChange = set)
        }
    }
}

/** A heading above a run of [EventRow]s. */
@Composable
fun GroupLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 2.dp),
    )
}

/** Pastel tiles for event icons, as on the Events and Live pages. */
object Tiles {
    val green = Color(0xFF8EE3A0)
    val mint = Color(0xFF7FDDCB)
    val pink = Color(0xFFF7A8C8)
    val rose = Color(0xFFF4A3A0)
    val coral = Color(0xFFFFAE8C)
    val orange = Color(0xFFFFC183)
    val yellow = Color(0xFFF4D774)
    val sky = Color(0xFF8CCBF6)
    val cyan = Color(0xFF7ED8E6)
    val lilac = Color(0xFFCDB6FA)
    val grey = Color(0xFFC9CBD2)
}

/**
 * A row of chips to pick one option. With [isBool] the option values are "true"/"false"
 * and the setting is stored as a switch.
 */
@Composable
fun PrefChoice(
    title: String,
    key: String,
    options: List<Pair<String, String>>,
    desc: String? = null,
    isBool: Boolean = false,
) {
    val ctx = LocalContext.current
    var value by remember {
        mutableStateOf(if (isBool) Prefs.bool(ctx, key).toString() else Prefs.str(ctx, key))
    }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (desc != null) Hint(desc, Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (v, label) ->
                val selected = value == v
                FilterChip(
                    selected = selected,
                    onClick = {
                        value = v
                        if (isBool) Prefs.setBool(ctx, key, v == "true") else Prefs.setStr(ctx, key, v)
                    },
                    label = { Text(label) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                    } else null,
                    shape = RoundedCornerShape(12.dp),
                )
            }
        }
    }
}

@Composable
fun PrefSlider(
    title: String,
    key: String,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    desc: String? = null,
    label: (Float) -> String,
) {
    val ctx = LocalContext.current
    var v by remember { mutableFloatStateOf(Prefs.float(ctx, key).coerceIn(range.start, range.endInclusive)) }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (desc != null) Hint(desc, Modifier.padding(top = 2.dp))
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    label(v),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Slider(
            value = v,
            onValueChange = {
                v = it
                Prefs.setFloat(ctx, key, it)
            },
            valueRange = range,
            steps = steps,
        )
    }
}

@Composable
fun ActionRow(title: String, desc: String?, actionLabel: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (desc != null) Hint(desc, Modifier.padding(top = 2.dp))
        }
        TextButton(onClick = onClick) { Text(actionLabel) }
    }
}

class AppEntry(val pkg: String, val label: String, val icon: ImageBitmap?)

private fun loadApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val size = (ctx.resources.displayMetrics.density * 36).toInt()
    return pm.queryIntentActivities(launch, 0)
        .map { it.activityInfo.packageName }
        .distinct()
        .filter { it != ctx.packageName }
        .map { pkg ->
            val label = try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                pkg
            }
            val icon = try {
                pm.getApplicationIcon(pkg).toBitmap(size, size).asImageBitmap()
            } catch (_: Exception) {
                null
            }
            AppEntry(pkg, label, icon)
        }
        .sortedBy { it.label.lowercase() }
}

/** Dialog listing installed apps with checkboxes, saved to the string-set setting [key]. */
@Composable
fun AppPicker(title: String, key: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(Prefs.set(ctx, key)) }
    AppChooser(title, chosen, { pkg, on ->
        chosen = if (on) chosen + pkg else chosen - pkg
        Prefs.setSet(ctx, key, chosen)
    }, onDone)
}

/** Dialog listing installed apps with checkboxes. [onChange] gets each app as it's ticked or unticked. */
@Composable
fun AppChooser(title: String, chosen: Set<String>, onChange: (String, Boolean) -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val apps by produceState<List<AppEntry>?>(initialValue = null) {
        value = withContext(Dispatchers.Default) { loadApps(ctx) }
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(title) },
        text = {
            val list = apps
            if (list == null) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(list, key = { it.pkg }) { app ->
                        val on = app.pkg in chosen
                        val toggle = { onChange(app.pkg, !on) }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { toggle() }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val icon = app.icon
                            if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(32.dp))
                            else Spacer(Modifier.size(32.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Checkbox(checked = on, onCheckedChange = { toggle() })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Done") } },
    )
}

/** The drawer and the note box follow the same card style as everything else that drops down. */
fun cardBackdrop(c: android.content.Context, accent: Color): Color = when (Prefs.str(c, Prefs.CARD_LOOK)) {
    "tonal" -> androidx.compose.ui.graphics.lerp(Color(0xFF141419), accent, 0.18f)
    "glass" -> Color(0xD91B1B22)
    else -> Color.Black
}
