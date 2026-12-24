@file:OptIn(ExperimentalMaterial3Api::class)

package com.emill21.nesos

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Re-theme live when the app theme settings change.
            var themeTick by remember { mutableIntStateOf(0) }
            val listener = remember {
                SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
                    if (k == Prefs.APP_THEME || k == Prefs.APP_COLORS || k == null) themeTick++
                }
            }
            DisposableEffect(Unit) {
                val sp = Prefs.sp(this@MainActivity)
                sp.registerOnSharedPreferenceChangeListener(listener)
                onDispose { sp.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            NesosTheme(themeTick) {
                NesosApp(resumeTick, Page.entries.firstOrNull { it.name == intent.getStringExtra("page") } ?: Page.HOME)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}

private val NesosDark = darkColorScheme(
    primary = Color(0xFFC4B5FD),
    onPrimary = Color(0xFF2E1065),
    primaryContainer = Color(0xFF4C1D95),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = Color(0xFFA5B4FC),
    secondaryContainer = Color(0xFF312E81),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = Color(0xFF67E8F9),
    tertiaryContainer = Color(0xFF155E75),
    onTertiaryContainer = Color(0xFFCFFAFE),
    background = Color(0xFF0E0C15),
    surface = Color(0xFF0E0C15),
    surfaceContainerLowest = Color(0xFF0A0910),
    surfaceContainerLow = Color(0xFF15121E),
    surfaceContainer = Color(0xFF1A1724),
    surfaceContainerHigh = Color(0xFF221E2E),
    surfaceContainerHighest = Color(0xFF2B2639),
    onSurface = Color(0xFFECE8F5),
    onSurfaceVariant = Color(0xFFB3ACC4),
    outlineVariant = Color(0xFF3A3448),
)

private val NesosLight = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = Color(0xFF4F46E5),
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E1B4B),
    tertiary = Color(0xFF0E7490),
    tertiaryContainer = Color(0xFFCFFAFE),
    onTertiaryContainer = Color(0xFF083344),
    background = Color(0xFFFBFAFF),
    surface = Color(0xFFFBFAFF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F3FD),
    surfaceContainer = Color(0xFFF1EDFA),
    surfaceContainerHigh = Color(0xFFEBE6F6),
    surfaceContainerHighest = Color(0xFFE4DEF1),
    onSurface = Color(0xFF1B1726),
    onSurfaceVariant = Color(0xFF5F586E),
    outlineVariant = Color(0xFFD6CFE4),
)

