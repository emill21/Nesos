@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.emill21.nesos

import android.Manifest
import android.content.Context
import android.location.Geocoder
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// ---------------------------------------------------------------- App dock & calculator

@Composable
fun DockPage() {
    val ctx = LocalContext.current
    var pkgs by remember { mutableStateOf(Dock.load(ctx)) }
    var pick by remember { mutableStateOf(false) }
    val set: (List<String>) -> Unit = {
        pkgs = it.distinct().take(Dock.MAX)
        Dock.save(ctx, pkgs)
    }
    val apps by produceState(emptyMap<String, AppEntry>(), pkgs) {
        value = withContext(Dispatchers.IO) { pkgs.mapNotNull { p -> appEntry(ctx, p)?.let { p to it } }.toMap() }
    }
    Section("Opening it") {
        PrefSwitch("Swipe down on the island", "Works while the island is resting", Prefs.TOGGLES_DRAWER)
        RowDivider()
        PrefChoice(
            "Opens on", Prefs.DRAWER_FIRST,
            listOf("toggles" to "Toggles", "dock" to "Apps", "calc" to "Calculator", "last" to "Last used"),
            desc = "You can switch between all three once it's open. Double-tap and long-press can open them too, under Gestures",
        )
    }
    Section("Apps on the dock") {
        if (pkgs.isEmpty()) Hint("Nothing yet. Add up to ${Dock.MAX} apps.", Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
        pkgs.forEachIndexed { i, p ->
            val app = apps[p]
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val icon = app?.icon
                if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(38.dp)) else Spacer(Modifier.size(38.dp))
                Text(app?.label ?: "…", style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 14.dp))
                IconButton(enabled = i > 0, onClick = { set(pkgs.toMutableList().apply { add(i - 1, removeAt(i)) }) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Move ${app?.label ?: "app"} up") }
                IconButton(enabled = i < pkgs.size - 1, onClick = { set(pkgs.toMutableList().apply { add(i + 1, removeAt(i)) }) }) { Icon(Icons.Rounded.KeyboardArrowDown, "Move ${app?.label ?: "app"} down") }
                IconButton(onClick = { set(pkgs - p) }) { Icon(Icons.Rounded.Close, "Remove ${app?.label ?: "app"}") }
            }
        }
        FilledTonalButton(onClick = { pick = true }, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Text("Add or remove apps", modifier = Modifier.padding(start = 8.dp))
        }
    }
    if (pick) AppChooser("Apps on the dock", pkgs.toSet(), { p, on -> if (!on) set(pkgs - p) else if (pkgs.size < Dock.MAX) set(pkgs + p) }) { pick = false }
}

// ---------------------------------------------------------------- Automatic modes

private fun triggerIcon(t: String): ImageVector = when (t) {
    "place" -> Icons.Rounded.LocationOn
    "app" -> Icons.Rounded.Apps
    else -> Icons.Rounded.Schedule
}

private val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

private fun describe(m: Mode): String = when (m.trigger) {
    "place" -> if (m.lat == null) "No place set yet" else "At ${m.place.ifBlank { "your saved place" }}"
    "app" -> if (m.apps.isEmpty()) "No apps picked yet" else if (m.apps.size == 1) "While 1 app is open" else "While any of ${m.apps.size} apps is open"
    else -> {
        val d = when (m.days) {
            (1..7).toSet() -> "every day"
            (1..5).toSet() -> "weekdays"
            setOf(6, 7) -> "weekends"
            else -> m.days.sorted().joinToString(", ") { dayNames[it - 1] }.ifEmpty { "no days" }
        }
        "${Modes.clock(m.from)} to ${Modes.clock(m.to)}, $d"
    }
}