@Composable
fun NesosTheme(tick: Int = 0, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val themePref = remember(tick) { Prefs.str(ctx, Prefs.APP_THEME) }
    val colorsPref = remember(tick) { Prefs.str(ctx, Prefs.APP_COLORS) }
    val dark = when (themePref) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val scheme: ColorScheme = if (colorsPref != "nesos" && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        if (dark) NesosDark else NesosLight
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

fun accessibilityOn(ctx: Context): Boolean {
    if (IslandService.instance != null) return true
    val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    val me = ComponentName(ctx, IslandService::class.java)
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
}

fun notificationsOn(ctx: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

enum class Page(val title: String, val subtitle: String, val icon: ImageVector, val color: Color) {
    HOME("Nesos", "", Icons.Rounded.Tune, Color.Gray),
    APPEARANCE("Look", "Colors, corners, skins, text", Icons.Rounded.Palette, Color(0xFFEC6AA0)),
    RESTING("Resting island", "What it shows, pet, quick toggles", Icons.Rounded.Pets, Color(0xFF8BC34A)),
    LAYOUT("Size & position", "Camera fit, status bar, cards, two at once", Icons.Rounded.OpenWith, Color(0xFF5B8DEF)),
    ANIMATION("Animations", "Morph style, speed and effects", Icons.Rounded.AutoAwesome, Color(0xFFA574F2)),
    MUSIC("Music", "Pill, waveform, player, music gestures", Icons.Rounded.MusicNote, Color(0xFFF26D5B)),
    NOTIFICATIONS("Notifications", "Pop-ups, privacy, hidden apps", Icons.Rounded.Notifications, Color(0xFFE9A72F)),
    LIVE("Live activities", "Media, flashlight, timers, calls, speed", Icons.Rounded.Timer, Color(0xFFF2853D)),
    BATTERY("Battery & charging", "Live stats, charging animation, alerts", Icons.Rounded.BatteryChargingFull, Color(0xFF34B87A)),
    ALERTS("Events", "Wi-Fi, Bluetooth, hotspot, theme and more", Icons.Rounded.Campaign, Color(0xFF2FB4C2)),
    WEATHER("Weather", "Temperature and rain alerts", Icons.Rounded.WbSunny, Color(0xFFF5B83D)),
    PHONE("Privacy", "Camera & mic dots, timer chip", Icons.Rounded.Videocam, Color(0xFF5E9CF2)),
    BEHAVIOUR("Behavior", "When to hide, screen time, haptics", Icons.Rounded.Tune, Color(0xFF7C8796)),
    GESTURES("Gestures", "Double-tap, long-press, swipes", Icons.Rounded.TouchApp, Color(0xFF4FA3E8)),
    MODES("Automatic modes", "Change by time, place or app", Icons.Rounded.Schedule, Color(0xFF9A8CF5)),
    DOCK("App dock & calculator", "Your apps and a calculator in the island", Icons.Rounded.Apps, Color(0xFF3FB6A8)),
    BUILDER("Animation builder", "Make your own, then use it anywhere", Icons.Rounded.Animation, Color(0xFFE2739F)),
    ABOUT("About & help", "Permissions, updates, app theme, reset", Icons.Rounded.Info, Color(0xFF8E8E93)),
}

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    CUSTOMISE("Customize", Icons.Rounded.Palette),
    NOTES("Notes", Icons.Rounded.Description),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

@Composable
fun NesosApp(resumeTick: Int, startPage: Page = Page.HOME) {
    val ctx = LocalContext.current
    var onboarded by remember { mutableStateOf(Prefs.bool(ctx, Prefs.ONBOARDED)) }
    if (!onboarded) {
        Onboarding(resumeTick) {
            Prefs.setBool(ctx, Prefs.ONBOARDED, true)
            onboarded = true
        }
        return
    }

    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var page by rememberSaveable { mutableStateOf(startPage) }
    var resetKey by remember { mutableIntStateOf(0) }
    // An item's own settings page (opened by tapping an event or live activity row).
    var item by rememberSaveable { mutableStateOf<String?>(null) }
    var lastItem by remember { mutableStateOf("") }
    item?.let { lastItem = it }
    // Goes up when the customizer closes, so Home shows any switch changed in there.
    var closes by remember { mutableIntStateOf(0) }
    // Home's open tab and scroll spot, kept here so coming back from a page lands where you were.
    val homeScroll = androidx.compose.foundation.rememberScrollState()
    val homeScope = androidx.compose.runtime.rememberCoroutineScope()
    var homePick by rememberSaveable { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(item) { if (item == null) closes++ }
    BackHandler(enabled = page != Page.HOME) { page = Page.HOME }
    BackHandler(enabled = page == Page.HOME && tab != Tab.HOME) { tab = Tab.HOME }
    BackHandler(enabled = item != null) { item = null }

    androidx.compose.runtime.CompositionLocalProvider(LocalOpenItem provides { k: String -> item = k }) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            val forward = targetState != Page.HOME
            if (forward) {
                (slideInHorizontally(tween(340)) { it / 3 } + fadeIn(tween(260))) togetherWith
                    (slideOutHorizontally(tween(340)) { -it / 8 } + fadeOut(tween(200)))
            } else {
                (slideInHorizontally(tween(340)) { -it / 8 } + fadeIn(tween(260))) togetherWith
                    (slideOutHorizontally(tween(340)) { it / 3 } + fadeOut(tween(200)))
            }
        },
        label = "pages",
    ) { p ->
        if (p == Page.HOME) {
            // The bar floats over the content, which scrolls underneath it.
            val pad = androidx.compose.foundation.layout.PaddingValues(bottom = FloatingBarSpace)
            androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 24 }) togetherWith fadeOut(tween(150)) },
                    label = "tabs",
                ) { t ->
                    androidx.compose.runtime.key(resetKey) {
                        when (t) {
                            Tab.HOME -> HomeTab(
                                pad, resumeTick, closes, homePick,
                                onPick = {
                                    homePick = it
                                    homeScope.launch { homeScroll.scrollTo(0) }
                                },
                                scroll = homeScroll, open = { page = it }, goTab = { tab = it },
                            )
                            Tab.CUSTOMISE -> CustomiseTab(pad) { page = it }
                            Tab.NOTES -> NotesTab(pad, resumeTick)
                            Tab.SETTINGS -> GroupTab(pad, "Settings", "How the island looks and works. What it shows is on Home. Search finds everything.", settingsGroups) { page = it }
                        }
                    }
                }
                FloatingBar(Tab.entries, tab, Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) { tab = it }
            }
            }
        } else {
            val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
            Scaffold(
                modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
                topBar = {
                    LargeTopAppBar(
                        title = { Text(p.title, fontWeight = FontWeight.Bold) },
                        navigationIcon = {
                            IconButton(onClick = { page = Page.HOME }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                            }
                        },
                        scrollBehavior = scroll,
                    )
                },
            ) { pad ->
                androidx.compose.runtime.key(resetKey) {
                    SettingsPage(p, pad, resumeTick, onResetAll = { resetKey++ })
                }
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = item != null,
        enter = slideInHorizontally(tween(340)) { it / 3 } + fadeIn(tween(260)),
        exit = slideOutHorizontally(tween(300)) { it / 3 } + fadeOut(tween(200)),
    ) {
        if (lastItem.isNotEmpty()) ItemScreen(lastItem) { item = null }
    }
    }
    }
}

val islandPages = listOf(Page.APPEARANCE, Page.RESTING, Page.LAYOUT, Page.ANIMATION, Page.BUILDER)
val featurePages = listOf(Page.MUSIC, Page.NOTIFICATIONS, Page.LIVE, Page.ALERTS, Page.BATTERY, Page.WEATHER)
val settingsPages = listOf(Page.MODES, Page.DOCK, Page.GESTURES, Page.BEHAVIOUR, Page.PHONE, Page.ABOUT)

/** Pages for the Settings tab. What the island shows ([featurePages]) lives on Home; search still finds it. */
val settingsGroups = listOf(
    "The island" to islandPages,
    "How it works" to settingsPages,
)