@Composable
fun ModesPage() {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var modes by remember { mutableStateOf(Modes.load(ctx)) }
    var edit by remember { mutableStateOf<Mode?>(null) }
    var live by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(Unit) {
        while (true) {
            live = IslandService.instance?.activeModes() ?: emptySet()
            delay(1000)
        }
    }
    val save: (List<Mode>) -> Unit = {
        modes = it
        Modes.save(ctx, it)
    }
    val id = { "m" + System.currentTimeMillis() }
    if (modes.isEmpty()) {
        Hint("A mode changes the island by itself, then puts everything back when it ends. Your saved settings never change.", Modifier.padding(horizontal = 8.dp))
    }
    modes.forEachIndexed { i, m ->
        Surface(onClick = { edit = m }, shape = RoundedCornerShape(26.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(46.dp).background(if (m.id in live) scheme.primary else Tiles.lilac, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    Icon(triggerIcon(m.trigger), contentDescription = null, tint = if (m.id in live) scheme.onPrimary else Color(0xFF1C1B22))
                }
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(m.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(describe(m), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    if (m.id in live) Text("On now", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                    else if (m.changes.isEmpty()) Text("Doesn't change anything yet", style = MaterialTheme.typography.bodyMedium, color = scheme.error)
                }
                if (i > 0) IconButton(onClick = { save(modes.toMutableList().apply { add(i - 1, removeAt(i)) }) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Move ${m.name} up") }
                CheckSwitch(checked = m.on, onCheckedChange = { on -> save(modes.map { if (it.id == m.id) it.copy(on = on) else it }) })
            }
        }
    }
    if (modes.size > 1) Hint("If two modes are on at once and disagree, the higher one wins.", Modifier.padding(horizontal = 8.dp))

    GroupLabel("Add a mode")
    @Composable
    fun Starter(name: String, desc: String, trigger: String, make: () -> Mode) {
        Surface(onClick = { edit = make() }, shape = RoundedCornerShape(26.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(triggerIcon(trigger), contentDescription = null, tint = scheme.primary)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Text(desc, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.Add, contentDescription = null, tint = scheme.onSurfaceVariant)
            }
        }
    }
    Starter("At a time", "Like quiet nights or school hours", "time") {
        Mode(id(), "Night", changes = mapOf("notifs" to "off", "events" to "off"))
    }
    Starter("In a place", "Like home, work or the gym", "place") {
        Mode(id(), "Work", trigger = "place", changes = mapOf("words" to "off", "haptics" to "on"))
    }
    Starter("While an app is open", "Like games, videos or maps", "app") {
        Mode(id(), "Gaming", trigger = "app", changes = mapOf("notifs" to "off", "events" to "off"))
    }
    Section { PrefSwitch("Show a pill when a mode starts", null, Prefs.MODE_PILL) }

    edit?.let { m ->
        ModeEditor(
            m, modes.any { it.id == m.id },
            onSave = { n ->
                save(if (modes.any { it.id == n.id }) modes.map { if (it.id == n.id) n else it } else modes + n)
                edit = null
            },
            onDelete = {
                save(modes.filter { it.id != m.id })
                edit = null
            },
        ) { edit = null }
    }
}

@Composable
private fun ModeEditor(start: Mode, exists: Boolean, onSave: (Mode) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var m by remember(start.id) { mutableStateOf(start) }
    var clock by remember { mutableStateOf<String?>(null) }
    var apps by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = scheme.surfaceContainerLow,
        contentColor = scheme.onSurface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OutlinedTextField(m.name, { m = m.copy(name = it.take(24)) }, label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth())
                Section("Turns on") {
                    Chips(listOf("time" to "At a time", "place" to "In a place", "app" to "With an app"), m.trigger) { m = m.copy(trigger = it) }
                    when (m.trigger) {
                        "time" -> {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf("from" to m.from, "to" to m.to).forEach { (k, v) ->
                                    Surface(onClick = { clock = k }, shape = RoundedCornerShape(20.dp), color = scheme.surfaceContainerHighest, modifier = Modifier.weight(1f)) {
                                        Column(Modifier.padding(14.dp)) {
                                            Text(if (k == "from") "Starts" else "Ends", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                                            Text(Modes.clock(v), style = MaterialTheme.typography.titleLarge)
                                        }
                                    }
                                }
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                dayNames.forEachIndexed { i, n ->
                                    val on = i + 1 in m.days
                                    FilterChip(on, { m = m.copy(days = if (on) m.days - (i + 1) else m.days + (i + 1)) }, { Text(n) }, shape = CircleShape)
                                }
                            }
                            if (m.to < m.from) Hint("Ends the next morning. The days are the ones it starts on.", Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                        }
                        "place" -> PlacePicker(m) { m = it }
                        else -> {
                            Hint(if (m.apps.isEmpty()) "Pick at least one app." else "${m.apps.size} picked", Modifier.padding(horizontal = 20.dp))
                            FilledTonalButton(onClick = { apps = true }, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { Text("Pick apps") }
                        }
                    }
                }
                Section("Alerts") { Modes.alerts.forEach { ChangeRow(it.id, it.title, it.options, m) { n -> m = n } } }
                Section("Look") {
                    Modes.looks.forEach { ChangeRow(it.id, it.title, it.options, m) { n -> m = n } }
                    val mixes = remember { Mixes.load(ctx) }
                    if (mixes.isNotEmpty()) ChangeRow("mix", "Animation", mixes.map { it.id to it.name }, m) { n -> m = n }
                    else Hint("Animations you save in the animation builder can go here too.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (exists) IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "Delete this mode", tint = scheme.error) }
                Button(onClick = { onSave(m.copy(name = m.name.trim().ifEmpty { "Mode" })) }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Save") }
            }
        }
    }
    clock?.let { which ->
        val v = if (which == "from") m.from else m.to
        val st = rememberTimePickerState(v / 60 % 24, v % 60, android.text.format.DateFormat.is24HourFormat(ctx))
        AlertDialog(
            onDismissRequest = { clock = null },
            confirmButton = {
                TextButton(onClick = {
                    val n = st.hour * 60 + st.minute
                    m = if (which == "from") m.copy(from = n) else m.copy(to = n)
                    clock = null
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { clock = null }) { Text("Cancel") } },
            title = { Text(if (which == "from") "Starts at" else "Ends at") },
            text = { TimePicker(st) },
        )
    }
    if (apps) AppChooser("Turn on with", m.apps, { p, on -> m = m.copy(apps = if (on) m.apps + p else m.apps - p) }) { apps = false }
}

@Composable
private fun Chips(options: List<Pair<String, String>>, value: String, onPick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, name) ->
            FilterChip(
                v == value, { onPick(v) }, { Text(name) }, shape = RoundedCornerShape(12.dp),
                leadingIcon = if (v == value) ({ Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }) else null,
            )
        }
    }
}

/** One thing a mode can change. "No change" leaves your own setting alone. */
@Composable
private fun ChangeRow(id: String, title: String, options: List<Pair<String, String>>, m: Mode, set: (Mode) -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 20.dp))
        Chips(listOf("" to "No change") + options, m.changes[id] ?: "") { v -> set(m.copy(changes = if (v.isEmpty()) m.changes - id else m.changes + (id to v))) }
    }
}

@Composable
private fun PlacePicker(m: Mode, set: (Mode) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    val always = remember(tick) { canLocateAlways(ctx) }
    val latest = androidx.compose.runtime.rememberUpdatedState(m)
    val useHere: () -> Unit = {
        status = "Finding you…"
        try {
            val lm = ctx.getSystemService(LocationManager::class.java)
            lm.getCurrentLocation(locationProvider(lm), null, ctx.mainExecutor) { loc ->
                if (loc == null) status = "Couldn't find you. Check that location is on, or type an address."
                else {
                    set(latest.value.copy(lat = loc.latitude, lon = loc.longitude, place = "where you saved it"))
                    status = ""
                }
            }
        } catch (_: Exception) {
            status = "Couldn't find you. Try typing an address."
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        tick++
        if (got.values.any { it }) useHere() else status = "Location permission wasn't given."
    }
    val askAlways = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val askBasic = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        tick++
        if (got.values.any { it }) askAlways.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }
    val both = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (m.lat == null) "No place set yet" else "Set to ${m.place}", style = MaterialTheme.typography.bodyLarge)
        if (status.isNotEmpty()) Hint(status)
        FilledTonalButton(onClick = { if (canLocate(ctx)) useHere() else ask.launch(both) }) {
            Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(20.dp))
            Text("Use where I am now", modifier = Modifier.padding(start = 8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it }, label = { Text("Or type an address") }, singleLine = true, shape = RoundedCornerShape(20.dp), modifier = Modifier.weight(1f))
            TextButton(onClick = {
                val q = query.trim()
                if (q.isEmpty()) return@TextButton
                status = "Searching…"
                scope.launch {
                    val hit = withContext(Dispatchers.IO) { findAddress(ctx, q) }
                    if (hit == null) status = "Couldn't find that. Try adding the city."
                    else {
                        set(latest.value.copy(lat = hit.first, lon = hit.second, place = q))
                        status = ""
                    }
                }
            }) { Text("Set") }
        }
        Text("Within ${if (m.radius >= 1000) "${m.radius / 100 / 10f} km" else "${m.radius} m"}", style = MaterialTheme.typography.bodyLarge)
        Slider(m.radius.toFloat(), { set(m.copy(radius = (it / 50).roundToInt() * 50)) }, valueRange = 100f..2000f)
        if (!always) {
            Hint("To notice when you arrive, Nesos needs location set to “Allow all the time”. It checks only while the screen is on, and your location never leaves the phone.")
            Button(onClick = { if (canLocate(ctx)) askAlways.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) else askBasic.launch(both) }) { Text("Allow all the time") }
        }
    }
}

@Suppress("DEPRECATION")
private fun findAddress(c: Context, q: String): Pair<Double, Double>? = try {
    Geocoder(c).getFromLocationName(q, 1)?.firstOrNull()?.let { it.latitude to it.longitude }
} catch (_: Exception) {
    null
}

// ---------------------------------------------------------------- Animation builder

@Composable
fun BuilderPage() {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val item = remember { Items.byKey(Prefs.EV_BT_ON) ?: Items.all.first() }
    var saved by remember { mutableStateOf(Mixes.load(ctx)) }
    var mix by remember { mutableStateOf(Mix("x" + System.currentTimeMillis(), "", CustomMotion(x = 0, y = 26, size = 60, curve = "spring").toString(), 1f, "none", "sparkle")) }
    var use by remember { mutableStateOf<Mix?>(null) }
    val clock = rememberClock()
    val own = CustomMotion.isCustom(mix.motion)
    val cm = CustomMotion.parse(mix.motion).takeIf { own } ?: CustomMotion()
    val side = remember(mix) { SideStyle(motion = mix.motion, speed = mix.speed, effect = mix.effect) }

    Surface(shape = RoundedCornerShape(40.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(156.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { LoopingPill(item, mix, clock) }
    }

    Section("How it comes in") {
        Chips(listOf("own" to "Build your own", "ready" to "Ready-made"), if (own) "own" else "ready") {
            if (it == "own" && !own) mix = mix.copy(motion = CustomMotion().toString())
            if (it == "ready" && own) mix = mix.copy(motion = "pop")
        }
        if (own) {
            val put: (CustomMotion) -> Unit = { mix = mix.copy(motion = it.toString()) }
            Dial("Sideways", if (cm.x == 0) "None" else if (cm.x > 0) "From the camera" else "From the edge", cm.x, -30, 30) { put(cm.copy(x = it)) }
            Dial("Up and down", if (cm.y == 0) "None" else if (cm.y > 0) "From below" else "From above", cm.y, -40, 40) { put(cm.copy(y = it)) }
            Dial("Turn", "${cm.turn}°", cm.turn, -360, 360, 15) { put(cm.copy(turn = it)) }
            Dial("Starting size", "${cm.size}%", cm.size, 0, 250, 5) { put(cm.copy(size = it)) }
            Text("How it settles", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 20.dp, top = 6.dp))
            Chips(listOf("smooth" to "Smooth", "spring" to "Springy", "bounce" to "Bouncy", "over" to "Overshoot"), cm.curve) { put(cm.copy(curve = it)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Fade in", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                CheckSwitch(cm.fade, { put(cm.copy(fade = it)) })
            }
        } else {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) { MotionStrip(item, side, false, false, mix.motion, clock) { mix = mix.copy(motion = it) } }
        }
        Dial("Speed", "${mix.speed}×", (mix.speed * 20).roundToInt(), 5, 60) { mix = mix.copy(speed = it / 20f) }
    }
    Section("While it's showing") {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) { EffectStrip(item, side, false, false, mix.effect, clock) { mix = mix.copy(effect = it) } }
    }
    Section("Around the island") {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) { EntryStrip(false, mix.entry, clock) { mix = mix.copy(entry = it) } }
    }
    Section("Save it") {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(mix.name, { mix = mix.copy(name = it.take(24)) }, label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth())
            val named = { mix.copy(name = mix.name.trim().ifEmpty { "Animation ${saved.size + 1}" }) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    mix = named()
                    Mixes.put(ctx, mix)
                    saved = Mixes.load(ctx)
                }) { Text("Save") }
                FilledTonalButton(onClick = {
                    mix = named()
                    Mixes.put(ctx, mix)
                    saved = Mixes.load(ctx)
                    use = mix
                }) { Text("Save and use on…") }
            }
        }
    }
    if (saved.isNotEmpty()) GroupLabel("Your animations")
    saved.forEach { s ->
        Surface(onClick = { mix = s }, shape = RoundedCornerShape(26.dp), color = if (s.id == mix.id) scheme.secondaryContainer else scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(Motions.label(s.motion), IconFx.label(s.effect).takeIf { s.effect != "none" }, EntryArt.label(s.entry).takeIf { s.entry != "none" }).joinToString(" + "),
                        style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { use = s }) { Text("Use on…") }
                IconButton(onClick = {
                    Mixes.remove(ctx, s.id)
                    saved = Mixes.load(ctx)
                    if (mix.id == s.id) mix = s.copy(id = "x" + System.currentTimeMillis(), name = "")
                }) { Icon(Icons.Rounded.Delete, "Delete ${s.name}") }
            }
        }
    }
    if (saved.isNotEmpty()) {
        TextButton(onClick = { mix = Mix("x" + System.currentTimeMillis(), "", CustomMotion().toString()) }) { Text("Start a new one") }
    }

    use?.let { m ->
        var chosen by remember(m.id) { mutableStateOf(emptySet<String>()) }
        AlertDialog(
            onDismissRequest = { use = null },
            title = { Text("Use ${m.name} on") },
            text = {
                Column(Modifier.height(420.dp).verticalScroll(rememberScrollState())) {
                    @Composable
                    fun Line(text: String, on: Boolean, bold: Boolean = false, flip: () -> Unit) {
                        Surface(onClick = flip, color = Color.Transparent) {
                            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(on, { flip() })
                                Text(text, fontWeight = if (bold) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    val every = remember { Items.all.map { it.key }.toSet() }
                    Line("Everything", chosen.size == every.size, true) { chosen = if (chosen.size == every.size) emptySet() else every }
                    (Items.live + Items.events).forEach { g ->
                        g.items.forEach { i -> Line(i.title, i.key in chosen) { chosen = if (i.key in chosen) chosen - i.key else chosen + i.key } }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = chosen.isNotEmpty(), onClick = {
                    Mixes.apply(ctx, m, chosen)
                    use = null
                }) { Text("Use") }
            },
            dismissButton = { TextButton(onClick = { use = null }) { Text("Cancel") } },
        )
    }
}

/** A pill that keeps opening with [mix], drawn exactly as the island draws it. */
@Composable
private fun LoopingPill(item: IslandItem, mix: Mix, clock: androidx.compose.runtime.State<Long>) {
    val style = remember(mix) { mix.on(ItemStyle()) }
    val start = remember(mix) { System.currentTimeMillis() }
    val t = ((clock.value - start) % 4200L).toFloat()
    val slide = (t / (Motions.ms(mix.motion) / mix.speed.coerceIn(0.2f, 4f))).coerceIn(0f, 1f)
    IslandPreview(item, style, true, slide, slide, 1f, (t / 900f).coerceIn(0f, 1f), clock.value)
}

@Composable
private fun Dial(title: String, value: String, v: Int, min: Int, max: Int, step: Int = 1, set: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 2.dp)) {
        Row {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(v.toFloat(), { x ->
            val n = (x / step).roundToInt() * step
            if (n != v) set(n.coerceIn(min, max))
        }, valueRange = min.toFloat()..max.toFloat())
    }
}
