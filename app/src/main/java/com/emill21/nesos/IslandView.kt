package com.emill21.nesos

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The island: one shape that morphs between idle, music, live activities, alerts,
 * notifications, the music player and the charging card. Everything is drawn by hand.
 *
 * Smoothness: the shape is drawn at its absolute screen position (getLocationOnScreen),
 * so resizing the overlay window never moves it; width and height ease on staggered curves.
 */
@SuppressLint("ViewConstructor")
class IslandView(context: Context, private val host: Host) : View(context) {

    interface Host {
        /** The drawing window: fixed size, never moves, never takes touches. */
        fun setDrawWindow(width: Int, height: Int)
        /** The invisible touch window, sized to the island (screen coordinates). */
        fun setTouchRect(left: Int, top: Int, right: Int, bottom: Int, touchable: Boolean)
        fun openSettings()
        fun media(): MediaWatcher?
        fun batteryDetails(): BatteryDetails
        fun toggleTorch()
        /** Live loudness per frequency band (0..1), or null when real audio isn't available. */
        fun audioLevels(): FloatArray?
        fun outputName(): String
        fun openOutputSwitcher()
        /** Milliseconds left on the music sleep timer, or 0. */
        fun sleepLeft(): Long
        fun cycleSleepTimer()
        fun weather(): WeatherNow?
        fun cameraInUse(): Boolean
        /** Look at the status bar again shortly. */
        fun scanSoon()
        fun micInUse(): Boolean
        fun openReply(n: NotifInfo, action: NotifAction)
        fun openNote()
        /** Opens the drawer on [tab] (toggles, dock or calc), or on the one picked in settings if empty. */
        fun openToggles(tab: String)
    }

    enum class Kind { HIDDEN, IDLE, BATTERY, MEDIA, LIVE, SPLIT, ALERT, NOTIF, PLAYER, BATTERY_INFO, CALL, DOWNLOAD, TIMER, NAV, WEATHER }
    private enum class Btn { NONE, PREV, PLAY, NEXT }

    /** w/h/r/alpha = geometry; cw/ch = the size its content is laid out for. */
    private class Shape(
        val kind: Kind,
        val w: Float,
        val h: Float,
        val r: Float,
        val alpha: Float,
        val payload: Any?,
        val cw: Float = w,
        val ch: Float = h,
        /** Top edge on screen; -1 means "at the camera". */
        val y: Float = -1f,
        /** How far the pill's middle sits right of the camera. Pills hug it, so their two ends differ. */
        val off: Float = 0f,
    )

    /** How far a pill reaches from the middle of the camera on each side. */
    private class Reach(val left: Float, val right: Float) {
        val w get() = left + right
        val off get() = (right - left) / 2
    }

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private var textScale = 1f
    private fun sp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics) * textScale

    private val main = Handler(Looper.getMainLooper())
    private fun now() = SystemClock.uptimeMillis()
    /** The clock that effects and GIFs run on. It stands still while saving battery. */
    private fun fxNow() = if (saving) 0L else now()

    // ---- configuration ----
    private var screenW = 1080
    private var centerX = 540
    private var topY = 0f
    private var holeW = 0f
    private var landscape = false
    private var insetStatusVisible = true
    private var scanStatusVisible: Boolean? = null
    private var shadeOpen = false
    private var safeLeft = 0
    private var safeRight = Int.MAX_VALUE
    private var lastCutout: Rect? = null
    private var foregroundHidden = false

    // ---- settings ----
    private var enabled = true
    private var idleW = dp(96f)
    private var barH = dp(32f)
    private var musicExtra = dp(24f)
    private var edgeMargin = dp(10f)
    private var avoidIcons = true
    private var iconGap = dp(6f)
    private var camSpace = dp(2f)
    private var islandColor = Color.BLACK
    private var outline = "none"
    private var cardRadius = dp(40f)
    private var glow = false
    private var bubbleOn = true
    private var bubbleSidePref = "auto"
    private var dropCards = true
    private var dropGap = dp(8f)
    private var goo = true
    private var twoMode = "split"
    private var accentPref = "auto"
    private var cardShadow = true
    private var idleShows = "nothing"
    private var playerBg = "blur"
    private var playerVolume = true
    private var playerQueue = true
    private var pillRight = "wave"
    private var skin = "classic"
    private var playerStyle = "classic"
    private var lyricsOn = true
    private var playerActions = true
    private var outputChip = true
    private var privacyDots = true
    private var holeCx = 0f
    private var holeCy = 0f
    private var holeR = 0f
    private val statusBarH: Int by lazy {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id > 0) resources.getDimensionPixelSize(id) else dp(36f).toInt()
    }
    private var animStyle = "smooth"
    /** The morph and content styles in play right now (an item can override the global ones). */
    private var curAnim = "smooth"
    private var curContent = "fade"
    /** True while the quick note box is open: it takes the island's place. */
    private var suppressed = false
    /** The per-item style of what's showing now (null = defaults). */
    private var curStyle: ItemStyle? = null
    private val styleCache = HashMap<String, ItemStyle>()
    private val noStyle = ItemStyle()
    /** When the current item's content arrived (for its slide-in), and its entry animation. */
    private var contentAt = 0L
    private var entryAt = 0L
    private var entryStyle = "none"
    private var entryColor = Color.WHITE
    private var entrySpeed = 1f
    /** Set while drawing when a side's effect keeps moving. */
    private var frameAgain = false
    private val leftSpec = SideSpec()
    private val entryPath = Path()
    private val rightSpec = SideSpec()

    private fun isNight() =
        (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    /** Works out what one side of an item shows, from its saved style and the item's defaults. */
    private fun resolveSide(
        out: SideSpec, id: String, right: Boolean, baseColor: Int, label: String, value: String,
        glyph: String, app: android.graphics.Bitmap?, live: Boolean, mono: android.graphics.Bitmap? = null,
        ticking: String? = null,
    ): SideSpec {
        val item = Items.byKey(id)
        val st = styleFor(id).side(right)
        val variant = st.variant ?: if (item != null) ItemDefaults.variant(item, right)
            else if (live) (if (right) "timer" else "native") else (if (right) "value" else "native")
        val digits = value.filter { it.isDigit() }
        val level = digits.take(3).toIntOrNull() ?: -1
        out.glyph = glyph.ifEmpty { item?.glyph ?: "" }
        out.text = ""
        out.level = level
        out.app = null
        out.mono = null
        out.widest = null
        when {
            // The right side draws its own timers and progress rings; the left just shows the number.
            !right && (variant == "timer" || variant == "time") -> {
                out.kind = if (ticking.isNullOrEmpty()) "none" else "text"
                out.text = ticking ?: ""
                out.widest = ticking?.let { digitTemplate(it) }
            }
            variant == "native" && live && right -> out.kind = "timer"
            variant == "time" -> {
                out.kind = "time"
                out.text = value
            }
            variant == "native" -> {
                if (live) {
                    if (app != null) {
                        out.kind = "app"
                        out.app = app
                        out.mono = mono
                    } else out.kind = if (glyph.isNotEmpty()) "glyph" else "dot"
                } else out.kind = "native"
            }
            // Your own picture. If it was deleted, the item's usual icon stands in.
            variant.startsWith(PicStore.PREFIX) -> {
                val id = variant.substringAfter(':')
                if (PicStore.exists(id)) {
                    out.kind = "image"
                    out.glyph = id
                } else out.kind = "glyph"
            }
            variant.startsWith("glyph:") || variant.startsWith("ring:") || variant.startsWith("disc:") -> {
                out.kind = variant.substringBefore(':')
                out.glyph = variant.substringAfter(':')
            }
            variant.startsWith(AnimIcons.PREFIX) -> {
                out.kind = "anim"
                out.glyph = variant.substringAfter(':')
                out.on = live || AnimIcons.isOn(label, value)
                out.repeats = !saving
                out.speed = (st.speed ?: 1f).coerceIn(0.2f, 4f)
                out.age = max(0L, ((now() - contentAt) * out.speed).toLong())
            }
            variant == "iconlabel" -> {
                out.kind = "iconlabel"
                out.text = label
            }
            variant == "label" -> {
                out.kind = "label"
                out.text = label
            }
            variant == "value" -> {
                out.kind = if (value.isEmpty()) "none" else "text"
                out.text = value
            }
            variant == "percent" -> {
                out.kind = "text"
                out.text = if (level >= 0) "$level%" else value
            }
            variant == "number" -> {
                out.kind = "text"
                out.text = if (level >= 0) "$level" else value
            }
            else -> out.kind = variant // battery*, timer, dot, none
        }
        out.color = (if (isNight()) st.colorNight else st.colorDay) ?: baseColor
        out.iconStyle = st.iconStyle ?: "tonal"
        out.shape = st.shape ?: "squircle"
        out.effect = st.effect ?: "none"
        out.font = st.font ?: "default"
        out.textScale = when (st.textSize) {
            "small" -> 0.86f
            "large" -> 1.16f
            else -> 1f
        }
        out.weight = st.weight ?: ""
        out.stack = st.stack == true
        out.alignEnd = right
        out.textBg = st.iconStyle != "plain"
        out.textBgFilled = st.iconStyle == "filled"
        if (out.kind == "label" || out.kind == "text" || out.kind == "iconlabel" || out.kind == "time") {
            st.text?.let { out.text = it }
            if (st.text != null) out.widest = null
            if (st.caps == true) out.text = out.text.uppercase()
        }
        // An icon and words together.
        val w = st.words
        if (w != null && variant !in ItemDefaults.textVariants && out.kind != "none" && out.kind != "timer") {
            val said = st.text ?: ItemDefaults.words(w, label, value, ticking)
            if (said.isNotBlank()) {
                out.pairWith(if (st.caps == true) said.uppercase() else said, w != "label")
                if (st.text == null && (w == "timer" || w == "time")) out.widest = digitTemplate(out.text)
            }
        }
        return out
    }

    /** What counts on a live pill: its running time, how far along it is, or its words. */
    private fun ticking(l: LiveActivity) = l.timerText()
        ?: if (!l.isTimer && !l.isNav && !l.indeterminate && l.progressMax > 0) "${(l.progress * 100f / l.progressMax).coerceIn(0f, 100f).roundToInt()}%" else l.title

    private fun ticking(m: MediaInfo) = if (m.duration > 0) "-" + formatTime(m.duration - m.currentPosition()) else ""

    /** One side of a live pill. */
    private fun liveSide(out: SideSpec, l: LiveActivity, right: Boolean): SideSpec {
        resolveSide(out, l.item, right, liveColor(l), l.title, l.title, l.glyph, if (right) null else l.icon, true, if (right) null else l.mono, ticking(l))
        // Directions have no time or progress to draw, just the distance.
        if (l.isNav && out.kind == "timer") {
            out.kind = "text"
            out.text = l.title
        }
        return out
    }

    /** Directions and recordings have a look of their own until you customize them. */
    private fun ownLook(l: LiveActivity) = (l.isNav || l.isRecord) && styleFor(l.item).let { it.left.isDefault && it.right.isDefault }

    /** 0→1 progress of a side's slide-in, and how it moves. */
    private fun motionOf(id: String, right: Boolean): Pair<String, Float> {
        val st = styleFor(id).side(right)
        val kind = st.motion ?: "motion"
        if (kind == "still") return kind to 1f
        val sp = (st.speed ?: 1f).coerceIn(0.2f, 4f)
        val p = ((now() - contentAt) / (Motions.ms(kind) / sp)).coerceIn(0f, 1f)
        if (p < 1f) fastFrame = true
        return kind to p
    }

    /** While a side comes in, keeps it on its own side, so it slides out from behind the camera. */
    private fun keepSide(c: Canvas, right: Boolean, p: Float, cy: Float, h: Float) {
        if (p >= 1f) return
        if (right) c.clipRect(camX, cy - h, camX + width, cy + h) else c.clipRect(camX - width, cy - h, camX, cy + h)
    }

    /** For the music cover and waves, which draw themselves: plays the side's animation on [art]. */
    private fun comeIn(c: Canvas, right: Boolean, l: Float, r: Float, cy: Float, h: Float, a: Float, art: (Float) -> Unit) {
        val (kind, p) = motionOf(Prefs.MEDIA, right)
        c.save()
        keepSide(c, right, p, cy, h)
        art(a * Motions.apply(c, kind, p, right, (l + r) / 2, cy, r - l, h, dp(1f)))
        c.restore()
    }

    /** The middle of the camera in this view, for whatever content is being drawn. */
    private var camX = 0f

    /** Asks for the frames a side needs: smooth while an icon arrives, none while it rests. */
    private fun keepMoving(spec: SideSpec) {
        if (SideArt.animates(spec)) frameAgain = true
        spec.icon?.let { if (spec.kind == "pair") keepMoving(it) }
        if (spec.kind != "anim") return
        if (AnimIcons.arriving(spec.age)) fastFrame = true
        else {
            sideWait = min(sideWait, max(33L, (AnimIcons.wait(spec.glyph, spec.age, spec.repeats) / spec.speed).toLong()))
        }
    }

    /** The shortest time until a resting icon moves again. */
    private var sideWait = NEVER

    /** Draws a side with its slide-in applied; [towardCamera] is the direction it slides from. */
    private fun drawSide(c: Canvas, spec: SideSpec, x: Float, cy: Float, h: Float, a: Float, id: String, right: Boolean,
                         native: ((Canvas, Float, Float, Float, Int) -> Unit)?) {
        keepMoving(spec)
        val (kind, p) = motionOf(id, right)
        var w = SideArt.width(spec, h, dp(1f), text, sp(13f))
        // The outer end stays put; the camera is the limit.
        val end = if (right) x + w else x
        val room = if (right) end - (camX + holeW / 2 + dp(1f)) else camX - holeW / 2 - dp(1f) - x
        // Very long words end in "…" instead of getting too small to read.
        if (room > dp(24f) && w * 0.72f > room && !animating) {
            SideArt.shorten(spec, room / 0.72f, h, dp(1f), text, sp(13f))
            w = SideArt.width(spec, h, dp(1f), text, sp(13f))
        }
        c.save()
        // A running time that gained a digit asks for a slightly wider pill.
        if (spec.widest != null && w > room + dp(1f) && !animating) main.post { evaluate() }
        if (w > room && room > 0f) (room / w).coerceAtLeast(0.45f).let { c.scale(it, it, end, cy) }
        keepSide(c, right, p, cy, h)
        val alpha = a * Motions.apply(c, kind, p, right, if (right) end - w / 2 else x + w / 2, cy, w, h, dp(1f))
        SideArt.draw(c, spec, if (right) end - w else x, cy, h, dp(1f), text, sp(13f), alpha, fxNow(), native)
        c.restore()
    }

    private fun styleFor(id: String): ItemStyle =
        if (id.isEmpty()) noStyle else styleCache.getOrPut(id) { ItemStyles.get(context, id) }
    private var speed = 1f
    private var contentAnim = "fade"
    private var tapRipple = true
    private var pressSquish = true
    private var arrivalWiggle = false
    private var chargeSweep = true
    private var unlockAnim = true
    private var showMedia = true
    private var artInPill = true
    private var spinArt = false
    private var waveform = true
    private var waveStyle = "bars"
    private var waveAlbum = true
    private var playerTint = true
    private var tapMusic = "player"
    private var liveFirst = true
    private var chargePill = false
    private var batteryDetailsOn = true
    private var progressDetails = true
    private var timerDetails = true
    private var navDetails = true
    private var weatherDetails = true
    /** How drop-down cards look: classic, tonal or glass. */
    private var cardLook = "classic"
    private var compact = false
    /** Saving battery: effects and GIFs hold still and everything redraws less often. */
    private var saving = false
    /** False while the screen is off, when nothing needs drawing at all. */
    private var awake = true
    private var fahrenheit = true
    private var hideIdle = false
    private var hideLandscape = true
    private var hideFullscreen = true
    private var hideLocked = false
    private var hideShade = true
    private var haptics = true
    private var hapticStrength = "light"
    private var privateOnLock = true
    private var showAppName = true
    private var longPress = "settings"
    private var mediaLongPress = "app"
    private var swipeSkip = true
    private var togglesDrawer = true
    private var skipNudgeAt = 0L
    private var skipNudgeDir = 0f
    private val coverOut = SideSpec()

    /** The music item's left-side shape and effect, used for album covers. */
    private fun coverSpec(): SideSpec {
        val st = styleFor(Prefs.MEDIA).left
        coverOut.shape = st.shape ?: "squircle"
        coverOut.effect = st.effect ?: "none"
        coverOut.color = media?.let { waveColor(it) } ?: Color.WHITE
        return coverOut
    }
    private var doubleTap = "none"
    private var notifMs = 4000L
    private var alertMs = 2600L
    private var playerMs = 10_000L
    private var lingerMs = 20_000L

    // ---- typefaces ----
    private var bold: Typeface = Typeface.DEFAULT_BOLD
    private var medium: Typeface = Typeface.DEFAULT
    private var regular: Typeface = Typeface.DEFAULT

    // ---- state ----
    private var media: MediaInfo? = null
    private var pausedAt = 0L
    private var transient: Any? = null
    private var transientAt = 0L
    private var card: Kind? = null // PLAYER or BATTERY_INFO when opened
    private var cardOpenedAt = 0L
    private var charging = false
    private var batteryLevel = -1
    private var battery: BatteryDetails? = null
    private var locked = false
    private val live = LinkedHashMap<String, LiveActivity>()
    private val dismissedLive = HashSet<String>()
    private var shownProgress = 0f

    private var from = Shape(Kind.HIDDEN, idleW, barH, barH / 2, 0f, null)
    private var to = from
    private var t = 1f
    private var growing = true
    private var animating = false
    private var animStart = 0L
    private var animDur = 1L

    // ---- the bubble (a second activity shown beside the island) ----
    private var bubKind: Kind? = null
    private var bubPayload: Any? = null
    private var bubSide = 1
    private var bubTarget = 0f
    private var bubFrom = 0f
    private var bubStart = 0L
    private var bubDown = false
    private val bubHit = RectF()
    private var pendingBub: Triple<Kind, Any, Int>? = null
    private fun bubDur() = (440f / speed)
    private fun bubP(): Float {
        val e = ((now() - bubStart) / bubDur()).coerceIn(0f, 1f)
        return lerp(bubFrom, bubTarget, smoothEase.getInterpolation(e))
    }
    private fun bubAnimating() = now() - bubStart < bubDur()

    // ---- player extras ----
    private var queueOpen = false
    private var lyricsOpen = false
    private val hitLyrics = RectF()
    private val hitOutput = RectF()
    private val hitSleep = RectF()
    private val actionHits = ArrayList<Pair<RectF, String>>()
    private var callKey: String? = null
    private val callHits = ArrayList<Pair<RectF, LiveAction>>()
    private var scrollAccum = 0f
    private var volDragging = false
    private val hitQueueBtn = RectF()
    private val hitAppBtn = RectF()
    private val hitVol = RectF()
    private val queueHits = ArrayList<Pair<RectF, Long>>()
    private val audioMgr = context.getSystemService(android.media.AudioManager::class.java)
    private val shownLevels = FloatArray(AudioReactor.BANDS)
    private var audioLive = false
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(context.resources.displayMetrics.density * 14f, BlurMaskFilter.Blur.NORMAL)
    }
    private val gooPath = Path()
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    // ---- micro-animations ----
    private var rippleAt = 0L
    private var wiggleAt = 0L
    private var sweepAt = 0L
    private var chargeAnimAt = 0L
    private var chargeAnim = "sweep"
    private var appGlow = true
    private var islandRadius = 48f

    // A pill shown for a few seconds from an item's editor ("Show pill"), using its current styling.
    private var previewPill: Pair<Kind, Any>? = null
    private var previewUntil = 0L

    fun currentMedia(): MediaInfo? = media

    fun showPreviewPill(kind: Kind, payload: Any, ms: Long) {
        previewPill = kind to payload
        previewUntil = SystemClock.uptimeMillis() + ms
        styleCache.clear()
        evaluate(force = true)
        main.postDelayed({
            if (SystemClock.uptimeMillis() >= previewUntil) {
                previewPill = null
                evaluate()
            }
        }, ms + 20)
    }

    private fun startChargeAnim(delay: Long) {
        if (chargeAnim == "sweep") sweepAt = now() + delay else chargeAnimAt = now() + delay
        postInvalidateOnAnimation()
    }

    /**
     * Charging animations that reach outside the island: a glow along the top of the screen,
     * rings spreading out, or sparks. ("sweep" and "fill" happen inside the island.)
     * Returns true while it's still playing.
     */
    private fun drawChargeAnim(c: Canvas, nowMs: Long, a: Float): Boolean {
        if (chargeAnimAt == 0L) return false
        val dur = when (chargeAnim) { "glow" -> 1700f; "rings" -> 1500f; "fill" -> 1600f; else -> 1300f }
        val p = (nowMs - chargeAnimAt) / dur
        if (p < 0f) return true
        if (p > 1f) {
            chargeAnimAt = 0L
            return false
        }
        val env = sin(p * PI.toFloat())
        when (chargeAnim) {
            "glow" -> {
                // Light spreads from the camera out to both edges of the screen, then fades.
                val spread = smoothEase.getInterpolation((p * 1.6f).coerceAtMost(1f))
                val half = screenW / 2f * spread
                val cx = island.centerX()
                val depth = dp(46f)
                sweepPaint.shader = LinearGradient(
                    0f, 0f, 0f, depth,
                    alphaOf(GREEN, 0.55f * env * a), Color.TRANSPARENT, Shader.TileMode.CLAMP,
                )
                c.drawRect(cx - half, 0f, cx + half, depth, sweepPaint)
                sweepPaint.shader = LinearGradient(
                    cx - half, 0f, cx + half, 0f,
                    intArrayOf(Color.TRANSPARENT, alphaOf(GREEN, env * a), alphaOf(Color.WHITE, env * a), alphaOf(GREEN, env * a), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP,
                )
                c.drawRect(cx - half, 0f, cx + half, dp(2.5f), sweepPaint)
                sweepPaint.shader = null
            }
            "rings" -> for (k in 0..2) {
                val q = ((p - k * 0.18f) / 0.64f).coerceIn(0f, 1f)
                if (q <= 0f || q >= 1f) continue
                val grow = dp(22f) * (1f - (1f - q) * (1f - q))
                tmp.set(island)
                tmp.inset(-grow, -grow)
                strokePaint.strokeWidth = dp(2.2f) * (1f - q) + dp(0.6f)
                strokePaint.color = alphaOf(GREEN, (1f - q) * 0.9f * a)
                val rr = island.height() / 2 + grow
                c.drawRoundRect(tmp, rr, rr, strokePaint)
            }
            "sparks" -> {
                val cx = island.centerX()
                val cy = island.centerY()
                for (i in 0 until 16) {
                    val seed = (i * 2654435761L).toInt()
                    val ang = (i / 16f) * 2 * PI.toFloat() + ((seed and 0xFF) / 255f - 0.5f) * 0.5f
                    val speed = dp(38f) + dp(30f) * (((seed shr 8) and 0xFF) / 255f)
                    val t = smoothEase.getInterpolation(p)
                    val px = cx + cos(ang) * (island.width() / 2 + speed * t)
                    val py = cy + sin(ang) * (island.height() / 2 + speed * 0.6f * t) + dp(26f) * p * p
                    if (py < 0f) continue
                    fill.color = alphaOf(if (i % 3 == 0) Color.WHITE else GREEN, (1f - p) * a)
                    c.drawCircle(px, py, dp(1.8f) * (1f - p * 0.6f), fill)
                }
                // A quick flash on the island's edge as the power arrives.
                if (p < 0.25f) {
                    strokePaint.strokeWidth = dp(1.6f)
                    strokePaint.color = alphaOf(GREEN, (1f - p / 0.25f) * a)
                    val rr = island.height() / 2
                    c.drawRoundRect(island, rr, rr, strokePaint)
                }
            }
        }
        return true
    }
    private var pressScale = 1f
    private var pressTarget = 1f

    private var scrubbing = false
    private var scrubFrac = 0f
    private var pressed = Btn.NONE

    private var drawW = 0
    private var drawH = 0

    // ---- paints ----
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowBlur = 0f
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { pathEffect = CornerPathEffect(density * 2.5f) }
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)

    private val island = RectF()
    private val tmp = RectF()
    private val tmp2 = RectF()
    private val clip = Path()
    private val iconPath = Path()
    private val loc = IntArray(2)

    private var tintKey = ""
    private var tintShader: Shader? = null

    private val hitPrev = RectF()
    private val hitPlay = RectF()
    private val hitNext = RectF()
    private val hitBar = RectF()
    private val hitHeader = RectF()
    private var barX0 = 0f
    private var barX1 = 1f

    private val smoothEase = PathInterpolator(0.25f, 0.1f, 0.05f, 1f)
    private val snappyEase = PathInterpolator(0.4f, 0f, 0f, 1f)
    private val gentleEase = PathInterpolator(0.45f, 0f, 0.2f, 1f)
    private val bouncyEase = OvershootInterpolator(1.15f)
    private val popEase = OvershootInterpolator(2.2f)

    private val clearTransient = Runnable {
        transient = null
        evaluate()
    }
    private val collapse = Runnable {
        if (scrubbing) bumpCollapse() else closeCard()
    }
    private val recheck = Runnable { evaluate() }
    private val tick = Runnable { invalidate() }
    private val batteryPoll = object : Runnable {
        override fun run() {
            if (card == Kind.BATTERY_INFO) {
                battery = host.batteryDetails()
                invalidate()
                main.postDelayed(this, 1000L)
            }
        }
    }

    init {
        setOnApplyWindowInsetsListener { _, insets ->
            val visible = insets.isVisible(WindowInsets.Type.statusBars())
            if (visible != insetStatusVisible) {
                insetStatusVisible = visible
                evaluate()
            }
            insets
        }
    }

    // ================= public API =================

    fun configure(screenWidth: Int, cutout: Rect?, isLandscape: Boolean) {
        screenW = screenWidth
        landscape = isLandscape
        readPrefs(cutout)
        evaluate(force = true)
    }

    fun prefsChanged() {
        styleCache.clear()
        readPrefs(lastCutout)
        evaluate(force = true)
    }

    fun cameraCenterX(): Int = centerX

    fun holeHalf(): Int = (holeW / 2).toInt()

    fun setStatusBar(left: Int, right: Int, visible: Boolean, shade: Boolean) {
        val changed = left != safeLeft || right != safeRight || scanStatusVisible != visible || shade != shadeOpen
        safeLeft = left
        safeRight = right
        scanStatusVisible = visible
        shadeOpen = shade
        if (changed) evaluate()
    }

    private var shadeFraction = 0f

    /**
     * How far the notification shade is pulled down (0 = closed, 1 = open). The island shrinks
     * and fades with it, smoothly, so it moves with your finger instead of popping away.
     */
    fun setShadeFraction(f: Float) {
        val t = if (locked) 0f else f.coerceIn(0f, 1f)
        if (kotlin.math.abs(t - shadeFraction) < 0.01f) return
        shadeFraction = t
        getLocationOnScreen(loc)
        pivotX = (centerX - loc[0]).toFloat()
        pivotY = (topY - loc[1]).toFloat()
        // Shrinks a little while the shade comes down and settles back when it's open,
        // so it never pops. It only fades away if "Hide with notification shade" is on.
        val s = if (hideShade) 1f - 0.6f * t else 1f - 0.14f * kotlin.math.sin(t * Math.PI).toFloat()
        animate()
            .scaleX(s).scaleY(s)
            .alpha(if (hideShade) (1f - t * 1.35f).coerceIn(0f, 1f) else 1f)
            .setDuration(160L)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
    }

    fun setForegroundHidden(hidden: Boolean) {
        if (hidden == foregroundHidden) return
        foregroundHidden = hidden
        evaluate()
    }

    private fun readPrefs(cutout: Rect?) {
        lastCutout = cutout
        val c = context
        enabled = Prefs.bool(c, Prefs.ENABLED)
        outline = Prefs.str(c, Prefs.OUTLINE)
        islandColor = when (Prefs.str(c, Prefs.ISLAND_COLOR)) {
            "graphite" -> 0xFF1C1C1E.toInt()
            "midnight" -> 0xFF0B1026.toInt()
            else -> Color.BLACK
        }
        cardRadius = dp(Prefs.float(c, Prefs.CARD_RADIUS))
        glow = Prefs.bool(c, Prefs.GLOW)
        bubbleOn = Prefs.bool(c, Prefs.BUBBLE)
        bubbleSidePref = Prefs.str(c, Prefs.BUBBLE_SIDE)
        dropCards = Prefs.bool(c, Prefs.DROP_CARDS)
        dropGap = dp(Prefs.float(c, Prefs.DROP_GAP))
        goo = Prefs.bool(c, Prefs.GOO)
        twoMode = Prefs.str(c, Prefs.TWO_MODE)
        accentPref = Prefs.str(c, Prefs.ACCENT)
        cardShadow = Prefs.bool(c, Prefs.CARD_SHADOW)
        idleShows = Prefs.str(c, Prefs.IDLE_SHOWS)
        pet = Prefs.bool(c, Prefs.PET)
        petKind = Prefs.str(c, Prefs.PET_KIND)
        playerBg = Prefs.str(c, Prefs.PLAYER_BG)
        playerVolume = Prefs.bool(c, Prefs.PLAYER_VOLUME)
        playerQueue = Prefs.bool(c, Prefs.PLAYER_QUEUE)
        pillRight = Prefs.str(c, Prefs.PILL_RIGHT)
        skin = Prefs.str(c, Prefs.SKIN)
        playerStyle = Prefs.str(c, Prefs.PLAYER_STYLE)
        lyricsOn = Prefs.bool(c, Prefs.LYRICS)
        playerActions = Prefs.bool(c, Prefs.PLAYER_ACTIONS)
        outputChip = Prefs.bool(c, Prefs.OUTPUT_CHIP)
        privacyDots = Prefs.bool(c, Prefs.PRIVACY_DOTS)
        textScale = Prefs.float(c, Prefs.TEXT_SCALE).coerceIn(0.7f, 1.5f)
        val family = when (Prefs.str(c, Prefs.FONT)) {
            "condensed" -> "sans-serif-condensed"
            "serif" -> "serif"
            "mono" -> "monospace"
            else -> "sans-serif"
        }
        val base = Typeface.create(family, Typeface.NORMAL)
        regular = Typeface.create(base, 400, false)
        medium = Typeface.create(base, 500, false)
        bold = Typeface.create(base, 700, false)

        idleW = dp(Prefs.float(c, Prefs.WIDTH))
        barH = dp(Prefs.float(c, Prefs.HEIGHT))
        musicExtra = dp(Prefs.float(c, Prefs.MUSIC_EXTRA))
        edgeMargin = dp(Prefs.float(c, Prefs.EDGE_MARGIN))
        avoidIcons = Prefs.bool(c, Prefs.AVOID_ICONS)
        iconGap = dp(Prefs.float(c, Prefs.ICON_GAP))
        camSpace = dp(Prefs.float(c, Prefs.CAM_GAP))

        animStyle = Prefs.str(c, Prefs.ANIM_STYLE)
        speed = Prefs.float(c, Prefs.ANIM_SPEED).coerceIn(0.3f, 3f)
        contentAnim = Prefs.str(c, Prefs.CONTENT_ANIM)
        if (!animating) {
            curAnim = animStyle
            curContent = contentAnim
        }
        tapRipple = Prefs.bool(c, Prefs.TAP_RIPPLE)
        pressSquish = Prefs.bool(c, Prefs.PRESS_SQUISH)
        arrivalWiggle = Prefs.bool(c, Prefs.ARRIVAL_WIGGLE)
        chargeSweep = Prefs.bool(c, Prefs.CHARGE_SWEEP)
        chargeAnim = Prefs.str(c, Prefs.CHARGE_ANIM)
        appGlow = Prefs.bool(c, Prefs.APP_GLOW)
        islandRadius = Prefs.float(c, Prefs.ISLAND_RADIUS)
        unlockAnim = Prefs.bool(c, Prefs.UNLOCK_ANIM)

        showMedia = Prefs.bool(c, Prefs.MEDIA)
        artInPill = Prefs.bool(c, Prefs.ART_IN_PILL)
        spinArt = Prefs.bool(c, Prefs.SPIN_ART)
        waveform = Prefs.bool(c, Prefs.WAVEFORM)
        waveStyle = Prefs.str(c, Prefs.WAVE_STYLE)
        waveAlbum = Prefs.bool(c, Prefs.WAVE_ALBUM_COLOR)
        playerTint = Prefs.bool(c, Prefs.PLAYER_TINT)
        tapMusic = Prefs.str(c, Prefs.TAP_MUSIC)
        playerMs = (Prefs.float(c, Prefs.PLAYER_SECONDS) * 1000).toLong()
        lingerMs = (Prefs.float(c, Prefs.PAUSE_LINGER) * 1000).toLong()

        liveFirst = Prefs.bool(c, Prefs.LIVE_FIRST)
        chargePill = Prefs.bool(c, Prefs.CHARGE_PILL)
        batteryDetailsOn = Prefs.bool(c, Prefs.BATTERY_DETAILS)
        progressDetails = Prefs.bool(c, Prefs.PROGRESS_DETAILS)
        timerDetails = Prefs.bool(c, Prefs.TIMER_DETAILS)
        navDetails = Prefs.bool(c, Prefs.NAV_DETAILS)
        weatherDetails = Prefs.bool(c, Prefs.WEATHER_DETAILS)
        cardLook = Prefs.str(c, Prefs.CARD_LOOK)
        compact = Prefs.bool(c, Prefs.CARD_COMPACT)
        fahrenheit = Prefs.str(c, Prefs.TEMP_UNIT) != "c"

        hideIdle = Prefs.bool(c, Prefs.HIDE_IDLE)
        hideLandscape = Prefs.bool(c, Prefs.HIDE_LANDSCAPE)
        hideFullscreen = Prefs.bool(c, Prefs.HIDE_FULLSCREEN)
        hideLocked = Prefs.bool(c, Prefs.HIDE_LOCKED)
        hideShade = Prefs.bool(c, Prefs.HIDE_SHADE)
        haptics = Prefs.bool(c, Prefs.HAPTICS)
        hapticStrength = Prefs.str(c, Prefs.HAPTIC_STRENGTH)
        privateOnLock = Prefs.bool(c, Prefs.PRIVATE_LOCK)
        showAppName = Prefs.bool(c, Prefs.NOTIF_APPNAME)
        longPress = Prefs.str(c, Prefs.LONG_PRESS)
        mediaLongPress = Prefs.str(c, Prefs.MEDIA_LONG_PRESS)
        swipeSkip = Prefs.bool(c, Prefs.SWIPE_SKIP)
        togglesDrawer = Prefs.bool(c, Prefs.TOGGLES_DRAWER)
        doubleTap = Prefs.str(c, Prefs.DOUBLE_TAP)
        gestures.setOnDoubleTapListener(if (doubleTap == "none") null else doubleTapListener)

        notifMs = (Prefs.float(c, Prefs.NOTIF_SECONDS) * 1000).toLong()
        alertMs = (Prefs.float(c, Prefs.ALERT_SECONDS) * 1000).toLong()

        val offX = dp(Prefs.float(c, Prefs.OFFSET_X))
        val offY = dp(Prefs.float(c, Prefs.OFFSET_Y))
        val hasCutout = cutout != null && !cutout.isEmpty && !landscape
        val baseX = if (hasCutout) cutout!!.exactCenterX() else screenW / 2f
        val baseTop = if (hasCutout) cutout!!.exactCenterY() - barH / 2f else dp(6f)
        holeW = if (hasCutout) cutout!!.width().toFloat() else 0f
        holeCx = if (hasCutout) cutout!!.exactCenterX() else screenW / 2f
        holeR = if (hasCutout) min(cutout!!.width(), cutout.height()) / 2f else dp(6f)
        centerX = (baseX + offX).toInt()
        topY = max(0f, baseTop + offY)
        holeCy = if (hasCutout) cutout!!.exactCenterY() else topY + barH / 2
        if (!showMedia && card == Kind.PLAYER) card = null
        // One big drawing window that never moves, so nothing can jump.
        val tallest = maxOf(batteryCardHeight(), playerMaxHeight(), downloadCardHeight(true), maxOf(weatherCardHeight(5), navCardHeight(null), timerCardHeight(null)), callCardHeight(), cardInset() + dp(230f) * cardScale())
        val dw = screenW
        val cardY = if (dropCards) cardTop() else topY
        val dh = (max(cardY, topY) + tallest * 1.15f + dp(40f)).toInt()
        if (dw != drawW || dh != drawH) {
            drawW = dw
            drawH = dh
            host.setDrawWindow(dw, dh)
        }
    }

    fun setMedia(info: MediaInfo?) {
        val wasPlaying = media?.playing == true
        media = info
        if (info == null) {
            if (card == Kind.PLAYER) card = null
        } else if (wasPlaying && !info.playing) {
            pausedAt = SystemClock.elapsedRealtime()
            main.removeCallbacks(recheck)
            main.postDelayed(recheck, lingerMs + 100)
        }
        evaluate()
    }

    fun setBattery(isCharging: Boolean, level: Int) {
        if (isCharging == charging && level == batteryLevel) return
        val startedCharging = isCharging && !charging
        charging = isCharging
        batteryLevel = level
        if (startedCharging && chargeSweep) startChargeAnim(200)
        evaluate()
    }

    fun setLocked(isLocked: Boolean) {
        if (isLocked == locked) return
        locked = isLocked
        if (!isLocked && unlockAnim && enabled && transient == null) {
            showTransient(AlertInfo(AlertKind.UNLOCK, "", "", Color.WHITE, item = Prefs.UNLOCK_ANIM), 1300L, vibrate = false)
            return
        }
        evaluate()
    }

    fun putLive(raw: LiveActivity) {
        val a = raw
        // Downloads keep their place as they update, so two at once don't keep trading spots.
        if (!isProgress(a)) live.remove(a.key)
        live[a.key] = a // newest last
        follow(a)
        watchTimer(a)
        evaluate()
    }

    /** Takes down an alert or preview pill at once, so the next one plays from the start. */
    fun collapseForReplay() {
        main.removeCallbacks(clearTransient)
        transient = null
        live.remove("nesos-preview")
        evaluate()
    }

    /** Changes a pill that's already showing without moving it to the front (for values that tick, like speed). */
    fun updateLive(raw: LiveActivity) {
        if (!live.containsKey(raw.key)) {
            putLive(raw)
            return
        }
        live[raw.key] = raw
        follow(raw)
        watchTimer(raw)
        evaluate()
    }

    fun removeLive(key: String) {
        dismissedLive.remove(key)
        tracks.remove(key)
        timerTotals.remove(key)
        val gone = live.remove(key) != null
        if (isLiveCard(card) && key == cardKey) closeCard() else if (gone) evaluate()
    }

    private val stopWords = Regex("\\b(delete|reset|cancel|stop|dismiss|remove|done)\\b")
    private val pauseWord = Regex("\\bpause\\b")
    private val resumeWords = Regex("\\b(resume|start|continue|play)\\b")
    private val addMinute = Regex("(\\+\\s?1:00|\\+\\s?1\\b|add 1 minute|add one minute|\\+1 min)")

    /** A button was tapped inside a clock app: keep the island's timers in step with it. */
    fun clockButton(pkg: String, label: String) {
        val mine = live.values.filter { it.pkg == pkg && it.isTimer && !it.isCall }
        if (mine.isEmpty()) return
        val now = System.currentTimeMillis()
        fun remaining(l: LiveActivity) = if (l.frozenMs >= 0) l.frozenMs
        else if (l.countDown) l.base - now else now - l.base
        when {
            addMinute.containsMatchIn(label) -> mine.forEach { l ->
                if (!l.countDown) return@forEach
                live[l.key] = if (l.frozenMs >= 0) l.copy(frozenMs = l.frozenMs + 60_000L) else l.copy(base = l.base + 60_000L)
            }
            pauseWord.containsMatchIn(label) -> mine.forEach { l ->
                if (l.frozenMs < 0 && !l.timeUnknown) live[l.key] = l.copy(frozenMs = max(0L, remaining(l)))
            }
            resumeWords.containsMatchIn(label) -> mine.forEach { l ->
                if (l.frozenMs >= 0) {
                    val b = if (l.countDown) now + l.frozenMs else now - l.frozenMs
                    live[l.key] = l.copy(base = b, frozenMs = -1L)
                }
            }
            stopWords.containsMatchIn(label) -> mine.forEach { live.remove(it.key) }
            else -> return
        }
        mine.forEach { m -> live[m.key]?.let { watchTimer(it) } }
        evaluate()
    }

    /** Called when saving battery starts or stops. */
    fun setSaving(on: Boolean) {
        if (on == saving) return
        saving = on
        invalidate()
    }

    /** The screen went on or off. */
    fun setAwake(on: Boolean) {
        if (on == awake) return
        awake = on
        main.removeCallbacks(tick)
        main.removeCallbacks(trackLoop)
        if (on) {
            main.post(trackLoop)
            pruneFinished()
            evaluate()
            invalidate()
        }
    }

    /** Shows a card so you can see its look from the settings. */
    fun showSampleCard() {
        if (media != null && showMedia) openCard(Kind.PLAYER) else openCard(Kind.BATTERY_INFO)
    }

    /** Opens the forecast card, if there's a forecast. */
    fun openWeather() {
        if (weatherDetails && host.weather() != null) openCard(Kind.WEATHER) else dismissTransient()
    }

    fun showNotification(n: NotifInfo) {
        if (!enabled || (hideLocked && locked)) return
        var info = n
        if (privateOnLock) {
            val km = context.getSystemService(KeyguardManager::class.java)
            if (km?.isKeyguardLocked == true) {
                info = n.copy(title = n.appName, text = "New notification", icon = n.appIcon, iconIsAvatar = false)
            }
        }
        card = null
        showTransient(info, notifMs)
    }


    /** For the app's "Live now" card. */
    fun liveSummary(): List<String> = live.values.filter { it.key !in dismissedLive }.map { l ->
        val t = l.timerText()
        when {
            l.isNav -> "Directions · ${l.title}"
            t != null -> "${l.title} · $t"
            l.progressMax > 0 -> "${l.appName} · ${(l.progress * 100 / l.progressMax)}%"
            else -> l.title
        }
    }

    fun batteryNow(): Pair<Int, Boolean> = batteryLevel to charging

        fun privacyChanged() = invalidate()

    fun weatherChanged() {
        // The card's height depends on how much of the forecast arrived.
        if (card == Kind.WEATHER) evaluate()
        invalidate()
    }

    fun showAlert(a: AlertInfo) {
        if (!enabled || (hideLocked && locked)) return
        if (transient is NotifInfo) return // don't cover a notification that's still up
        if (a.kind == AlertKind.CHARGING && chargeSweep) startChargeAnim(250)
        if (addsIcon(a.kind)) {
            // By the time this runs out the new icon has been seen, and the pill gets back any room to spare.
            roomUntil = now() + 1400L
            main.removeCallbacks(roomOver)
            main.postDelayed(roomOver, 1450L)
        }
        showTransient(a, alertMs)
    }

    private fun showTransient(tr: Any, ms: Long, vibrate: Boolean = true) {
        transient = tr
        transientAt = now()
        main.removeCallbacks(clearTransient)
        main.postDelayed(clearTransient, ms)
        if (card == null && arrivalWiggle && tr !is AlertInfo || (card == null && tr is AlertInfo && arrivalWiggle && tr.kind != AlertKind.UNLOCK)) {
            wiggleAt = now() + (300 / speed).toLong()
        }
        evaluate()
        // An open card stays put, so there'd be nothing to see for the buzz.
        if (vibrate && card == null) buzz()
    }

    // ================= state machine =================

    private fun mediaVisible(): Boolean {
        val m = media ?: return false
        if (!showMedia) return false
        return m.playing || SystemClock.elapsedRealtime() - pausedAt < lingerMs
    }

    /** Drops countdowns that have run out (their notification may be tucked away). */
    private fun pruneFinished(): Boolean {
        val now = System.currentTimeMillis()
        val done = live.values.filter {
            it.isTimer && it.countDown && it.frozenMs < 0 && !it.timeUnknown && it.base < now - 1500
        }.map { it.key }
        done.forEach {
            live.remove(it)
            timerTotals.remove(it)
            dismissedLive.remove(it)
        }
        return done.isNotEmpty()
    }

    private fun currentLive(): LiveActivity? =
        live.values.lastOrNull { it.key !in dismissedLive }

    private fun fullWidth() = min(screenW - 2 * edgeMargin, dp(440f))

    /** The widest a pill can be without touching status bar icons. */
    private fun safeWidth(): Float {
        if (!avoidIcons) return Float.MAX_VALUE
        // Couldn't read the status bar: stay within the middle of the screen, where icons rarely are.
        if (safeRight == Int.MAX_VALUE) return screenW * UNKNOWN_RIGHT * 2
        val half = min(centerX - safeLeft, safeRight - centerX) - iconGap
        val floor = max(holeW + dp(8f), dp(30f))
        return max(floor, 2 * half)
    }

    private fun pill(want: Float) = min(min(want, fullWidth()), safeWidth())
    private fun compactWidth() = pill(idleW + 2 * musicExtra)
    private fun alertWidth() = pill(idleW + dp(112f))
    private fun liveWidth() = pill(idleW + dp(96f))
    private fun cardR(h: Float) = min(h / 2, cardRadius)
    private val measurePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    /** Where the player's controls/volume end, using exactly the same maths as drawPlayer. */
    private fun playerContentBottom(): Float {
        val ts = 0.85f + 0.15f * textScale
        val artBottom = dp(20f) + dp(78f) * ts
        val barY = artBottom + dp(28f)
        measurePaint.typeface = medium
        measurePaint.textSize = sp(11.5f)
        val timeBase = barY + dp(10f) - measurePaint.ascent()
        val cy = timeBase + dp(36f)
        val afterVol = if (playerVolume) cy + dp(30f) + dp(26f) + dp(6f) else cy + dp(30f)
        return if (hasExtrasRow()) afterVol + dp(58f) else afterVol
    }

    private fun hasExtrasRow(): Boolean =
        lyricsOn || outputChip || (playerActions && (media?.customActions?.isNotEmpty() == true)) || true

    private fun lyricsBlock() = dp(20f) + 5 * dp(34f) * (0.85f + 0.15f * textScale) + dp(12f)

    private fun queueBlock(rows: Int) = dp(26f) + dp(18f) + rows * dp(56f) + dp(10f)

    private fun styleBaseHeight(style: String): Float {
        val ts = 0.85f + 0.15f * textScale
        return when (style) {
            "lyrics" -> dp(210f) + dp(150f) * ts
            "waveform" -> dp(348f) + dp(20f) * (ts - 0.85f) / 0.3f
            "glass" -> dp(352f)
            "carousel" -> dp(334f)
            else -> -1f
        }
    }

    private fun miniPlayerHeight() = cardPush() + dp(16f + 52f + 14f) + dp(4f) + dp(18f)

    private fun playerHeight(): Float {
        if (compact) return miniPlayerHeight()
        return cardPush() + fullPlayerHeight()
    }

    private fun fullPlayerHeight(): Float {
        val q = media?.queue ?: emptyList()
        val sb = styleBaseHeight(playerStyle)
        if (sb > 0f) {
            return if (queueOpen && playerQueue && q.isNotEmpty() && playerStyle != "lyrics")
                sb + queueBlock(min(q.size, 4)) - dp(10f) else sb
        }
        val bottom = playerContentBottom()
        return when {
            lyricsOpen -> bottom + lyricsBlock()
            queueOpen && playerQueue && q.isNotEmpty() -> bottom + queueBlock(min(q.size, 4))
            else -> bottom + dp(22f)
        }
    }

    private fun playerMaxHeight(): Float = cardPush() + max(
        playerContentBottom() + max(queueBlock(4), lyricsBlock()),
        listOf("lyrics", "waveform", "glass", "carousel").maxOf { styleBaseHeight(it) } + queueBlock(4),
    )
    private fun callCardHeight() = cardPush() + if (compact) dp(130f) else dp(176f) * (0.85f + 0.15f * textScale)

    // ================= downloads =================

    private val tracks = HashMap<String, DownloadTrack>()
    /** The live activity whose card is open, and that card's buttons (null = Open). */
    private var cardKey: String? = null
    private val cardHits = ArrayList<Pair<RectF, LiveAction?>>()

    private fun isLiveCard(k: Kind?) = k == Kind.DOWNLOAD || k == Kind.TIMER || k == Kind.NAV

    /** Cards that close when you touch elsewhere, swipe up, or tap an empty spot. */
    private fun isOwnCard(k: Kind) = k == Kind.PLAYER || k == Kind.BATTERY_INFO || k == Kind.WEATHER || isLiveCard(k)
    private var graphTop = 0f

    /** The phone's bytes received and sent since it started. */
    internal var traffic: () -> Pair<Long, Long> = {
        android.net.TrafficStats.getTotalRxBytes() to android.net.TrafficStats.getTotalTxBytes()
    }

    private fun isProgress(l: LiveActivity) =
        l.item == Prefs.LIVE_PROGRESS && !l.isTimer && !l.isCall && !l.isNav && !l.isRecord && l.onTap == null

    private val trackLoop = object : Runnable {
        override fun run() {
            tracks.keys.retainAll(live.keys)
            if (tracks.isEmpty() || !awake) return
            val (rx, tx) = traffic()
            tracks.values.forEach { it.traffic(rx, tx, now()) }
            main.postDelayed(this, 1000L)
        }
    }

    private fun follow(l: LiveActivity) {
        if (!isProgress(l)) return
        val first = tracks.isEmpty()
        tracks.getOrPut(l.key) { DownloadTrack() }.update(l, now())
        if (first) {
            main.removeCallbacks(trackLoop)
            main.post(trackLoop)
        }
    }

    /** The download whose details a pill opens. The network speed pill opens whatever is downloading. */
    private fun downloadFor(l: LiveActivity): LiveActivity? = when {
        !progressDetails -> null
        isProgress(l) -> l
        l.item == Prefs.LIVE_SPEED -> live.values.lastOrNull { isProgress(it) }
        else -> null
    }

    /** The card that a live pill opens, if it has one that's switched on. */
    private fun cardFor(l: LiveActivity): Pair<Kind, LiveActivity>? {
        downloadFor(l)?.let { return Kind.DOWNLOAD to it }
        if (l.onTap != null) return null
        return when {
            navDetails && l.isNav -> Kind.NAV to l
            timerDetails && l.isTimer && !l.isCall && !l.isRecord && l.item != Prefs.LIVE_SPEED && l.timerText() != null -> Kind.TIMER to l
            else -> null
        }
    }

    private fun openLive(l: LiveActivity) {
        val d = cardFor(l)
        if (d != null) openLiveCard(d) else l.intent?.let { sendPendingIntent(context, it) }
    }

    private fun openLiveCard(d: Pair<Kind, LiveActivity>) {
        graphTop = 0f
        cardKey = d.second.key
        openCard(d.first)
    }

    /** The app's own buttons, plus Open (null). */
    private fun cardButtons(l: LiveActivity): List<LiveAction?> {
        val own = l.actions.filter { it.title.isNotBlank() }
        return if (l.intent != null) own.take(2) + null else own.take(3)
    }

    private fun cardScale() = 0.85f + 0.15f * textScale

    /** Dropped cards sit under the camera; the rest start below it. */
    private fun cardInset() = if (dropCards) dp(18f) else barH + dp(8f)

    private fun downloadCardHeight(buttons: Boolean) =
        cardInset() + dp(44f + 14f + 8f + 16f) + (if (compact) 0f else dp(18f) * cardScale() + dp(6f + 58f + 14f)) + dp(54f) * cardScale() + buttonsHeight(buttons) + dp(20f)

    private fun drawDownloadCard(c: Canvas, r: RectF, l: LiveActivity, a: Float, record: Boolean) {
        val tr = tracks[l.key] ?: DownloadTrack().also { it.update(l, now()) }
        val t = now()
        val pad = dp(20f)
        val left = r.left + pad
        val right = r.right - pad
        val open = smooth(0f, 1f, (t - cardOpenedAt) / 700f)
        // Icon, name and percent.
        val iconBox = dp(44f)
        var y = r.top + cardInset()
        val midY = y + iconBox / 2
        val col = drawCardIcon(c, r, l, "download", left, midY, a, t)
        val known = l.progressMax > 0 && !l.indeterminate || tr.total > 0
        text.typeface = bold
        text.textSize = sp(26f)
        text.fontFeatureSettings = "tnum"
        text.color = alphaOf(Color.WHITE, a)
        text.textAlign = Paint.Align.RIGHT
        val pct = if (known) "${(tr.frac * 100).toInt()}%" else ""
        c.drawText(pct, right, midY - (text.ascent() + text.descent()) / 2, text)
        val pctW = if (known) text.measureText("100%") + dp(12f) else 0f
        text.textAlign = Paint.Align.LEFT
        text.fontFeatureSettings = null
        val tx = left + iconBox + dp(14f)
        val room = max(0f, right - pctW - tx)
        text.textSize = sp(16f)
        // The end of a file name says what it is, so long ones are cut in the middle.
        val name = TextUtils.ellipsize(l.title, text, room, TextUtils.TruncateAt.MIDDLE)
        c.drawText(name, 0, name.length, tx, midY - dp(3f), text)
        text.typeface = regular
        text.textSize = sp(13f)
        text.color = alphaOf(Color.WHITE, a * 0.6f)
        val status = when {
            tr.paused -> "Paused"
            tr.stalled(t) -> "Waiting"
            !known -> "Working on it"
            tr.upload -> "Uploading"
            else -> "In progress"
        }
        val sub = TextUtils.ellipsize(if (l.title == l.appName) status else "${l.appName} · $status", text, room, TextUtils.TruncateAt.END)
        c.drawText(sub, 0, sub.length, tx, midY + sp(15f), text)
        y += iconBox + dp(14f)

        // Progress bar.
        val bh = dp(8f)
        fill.color = alphaOf(Color.WHITE, a * 0.12f)
        c.drawRoundRect(left, y, right, y + bh, bh / 2, bh / 2, fill)
        fill.color = alphaOf(col, a)
        if (known) {
            shownProgress += (tr.frac.toFloat() - shownProgress) * settle(0.15f)
            if (abs(tr.frac.toFloat() - shownProgress) > 0.003f) ringMoving = true
            c.drawRoundRect(left, y, left + max(bh, (right - left) * shownProgress * open), y + bh, bh / 2, bh / 2, fill)
        } else if (!tr.paused) {
            val w = (right - left) * 0.3f
            val x = left - w + (right - left + w) * ((t % 1500L) / 1500f)
            c.save()
            c.clipRect(left, y, right, y + bh)
            c.drawRoundRect(x, y, x + w, y + bh, bh / 2, bh / 2, fill)
            c.restore()
        }
        y += bh + dp(16f)

        // The phone's traffic, second by second.
        if (!compact) {
        text.typeface = regular
        text.textSize = sp(12f)
        text.color = alphaOf(Color.WHITE, a * 0.55f)
        val rowH = dp(18f) * cardScale()
        val base = y + rowH - dp(5f)
        c.drawText("Internet", left, base, text)
        text.typeface = bold
        text.textAlign = Paint.Align.RIGHT
        val upText = "↑ ${ProgressText.size((tr.up.lastOrNull() ?: 0f).toDouble())}/s"
        val downText = "↓ ${ProgressText.size((tr.down.lastOrNull() ?: 0f).toDouble())}/s"
        c.drawText(upText, right, base, text)
        text.color = alphaOf(col, a)
        c.drawText(downText, right - text.measureText(upText) - dp(12f), base, text)
        text.textAlign = Paint.Align.LEFT
        y += rowH + dp(6f)
        drawTraffic(c, tr, left, y, right, y + dp(58f), col, a * open, t)
        y += dp(58f + 14f)
        }

        // Speed, time left and size.
        val own = tr.speed(t)
        val phone = tr.phoneSpeed()
        val speed = own ?: phone
        val eta = tr.left(t)
        val stats = listOf(
            // Without a file size, the phone's own speed is the closest there is; say so.
            (if (own == null && phone != null) "Phone speed" else "Speed") to (speed?.let { "${ProgressText.size(it)}/s" } ?: "…"),
            "Time left" to when {
                tr.paused -> "Paused"
                tr.stalled(t) -> "Waiting"
                eta != null -> ProgressText.duration(eta)
                known -> "Working out…"
                else -> "Unknown"
            },
            (if (tr.upload) "Uploaded" else "Downloaded") to (tr.amount() ?: if (known) pct else "Unknown"),
        )
        // The size needs the most room.
        y = drawTiles(c, stats, listOf(1f, 1f, 1.3f), left, right, y, a, t)
        drawButtons(c, l, left, right, y, col, a, record)
    }

    // ---- parts that cards share ----

    /** The pill's own icon, bigger, over a wash of its color. Returns that color. */
    private fun drawCardIcon(c: Canvas, r: RectF, l: LiveActivity, glyph: String, left: Float, midY: Float, a: Float, t: Long): Int {
        val spec = resolveSide(leftSpec, l.item, false, liveColor(l), l.title, l.title, l.glyph.ifEmpty { glyph }, l.icon, true, l.mono)
        if (spec.kind == "pair") spec.kind = spec.icon!!.kind
        val col = SideArt.tint(spec, fxNow())
        drawTint(c, r, spec.color, a * 0.6f)
        if (spec.kind in setOf("none", "dot", "text", "label", "iconlabel", "timer", "time")) {
            spec.kind = "glyph"
            spec.glyph = l.glyph.ifEmpty { glyph }
        }
        keepMoving(spec)
        SideArt.draw(c, spec, left, midY, dp(52f), dp(1f), text, sp(13f), a, fxNow(), null)
        return col
    }

    private fun ellipsized(c: Canvas, s: String, x: Float, base: Float, room: Float) {
        val e = TextUtils.ellipsize(s, text, max(0f, room), TextUtils.TruncateAt.END)
        c.drawText(e, 0, e.length, x, base, text)
    }

    /** A row of small labelled numbers that rise into place one after another. Returns the bottom edge. */
    private fun drawTiles(c: Canvas, stats: List<Pair<String, String>>, share: List<Float>, left: Float, right: Float, y: Float, a: Float, t: Long, from: Int = 0): Float {
        val gap = dp(8f)
        val unit = (right - left - (stats.size - 1) * gap) / share.sum()
        val th = dp(54f) * cardScale()
        var x = left
        for ((i, s) in stats.withIndex()) {
            val tw = unit * share[i]
            val d = (i + from) * 0.08f
            val ta = smooth(0.2f + d, 0.6f + d, (t - cardOpenedAt) / 800f)
            val off = dp(8f) * (1f - ta)
            fill.color = alphaOf(Color.WHITE, a * ta * 0.08f)
            c.drawRoundRect(x, y + off, x + tw, y + th + off, dp(14f), dp(14f), fill)
            text.typeface = regular
            text.textSize = sp(11f)
            text.color = alphaOf(Color.WHITE, a * ta * 0.6f)
            ellipsized(c, s.first, x + dp(10f), y + off + dp(8f) - text.ascent(), tw - dp(18f))
            text.typeface = bold
            text.textSize = sp(14.5f)
            // Shrink a long value a little before cutting it.
            val want = text.measureText(s.second)
            if (want > tw - dp(18f)) text.textSize = sp(14.5f) * max(0.72f, (tw - dp(18f)) / want)
            text.color = alphaOf(Color.WHITE, a * ta)
            ellipsized(c, s.second, x + dp(10f), y + off + th - dp(10f), tw - dp(16f))
            x += tw + gap
        }
        return y + th
    }

    private fun buttonsHeight(any: Boolean) = if (any) dp(12f + 44f) else 0f

    /** The app's own buttons and Open, side by side under [top]. */
    private fun drawButtons(c: Canvas, l: LiveActivity, left: Float, right: Float, top: Float, col: Int, a: Float, record: Boolean) {
        if (record) cardHits.clear()
        val buttons = cardButtons(l)
        if (buttons.isEmpty()) return
        val y = top + dp(12f)
        val gap = dp(8f)
        val bw = (right - left - gap * (buttons.size - 1)) / buttons.size
        for ((i, act) in buttons.withIndex()) {
            val label = act?.title ?: "Open"
            val stop = Regex("cancel|stop|exit|delete|dismiss").containsMatchIn(label.lowercase())
            val box = RectF(left + i * (bw + gap), y, left + i * (bw + gap) + bw, y + dp(44f))
            fill.color = if (act == null) alphaOf(col, a) else if (stop) alphaOf(RED, a * 0.24f) else alphaOf(Color.WHITE, a * 0.13f)
            c.drawRoundRect(box, dp(22f), dp(22f), fill)
            text.typeface = bold
            text.textSize = sp(14f)
            text.color = alphaOf(if (act == null) SideArt.onColor(col) else if (stop) 0xFFFF8A80.toInt() else Color.WHITE, a)
            text.textAlign = Paint.Align.CENTER
            ellipsized(c, label, box.centerX(), box.centerY() - (text.ascent() + text.descent()) / 2, bw - dp(14f))
            text.textAlign = Paint.Align.LEFT
            if (record) cardHits.add(box to act)
        }
    }

    // ================= timer card =================

    /** The longest each timer has had left, so its bar knows what "full" is. */
    private val timerTotals = HashMap<String, Long>()

    private fun remaining(l: LiveActivity): Long = when {
        l.frozenMs >= 0 -> l.frozenMs
        l.countDown -> l.base - System.currentTimeMillis()
        else -> System.currentTimeMillis() - l.base
    }

    private fun watchTimer(l: LiveActivity) {
        if (l.isTimer && l.countDown && !l.timeUnknown) timerTotals[l.key] = max(timerTotals[l.key] ?: 0L, remaining(l))
    }

    private fun timerCardHeight(l: LiveActivity?) = cardInset() + dp(44f) +
        (if (compact) 0f else dp(8f) + dp(60f) * cardScale() + if (l == null || l.countDown) dp(8f + 6f) else 0f) +
        buttonsHeight(l == null || cardButtons(l).isNotEmpty()) + dp(20f)

    private fun clockLabel(at: Long): String {
        val d = java.util.Date(at)
        val time = android.text.format.DateFormat.getTimeFormat(context).format(d)
        return if (abs(at - System.currentTimeMillis()) < 20 * 3600_000L) time
        else java.text.SimpleDateFormat("EEE, MMM d", java.util.Locale.getDefault()).format(d) + ", " + time
    }

    /** Time left in big digits, when it ends, and the clock app's own buttons. */
    private fun drawTimerCard(c: Canvas, r: RectF, l: LiveActivity, a: Float, record: Boolean) {
        val t = now()
        val left = r.left + dp(20f)
        val right = r.right - dp(20f)
        var y = r.top + cardInset()
        val midY = y + dp(22f)
        val col = drawCardIcon(c, r, l, "timer", left, midY, a, t)
        val ms = max(0L, remaining(l))
        val big = if (l.longCountdown && ms >= 86_400_000L) "${ms / 86_400_000L}d ${ms % 86_400_000L / 3_600_000L}h ${ms % 3_600_000L / 60_000L}m"
        else formatTime(ms)
        val paused = l.frozenMs >= 0
        val tx = left + dp(58f)
        var room = right - tx
        if (compact) {
            text.textAlign = Paint.Align.RIGHT
            val w = boldWidth(digitTemplate(big), sp(26f))
            text.fontFeatureSettings = "tnum"
            text.color = alphaOf(Color.WHITE, a * if (paused) 0.6f else 1f)
            c.drawText(big, right, midY - (text.ascent() + text.descent()) / 2, text)
            text.fontFeatureSettings = null
            text.textAlign = Paint.Align.LEFT
            room -= w + dp(12f)
        }
        text.typeface = bold
        text.textSize = sp(16f)
        text.color = alphaOf(Color.WHITE, a)
        ellipsized(c, l.title, tx, midY - dp(3f), room)
        text.typeface = regular
        text.textSize = sp(13f)
        text.color = alphaOf(Color.WHITE, a * 0.65f)
        val sub = if (paused) "Paused" else if (l.countDown) "Ends at ${clockLabel(l.base)}" else "Started at ${clockLabel(l.base)}"
        ellipsized(c, if (l.longCountdown && !paused) sub.replace("Ends at", "Until") else sub, tx, midY + sp(15f), room)
        y += dp(44f)
        if (!compact) {
            y += dp(8f)
            val th = dp(60f) * cardScale()
            text.typeface = bold
            text.fontFeatureSettings = "tnum"
            text.textSize = sp(50f)
            val w = text.measureText(digitTemplate(big))
            if (w > right - left) text.textSize = sp(50f) * (right - left) / w
            text.textAlign = Paint.Align.CENTER
            text.color = alphaOf(Color.WHITE, a * if (paused) 0.6f else 1f)
            c.drawText(big, r.centerX(), y + th / 2 - (text.ascent() + text.descent()) / 2, text)
            text.textAlign = Paint.Align.LEFT
            text.fontFeatureSettings = null
            y += th
            if (l.countDown) {
                y += dp(8f)
                val h = dp(6f)
                fill.color = alphaOf(Color.WHITE, a * 0.12f)
                c.drawRoundRect(left, y, right, y + h, h / 2, h / 2, fill)
                val f = (ms.toFloat() / max(1L, timerTotals[l.key] ?: ms)).coerceIn(0f, 1f) * smooth(0f, 1f, (t - cardOpenedAt) / 700f)
                fill.color = alphaOf(col, a * if (paused) 0.5f else 1f)
                if (f > 0f) c.drawRoundRect(left, y, left + max(h, (right - left) * f), y + h, h / 2, h / 2, fill)
                y += h
            }
        }
        drawButtons(c, l, left, right, y, col, a, record)
    }

    // ================= directions card =================

    private fun navTiles(l: LiveActivity): List<Pair<String, String>> {
        val i = NavText.parse(l.detail)
        return listOfNotNull(i.left?.let { "Time left" to it }, i.distance?.let { "Distance" to it }, i.arrival?.let { "Arrival" to it })
    }

    private fun navBody(l: LiveActivity) = if (l.subtitle.isEmpty()) null
        else bodyLayout(l.subtitle, (fullWidth() - dp(40f + 56f + 14f)).toInt(), if (compact) 1 else 2)

    private fun navHead(l: LiveActivity) = max(dp(56f), sp(25f) * 1.2f + dp(2f) + (navBody(l)?.height ?: 0))

    private fun navCardHeight(l: LiveActivity?): Float = cardInset() + (l?.let { navHead(it) } ?: (dp(72f) * cardScale())) +
        (if (compact || l != null && navTiles(l).isEmpty()) 0f else dp(14f) + dp(54f) * cardScale()) +
        buttonsHeight(l == null || cardButtons(l).isNotEmpty()) + dp(20f)

    /** The next turn, and how much of the trip is left. */
    private fun drawNavCard(c: Canvas, r: RectF, l: LiveActivity, a: Float, record: Boolean) {
        val left = r.left + dp(20f)
        val right = r.right - dp(20f)
        val col = resolveSide(leftSpec, l.item, false, liveColor(l), l.title, "", "directions", l.icon, true).color
        drawTint(c, r, col, a * 0.6f)
        val y = r.top + cardInset()
        val head = navHead(l)
        val box = RectF(left, y + head / 2 - dp(28f), left + dp(56f), y + head / 2 + dp(28f))
        val icon = l.icon
        if (icon != null) {
            fill.color = alphaOf(col, a * 0.22f)
            c.drawRoundRect(box, dp(18f), dp(18f), fill)
            box.inset(dp(8f), dp(8f))
            drawBitmapRounded(c, icon, box, dp(8f), a)
        } else {
            fill.color = alphaOf(col, a * 0.22f)
            c.drawRoundRect(box, dp(18f), dp(18f), fill)
            Glyphs.draw(c, "directions", box.left + dp(12f), box.centerY(), dp(32f), alphaOf(col, a))
        }
        val tx = left + dp(56f + 14f)
        val tiles = navTiles(l)
        val body = navBody(l)
        text.typeface = bold
        text.textSize = if (l.title.length <= 10) sp(25f) else sp(19f)
        text.color = alphaOf(Color.WHITE, a)
        val titleH = sp(25f) * 1.2f
        val block = titleH + if (body != null) dp(2f) + body.height else 0f
        val y0 = y + (head - block) / 2
        var room = right - tx
        val base = y0 + titleH / 2 - (text.ascent() + text.descent()) / 2
        // Without tiles, the time left (or the arrival time) goes beside the distance.
        val aside = if (compact) tiles.firstOrNull()?.second else null
        if (aside != null) {
            val was = text.textSize
            text.textSize = sp(15f)
            text.textAlign = Paint.Align.RIGHT
            text.color = alphaOf(Color.WHITE, a * 0.75f)
            c.drawText(aside, right, base, text)
            room -= text.measureText(aside) + dp(12f)
            text.textAlign = Paint.Align.LEFT
            text.textSize = was
            text.color = alphaOf(Color.WHITE, a)
        }
        ellipsized(c, l.title, tx, base, room)
        if (body != null) {
            bodyPaint.color = alphaOf(Color.WHITE, a * 0.8f)
            c.save()
            c.translate(tx, y0 + titleH + dp(2f))
            body.draw(c)
            c.restore()
        }
        var yy = y + head
        if (!compact && tiles.isNotEmpty()) yy = drawTiles(c, tiles, tiles.map { 1f }, left, right, yy + dp(14f), a, now())
        drawButtons(c, l, left, right, yy, col, a, record)
    }

    // ================= weather card =================

    private fun weatherColor(icon: String): Int = when (icon) {
        "sun" -> 0xFFFFC53D.toInt()
        "moon" -> 0xFF9A9BFF.toInt()
        "rain" -> 0xFF5BA8FF.toInt()
        "storm" -> 0xFFFFD60A.toInt()
        "snow" -> 0xFFBFE3FF.toInt()
        else -> 0xFF9FB8D6.toInt()
    }

    private fun weatherDays() = if (compact) 0 else min(5, host.weather()?.days?.size ?: 0)

    private fun weatherCardHeight(days: Int): Float = cardInset() + dp(56f) * cardScale() + dp(14f) + dp(82f) * cardScale() +
        (if (days > 0) dp(12f) + days * dp(28f) * cardScale() else 0f) + dp(18f)

    /** Now, the next hours, and the next days. */
    private fun drawWeatherCard(c: Canvas, r: RectF, a: Float) {
        val w = host.weather() ?: return
        val t = now()
        val left = r.left + dp(20f)
        val right = r.right - dp(20f)
        val col = weatherColor(w.icon)
        drawTint(c, r, col, a * 0.55f)
        fun center(p: TextPaint) = -(p.ascent() + p.descent()) / 2

        // Now.
        val headH = dp(56f) * cardScale()
        var y = r.top + cardInset()
        val my = y + headH / 2
        drawWeatherIcon(c, left + dp(20f), my, dp(22f), w.icon, a)
        text.typeface = bold
        text.textSize = sp(38f)
        text.color = alphaOf(Color.WHITE, a)
        val big = "${w.temp}°"
        val tx = left + dp(50f)
        c.drawText(big, tx, my + center(text), text)
        val sx = tx + text.measureText(big) + dp(14f)
        val soon = when {
            w.raining -> null
            w.rainInMin > 0 -> "Rain in ${w.rainInMin} min"
            else -> null
        }
        text.textSize = sp(16f)
        text.color = alphaOf(if (soon != null) weatherColor("rain") else Color.WHITE, a)
        ellipsized(c, soon ?: w.words.ifEmpty { "Right now" }, sx, my - sp(9f), right - sx)
        text.typeface = regular
        text.textSize = sp(12.5f)
        text.color = alphaOf(Color.WHITE, a * 0.7f)
        ellipsized(c, "Feels like ${w.feels}°" + if (w.wind.isNotEmpty()) " · wind ${w.wind}" else "", sx, my + sp(8f), right - sx)
        text.color = alphaOf(Color.WHITE, a * 0.5f)
        val where = listOf(w.place.substringBefore(','), if (w.humidity >= 0) "${w.humidity}% humidity" else "").filter { it.isNotBlank() }
        ellipsized(c, where.joinToString(" · "), sx, my + sp(24f), right - sx)
        y += headH + dp(14f)

        // The next hours.
        val hourH = dp(82f) * cardScale()
        fill.color = alphaOf(Color.WHITE, a * 0.07f)
        c.drawRoundRect(left, y, right, y + hourH, dp(18f), dp(18f), fill)
        val hours = w.hours.take(6)
        if (hours.isEmpty()) {
            text.textSize = sp(13f)
            text.color = alphaOf(Color.WHITE, a * 0.6f)
            c.drawText("Loading the forecast…", left + dp(16f), y + hourH / 2 + center(text), text)
        }
        val cw = (right - left) / max(1, hours.size)
        text.textAlign = Paint.Align.CENTER
        for ((i, h) in hours.withIndex()) {
            val ha = a * smooth(0.1f + i * 0.07f, 0.5f + i * 0.07f, (t - cardOpenedAt) / 800f)
            val x = left + cw * (i + 0.5f)
            text.typeface = regular
            text.textSize = sp(11f)
            text.color = alphaOf(Color.WHITE, ha * 0.65f)
            c.drawText(h.label, x, y + hourH * 0.17f + center(text), text)
            drawWeatherIcon(c, x, y + hourH * 0.42f, dp(8.5f), h.icon, ha)
            text.typeface = bold
            text.textSize = sp(13.5f)
            text.color = alphaOf(Color.WHITE, ha)
            c.drawText("${h.temp}°", x, y + hourH * 0.68f + center(text), text)
            if (h.rain >= 15) {
                text.textSize = sp(10f)
                text.color = alphaOf(weatherColor("rain"), ha)
                c.drawText("${h.rain}%", x, y + hourH * 0.88f + center(text), text)
            }
        }
        text.textAlign = Paint.Align.LEFT
        y += hourH

        // The next days: low to high on one shared scale.
        val days = w.days.take(weatherDays())
        if (days.isEmpty()) return
        y += dp(12f)
        val lo = days.minOf { it.low }
        val hi = max(lo + 1, days.maxOf { it.high })
        val rowH = dp(28f) * cardScale()
        val s = cardScale() * min(1.15f, textScale)
        val x1 = left + dp(58f) * s
        val x2 = x1 + dp(26f)
        val x3 = x2 + dp(76f) * s
        val barL = x3 + dp(8f)
        val barR = right - dp(42f) * s
        for ((i, d) in days.withIndex()) {
            val da = a * smooth(0.25f + i * 0.07f, 0.65f + i * 0.07f, (t - cardOpenedAt) / 800f)
            val cy = y + rowH * (i + 0.5f)
            text.typeface = medium
            text.textSize = sp(13f)
            text.color = alphaOf(Color.WHITE, da)
            c.drawText(d.label, left + dp(4f), cy + center(text), text)
            drawWeatherIcon(c, x1 + dp(8f), cy, dp(8f), d.icon, da)
            if (d.rain >= 15) {
                text.textSize = sp(11f)
                text.color = alphaOf(weatherColor("rain"), da)
                c.drawText("${d.rain}%", x2, cy + center(text), text)
            }
            text.textSize = sp(13f)
            text.textAlign = Paint.Align.RIGHT
            text.color = alphaOf(Color.WHITE, da * 0.6f)
            c.drawText("${d.low}°", x3, cy + center(text), text)
            text.color = alphaOf(Color.WHITE, da)
            c.drawText("${d.high}°", right - dp(4f), cy + center(text), text)
            text.textAlign = Paint.Align.LEFT
            val bh = dp(5f)
            fill.color = alphaOf(Color.WHITE, da * 0.1f)
            c.drawRoundRect(barL, cy - bh / 2, barR, cy + bh / 2, bh / 2, bh / 2, fill)
            val a0 = barL + (barR - barL) * (d.low - lo) / (hi - lo)
            val a1 = max(a0 + bh, barL + (barR - barL) * (d.high - lo) / (hi - lo))
            fill.color = alphaOf(col, da * 0.9f)
            c.drawRoundRect(min(a0, barR - bh), cy - bh / 2, min(a1, barR), cy + bh / 2, bh / 2, bh / 2, fill)
        }
    }

    // ================= card looks =================

    private var cardTint = Color.WHITE

    private fun contentColor(s: Shape): Int = when (s.kind) {
        Kind.PLAYER -> media?.accent ?: (s.payload as? MediaInfo)?.accent ?: Color.WHITE
        Kind.NOTIF -> (s.payload as? NotifInfo)?.accent ?: Color.WHITE
        Kind.BATTERY_INFO -> GREEN
        Kind.WEATHER -> weatherColor(host.weather()?.icon ?: "")
        Kind.DOWNLOAD, Kind.TIMER, Kind.NAV, Kind.CALL -> (s.payload as? LiveActivity)?.let { l ->
            resolveSide(coverOut, l.item, false, liveColor(l), l.title, "", l.glyph, null, true).color
        } ?: Color.WHITE
        else -> cardTint
    }

    private fun blend(from: Int, to: Int, k: Float): Int {
        val f = k.coerceIn(0f, 1f)
        fun ch(sh: Int) = ((from shr sh and 255) + ((to shr sh and 255) - (from shr sh and 255)) * f).roundToInt() and 255
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** What the island is filled with at height [h]: its own color as a pill, the card look when open. */
    private fun cardFill(h: Float): Int {
        if (cardLook == "classic" || h <= barH * 1.2f) return islandColor
        val col = when (cardLook) {
            // A plain white accent would only turn the card grey, so it gets less of it.
            "tonal" -> blend(0xFF141419.toInt(), cardTint, if (cardTint == Color.WHITE) 0.1f else 0.26f)
            else -> blend(0xCC1B1B22.toInt(), (cardTint and 0xFFFFFF) or 0xCC000000.toInt(), if (cardTint == Color.WHITE) 0f else 0.12f)
        }
        return blend(islandColor, col, smooth(barH * 1.2f, barH * 3f, h))
    }

    /** Glass: light catching the top of the card and its edge. */
    private fun drawSheen(c: Canvas, isl: RectF, r: Float, a: Float) {
        val k = a * smooth(barH * 1.2f, barH * 3f, isl.height())
        if (cardLook != "glass" || k < 0.01f) return
        overlayPaint.shader = LinearGradient(
            0f, isl.top, 0f, isl.top + isl.height() * 0.5f,
            Color.argb((34 * k).toInt(), 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP,
        )
        overlayPaint.alpha = 255
        c.drawRoundRect(isl, r, r, overlayPaint)
        strokePaint.strokeWidth = dp(1f)
        strokePaint.color = alphaOf(Color.WHITE, k * 0.26f)
        tmp.set(isl)
        tmp.inset(dp(0.5f), dp(0.5f))
        c.drawRoundRect(tmp, r, r, strokePaint)
    }

    /** When cards grow out of the camera instead of dropping below it, their content starts under it. */
    private fun cardPush() = if (dropCards) 0f else barH * 0.85f

    /** Download as a filled curve with upload as a thin line over it, sliding left as time passes. */
    private fun drawTraffic(c: Canvas, tr: DownloadTrack, l: Float, t: Float, r: Float, b: Float, color: Int, a: Float, now: Long) {
        fill.color = alphaOf(Color.WHITE, a * 0.05f)
        c.drawRoundRect(l, t, r, b, dp(14f), dp(14f), fill)
        val peak = max(20_000f, max(tr.down.maxOrNull() ?: 0f, tr.up.maxOrNull() ?: 0f)) * 1.15f
        graphTop = if (graphTop <= 0f) peak else graphTop + (peak - graphTop) * 0.12f
        if (tr.down.size < 2) return
        val step = (r - l) / (DownloadTrack.SECONDS - 2)
        // The newest second slides in from the right edge instead of popping in.
        val slide = if (saving) 1f else ((now - tr.netAt) / 1000f).coerceIn(0f, 1f)
        val foot = b - dp(5f)
        fun yOf(v: Float) = foot - (foot - t - dp(6f)) * (v / graphTop).coerceIn(0f, 1f)
        fun trace(list: ArrayDeque<Float>): Float {
            iconPath.reset()
            val n = list.size
            var px = 0f
            var py = 0f
            var first = 0f
            for (i in 0 until n) {
                val x = r + step * (1f - slide) - (n - 1 - i) * step
                val y = yOf(list[i])
                if (i == 0) {
                    iconPath.moveTo(x, y)
                    first = x
                } else iconPath.cubicTo((px + x) / 2, py, (px + x) / 2, y, x, y)
                px = x
                py = y
            }
            // Hold the last value until the next one arrives.
            iconPath.lineTo(r + step, py)
            return first
        }
        c.save()
        gooPath.reset()
        gooPath.addRoundRect(l, t, r, b, dp(14f), dp(14f), Path.Direction.CW)
        c.clipPath(gooPath)
        val x0 = trace(tr.down)
        strokePaint.strokeWidth = dp(2f)
        strokePaint.color = alphaOf(color, a)
        c.drawPath(iconPath, strokePaint)
        iconPath.lineTo(r + step, b)
        iconPath.lineTo(x0, b)
        iconPath.close()
        sweepPaint.shader = LinearGradient(0f, t, 0f, b, alphaOf(color, a * 0.42f), alphaOf(color, a * 0.03f), Shader.TileMode.CLAMP)
        c.drawPath(iconPath, sweepPaint)
        trace(tr.up)
        strokePaint.strokeWidth = dp(1.4f)
        strokePaint.color = alphaOf(Color.WHITE, a * 0.6f)
        c.drawPath(iconPath, strokePaint)
        c.restore()
    }

    private fun batteryCardHeight(): Float {
        val rows = if (compact) 1 else 2
        return cardInset() + dp(38f) + dp(14f) + rows * dp(54f) * cardScale() + (rows - 1) * dp(8f) + dp(20f)
    }

    private fun isHidden(): Boolean {
        if (!enabled) return true
        if (landscape && hideLandscape) return true
        if (hideLocked && locked) return true
        if (hideShade && shadeOpen) return true
        if (foregroundHidden) return true
        if (hideFullscreen) {
            val sbVisible = scanStatusVisible ?: insetStatusVisible
            if (!sbVisible && !locked && !shadeOpen) return true
        }
        return false
    }

    /** Where expanded cards sit: just below the status bar so its icons stay visible. */
    private fun cardTop(): Float =
        if (dropCards) max(topY + barH, statusBarH.toFloat()) + dropGap else -1f

    private fun yOf(s: Shape): Float = if (s.y < 0f) topY else s.y

    /** Ongoing things that can sit on the island, most important first. */
    private fun persistentList(): List<Pair<Kind, Any>> {
        previewPill?.let { if (SystemClock.uptimeMillis() < previewUntil) return listOf(it) }
        val out = ArrayList<Pair<Kind, Any>>()
        val lives = live.values.filter { it.key !in dismissedLive }.reversed()
        val m = media
        val musicOn = mediaVisible() && m != null
        if (liveFirst) {
            lives.forEach { out.add(Kind.LIVE to it) }
            if (musicOn) out.add(Kind.MEDIA to m!!)
        } else {
            if (musicOn) out.add(Kind.MEDIA to m!!)
            lives.forEach { out.add(Kind.LIVE to it) }
        }
        if (chargePill && charging && batteryLevel >= 0) out.add(Kind.BATTERY to batteryLevel)
        return out
    }

    /** Fits the pill plus a bubble into the free space. Returns (pill, side) or null. */
    private fun fitBubble(want: Reach): Pair<Reach, Int>? {
        val d = barH
        val gap = dp(6f)
        val known = avoidIcons && safeRight != Int.MAX_VALUE
        val unknownHalf = if (avoidIcons) screenW * 0.23f else Float.MAX_VALUE
        // The round bubble keeps a little more distance from icons than pills do.
        val clear = iconGap + dp(4f)
        val halfL = min(centerX - edgeMargin, if (known) centerX - safeLeft - clear else unknownHalf)
        val halfR = min(screenW - centerX - edgeMargin, if (known) safeRight - centerX - clear else unknownHalf * UNKNOWN_RIGHT / 0.23f)
        // Each side needs room for at least an icon, unless it wants less than that.
        val least = camGap() + dp(28f)
        fun fit(maxL: Float, maxR: Float, side: Int): Pair<Reach, Int>? =
            if (maxL >= min(want.left, least) && maxR >= min(want.right, least)) Reach(min(want.left, maxL), min(want.right, maxR)) to side else null
        fun right() = fit(halfL, halfR - gap - d, 1)
        fun left() = fit(halfL - gap - d, halfR, -1)
        return when (bubbleSidePref) {
            "right" -> right()
            "left" -> left()
            else -> right() ?: left()
        }
    }

    private fun widthFor(k: Kind, payload: Any? = null): Reach = when (k) {
        Kind.LIVE -> (payload as? LiveActivity)?.let { liveWidthFor(it) } ?: even(liveWidth())
        Kind.MEDIA -> (payload as? MediaInfo)?.let { mediaWidthFor(it) } ?: even(compactWidth())
        Kind.BATTERY -> batteryWidth()
        else -> even(pill(idleW + 2 * max(musicExtra, dp(26f))))
    }

    private fun even(w: Float) = Reach(w / 2, w / 2)

    // ---- Pills hug the camera: just wide enough for what's on each side. ----

    /** From the middle of the camera to where a side's content starts. */
    private fun camGap() = max(holeW / 2, dp(6f)) + camSpace

    /** Until then, room is kept for an icon that's about to join the status bar. */
    private var roomUntil = 0L
    private val roomOver = Runnable { evaluate() }

    /** Events that usually put an icon of their own in the status bar. */
    private fun addsIcon(k: AlertKind) = when (k) {
        AlertKind.RINGER, AlertKind.DND, AlertKind.HEADSET, AlertKind.BLUETOOTH, AlertKind.HOTSPOT, AlertKind.VPN, AlertKind.AIRPLANE,
        AlertKind.LOCATION, AlertKind.SAVER, AlertKind.WIFI, AlertKind.NETWORK, AlertKind.CHARGING -> true
        else -> false
    }

    /** How far a pill may reach on each side before it touches status bar icons. */
    private fun limits(): Reach {
        val edgeL = min(centerX - edgeMargin, dp(220f))
        val edgeR = min(screenW - centerX - edgeMargin, dp(220f))
        if (!avoidIcons) return Reach(edgeL, edgeR)
        val least = max(holeW + dp(8f), dp(30f)) / 2
        if (safeRight == Int.MAX_VALUE) return Reach(min(edgeL, screenW * 0.23f), min(edgeR, screenW * UNKNOWN_RIGHT))
        return Reach(
            min(edgeL, max(least, centerX - safeLeft - iconGap)),
            min(edgeR, max(least, safeRight - centerX - iconGap - if (now() < roomUntil) dp(22f) else 0f)),
        )
    }

    /** A pill where each side is only as long as what's on it, so both sit right against the camera. */
    private fun hug(leftSide: Float, rightSide: Float): Reach {
        val lim = limits()
        // An empty side still wraps round the camera.
        val bare = max(holeW / 2 + dp(5f), barH / 2)
        return Reach(
            min(lim.left, max(bare, if (leftSide > 0f) camGap() + leftSide else 0f)),
            min(lim.right, max(bare, if (rightSide > 0f) camGap() + rightSide else 0f)),
        )
    }

    /** [w] of content plus its distance from the pill's end; nothing if there's no content. */
    private fun side(edge: Float, w: Float) = if (w > 0f) edge + w else 0f

    /** Digits swapped for 8s so a ticking number doesn't make the pill twitch. */
    private fun digitTemplate(t: String) = t.map { if (it.isDigit()) '8' else it }.joinToString("")

    private fun boldWidth(t: String, size: Float): Float {
        text.typeface = bold
        text.textSize = size
        text.fontFeatureSettings = "tnum"
        val w = text.measureText(t)
        text.fontFeatureSettings = null
        return w
    }

    private fun mediaWidthFor(m: MediaInfo): Reach {
        val s = barH - dp(8f)
        val inset = (barH - s) / 2
        val color = waveColor(m)
        val ls = resolveSide(leftSpec, Prefs.MEDIA, false, color, m.title, "", "", null, false, ticking = ticking(m))
        val rs = resolveSide(rightSpec, Prefs.MEDIA, true, color, m.title, "", "", null, false, ticking = ticking(m))
        val leftW = if (ls.kind == "native") s else side(dp(1f), SideArt.width(ls, barH, dp(1f), text, sp(13f)))
        if (rs.kind != "native" && rs.kind != "time") {
            return hug(side(inset, leftW), side(inset + dp(2f), SideArt.width(rs, barH, dp(1f), text, sp(13f))))
        }
        if (rs.kind == "time") return hug(
            side(inset, leftW),
            if (m.duration <= 0) 0f
            else inset + dp(2f) + boldWidth("-" + digitTemplate(formatTime(m.duration)), sp(11.5f)) + if (rs.textBg) dp(8f) else 0f,
        )
        val right = when {
            pillRight == "time" && m.duration > 0 -> inset + dp(2f) + boldWidth("-" + digitTemplate(formatTime(m.duration)), sp(11.5f))
            else -> inset + dp(2f) + waveWidth()
        }
        return hug(side(inset, leftW), right)
    }

    /** How wide each compact wave style draws (see [drawWave]). */
    private fun waveWidth() = when (waveStyle) {
        "wave" -> dp(23f)
        "dots" -> dp(20.4f)
        "mirror" -> dp(19.1f)
        else -> dp(12.2f)
    }

    private fun batteryWidth(): Reach {
        val inset = (barH - SideArt.tileSize(barH, dp(1f))) / 2 + dp(1f)
        val lv = batteryLevel.coerceAtLeast(0)
        val l = resolveSide(leftSpec, Prefs.CHARGE_PILL, false, GREEN, "Charging", "$lv%", "bolt", null, false)
        val r = resolveSide(rightSpec, Prefs.CHARGE_PILL, true, GREEN, "Charging", digitTemplate("$lv%"), "bolt", null, false)
        if (l.kind == "native") l.kind = "glyph"
        return hug(side(inset, SideArt.width(l, barH, dp(1f), text, sp(13f))), side(inset, SideArt.width(r, barH, dp(1f), text, sp(13f))))
    }

    private fun liveWidthFor(l: LiveActivity): Reach {
        val h = barH
        if (ownLook(l)) {
            val s = h - dp(9f)
            val inset = (h - s) / 2 + dp(1f)
            val txt = if (l.isNav) l.title else digitTemplate(l.timerText() ?: l.title)
            // The dot and the arrow are smaller than their box, so the box may reach under the camera's edge.
            val iconW = if (l.isRecord) s * 0.84f else if (l.icon == null) s * 0.84f else s
            return hug(inset + iconW, inset + dp(3f) + boldWidth(txt, sp(12.5f)))
        }
        val left = liveSide(leftSpec, l, false)
        val right = liveSide(rightSpec, l, true)
        val inset = (h - SideArt.tileSize(h, dp(1f))) / 2 + dp(1f)
        val leftSide = side(inset, SideArt.width(left, h, dp(1f), text, sp(13f)))
        val known = !l.indeterminate && l.progressMax > 0
        // Room for as many digits as it has now, so 5% doesn't leave a hole for 100%.
        val percent = if (known) digitTemplate("${(l.progress * 100f / l.progressMax).coerceIn(0f, 100f).roundToInt()}%") else ""
        val pad = pillPad(h)
        val rightSide = when (right.kind) {
            "timer" -> if (l.isTimer) pad + boldWidth(l.timerText()?.let { digitTemplate(it) } ?: l.title, sp(13f)) + dp(1f) + if (right.textBg) dp(8f) else 0f
                else if (right.textBg) inset + SideArt.tileSize(h, dp(1f)) + if (known) dp(9f) + boldWidth(percent, sp(11.5f)) else 0f
                else pad + (h - dp(14f)) + if (known) dp(6f) + boldWidth(percent, sp(11.5f)) else 0f
            else -> side(inset, SideArt.width(right, h, dp(1f), text, sp(13f)))
        }
        return hug(leftSide, rightSide)
    }

    private fun alertIconWidth(kind: AlertKind, size: Float): Float = when (kind) {
        AlertKind.CHARGING, AlertKind.UNPLUGGED, AlertKind.TORCH, AlertKind.BLUETOOTH -> size * 0.7f
        AlertKind.LOW_BATTERY, AlertKind.FULL -> size * 1.3f
        AlertKind.RINGER -> dp(8f)
        AlertKind.UNLOCK -> size * 0.8f
        AlertKind.RAIN -> size * 1.2f
        else -> size
    }

    private fun targetShape(): Shape {
        pendingBub = null
        if (isHidden()) return Shape(Kind.HIDDEN, pill(idleW), barH, barH / 2, 0f, null)
        // A card about something that has ended has nothing left to show.
        if (isLiveCard(card) && live[cardKey] == null || card == Kind.CALL && live[callKey] == null || card == Kind.WEATHER && host.weather() == null) card = null
        val tr = transient
        val m = media
        val cy = cardTop()
        val ringing = live.values.firstOrNull { it.isCall && it.incoming && it.key !in dismissedLive }
        if (ringing != null || (card == Kind.CALL && live[callKey] != null)) {
            val l = ringing ?: live[callKey]!!
            val h = callCardHeight()
            return Shape(Kind.CALL, fullWidth(), h, cardR(h), 1f, l, y = cy)
        }
        if (card == Kind.PLAYER && m != null) {
            val h = playerHeight()
            return Shape(Kind.PLAYER, fullWidth(), h, cardR(h), 1f, m, y = cy)
        }
        if (card == Kind.BATTERY_INFO) {
            val h = batteryCardHeight()
            return Shape(Kind.BATTERY_INFO, fullWidth(), h, cardR(h), 1f, "battery", y = cy)
        }
        val open = card
        if (open != null && isLiveCard(open)) live[cardKey]?.let { l ->
            val h = when (open) {
                Kind.TIMER -> timerCardHeight(l)
                Kind.NAV -> navCardHeight(l)
                else -> downloadCardHeight(cardButtons(l).isNotEmpty())
            }
            return Shape(open, fullWidth(), h, cardR(h), 1f, l, y = cy)
        }
        if (open == Kind.WEATHER) {
            val h = weatherCardHeight(weatherDays())
            return Shape(Kind.WEATHER, fullWidth(), h, cardR(h), 1f, "weather", y = cy)
        }
        if (tr is NotifInfo) {
            val h = notifHeight(tr)
            return Shape(Kind.NOTIF, fullWidth(), h, cardR(h), 1f, tr, y = cy)
        }
        if (tr is AlertInfo) {
            val w = alertWidthFor(tr)
            return Shape(Kind.ALERT, w.w, barH, barH / 2, 1f, tr, off = w.off)
        }
        val list = persistentList()
        val prim = list.firstOrNull()
            ?: return Shape(
                Kind.IDLE, pill(idleW + if (pet) petRoom() * 2 else 0f), barH, barH / 2,
                if (hideIdle && !pet) 0f else 1f, null,
            )
        val second = list.getOrNull(1)
        if (second != null && twoMode == "split") {
            // One on each side of the camera; music goes on the left.
            val (l, rgt) = if (second.first == Kind.MEDIA) second to prim else prim to second
            val lim = limits()
            val least = camGap() + dp(28f)
            // Two halves need room on both sides; if the status bar icons are too close, show one.
            if (lim.left >= least && lim.right >= least) {
                val w = hug(halfWidth(l), halfWidth(rgt))
                return Shape(Kind.SPLIT, w.w, barH, barH / 2, 1f, l to rgt, off = w.off)
            }
        }
        var w = widthFor(prim.first, prim.second)
        val sec = if (bubbleOn && twoMode == "bubble") list.getOrNull(1) else null
        if (sec != null) {
            val fit = fitBubble(w)
            if (fit != null) {
                w = fit.first
                pendingBub = Triple(sec.first, sec.second, fit.second)
            }
        }
        return Shape(prim.first, w.w, barH, barH / 2, 1f, prim.second, off = w.off)
    }

    /** What one half of a split pill needs, measured the way [drawHalf] draws it. */
    private fun halfWidth(item: Pair<Kind, Any>): Float {
        val h = barH
        val s = h - dp(9f)
        val inset = (h - s) / 2 + dp(1f)
        val l = item.second as? LiveActivity
        return when {
            item.first == Kind.BATTERY -> inset + dp(13f) + boldWidth(digitTemplate("${batteryLevel.coerceAtLeast(0)}%"), sp(12.5f))
            l == null -> inset + s
            l.isNav -> inset + dp(3f) + boldWidth(l.title, sp(12.5f))
            l.isTimer -> inset + dp(3f) + boldWidth(l.timerText()?.let { digitTemplate(it) } ?: l.title, sp(12.5f))
            else -> inset + (h - dp(14f)) + dp(2.5f)
        }
    }

    private fun applyBubble() {
        val pb = pendingBub
        val target = if (pb != null) 1f else 0f
        if (pb != null) {
            bubKind = pb.first
            bubPayload = pb.second
            bubSide = pb.third
        }
        if (target != bubTarget) {
            bubFrom = bubP()
            bubTarget = target
            bubStart = now()
            host.scanSoon()
            invalidate()
        }
    }

    /** The per-item style for what a shape shows, or null when it has none. */
    private fun itemIdOf(s: Shape): String = when (s.kind) {
        Kind.ALERT -> (s.payload as? AlertInfo)?.item ?: ""
        Kind.LIVE -> (s.payload as? LiveActivity)?.item ?: ""
        Kind.MEDIA, Kind.PLAYER -> Prefs.MEDIA
        Kind.BATTERY -> Prefs.CHARGE_PILL
        else -> ""
    }

    private fun styleOf(s: Shape): ItemStyle? {
        val id = when (s.kind) {
            Kind.ALERT -> (s.payload as? AlertInfo)?.item
            Kind.LIVE -> (s.payload as? LiveActivity)?.item
            Kind.MEDIA, Kind.PLAYER -> Prefs.MEDIA
            Kind.BATTERY -> Prefs.CHARGE_PILL
            else -> null
        }
        if (id.isNullOrEmpty()) return null
        return styleFor(id).takeIf { !it.isDefault }
    }

    /** Just wide enough for what each side of the camera shows. */
    private fun alertWidthFor(al: AlertInfo): Reach {
        val l = resolveSide(leftSpec, al.item, false, al.color, al.label, al.value, al.glyph, null, false)
        val r = resolveSide(rightSpec, al.item, true, al.color, al.label, al.value, al.glyph, null, false)
        val pad = (barH - SideArt.tileSize(barH, dp(1f))) / 2 + dp(1f)
        val lw = SideArt.width(l, barH, dp(1f), text, sp(13f))
        val rw = SideArt.width(r, barH, dp(1f), text, sp(13f))
        return hug(side(pad, lw), side(pad, rw))
    }

    /** Shrinks the text size (down to a floor) until [str] fits [room]. */
    private fun fitText(str: String, room: Float, start: Float) {
        var size = start
        text.textSize = size
        val floor = sp(10f)
        while (size > floor && text.measureText(str) > room) {
            size -= sp(0.5f)
            text.textSize = size
        }
    }

    /** Hides the island while the quick note box stands in for it. */
    fun setSuppressed(on: Boolean) {
        if (on == suppressed) return
        suppressed = on
        if (!on) {
            // Come back exactly as the note card left it: no morph replay.
            from = to
            t = 1f
            animating = false
        }
        visibility = if (on) View.INVISIBLE else View.VISIBLE
        updateTouch(to)
        if (!on) invalidate()
    }

    /**
     * Where the quick note box should grow from and to, in screen pixels:
     * [left, top, right, bottom, radius] of the island now, then [left, top, width, radius] of the card.
     */
    /** What's sitting on the island right now (music, a live activity or the charging level), for the note card. */
    fun pillNow(): Any? = persistentList().firstOrNull()?.second

    fun noteGeometry(): FloatArray {
        getLocationOnScreen(loc)
        val shown = to.alpha > 0f && to.kind != Kind.HIDDEN && island.width() > 1f && island.height() > 1f
        val sl: Float
        val st: Float
        val sr: Float
        val sb: Float
        if (shown) {
            sl = island.left + loc[0]
            st = island.top + loc[1]
            sr = island.right + loc[0]
            sb = island.bottom + loc[1]
        } else {
            val w = pill(idleW)
            sl = centerX - w / 2
            st = topY
            sr = centerX + w / 2
            sb = topY + barH
        }
        val ew = fullWidth()
        val et = if (dropCards) cardTop() else topY
        return floatArrayOf(sl, st, sr, sb, min((sb - st) / 2, cardRadius), centerX - ew / 2, et, ew, cardRadius)
    }

    /** True if both show the same download, song or timer, even if its numbers moved on. */
    private fun sameThing(a: Shape, b: Shape) = a.kind == b.kind && sameItem(a.payload, b.payload)

    private fun sameItem(a: Any?, b: Any?): Boolean = when {
        a === b -> true
        a is LiveActivity && b is LiveActivity -> a.key == b.key
        a is MediaInfo && b is MediaInfo -> a.title == b.title && a.artist == b.artist
        a is Int && b is Int -> true // the charging level
        a is Pair<*, *> && b is Pair<*, *> -> sameItem(a.first, b.first) && sameItem(a.second, b.second)
        a is Kind && b is Kind -> a == b
        else -> false
    }

    private fun sameShape(a: Shape, b: Shape) =
        a.kind == b.kind && a.w == b.w && a.off == b.off && a.h == b.h && a.r == b.r && a.alpha == b.alpha && a.y == b.y

    private fun durations(): Pair<Long, Long> = when (curAnim) {
        "bouncy" -> 560L to 460L
        "jelly" -> 760L to 600L
        "snappy" -> 330L to 290L
        "gentle" -> 740L to 640L
        else -> 520L to 440L
    }

    private fun evaluate(force: Boolean = false) {
        val target = targetShape()
        curStyle = styleOf(target)
        applyBubble()
        if (sameShape(target, to)) {
            to = target
            if (!animating) {
                from = target
                if (force) updateTouch(target)
            }
            invalidate()
            return
        }

        curAnim = animStyle
        curContent = contentAnim
        val itemSpeed = 1f
        // Something new arrived: its sides slide in, and its entry animation plays.
        if (!sameThing(target, to)) {
            // Wait until the pill is mostly open, or half the movement would be over before you could see it.
            contentAt = now() + (durations().first / speed * 0.42f).toLong()
            host.scanSoon()
            val entry = curStyle?.entry ?: "none"
            if (entry != "none") {
                entryStyle = entry
                entrySpeed = (curStyle?.entrySpeed ?: 1f).coerceIn(0.2f, 4f)
                entryAt = now() + 80L
                val id = itemIdOf(target)
                entryColor = when (val pl = target.payload) {
                    is AlertInfo -> resolveSide(SideSpec(), id, false, pl.color, pl.label, pl.value, pl.glyph, null, false).color
                    is LiveActivity -> resolveSide(SideSpec(), id, false, liveColor(pl), pl.title, "", pl.glyph, null, true).color
                    else -> accentNow()
                }
            }
        }

        if (animating) t = timeT()
        val cur = Shape(
            to.kind,
            lerp(from.w, to.w, wT()),
            lerp(from.h, to.h, hT()),
            lerp(from.r, to.r, hT()),
            lerp(from.alpha, to.alpha, t.coerceIn(0f, 1f)),
            to.payload,
            to.cw,
            to.ch,
            lerp(yOf(from), yOf(to), yT()),
            lerp(from.off, to.off, wT()),
        )
        growing = target.w * target.h >= cur.w * cur.h
        from = cur
        to = target
        dropMorph = abs(yOf(from) - yOf(to)) > dp(1f)
        t = 0f
        if (to.kind != Kind.PLAYER) {
            scrubbing = false
            pressed = Btn.NONE
        }
        updateTouch(to)

        val (open, close) = durations()
        // Dropping and rising take the same time so one is the mirror of the other.
        val base = if (dropMorph) (open + close) / 2 else if (growing) open else close
        animDur = max(1L, (base / (speed * itemSpeed)).toLong())
        animStart = now()
        animating = true
        postInvalidateOnAnimation()
    }

    /** Morph progress from our own clock (works even if system animations are turned off). */
    private fun timeT(): Float = ((now() - animStart) / animDur.toFloat()).coerceIn(0f, 1f)

    private fun ease(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return when (curAnim) {
            "bouncy" -> bouncyEase.getInterpolation(c)
            "jelly" -> if (c >= 1f) 1f else 1f - exp(-6.5f * c) * cos(12f * c)
            "snappy" -> snappyEase.getInterpolation(c)
            "gentle" -> gentleEase.getInterpolation(c)
            else -> smoothEase.getInterpolation(c)
        }
    }

    /** Width leads when opening, height leads when closing (like the iPhone). */
    // Pulling a card back up: it shrinks in first, then rises into the camera pill.
    private fun closeW(x: Float) = ease(x / 0.6f)
    private fun closeH(x: Float) = ease(x / 0.68f)
    private fun closeY(x: Float) = gravityEase.getInterpolation(((x - 0.28f) / 0.72f).coerceIn(0f, 1f))

    // Dropping a card down starts moving the instant you tap: it widens, drops and grows
    // together, fast at first and settling at the end.
    private fun openW(x: Float) = ease(x / 0.72f)
    private fun openH(x: Float) = ease((x - 0.04f) / 0.9f)
    private fun openY(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return 1f - (1f - c) * (1f - c) * (1f - c)
    }

    private fun wT(): Float = when {
        dropMorph && growing -> openW(t)
        dropMorph -> closeW(t)
        growing -> ease(t / 0.82f)
        else -> ease((t - 0.14f) / 0.86f)
    }

    private fun hT(): Float = when {
        dropMorph && growing -> openH(t)
        dropMorph -> closeH(t)
        growing -> ease((t - 0.12f) / 0.88f)
        else -> ease(t / 0.82f)
    }

    /** Vertical travel for cards that drop below the status bar. */
    private fun yT(): Float = when {
        dropMorph && growing -> openY(t)
        dropMorph -> closeY(t)
        else -> hT()
    }

    private var dropMorph = false
    private val gravityEase = PathInterpolator(0.55f, 0f, 0.2f, 1f)

    private fun effectMargin() = if (glow || tapRipple) dp(14f) else dp(6f)

    private fun updateTouch(b: Shape) {
        // A hidden idle island still answers a long-press (quick note) or double-tap over the camera.
        val hiddenIdleGesture = b.kind == Kind.IDLE && (longPress != "none" || doubleTap != "none" || togglesDrawer)
        val touchable = !suppressed && ((b.alpha > 0f && b.kind != Kind.HIDDEN) || hiddenIdleGesture)
        val pad = dp(8f)
        val top = yOf(b)
        var left = centerX + b.off - b.w / 2 - pad
        var right = centerX + b.off + b.w / 2 + pad
        if (bubTarget > 0f) {
            val extra = dp(6f) + barH
            if (bubSide > 0) right += extra else left -= extra
        }
        host.setTouchRect(
            left.toInt(),
            max(0f, top - pad).toInt(),
            right.toInt(),
            (top + b.h + pad).toInt(),
            touchable,
        )
    }

    private fun buzz() {
        if (!haptics) return
        try {
            val effect = when (hapticStrength) {
                "strong" -> VibrationEffect.EFFECT_HEAVY_CLICK
                "medium" -> VibrationEffect.EFFECT_CLICK
                else -> VibrationEffect.EFFECT_TICK
            }
            context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createPredefined(effect))
        } catch (_: Exception) {
        }
    }

    // ================= drawing =================

    private fun accentNow(): Int {
        when (accentPref) {
            "purple" -> return 0xFFA78BFA.toInt()
            "blue" -> return 0xFF60A5FA.toInt()
            "green" -> return 0xFF34D399.toInt()
            "pink" -> return 0xFFF472B6.toInt()
            "orange" -> return 0xFFFB923C.toInt()
        }
        val m = media
        return when {
            (to.kind == Kind.MEDIA || to.kind == Kind.PLAYER) && m != null -> m.accent
            to.kind == Kind.BATTERY || to.kind == Kind.BATTERY_INFO -> GREEN
            to.kind == Kind.ALERT -> (to.payload as? AlertInfo)?.color ?: Color.WHITE
            to.kind == Kind.WEATHER -> contentColor(to)
            to.kind == Kind.LIVE || to.kind == Kind.CALL || isLiveCard(to.kind) -> liveColor(to.payload as? LiveActivity)
            else -> Color.WHITE
        }
    }

    private var lastFrameAt = 0L
    private var frameSteps = 1f
    private var ringMoving = false

    /** [k] is how far a value moves in one 60 Hz frame; this is how far it moves in the frame being drawn. */
    private fun settle(k: Float) = 1f - Math.pow((1f - k).toDouble(), frameSteps.toDouble()).toFloat()

    override fun onDraw(c: Canvas) {
        val nowMs = now()
        fastFrame = false
        petFrames = false
        ringMoving = false
        sideWait = NEVER
        // Eased values move by time, not by frame, so they look the same at any frame rate.
        frameSteps = ((nowMs - lastFrameAt) / 16f).coerceIn(0.5f, 6f)
        lastFrameAt = nowMs
        if (animating) {
            t = timeT()
            if (t >= 1f) {
                t = 1f
                animating = false
                from = to
            }
        }
        getLocationOnScreen(loc)
        var cx = centerX - loc[0].toFloat()
        val camTop = topY - loc[1].toFloat()
        val top = lerp(yOf(from), yOf(to), yT()) - loc[1].toFloat()

        // Arrival wiggle.
        var wiggling = false
        if (wiggleAt > 0) {
            val p = (nowMs - wiggleAt) / 620f
            if (p in 0f..1f) {
                cx += dp(5f) * sin(p * 6f * PI.toFloat()) * (1f - p)
                wiggling = true
            } else if (p > 1f) wiggleAt = 0
            else wiggling = true
        }

        // Press squish (springs back smoothly).
        pressScale += (pressTarget - pressScale) * settle(0.3f)
        val squishing = abs(pressTarget - pressScale) > 0.001f
        if (!squishing) pressScale = pressTarget

        if ((to.kind == Kind.LIVE || to.kind == Kind.SPLIT || to.kind == Kind.TIMER || bubKind == Kind.LIVE) && pruneFinished()) {
            main.post { evaluate() }
        }
        val lv = host.audioLevels()
        audioLive = lv != null && media?.playing == true
        for (i in shownLevels.indices) {
            val target = if (audioLive) lv!![i] else 0f
            val k = settle(if (target > shownLevels[i]) 0.55f else 0.16f)
            shownLevels[i] += (target - shownLevels[i]) * k
        }

        val w = lerp(from.w, to.w, wT())
        val h = lerp(from.h, to.h, hT())
        // Island corners (a setting, in dp) apply to the island and pills; cards keep their own.
        val r = min(lerp(from.r, to.r, hT()), h / 2).let { if (h < barH * 1.8f) min(it, dp(islandRadius)) else it }
        val tc = t.coerceIn(0f, 1f)
        val a = lerp(from.alpha, to.alpha, smooth(0f, 0.6f, tc))
        val mid = cx + lerp(from.off, to.off, wT())
        island.set(mid - w / 2, top, mid + w / 2, top + h)
        if (from.h <= barH * 1.2f && to.h <= barH * 1.2f) {
            // Springy animations swing wider than they end up; don't let them swing over the icons.
            val lim = limits()
            island.left = max(island.left, cx - lim.left)
            island.right = min(island.right, cx + lim.right)
        }

        var needFrames = wiggling || squishing
        // Soft pulses don't need every frame, and blurring each one is expensive.
        var softFrames = false
        val keepDrawing = frameAgain
        frameAgain = false
        if (a > 0.01f && w > 1f && h > 1f) {
            c.save()
            if (pressScale != 1f) c.scale(pressScale, pressScale, island.centerX(), island.centerY())

            // Soft glow behind the island for music and charging.
            val m = media
            val glowing = glow && ((to.kind == Kind.MEDIA || to.kind == Kind.PLAYER) && m?.playing == true ||
                to.kind == Kind.BATTERY || (to.kind == Kind.ALERT && (to.payload as? AlertInfo)?.kind == AlertKind.CHARGING))
            if (glowing) {
                val blur = dp(9f)
                if (glowBlur != blur) {
                    glowBlur = blur
                    glowPaint.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
                }
                val pulse = 0.45f + 0.2f * sin(fxNow() / 1000f * 3f)
                glowPaint.color = alphaOf(accentNow(), a * pulse)
                c.drawRoundRect(island, r, r, glowPaint)
                softFrames = true
            }

            // Notifications glow in their own app's color (picked from the app's icon).
            val notifColor = if (appGlow && to.kind == Kind.NOTIF) (to.payload as? NotifInfo)?.accent?.takeIf { it != Color.WHITE } else null
            if (notifColor != null) {
                val blur = dp(10f)
                if (glowBlur != blur) {
                    glowBlur = blur
                    glowPaint.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
                }
                val since = (nowMs - transientAt) / 600f
                val pulse = 0.55f + 0.25f * sin(fxNow() / 1000f * 3.2f)
                glowPaint.color = alphaOf(notifColor, a * pulse * since.coerceIn(0f, 1f))
                c.drawRoundRect(island, r, r, glowPaint)
                softFrames = true
            }

            if (to.h > barH * 1.2f && to.kind != Kind.HIDDEN) {
                val want = contentColor(to)
                cardTint = if (animating && from.h > barH * 1.2f) blend(cardTint, want, settle(0.2f)) else want
            }
            val bg = cardFill(h)
            val bgA = (Color.alpha(bg) * a).toInt()
            bgPaint.color = islandColor
            bgPaint.alpha = (255 * a).toInt()

            if (cardShadow && h > barH * 1.6f) {
                // A shadow seen through glass would only make it muddy.
                val hollow = cardLook == "glass"
                if (hollow) {
                    c.save()
                    clip.reset()
                    clip.addRoundRect(island, r, r, Path.Direction.CW)
                    c.clipOutPath(clip)
                }
                shadowPaint.color = Color.argb((110 * a * smooth(barH * 1.6f, barH * 3f, h)).toInt(), 0, 0, 0)
                tmp.set(island)
                tmp.offset(0f, dp(6f))
                c.drawRoundRect(tmp, r, r, shadowPaint)
                if (hollow) c.restore()
            }

            // When a card drops below the status bar, a pill stays at the camera
            // and the card drips down out of it.
            val dropped = top - camTop
            if (dropped > dp(1f)) {
                val aw = pill(idleW)
                val anchorA = smooth(0f, barH * 0.6f, dropped) * (if (hideIdle) 0f else 1f)
                if (anchorA > 0.01f) {
                    bgPaint.alpha = (255 * anchorA).toInt()
                    tmp.set(cx - aw / 2, camTop, cx + aw / 2, camTop + barH)
                    c.drawRoundRect(tmp, barH / 2, barH / 2, bgPaint)
                }
                // The neck only exists while the drop is forming or rejoining, and
                // pinches to nothing before the card reaches its resting place.
                val restGap = max(dp(10f), cardTop() - (camTop + loc[1] + barH))
                val reach = restGap * 0.85f
                val gap = top - (camTop + barH)
                if (goo && animating && gap < reach) {
                    val k = (1f - max(0f, gap) / reach).coerceIn(0f, 1f)
                    if (k > 0.04f) {
                        bgPaint.alpha = (255 * a).toInt()
                        val ends = min(aw, w)
                        gooBridgeV(c, cx, camTop + barH, ends * (0.4f + 0.45f * k), top, ends * (0.4f + 0.45f * k), k)
                    }
                }
                bgPaint.alpha = (255 * a).toInt()
            }
            if (entryAt > 0) {
                if (drawEntry(c, island, r, a)) needFrames = true
            }
            bgPaint.color = bg
            bgPaint.alpha = bgA
            c.drawRoundRect(island, r, r, bgPaint)
            drawSheen(c, island, r, a)

            c.save()
            clip.reset()
            clip.addRoundRect(island, r, r, Path.Direction.CW)
            c.clipPath(clip)

            val changed = !sameThing(from, to)
            if (changed && animating) {
                val outP = smooth(0f, 0.28f, tc)
                val oldA = (1f - outP) * a
                if (oldA > 0.01f) {
                    val (s, dy) = when (curContent) {
                        "slide" -> 1f to dp(10f) * outP
                        "pop" -> (1f - 0.2f * outP) to 0f
                        else -> (1f - 0.05f * outP) to 0f
                    }
                    drawContent(c, from, cx, top, oldA, s, dy, false)
                }
                // Pills fade in early so their sides' own animations can be seen; cards take their time.
                val inP = if (to.h <= barH * 1.2f) smooth(0.24f, 0.45f, tc) else smooth(0.3f, 0.85f, tc)
                if (inP > 0.01f) {
                    val (s, dy) = when (curContent) {
                        "slide" -> 1f to -dp(14f) * (1f - inP)
                        "pop" -> (0.6f + 0.4f * popEase.getInterpolation(inP)) to 0f
                        else -> (0.94f + 0.06f * inP) to 0f
                    }
                    drawContent(c, to, cx, top, inP * a, s, dy, true)
                }
            } else {
                drawContent(c, to, cx, top, a, 1f, 0f, true)
            }

            if (to.kind == Kind.IDLE && !animating && idleShows != "nothing") drawIdleExtras(c, cx, top, a)
            if (pet && to.kind == Kind.IDLE && to.alpha > 0f) {
                drawPet(c, cx, top, a * smooth(0.6f, 1f, if (animating) t else 1f))
                petFrames = true
            }

            // Green light sweeping across when charging starts.
            if (sweepAt > 0) {
                val p = (nowMs - sweepAt) / 1100f
                if (p in 0f..1f) {
                    val band = dp(70f)
                    val x = island.left - band + (island.width() + band * 2) * smoothEase.getInterpolation(p)
                    sweepPaint.shader = LinearGradient(
                        x - band, 0f, x + band, 0f,
                        intArrayOf(Color.TRANSPARENT, alphaOf(GREEN, 0.45f * a), Color.TRANSPARENT),
                        null, Shader.TileMode.CLAMP,
                    )
                    c.drawRect(island, sweepPaint)
                    needFrames = true
                } else if (p > 1f) sweepAt = 0
                else needFrames = true
            }
            // "Fill": green rises through the island like a battery filling up, then drains.
            if (chargeAnimAt > 0 && chargeAnim == "fill") {
                val p = (nowMs - chargeAnimAt) / 1600f
                if (p in 0f..1f) {
                    val up = smoothEase.getInterpolation((p / 0.55f).coerceAtMost(1f))
                    val fade = if (p < 0.6f) 1f else 1f - (p - 0.6f) / 0.4f
                    val lvl = if (batteryLevel in 1..100) batteryLevel / 100f else 1f
                    sweepPaint.shader = LinearGradient(
                        island.left, 0f, island.right, 0f,
                        alphaOf(GREEN, 0.55f * fade * a), alphaOf(0xFF7CF29A.toInt(), 0.35f * fade * a), Shader.TileMode.CLAMP,
                    )
                    c.drawRect(island.left, island.top, island.left + island.width() * lvl * up, island.bottom, sweepPaint)
                    sweepPaint.shader = null
                    needFrames = true
                } else if (p > 1f) chargeAnimAt = 0
                else needFrames = true
            }
            c.restore()
            if (chargeAnim != "fill" && drawChargeAnim(c, nowMs, a)) needFrames = true

            // Camera / microphone in use: little dots like the iPhone's.
            if (privacyDots && to.kind in setOf(Kind.IDLE, Kind.MEDIA, Kind.LIVE, Kind.SPLIT, Kind.BATTERY) && !animating) {
                val cam = host.cameraInUse()
                val mic = host.micInUse()
                if (cam || mic) {
                    var dx = island.right - dp(7f)
                    if (to.kind != Kind.IDLE) dx = island.right + dp(9f)
                    if (cam) {
                        fill.color = alphaOf(GREEN, a)
                        c.drawCircle(dx, island.centerY(), dp(3.5f), fill)
                        dx += if (to.kind != Kind.IDLE) dp(10f) else -dp(10f)
                    }
                    if (mic) {
                        fill.color = alphaOf(ORANGE, a)
                        c.drawCircle(dx, island.centerY(), dp(3.5f), fill)
                    }
                }
            }

            if (skin != "classic") {
                if (drawSkin(c, island, r, a)) softFrames = true
            }

            if (notifColor != null) {
                strokePaint.strokeWidth = dp(1.4f)
                strokePaint.color = alphaOf(notifColor, a * 0.85f)
                tmp.set(island)
                tmp.inset(dp(0.7f), dp(0.7f))
                c.drawRoundRect(tmp, r, r, strokePaint)
            } else if (outline != "none") {
                val oc = if (outline == "album") accentNow() else Color.WHITE
                strokePaint.strokeWidth = dp(1.2f)
                strokePaint.color = alphaOf(oc, a * if (outline == "album") 0.75f else 0.16f)
                tmp.set(island)
                tmp.inset(dp(0.6f), dp(0.6f))
                c.drawRoundRect(tmp, r, r, strokePaint)
            }

            // The bubble: splits off the island's side like a droplet.
            val bp = bubP()
            if (bp > 0.01f && bubKind != null && to.kind != Kind.HIDDEN) {
                drawBubble(c, island, camTop, bp, a)
                if (bubAnimating()) needFrames = true
            } else bubHit.setEmpty()

            // Tap ripple.
            if (rippleAt > 0) {
                val p = (nowMs - rippleAt) / 480f
                if (p in 0f..1f) {
                    val g = dp(13f) * (1f - (1f - p) * (1f - p))
                    tmp.set(island)
                    tmp.inset(-g, -g)
                    strokePaint.strokeWidth = dp(2f) * (1f - p) + dp(0.5f)
                    strokePaint.color = alphaOf(accentNow(), 0.55f * (1f - p) * a)
                    c.drawRoundRect(tmp, r + g, r + g, strokePaint)
                    needFrames = true
                } else rippleAt = 0
            }
            c.restore()
        }

        schedule(needFrames || fastFrame, softFrames, keepDrawing || frameAgain)
    }

    /**
     * Asks for the next frame only when something will look different by then. A still pill asks for none,
     * a timer for a few a second, and only real movement gets the full 60.
     */
    private fun schedule(moving: Boolean, soft: Boolean, effects: Boolean) {
        main.removeCallbacks(tick)
        if (!awake) return
        if (animating || moving) {
            postInvalidateOnAnimation()
            return
        }
        var wait = NEVER
        if (!saving) {
            if (soft) wait = 40L
            if (effects) wait = min(wait, 33L)
        }
        wait = min(wait, if (petFrames) (if (saving) 100L else 50L) else NEVER)
        // A ring or bar only moves while it catches up with the real number.
        if (ringMoving) wait = min(wait, 33L)
        wait = min(wait, sideWait)
        wait = min(wait, frameGap(to.kind, to.payload))
        if (bubTarget > 0f) wait = min(wait, frameGap(bubKind ?: Kind.IDLE, bubPayload, bubble = true))
        if (wait < NEVER) main.postDelayed(tick, max(16L, wait))
    }

    /** How long until a piece of content needs drawing again. */
    private fun frameGap(k: Kind, payload: Any?, bubble: Boolean = false): Long {
        val opened = now() - cardOpenedAt
        val m = media
        val music = if (saving) 66L else 33L
        val l = payload as? LiveActivity
        return when (k) {
            Kind.MEDIA -> when {
                m?.playing != true -> NEVER
                bubble -> if (spinArt && !saving) 33L else NEVER
                spinArt && artInPill && !saving -> 33L
                waveShows() -> music
                else -> 250L // the time
            }
            Kind.PLAYER -> when {
                opened < 900L || scrubbing || volDragging -> 16L
                m?.playing == true -> music
                else -> 500L
            }
            Kind.BATTERY_INFO -> if (opened < 1500L) 16L else if (battery?.charging == true && battery?.full != true && !saving) 33L else 1000L
            Kind.DOWNLOAD -> if (opened < 1200L) 16L else if (saving || compact) 250L else 33L
            Kind.TIMER -> if (opened < 900L) 16L else 200L
            Kind.NAV -> if (opened < 1200L) 16L else NEVER
            Kind.WEATHER -> if (opened < 1400L) 16L else 60_000L
            Kind.CALL -> 250L
            Kind.NOTIF -> if (saving) 100L else 33L
            Kind.ALERT -> if ((payload as? AlertInfo)?.kind == AlertKind.UNLOCK) 16L else NEVER
            Kind.SPLIT -> {
                val p = payload as? Pair<*, *>
                listOf(p?.first, p?.second).minOf { half -> (half as? Pair<*, *>)?.let { frameGap(it.first as Kind, it.second) } ?: NEVER }
            }
            Kind.LIVE -> when {
                l == null || l.isNav -> NEVER
                l.isRecord -> if (saving) 500L else 50L
                l.isTimer -> if (bubble && !saving) 33L else 200L
                // Only the full pill spins for "no idea how far along it is".
                l.indeterminate && !bubble && to.kind == Kind.LIVE -> music
                else -> NEVER
            }
            Kind.IDLE -> if (idleShows == "time" && !bubble) 60_050L - System.currentTimeMillis() % 60_000L else NEVER
            else -> NEVER
        }
    }

    /** Whether the music pill has anything dancing on it. */
    private fun waveShows() = waveform && (pillRight == "wave" || to.kind == Kind.SPLIT)

    /**
     * A liquid neck between two blobs stacked vertically: wide where it meets each blob,
     * pinched in the middle. [k] = 1 fully joined, 0 just snapped.
     */
    private fun gooBridgeV(c: Canvas, cx: Float, y0: Float, w0: Float, y1: Float, w1: Float, k: Float) {
        if (y1 <= y0 + dp(1f)) return
        val waist = min(w0, w1) * 0.62f * k * k * k
        if (waist < dp(0.8f)) return
        val ym = (y0 + y1) / 2
        val o = dp(4f)
        gooPath.reset()
        gooPath.moveTo(cx - w0 / 2, y0 - o)
        gooPath.cubicTo(cx - w0 / 2, y0 + (ym - y0) * 0.6f, cx - waist / 2, ym - (ym - y0) * 0.35f, cx - waist / 2, ym)
        gooPath.cubicTo(cx - waist / 2, ym + (y1 - ym) * 0.35f, cx - w1 / 2, y1 - (y1 - ym) * 0.6f, cx - w1 / 2, y1 + o)
        gooPath.lineTo(cx + w1 / 2, y1 + o)
        gooPath.cubicTo(cx + w1 / 2, y1 - (y1 - ym) * 0.6f, cx + waist / 2, ym + (y1 - ym) * 0.35f, cx + waist / 2, ym)
        gooPath.cubicTo(cx + waist / 2, ym - (ym - y0) * 0.35f, cx + w0 / 2, y0 + (ym - y0) * 0.6f, cx + w0 / 2, y0 - o)
        gooPath.close()
        c.drawPath(gooPath, bgPaint)
    }

    /** Same idea sideways, for the bubble. */
    private fun gooBridgeH(c: Canvas, cy: Float, x0: Float, h0: Float, x1: Float, h1: Float, k: Float) {
        val waist = min(h0, h1) * 0.6f * k * k
        if (waist < dp(1f) || abs(x1 - x0) < dp(1f)) return
        val xm = (x0 + x1) / 2
        val dir = if (x1 > x0) 1f else -1f
        val o = dp(4f) * dir
        gooPath.reset()
        gooPath.moveTo(x0 - o, cy - h0 / 2)
        gooPath.cubicTo(x0 + (xm - x0) * 0.6f, cy - h0 / 2, xm - (xm - x0) * 0.35f, cy - waist / 2, xm, cy - waist / 2)
        gooPath.cubicTo(xm + (x1 - xm) * 0.35f, cy - waist / 2, x1 - (x1 - xm) * 0.6f, cy - h1 / 2, x1 + o, cy - h1 / 2)
        gooPath.lineTo(x1 + o, cy + h1 / 2)
        gooPath.cubicTo(x1 - (x1 - xm) * 0.6f, cy + h1 / 2, xm + (x1 - xm) * 0.35f, cy + waist / 2, xm, cy + waist / 2)
        gooPath.cubicTo(xm - (xm - x0) * 0.35f, cy + waist / 2, x0 + (xm - x0) * 0.6f, cy + h0 / 2, x0 - o, cy + h0 / 2)
        gooPath.close()
        c.drawPath(gooPath, bgPaint)
    }

    /** Optional extras on the resting island: battery ring round the camera, battery % or time. */
    // ================= island pet =================

    private var pet = false
    private var petKind = "cat"
    private var petFrames = false
    private var petPokeAt = 0L
    private val petBorn = SystemClock.uptimeMillis()

    /** Extra width on each side of the resting island so the pet has room to walk. */
    private fun petRoom() = dp(28f)

    /**
     * A tiny creature living on the left of the resting island. It wanders, blinks and looks
     * around; sleeps at night; is happy while charging; tired when the battery is low; and
     * jumps with a heart when you tap it.
     */
    private fun drawPet(c: Canvas, cx: Float, top: Float, a: Float) {
        if (a <= 0.01f) return
        val now = SystemClock.uptimeMillis()
        val t = (now - petBorn).toFloat()
        val h = island.height()
        val s = h * 0.56f                       // body size
        val hx = holeCx - (centerX - cx)        // camera in view space
        val zoneL = island.left + h * 0.42f
        val zoneR = hx - holeR - dp(7f) - s
        if (zoneR <= zoneL) return

        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val poke = ((now - petPokeAt) / 900f).let { if (it in 0f..1f) it else -1f }
        val asleep = (hour >= 23 || hour < 7) && poke < 0f
        val happy = charging || poke >= 0f
        val tired = !charging && batteryLevel in 0..15

        // Wandering: slow drifts with pauses; it faces where it's going.
        val speed = if (asleep) 0f else if (tired) 0.4f else 1f
        val wave = sin(t / 5200f) * 0.6f + sin(t / 2300f + 1.3f) * 0.4f
        val walk = (0.5f + 0.5f * wave * speed).coerceIn(0f, 1f)
        val dir = cos(t / 5200f) * 0.6f / 5200f + cos(t / 2300f + 1.3f) * 0.4f / 2300f
        val moving = !asleep && abs(dir) > 0.00009f
        val facing = if (dir >= 0f) 1f else -1f
        val px = zoneL + (zoneR - zoneL) * walk
        val step = if (moving) abs(sin(t / 110f)) else 0f
        val breathe = sin(t / (if (asleep) 900f else 600f)) * 0.04f
        val jump = if (poke >= 0f) sin(poke * PI.toFloat()) * h * 0.38f else step * h * 0.05f
        val baseY = island.centerY() + h * 0.24f
        val bodyW = s * (1f + breathe)
        val bodyH = s * 0.82f * (1f - breathe) * (if (asleep) 0.85f else 1f)
        val bx = px + s / 2
        val by = baseY - bodyH / 2 - jump
        petHit.set(px - dp(8f), island.top - dp(4f), px + s + dp(8f), island.bottom + dp(4f))

        val col = when (petKind) {
            "ghost" -> 0xFFF2F4F8.toInt()
            "blob" -> accentNow().let { if (it == Color.WHITE) 0xFF7CF2C8.toInt() else it }
            "bunny" -> 0xFFF5E6DA.toInt()
            else -> 0xFFF7B267.toInt()
        }
        fill.color = alphaOf(col, a)

        c.save()
        // Ears / tail first so the body sits over them.
        when (petKind) {
            "cat" -> {
                val e = bodyW * 0.26f
                for (side in listOf(-1f, 1f)) {
                    petPath.reset()
                    val ex = bx + side * bodyW * 0.26f
                    petPath.moveTo(ex - e * 0.6f, by - bodyH * 0.3f)
                    petPath.lineTo(ex + side * e * 0.15f, by - bodyH * 0.5f - e * 0.9f)
                    petPath.lineTo(ex + e * 0.6f, by - bodyH * 0.3f)
                    petPath.close()
                    c.drawPath(petPath, fill)
                }
                // Tail, swishing behind.
                strokePaint.strokeWidth = s * 0.12f
                strokePaint.strokeCap = Paint.Cap.ROUND
                strokePaint.color = alphaOf(col, a)
                val tx = bx - facing * bodyW * 0.45f
                val swish = sin(t / 320f) * s * 0.18f
                petPath.reset()
                petPath.moveTo(tx, by + bodyH * 0.2f)
                petPath.quadTo(tx - facing * s * 0.35f, by, tx - facing * s * 0.3f + swish, by - bodyH * 0.45f)
                c.drawPath(petPath, strokePaint)
                strokePaint.strokeCap = Paint.Cap.BUTT
            }
            "bunny" -> {
                for (side in listOf(-1f, 1f)) {
                    val droop = if (tired || asleep) 0.5f else 0f
                    c.save()
                    c.rotate(side * (12f + droop * 50f) + sin(t / 700f + side) * 4f, bx + side * bodyW * 0.18f, by - bodyH * 0.35f)
                    tmp2.set(bx + side * bodyW * 0.18f - s * 0.1f, by - bodyH * 0.35f - s * 0.62f, bx + side * bodyW * 0.18f + s * 0.1f, by - bodyH * 0.3f)
                    c.drawRoundRect(tmp2, s * 0.1f, s * 0.1f, fill)
                    c.restore()
                }
            }
        }

        // Body.
        if (petKind == "ghost") {
            petPath.reset()
            val l = bx - bodyW / 2
            val r = bx + bodyW / 2
            val topY0 = by - bodyH / 2
            val bot = by + bodyH / 2
            petPath.moveTo(l, bot)
            petPath.lineTo(l, topY0 + bodyW / 2)
            petPath.arcTo(l, topY0, r, topY0 + bodyW, 180f, 180f, false)
            petPath.lineTo(r, bot)
            val wv = bodyW / 3
            val ph = sin(t / 200f) * s * 0.05f
            for (k in 0 until 3) {
                val x0 = r - wv * k
                petPath.quadTo(x0 - wv / 2, bot - s * 0.12f + ph, x0 - wv, bot)
            }
            petPath.close()
            c.drawPath(petPath, fill)
        } else {
            tmp2.set(bx - bodyW / 2, by - bodyH / 2, bx + bodyW / 2, by + bodyH / 2)
            val rr = if (petKind == "blob") bodyH * 0.5f else bodyH * 0.42f
            c.drawRoundRect(tmp2, rr, rr, fill)
            // Little feet that step while walking.
            if (petKind != "blob") {
                for (k in listOf(-1f, 1f)) {
                    val lift = if (moving) max(0f, sin(t / 110f + if (k > 0) PI.toFloat() else 0f)) * s * 0.08f else 0f
                    c.drawCircle(bx + k * bodyW * 0.24f, by + bodyH / 2 - lift, s * 0.1f, fill)
                }
            }
        }

        // Face.
        val faceCol = alphaOf(0xFF1C1B22.toInt(), a)
        val look = if (moving) facing else sin(t / 3000f).let { if (it > 0.7f) 1f else if (it < -0.7f) -1f else 0f }
        val ex = bodyW * 0.17f
        val ey = by - bodyH * 0.06f
        val fx = bx + look * bodyW * 0.08f
        val blink = (now % 4200L) < 140L
        strokePaint.color = faceCol
        strokePaint.strokeWidth = s * 0.07f
        strokePaint.strokeCap = Paint.Cap.ROUND
        fill.color = faceCol
        for (side in listOf(-1f, 1f)) {
            val x = fx + side * ex
            when {
                asleep || (blink && !happy) -> c.drawLine(x - s * 0.06f, ey, x + s * 0.06f, ey, strokePaint)
                happy -> {
                    // ^ ^
                    petPath.reset()
                    petPath.moveTo(x - s * 0.07f, ey + s * 0.03f)
                    petPath.lineTo(x, ey - s * 0.05f)
                    petPath.lineTo(x + s * 0.07f, ey + s * 0.03f)
                    strokePaint.style = Paint.Style.STROKE
                    c.drawPath(petPath, strokePaint)
                }
                tired -> c.drawCircle(x, ey + s * 0.02f, s * 0.045f, fill)
                else -> c.drawCircle(x, ey, s * 0.065f, fill)
            }
        }
        if (happy && !asleep) {
            // Little smile.
            tmp2.set(fx - s * 0.08f, ey + s * 0.02f, fx + s * 0.08f, ey + s * 0.16f)
            c.drawArc(tmp2, 20f, 140f, false, strokePaint)
        }
        strokePaint.strokeCap = Paint.Cap.BUTT

        // Extras: zzz when asleep, a sweat drop when tired, a heart when tapped, a bolt when charging.
        text.typeface = bold
        text.textAlign = Paint.Align.LEFT
        when {
            asleep -> {
                val zp = (now % 2400L) / 2400f
                text.textSize = h * 0.3f * (0.7f + zp * 0.5f)
                text.color = alphaOf(Color.WHITE, a * (1f - zp))
                c.drawText("z", bx + bodyW * 0.35f + zp * s * 0.3f, by - bodyH * 0.4f - zp * h * 0.3f, text)
            }
            poke >= 0f -> {
                val hy = by - bodyH * 0.7f - poke * h * 0.35f
                fill.color = alphaOf(0xFFFF5C8A.toInt(), a * (1f - poke))
                val hs = s * 0.16f
                c.drawCircle(bx - hs * 0.5f, hy, hs * 0.55f, fill)
                c.drawCircle(bx + hs * 0.5f, hy, hs * 0.55f, fill)
                petPath.reset()
                petPath.moveTo(bx - hs * 1.02f, hy + hs * 0.15f)
                petPath.lineTo(bx, hy + hs * 1.25f)
                petPath.lineTo(bx + hs * 1.02f, hy + hs * 0.15f)
                petPath.close()
                c.drawPath(petPath, fill)
            }
            tired -> {
                fill.color = alphaOf(0xFF64D2FF.toInt(), a * 0.9f)
                c.drawCircle(bx + bodyW * 0.42f, by - bodyH * 0.25f + (now % 1600L) / 1600f * s * 0.2f, s * 0.07f, fill)
            }
        }
        strokePaint.style = Paint.Style.STROKE
        c.restore()
    }

    private val petPath = Path()
    private val petHit = RectF()

    private fun drawIdleExtras(c: Canvas, cx: Float, top: Float, a: Float) {
        val level = batteryLevel
        when (idleShows) {
            "ring" -> if (level >= 0) {
                val hx = holeCx - (centerX - cx)
                val hy = holeCy - (topY - top)
                val rr = holeR + dp(3f)
                strokePaint.strokeWidth = dp(2.2f)
                strokePaint.color = alphaOf(Color.WHITE, a * 0.15f)
                c.drawCircle(hx, hy, rr, strokePaint)
                strokePaint.color = alphaOf(if (charging) GREEN else if (level <= 20) RED else accentNow(), a)
                tmp2.set(hx - rr, hy - rr, hx + rr, hy + rr)
                c.drawArc(tmp2, -90f, 360f * level / 100f, false, strokePaint)
            }
            "battery" -> if (level >= 0) {
                text.typeface = bold
                text.textSize = sp(11f)
                text.color = alphaOf(if (charging) GREEN else if (level <= 20) RED else Color.WHITE, a)
                text.textAlign = Paint.Align.RIGHT
                c.drawText("$level", island.right - pillPad(island.height()) + dp(2f), island.centerY() - (text.ascent() + text.descent()) / 2, text)
                text.textAlign = Paint.Align.LEFT
            }
            "weather" -> {
                val w = host.weather() ?: return
                text.typeface = bold
                text.textSize = sp(11.5f)
                val label = "${w.temp}°"
                val tx = island.right - pillPad(island.height()) + dp(3f)
                // With the pet living on the left, the icon moves over beside the temperature.
                val ix = if (pet) tx - text.measureText(label) - dp(18f) else island.left + pillPad(island.height()) - dp(3f)
                drawWeatherIcon(c, ix + dp(7f), island.centerY(), dp(7f), w.icon, a)
                text.color = alphaOf(Color.WHITE, a)
                text.textAlign = Paint.Align.RIGHT
                c.drawText(label, tx, island.centerY() - (text.ascent() + text.descent()) / 2, text)
                text.textAlign = Paint.Align.LEFT
            }
            "time" -> {
                val cal = java.util.Calendar.getInstance()
                val h12 = cal.get(java.util.Calendar.HOUR).let { if (it == 0) 12 else it }
                val label = "%d:%02d".format(h12, cal.get(java.util.Calendar.MINUTE))
                text.typeface = bold
                text.textSize = sp(11f)
                text.color = alphaOf(Color.WHITE, a)
                // The pet lives on the left, so the time moves to the right when it's on.
                if (pet) {
                    text.textAlign = Paint.Align.RIGHT
                    c.drawText(label, island.right - pillPad(island.height()) + dp(2f), island.centerY() - (text.ascent() + text.descent()) / 2, text)
                    text.textAlign = Paint.Align.LEFT
                } else {
                    text.textAlign = Paint.Align.LEFT
                    c.drawText(label, island.left + pillPad(island.height()) - dp(2f), island.centerY() - (text.ascent() + text.descent()) / 2, text)
                }
            }
        }
    }

    /** Two things at once: one on each side of the camera. */
    private fun drawSplit(c: Canvas, r: RectF, pair: Pair<Pair<Kind, Any>, Pair<Kind, Any>>, a: Float) {
        val hole = camGap()
        drawHalf(c, RectF(r.left, r.top, camX - hole, r.bottom), pair.first, true, a)
        drawHalf(c, RectF(camX + hole, r.top, r.right, r.bottom), pair.second, false, a)
    }

    private fun drawHalf(c: Canvas, r: RectF, item: Pair<Kind, Any>, left: Boolean, a: Float, iconOnly: Boolean = false) {
        val h = r.height()
        val s = h - dp(9f)
        val inset = (h - s) / 2 + dp(1f)
        when (item.first) {
            Kind.MEDIA -> {
                val m = (item.second as? MediaInfo)?.let { media ?: it } ?: return
                val ix = if (left) r.left + inset else r.right - inset - s
                val icon = RectF(ix, r.centerY() - s / 2, ix + s, r.centerY() + s / 2)
                drawMusicIcon(c, m, icon, s * 0.3f, a, allowSpin = true)
                val room = r.width() - inset - s - dp(6f)
                if (waveform && room > dp(14f)) {
                    val waveRight = if (left) icon.right + dp(4f) + min(room, dp(22f)) else icon.left - dp(4f)
                    drawWave(c, waveRight, r.centerY(), s * 0.72f, waveColor(m), m.playing, a, compact = true)
                }
            }
            Kind.LIVE -> {
                val l = item.second as? LiveActivity ?: return
                val col = liveColor(l)
                if (iconOnly || l.isNav) {
                    // Maneuver arrow / app icon on the outer edge; distance on the other side.
                    if (iconOnly) {
                        if (l.isRecord) {
                            val pulse = 0.6f + 0.4f * sin(now() / 400f)
                            fill.color = alphaOf(RED, a * pulse)
                            c.drawCircle(if (left) r.left + inset + s / 2 else r.right - inset - s / 2, r.centerY(), s * 0.32f, fill)
                        } else {
                            val ix = if (left) r.left + inset else r.right - inset - s
                            val icon = l.icon
                            if (icon != null) drawBitmapRounded(c, icon, RectF(ix, r.centerY() - s / 2, ix + s, r.centerY() + s / 2), s * 0.25f, a)
                            else if (l.glyph.isNotEmpty()) Glyphs.draw(c, l.glyph, ix + s * 0.1f, r.centerY(), s * 0.8f, alphaOf(col, a))
                        }
                        return
                    }
                    text.typeface = bold
                    text.textSize = sp(12.5f)
                    text.color = alphaOf(BLUE, a)
                    text.textAlign = if (left) Paint.Align.LEFT else Paint.Align.RIGHT
                    val x = if (left) r.left + inset + dp(2f) else r.right - inset - dp(2f)
                    val label = TextUtils.ellipsize(l.title, text, max(0f, r.width() - inset - dp(2f)), TextUtils.TruncateAt.END)
                    c.drawText(label, 0, label.length, x, r.centerY() - (text.ascent() + text.descent()) / 2, text)
                    text.textAlign = Paint.Align.LEFT
                } else if (l.isTimer) {
                    text.typeface = bold
                    text.textSize = sp(12.5f)
                    text.fontFeatureSettings = "tnum"
                    text.color = alphaOf(col, a)
                    text.textAlign = if (left) Paint.Align.LEFT else Paint.Align.RIGHT
                    val x = if (left) r.left + inset + dp(2f) else r.right - inset - dp(2f)
                    val label = TextUtils.ellipsize(l.timerText() ?: l.title, text, max(0f, r.width() - inset - dp(2f)), TextUtils.TruncateAt.END)
                    c.drawText(label, 0, label.length, x, r.centerY() - (text.ascent() + text.descent()) / 2, text)
                    text.textAlign = Paint.Align.LEFT
                    text.fontFeatureSettings = null
                } else {
                    val rr = (h - dp(14f)) / 2
                    val rcx = if (left) r.left + inset + rr else r.right - inset - rr
                    // Same look as the full pill: a tonal disc under the ring.
                    fill.color = alphaOf(col, a * 0.26f)
                    c.drawCircle(rcx, r.centerY(), rr + dp(2.5f), fill)
                    strokePaint.strokeWidth = dp(2.4f)
                    strokePaint.color = alphaOf(Color.WHITE, a * 0.22f)
                    c.drawCircle(rcx, r.centerY(), rr, strokePaint)
                    strokePaint.color = alphaOf(col, a)
                    tmp2.set(rcx - rr, r.centerY() - rr, rcx + rr, r.centerY() + rr)
                    val f = if (l.progressMax > 0) (l.progress.toFloat() / l.progressMax).coerceIn(0f, 1f) else 0.25f
                    c.drawArc(tmp2, -90f, 360f * f, false, strokePaint)
                }
            }
            Kind.BATTERY -> {
                val lvl = batteryLevel
                text.typeface = bold
                text.textSize = sp(12.5f)
                text.color = alphaOf(GREEN, a)
                val label = "$lvl%"
                val tw = text.measureText(label)
                val bw = dp(9f)
                val x0 = if (left) r.left + inset else r.right - inset - tw - bw - dp(3f)
                drawBolt(c, RectF(x0, r.centerY() - dp(6.5f), x0 + bw, r.centerY() + dp(6.5f)), alphaOf(GREEN, a))
                c.drawText(label, x0 + bw + dp(3f), r.centerY() - (text.ascent() + text.descent()) / 2, text)
            }
            else -> Unit
        }
    }

    private fun itemTap(item: Pair<Kind, Any>) {
        val l = item.second as? LiveActivity
        val own = l?.onTap
        if (item.first == Kind.LIVE && own != null) {
            own()
            buzz()
            return
        }
        if (item.first == Kind.LIVE && l != null && l.isCall) {
            callKey = l.key
            openCard(Kind.CALL)
            return
        }
        when (item.first) {
            Kind.MEDIA -> when (tapMusic) {
                "playpause" -> host.media()?.playPause()
                "app" -> host.media()?.openApp()
                else -> openCard(Kind.PLAYER)
            }
            Kind.LIVE -> l?.let { openLive(it) }
            Kind.BATTERY -> if (batteryDetailsOn) openCard(Kind.BATTERY_INFO)
            else -> Unit
        }
    }

    /** Island skins: neon edge, frosted glass, rainbow. Returns true when it animates. */
    /** Which seasonal skin "auto" means today. */
    private fun seasonNow(): String = when (java.util.Calendar.getInstance().get(java.util.Calendar.MONTH)) {
        java.util.Calendar.DECEMBER, java.util.Calendar.JANUARY, java.util.Calendar.FEBRUARY -> "snow"
        java.util.Calendar.MARCH, java.util.Calendar.APRIL, java.util.Calendar.MAY -> "petals"
        java.util.Calendar.JUNE, java.util.Calendar.JULY, java.util.Calendar.AUGUST -> "fireflies"
        else -> "leaves"
    }

    /** Snow, autumn leaves, spring petals or summer fireflies drifting off the island. */
    private fun drawSeason(c: Canvas, isl: RectF, r: Float, a: Float, kind: String) {
        val now = fxNow()
        val count = if (kind == "fireflies") 7 else 11
        for (i in 0 until count) {
            val period = 2600L + (i * 397L) % 1700L
            val ph = ((now + i * 733L) % period) / period.toFloat()
            val spot = ((i * 0.6180339f) % 1f)
            val fade = (if (ph < 0.15f) ph / 0.15f else if (ph > 0.7f) (1f - ph) / 0.3f else 1f) * a
            when (kind) {
                "fireflies" -> {
                    val ang = ph * 2 * PI.toFloat() + i
                    val px = isl.left + isl.width() * spot + cos(ang) * dp(6f)
                    val py = isl.bottom + dp(6f) + sin(ang * 1.3f) * dp(5f) + dp(10f) * spot
                    val tw = 0.4f + 0.6f * sin(now / 220f + i * 1.7f).coerceAtLeast(0f)
                    glowPaint.color = alphaOf(0xFFFFE066.toInt(), a * tw * 0.6f)
                    c.drawCircle(px, py, dp(3.2f), glowPaint)
                    fill.color = alphaOf(0xFFFFF3B0.toInt(), a * tw)
                    c.drawCircle(px, py, dp(1.3f), fill)
                }
                else -> {
                    val fall = dp(if (kind == "snow") 44f else 50f) * ph
                    val sway = sin(ph * 2 * PI.toFloat() * 1.3f + i) * dp(if (kind == "snow") 3f else 7f)
                    val px = isl.left + dp(6f) + (isl.width() - dp(12f)) * spot + sway
                    val py = isl.bottom - dp(3f) + fall
                    when (kind) {
                        "snow" -> {
                            fill.color = alphaOf(Color.WHITE, fade * 0.95f)
                            c.drawCircle(px, py, dp(1.1f + (i % 3) * 0.45f), fill)
                        }
                        else -> {
                            val col = if (kind == "leaves") intArrayOf(0xFFFF8A3D.toInt(), 0xFFE8553B.toInt(), 0xFFFFC23D.toInt(), 0xFFB5652B.toInt())[i % 4]
                            else intArrayOf(0xFFFFB7D5.toInt(), 0xFFFF8FB8.toInt(), 0xFFFFE1EC.toInt())[i % 3]
                            fill.color = alphaOf(col, fade)
                            val s = if (kind == "leaves") dp(3.4f) else dp(2.8f)
                            c.save()
                            c.rotate(ph * 360f * (if (i % 2 == 0) 1f else -1f) + i * 40f, px, py)
                            tmp2.set(px - s, py - s * 0.55f, px + s, py + s * 0.55f)
                            c.drawOval(tmp2, fill)
                            c.restore()
                        }
                    }
                }
            }
        }
        // A frosty rim for snow.
        if (kind == "snow") {
            strokePaint.strokeWidth = dp(1f)
            strokePaint.color = alphaOf(0xFFDDEEFF.toInt(), a * 0.35f)
            tmp.set(isl)
            tmp.inset(dp(0.5f), dp(0.5f))
            c.drawRoundRect(tmp, r, r, strokePaint)
        }
    }

    private fun drawSkin(c: Canvas, isl: RectF, r: Float, a: Float): Boolean {
        when (skin) {
            "snow", "leaves", "petals", "fireflies" -> {
                drawSeason(c, isl, r, a, skin)
                return true
            }
            "season" -> {
                drawSeason(c, isl, r, a, seasonNow())
                return true
            }
            "glass" -> {
                fill.color = Color.argb((40 * a).toInt(), 255, 255, 255)
                c.drawRoundRect(isl, r, r, fill)
                strokePaint.strokeWidth = dp(1f)
                strokePaint.color = alphaOf(Color.WHITE, a * 0.3f)
                tmp.set(isl)
                tmp.inset(dp(0.5f), dp(0.5f))
                c.drawRoundRect(tmp, r, r, strokePaint)
                return false
            }
            "neon" -> {
                val pulse = 0.65f + 0.35f * sin(fxNow() / 600f)
                glowPaint.maskFilter = BlurMaskFilter(dp(6f), BlurMaskFilter.Blur.NORMAL)
                glowBlur = -1f
                glowPaint.style = Paint.Style.STROKE
                glowPaint.strokeWidth = dp(3f)
                glowPaint.color = alphaOf(accentNow().let { if (it == Color.WHITE) 0xFFA78BFA.toInt() else it }, a * pulse)
                c.drawRoundRect(isl, r, r, glowPaint)
                glowPaint.style = Paint.Style.FILL
                strokePaint.strokeWidth = dp(1.4f)
                strokePaint.color = glowPaint.color
                c.drawRoundRect(isl, r, r, strokePaint)
                return true
            }
            "rainbow" -> {
                val angle = (fxNow() % 4000L) / 4000f * 360f
                val sweep = android.graphics.SweepGradient(
                    isl.centerX(), isl.centerY(),
                    intArrayOf(0xFFFF5E5E.toInt(), 0xFFFFC75E.toInt(), 0xFF5EFF8B.toInt(), 0xFF5EC8FF.toInt(), 0xFFB45EFF.toInt(), 0xFFFF5E5E.toInt()),
                    null,
                )
                val mtx = android.graphics.Matrix()
                mtx.setRotate(angle, isl.centerX(), isl.centerY())
                sweep.setLocalMatrix(mtx)
                rainbowPaint.shader = sweep
                rainbowPaint.alpha = (255 * a).toInt()
                tmp.set(isl)
                tmp.inset(dp(0.8f), dp(0.8f))
                c.drawRoundRect(tmp, r, r, rainbowPaint)
                return true
            }
        }
        return false
    }

    private val rainbowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private fun drawWeatherIcon(c: Canvas, cx: Float, cy: Float, s: Float, icon: String, a: Float) {
        when (icon) {
            "sun" -> {
                fill.color = alphaOf(0xFFFFD60A.toInt(), a)
                c.drawCircle(cx, cy, s * 0.55f, fill)
            }
            "moon" -> {
                drawMoon(c, cx, cy, s * 0.62f, alphaOf(0xFFE5E7EB.toInt(), a))
            }
            else -> {
                val col = if (icon == "storm") 0xFFFFD60A.toInt() else 0xFFE5E7EB.toInt()
                fill.color = alphaOf(0xFFD1D5DB.toInt(), a)
                c.drawCircle(cx - s * 0.35f, cy, s * 0.42f, fill)
                c.drawCircle(cx + s * 0.15f, cy - s * 0.2f, s * 0.55f, fill)
                tmp2.set(cx - s * 0.75f, cy, cx + s * 0.7f, cy + s * 0.42f)
                c.drawRoundRect(tmp2, s * 0.21f, s * 0.21f, fill)
                if (icon == "rain" || icon == "storm" || icon == "snow") {
                    fill.color = alphaOf(if (icon == "snow") Color.WHITE else if (icon == "storm") col else BLUE, a)
                    for (i in -1..1) c.drawCircle(cx + i * s * 0.4f, cy + s * 0.8f, s * 0.13f, fill)
                }
            }
        }
    }

    private fun drawOutputIcon(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.6f)
        tmp2.set(cx - s, cy - s * 0.6f, cx + s, cy + s * 0.6f)
        c.drawRoundRect(tmp2, s * 0.3f, s * 0.3f, strokePaint)
        fill.color = color
        c.drawCircle(cx, cy, s * 0.22f, fill)
    }

    private fun drawMoon(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        iconPath.reset()
        iconPath.addCircle(cx, cy, s, Path.Direction.CW)
        val cut = Path()
        cut.addCircle(cx + s * 0.55f, cy - s * 0.4f, s * 0.85f, Path.Direction.CW)
        iconPath.op(cut, Path.Op.DIFFERENCE)
        fill.color = color
        c.drawPath(iconPath, fill)
    }

    private fun drawQuote(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        fill.color = color
        for (i in 0..2) {
            tmp2.set(cx - s, cy - s * 0.7f + i * s * 0.7f - dp(1f), cx + s - (if (i == 2) s * 0.6f else 0f), cy - s * 0.7f + i * s * 0.7f + dp(1f))
            c.drawRoundRect(tmp2, dp(1f), dp(1f), fill)
        }
    }

    /** Call card: caller, timer or "Incoming call", and the call's own buttons. */
    private fun drawCallCard(c: Canvas, r: RectF, l: LiveActivity, a: Float, record: Boolean) {
        val pad = dp(if (compact) 16f else 20f)
        val av = dp(if (compact) 44f else 56f)
        val top = r.top + cardPush() + pad
        drawTint(c, r, if (l.incoming) GREEN else liveColor(l), a * 0.5f)
        val avR = RectF(r.left + pad, top, r.left + pad + av, top + av)
        val icon = l.icon
        if (icon != null) drawBitmapRounded(c, icon, avR, av / 2, a) else {
            fill.color = alphaOf(GREEN, a)
            c.drawCircle(avR.centerX(), avR.centerY(), av / 2, fill)
        }
        val tx = avR.right + dp(14f)
        text.typeface = bold
        text.textSize = sp(18f)
        text.color = alphaOf(Color.WHITE, a)
        val name = TextUtils.ellipsize(l.title, text, r.right - pad - tx, TextUtils.TruncateAt.END)
        c.drawText(name, 0, name.length, tx, avR.centerY() - dp(3f), text)
        text.typeface = medium
        text.textSize = sp(14f)
        text.color = alphaOf(if (l.incoming) Color.WHITE else GREEN, a * if (l.incoming) 0.65f else 1f)
        val sub = if (l.incoming) (l.subtitle.ifEmpty { "Incoming call" }) else (l.timerText() ?: l.subtitle)
        val subE = TextUtils.ellipsize(sub, text, r.right - pad - tx, TextUtils.TruncateAt.END)
        c.drawText(subE, 0, subE.length, tx, avR.centerY() + sp(17f), text)

        if (record) callHits.clear()
        val acts = l.actions.take(3)
        if (acts.isEmpty()) return
        val bh = dp(if (compact) 20f else 24f)
        val by = avR.bottom + if (compact) dp(34f) else dp(42f)
        val gap = dp(10f)
        val bw = (r.width() - 2 * pad - gap * (acts.size - 1)) / acts.size
        for ((i, act) in acts.withIndex()) {
            val t = act.title.lowercase()
            val col = when {
                "decline" in t || "hang" in t || "end" in t || "reject" in t -> RED
                "answer" in t || "accept" in t -> GREEN
                else -> 0x24FFFFFF
            }
            val b = RectF(r.left + pad + i * (bw + gap), by - bh, r.left + pad + i * (bw + gap) + bw, by + bh)
            fill.color = alphaOf(col, a)
            c.drawRoundRect(b, bh, bh, fill)
            text.typeface = bold
            text.textSize = sp(14f)
            text.color = alphaOf(Color.WHITE, a)
            text.textAlign = Paint.Align.CENTER
            val lab = TextUtils.ellipsize(act.title, text, bw - dp(12f), TextUtils.TruncateAt.END)
            c.drawText(lab, 0, lab.length, b.centerX(), by - (text.ascent() + text.descent()) / 2, text)
            text.textAlign = Paint.Align.LEFT
            if (record) callHits.add(b to act)
        }
    }


    private fun drawBubble(c: Canvas, isl: RectF, camTop: Float, p: Float, a: Float) {
        val d = barH
        val gap = dp(6f)
        val side = bubSide.toFloat()
        val edge = if (bubSide > 0) isl.right else isl.left
        val startC = edge - side * d / 2
        val endC = edge + side * (gap + d / 2)
        val bx = lerp(startC, endC, p)
        val by = camTop + barH / 2
        val rad = d / 2 * (0.55f + 0.45f * p)
        bgPaint.color = islandColor
        // Neck that stretches, pinches and snaps as the bubble pulls away.
        if (goo && p < 0.75f) {
            val k = 1f - p / 0.75f
            bgPaint.alpha = (255 * a).toInt()
            gooBridgeH(c, by, edge - side * dp(2f), d * (0.5f + 0.4f * k), bx, rad * 2f * (0.6f + 0.3f * k), k)
        }
        bgPaint.alpha = (255 * a * min(1f, p * 1.6f)).toInt()
        c.drawCircle(bx, by, rad, bgPaint)

        val ca = a * smooth(0.45f, 1f, p)
        if (ca > 0.01f) {
            val inner = rad - dp(4f)
            tmp2.set(bx - inner, by - inner, bx + inner, by + inner)
            when (bubKind) {
                Kind.MEDIA -> {
                    val m = (bubPayload as? MediaInfo)?.let { media ?: it }
                    val art = m?.art ?: m?.appIcon
                    if (art != null) {
                        val spin = if (spinArt && m?.playing == true) (fxNow() % 8000L) / 8000f * 360f else 0f
                        drawBitmapRounded(c, art, RectF(tmp2), inner, ca, spin)
                    } else if (m != null) {
                        fill.color = alphaOf(m.accent, ca)
                        c.drawCircle(bx, by, inner, fill)
                    }
                }
                Kind.LIVE -> {
                    val l = bubPayload as? LiveActivity
                    val icon = l?.icon
                    if (icon != null) drawBitmapRounded(c, icon, RectF(bx - inner * 0.72f, by - inner * 0.72f, bx + inner * 0.72f, by + inner * 0.72f), inner, ca)
                    else if (l != null && l.glyph.isNotEmpty()) Glyphs.draw(c, l.glyph, bx - inner * 0.6f, by, inner * 1.2f, alphaOf(liveColor(l), ca))
                    strokePaint.strokeWidth = dp(2f)
                    strokePaint.color = alphaOf(liveColor(l), ca)
                    val ring = rad - dp(2.2f)
                    tmp.set(bx - ring, by - ring, bx + ring, by + ring)
                    if (l != null && !l.isTimer && l.progressMax > 0) {
                        c.drawArc(tmp, -90f, 360f * (l.progress.toFloat() / l.progressMax).coerceIn(0f, 1f), false, strokePaint)
                    } else if (l != null && l.isTimer) {
                        val sweep = (fxNow() % 2000L) / 2000f * 360f
                        c.drawArc(tmp, sweep - 90f, 300f, false, strokePaint)
                    } else {
                        c.drawCircle(bx, by, ring, strokePaint)
                    }
                }
                Kind.BATTERY -> {
                    val s = inner * 1.2f
                    drawBolt(c, RectF(bx - s * 0.35f, by - s / 2, bx + s * 0.35f, by + s / 2), alphaOf(GREEN, ca))
                }
                else -> Unit
            }
        }
        if (p > 0.5f) {
            bubHit.set(bx - rad - dp(5f), by - rad - dp(6f), bx + rad + dp(5f), by + rad + dp(6f))
        } else bubHit.setEmpty()
    }

    private fun bubbleTap() {
        ripple()
        buzz()
        when (bubKind) {
            Kind.MEDIA -> when (tapMusic) {
                "playpause" -> host.media()?.playPause()
                "app" -> host.media()?.openApp()
                else -> openCard(Kind.PLAYER)
            }
            Kind.LIVE -> {
                val l = bubPayload as? LiveActivity
                val own = l?.onTap
                if (own != null) own() else if (l != null) openLive(l)
            }
            Kind.BATTERY -> if (batteryDetailsOn) openCard(Kind.BATTERY_INFO)
            else -> Unit
        }
    }

    private fun drawContent(c: Canvas, s: Shape, cx: Float, top: Float, alpha: Float, scale: Float, dy: Float, record: Boolean) {
        // Content belongs beside the camera, wherever the pill's own middle is.
        camX = cx
        val r = RectF(cx + s.off - s.cw / 2, top, cx + s.off + s.cw / 2, top + s.ch)
        c.save()
        if (dy != 0f) c.translate(0f, dy)
        if (scale != 1f) c.scale(scale, scale, cx, top + min(s.ch, island.height()) / 2)
        when (s.kind) {
            Kind.MEDIA -> (s.payload as? MediaInfo)?.let { drawMediaPill(c, r, media ?: it, alpha) }
            Kind.BATTERY -> (s.payload as? Int)?.let { drawBatteryPill(c, r, batteryLevel.takeIf { l -> l >= 0 } ?: it, alpha) }
            Kind.LIVE -> (s.payload as? LiveActivity)?.let { drawLivePill(c, r, it, alpha) }
            Kind.SPLIT -> {
                @Suppress("UNCHECKED_CAST")
                (s.payload as? Pair<Pair<Kind, Any>, Pair<Kind, Any>>)?.let { drawSplit(c, r, it, alpha) }
            }
            Kind.ALERT -> (s.payload as? AlertInfo)?.let { drawAlert(c, r, it, alpha) }
            Kind.NOTIF -> (s.payload as? NotifInfo)?.let { drawNotif(c, r, it, alpha, record) }
            Kind.PLAYER -> (s.payload as? MediaInfo)?.let {
                val m = media ?: it
                r.top += cardPush()
                when (if (compact) "compact" else playerStyle) {
                    "compact" -> drawPlayerCompact(c, r, m, alpha, record)
                    "lyrics" -> drawPlayerLyrics(c, r, m, alpha, record)
                    "waveform" -> drawPlayerWaveform(c, r, m, alpha, record)
                    "glass" -> drawPlayerGlass(c, r, m, alpha, record)
                    "carousel" -> drawPlayerCarousel(c, r, m, alpha, record)
                    else -> drawPlayer(c, r, m, alpha, record)
                }
            }
            Kind.BATTERY_INFO -> drawBatteryCard(c, r, alpha)
            Kind.DOWNLOAD -> (s.payload as? LiveActivity)?.let { drawDownloadCard(c, r, live[it.key] ?: it, alpha, record) }
            Kind.TIMER -> (s.payload as? LiveActivity)?.let { drawTimerCard(c, r, live[it.key] ?: it, alpha, record) }
            Kind.NAV -> (s.payload as? LiveActivity)?.let { drawNavCard(c, r, live[it.key] ?: it, alpha, record) }
            Kind.WEATHER -> drawWeatherCard(c, r, alpha)
            Kind.CALL -> (s.payload as? LiveActivity)?.let { drawCallCard(c, r, live[it.key] ?: it, alpha, record) }
            Kind.IDLE, Kind.HIDDEN -> Unit
        }
        c.restore()
    }

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val k = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return k * k * (3 - 2 * k)
    }

    private fun alphaOf(color: Int, a: Float): Int =
        Color.argb((Color.alpha(color) * a.coerceIn(0f, 1f)).toInt(), Color.red(color), Color.green(color), Color.blue(color))

    private fun drawBitmapRounded(c: Canvas, bmp: Bitmap, dst: RectF, radius: Float, a: Float, rotate: Float = 0f) {
        c.save()
        iconPath.reset()
        iconPath.addRoundRect(dst, radius, radius, Path.Direction.CW)
        c.clipPath(iconPath)
        if (rotate != 0f) c.rotate(rotate, dst.centerX(), dst.centerY())
        bmpPaint.alpha = (255 * a).toInt()
        c.drawBitmap(bmp, null, dst, bmpPaint)
        c.restore()
    }

    private fun waveColor(m: MediaInfo) = if (waveAlbum) m.accent else Color.WHITE

    /** Music visualiser in the chosen style; [right] is its right edge. */
    /** Level for bar i of n: real audio when we have it, otherwise a lively imitation. */
    private fun levelAt(i: Int, n: Int, nowS: Float): Float {
        if (audioLive) {
            val pos = if (n <= 1) 0f else i * (AudioReactor.BANDS - 1f) / (n - 1)
            val lo = pos.toInt().coerceIn(0, AudioReactor.BANDS - 1)
            val hi = min(lo + 1, AudioReactor.BANDS - 1)
            val f = pos - lo
            return (shownLevels[lo] * (1 - f) + shownLevels[hi] * f).coerceIn(0f, 1f)
        }
        return 0.5f + 0.25f * sin(nowS * (5.1f + i * 1.7f) + i * 1.3f) + 0.25f * sin(nowS * (8.3f - i * 0.9f) + i * 2.1f)
    }

    private fun drawWave(c: Canvas, right: Float, cy: Float, maxH: Float, color: Int, playing: Boolean, a: Float, compact: Boolean = false) {
        val nowS = SystemClock.uptimeMillis() / 1000f
        fill.color = alphaOf(color, a)
        when (waveStyle) {
            "wave" -> {
                val wdt = dp(22f)
                strokePaint.color = alphaOf(color, a)
                strokePaint.strokeWidth = dp(2f)
                iconPath.reset()
                val amp = if (playing) maxH * 0.45f * (if (audioLive) (0.25f + 0.75f * levelAt(0, 1, nowS)) else (0.75f + 0.25f * sin(nowS * 2.3f))) else dp(0.5f)
                var i = 0
                while (i <= 24) {
                    val f = i / 24f
                    val x = right - wdt + wdt * f
                    val env = sin(f * PI.toFloat())
                    val y = cy + amp * env * sin(f * 4f * PI.toFloat() + nowS * 7f)
                    if (i == 0) iconPath.moveTo(x, y) else iconPath.lineTo(x, y)
                    i++
                }
                c.drawPath(iconPath, strokePaint)
            }
            "dots" -> {
                val rr = dp(2.4f)
                for (i in 0 until 3) {
                    val x = right - rr - i * (rr * 2 + dp(3f))
                    val off = if (!playing) 0f else if (audioLive) -maxH * 0.4f * levelAt(i * 2, 6, nowS) else maxH * 0.32f * sin(nowS * 7f + i * 1.1f)
                    c.drawCircle(x, cy + off, rr, fill)
                }
            }
            "mirror" -> {
                val n = 5
                val bw = dp(2.3f)
                val gap = dp(1.9f)
                var x = right - n * bw - (n - 1) * gap
                for (i in 0 until n) {
                    val centerBias = 1f - abs(i - 2) * 0.22f
                    val v = if (!playing) 0f else if (audioLive) levelAt(i, n, nowS) * (0.7f + 0.3f * centerBias) else (0.45f + 0.3f * sin(nowS * 6.2f + i * 0.8f) + 0.25f * sin(nowS * 9.1f + i * 2.4f)) * centerBias
                    val bh = max(dp(3f), maxH * v)
                    tmp2.set(x, cy - bh / 2, x + bw, cy + bh / 2)
                    c.drawRoundRect(tmp2, bw / 2, bw / 2, fill)
                    x += bw + gap
                }
            }
            else -> {
                val n = if (compact) 3 else 4
                val bw = dp(2.6f)
                val gap = dp(2.2f)
                var x = right - n * bw - (n - 1) * gap
                for (i in 0 until n) {
                    val bh = if (playing) max(dp(3f), maxH * levelAt(i, n, nowS)) else dp(3f)
                    tmp2.set(x, cy - bh / 2, x + bw, cy + bh / 2)
                    c.drawRoundRect(tmp2, bw / 2, bw / 2, fill)
                    x += bw + gap
                }
            }
        }
    }

    private fun drawMusicIcon(c: Canvas, m: MediaInfo, dst: RectF, radius: Float, a: Float, allowSpin: Boolean) {
        val bmp = if (artInPill) (m.art ?: m.appIcon) else (m.appIcon ?: m.art)
        if (bmp != null) {
            val cover = coverSpec()
            if (allowSpin && spinArt && artInPill && m.art != null) {
                val angle = if (m.playing) (fxNow() % 8000L) / 8000f * 360f else 0f
                SideArt.drawCover(c, cover, bmp, dst, a, fxNow(), dp(1f), angle)
                fill.color = alphaOf(Color.BLACK, a)
                c.drawCircle(dst.centerX(), dst.centerY(), dst.width() * 0.12f, fill)
            } else {
                SideArt.drawCover(c, cover, bmp, dst, a, fxNow(), dp(1f))
            }
            if (SideArt.animates(cover)) frameAgain = true
        } else {
            fill.color = alphaOf(m.accent, a * 0.9f)
            c.drawRoundRect(dst, radius, radius, fill)
            drawNote(c, dst, alphaOf(Color.BLACK, a))
        }
    }

    private fun drawMediaPill(c: Canvas, r: RectF, m: MediaInfo, a: Float) {
        // A little sideways nudge after a swipe to skip, so you can tell it worked.
        val k = (now() - skipNudgeAt) / 380f
        if (k in 0f..1f) {
            fastFrame = true
            c.save()
            c.clipRect(r)
            c.translate(skipNudgeDir * dp(9f) * sin(k * PI.toFloat()), 0f)
            drawMediaPillInner(c, r, m, a)
            c.restore()
        } else drawMediaPillInner(c, r, m, a)
    }

    private fun drawMediaPillInner(c: Canvas, r: RectF, m: MediaInfo, a: Float) {
        val h = r.height()
        val s = h - dp(8f)
        val inset = (h - s) / 2
        val color = waveColor(m)
        val left = resolveSide(leftSpec, Prefs.MEDIA, false, color, m.title, "", "", null, false, ticking = ticking(m))
        val right = resolveSide(rightSpec, Prefs.MEDIA, true, color, m.title, "", "", null, false, ticking = ticking(m))
        if (left.kind == "native") {
            val icon = RectF(r.left + inset, r.centerY() - s / 2, r.left + inset + s, r.centerY() + s / 2)
            comeIn(c, false, icon.left, icon.right, r.centerY(), h, a) { drawMusicIcon(c, m, icon, s * 0.32f, it, allowSpin = true) }
        } else drawSide(c, left, r.left + inset + dp(1f), r.centerY(), h, a, Prefs.MEDIA, false) { cv, x, y, size, col ->
            // The album cover next to words: a little bigger than an icon.
            val big = size * 1.2f
            val cx = x + size / 2
            drawMusicIcon(cv, m, RectF(cx - big / 2, y - big / 2, cx + big / 2, y + big / 2), big * 0.32f, Color.alpha(col) / 255f, allowSpin = true)
        }
        val rightEdge = r.right - inset - dp(2f)
        when (right.kind) {
            "native" -> {
                if (SideArt.animates(right)) frameAgain = true
                val col = SideArt.tint(right, fxNow())
                val cy = r.centerY()
                val wide = if (pillRight == "time" && m.duration > 0) boldWidth("-" + digitTemplate(formatTime(m.duration)), sp(11.5f)) else s * 0.8f
                comeIn(c, true, rightEdge - wide, rightEdge, cy, h, a) { ia -> SideArt.decorate(c, right, rightEdge - wide, cy - s * 0.42f, rightEdge, cy + s * 0.42f, true, ia, fxNow(), dp(1f)) { va ->
                    when {
                        pillRight == "time" && m.duration > 0 -> drawMediaTime(c, m, rightEdge, cy, col, va)
                        pillRight == "wave" && waveform -> drawWave(c, rightEdge, cy, s * 0.8f, col, m.playing, va, compact = true)
                        !m.playing -> drawPause(c, rightEdge - s * 0.3f, cy, s * 0.28f, alphaOf(Color.WHITE, va * 0.8f))
                        else -> drawWave(c, rightEdge, cy, s * 0.8f, col, m.playing, va, compact = true)
                    }
                } }
            }
            "time" -> if (m.duration > 0) {
                if (SideArt.animates(right)) frameAgain = true
                val cy = r.centerY()
                val wide = boldWidth("-" + digitTemplate(formatTime(m.duration)), sp(11.5f)) + if (right.textBg) dp(12f) else 0f
                val edge = rightEdge + if (right.textBg) dp(4f) else 0f
                comeIn(c, true, edge - wide, edge, cy, h, a) { ia -> SideArt.decorate(c, right, edge - wide, cy - s / 2, edge, cy + s / 2, !right.textBg, ia, fxNow(), dp(1f)) { va ->
                    drawMediaTime(c, m, rightEdge, cy, SideArt.tint(right, fxNow()), va, if (right.textBg) right else null, h)
                } }
            }
            else -> {
                val rw = SideArt.width(right, h, dp(1f), text, sp(13f))
                drawSide(c, right, rightEdge - rw, r.centerY(), h, a, Prefs.MEDIA, true) { cv, x, y, size, col ->
                    val va = Color.alpha(col) / 255f
                    if (m.playing || pillRight == "wave" && waveform) {
                        // The wider wave styles shrink so they don't run into the words.
                        val k = min(1f, size * 1.15f / waveWidth())
                        cv.save()
                        cv.scale(k, k, x + size, y)
                        drawWave(cv, x + size, y, size, col or 0xFF000000.toInt(), m.playing, va, compact = true)
                        cv.restore()
                    }
                    else drawPause(cv, x + size / 2, y, size * 0.32f, col)
                }
            }
        }
    }

    private fun drawMediaTime(c: Canvas, m: MediaInfo, rightEdge: Float, cy: Float, color: Int, a: Float, bg: SideSpec? = null, h: Float = 0f) {
        text.typeface = bold
        text.textSize = sp(11.5f)
        text.fontFeatureSettings = "tnum"
        val label = "-" + formatTime(m.duration - m.currentPosition())
        var x = rightEdge
        if (bg != null) {
            // Tonal: a flat color block behind the time.
            val pad = dp(6f)
            val bh = SideArt.tileSize(h, dp(1f))
            val w = boldWidth("-" + digitTemplate(formatTime(m.duration)), sp(11.5f)) + pad * 2
            SideArt.block(c, bg, rightEdge - w + dp(4f), cy - bh / 2, rightEdge + dp(4f), cy + bh / 2, bh / 2, a, fxNow(), dp(1f))
            // Measuring for the block changed the text settings.
            text.typeface = bold
            text.textSize = sp(11.5f)
            text.fontFeatureSettings = "tnum"
            x = rightEdge + dp(4f) - pad
        }
        text.color = alphaOf(if (bg != null) SideArt.inkOn(bg, color, bg.textBgFilled) else color, a)
        text.textAlign = Paint.Align.RIGHT
        c.drawText(label, x, cy - (text.ascent() + text.descent()) / 2, text)
        text.textAlign = Paint.Align.LEFT
        text.fontFeatureSettings = null
    }

    private fun pillPad(h: Float) = max(dp(10f), (h - dp(16f)) / 2 + dp(4f))

    private fun drawBatteryPill(c: Canvas, r: RectF, level: Int, a: Float) {
        val h = r.height()
        val inset = (h - SideArt.tileSize(h, dp(1f))) / 2 + dp(1f)
        val left = resolveSide(leftSpec, Prefs.CHARGE_PILL, false, GREEN, "Charging", "$level%", "bolt", null, false)
        val right = resolveSide(rightSpec, Prefs.CHARGE_PILL, true, GREEN, "Charging", "$level%", "bolt", null, false)
        if (left.kind == "native") left.kind = "glyph"
        drawSide(c, left, r.left + inset, r.centerY(), h, a, Prefs.CHARGE_PILL, false, null)
        val rw = SideArt.width(right, h, dp(1f), text, sp(13f))
        drawSide(c, right, r.right - inset - rw, r.centerY(), h, a, Prefs.CHARGE_PILL, true, null)
    }

    private fun liveColor(l: LiveActivity?): Int = when {
        l == null -> Color.WHITE
        l.color != 0 -> l.color
        l.isRecord -> RED
        l.isNav -> BLUE
        l.isCall -> GREEN
        l.isTimer -> ORANGE
        else -> BLUE
    }

    private fun drawLivePill(c: Canvas, r: RectF, l: LiveActivity, a: Float) {
        if (ownLook(l)) {
            drawHalf(c, RectF(r.left, r.top, camX - camGap(), r.bottom), Kind.LIVE to l, true, a, iconOnly = true)
            drawHalf(c, RectF(camX + camGap(), r.top, r.right, r.bottom), Kind.LIVE to l, false, a)
            return
        }
        val h = r.height()
        val cy = r.centerY()
        val left = liveSide(leftSpec, l, false)
        val right = liveSide(rightSpec, l, true)
        val inset = (h - SideArt.tileSize(h, dp(1f))) / 2 + dp(1f)
        drawSide(c, left, r.left + inset, cy, h, a, l.item, false, null)
        if (right.kind != "timer") {
            val rw = SideArt.width(right, h, dp(1f), text, sp(13f))
            drawSide(c, right, r.right - inset - rw, cy, h, a, l.item, true, null)
            return
        }
        if (SideArt.animates(right)) frameAgain = true
        val color = SideArt.tint(right, fxNow())
        // Words and rings on a solid block turn black or white; otherwise they keep the color.
        val ink = if (right.textBg) SideArt.inkOn(right, color, right.textBgFilled) else color
        val outer = r.right - pillPad(h)
        val inner = camX + camGap() + if (right.textBg) dp(8f) else 0f
        val bh = SideArt.tileSize(h, dp(1f))
        val (mk, mp) = motionOf(l.item, true)
        if (l.isTimer) {
            val full = l.timerText() ?: l.title
            val tw = boldWidth(full, sp(13f))
            val room = outer - inner
            // A timer that gained a digit (9:59 → 10:00) asks for a slightly wider pill.
            if (tw > room + dp(1f) && !animating) main.post { evaluate() }
            val bpad = if (right.textBg) dp(6f) else 0f
            val end = if (right.textBg) outer + dp(4f) else outer
            val start = end - min(tw, max(0f, room)) - bpad * 2
            c.save()
            keepSide(c, true, mp, cy, h)
            val ma = a * Motions.apply(c, mk, mp, true, (start + end) / 2, cy, end - start, h, dp(1f))
            SideArt.decorate(c, right, start, cy - bh / 2, end, cy + bh / 2, !right.textBg, ma, fxNow(), dp(1f)) { va ->
                // Tonal / Filled: a flat color block behind the time.
                if (right.textBg) SideArt.block(c, right, start, cy - bh / 2, end, cy + bh / 2, bh / 2, va, fxNow(), dp(1f))
                text.typeface = bold
                text.textSize = sp(13f)
                text.fontFeatureSettings = "tnum"
                text.color = alphaOf(ink, va)
                text.textAlign = Paint.Align.RIGHT
                val label = TextUtils.ellipsize(full, text, max(0f, room), TextUtils.TruncateAt.END)
                c.drawText(label, 0, label.length, end - bpad, cy - (text.ascent() + text.descent()) / 2, text)
                text.textAlign = Paint.Align.LEFT
                text.fontFeatureSettings = null
            }
            c.restore()
            return
        }
        // A download or upload: a ring, and how far along it is. Tonal and Filled put both on one block.
        val known = !(l.indeterminate || l.progressMax <= 0)
        val target = if (known) (l.progress.toFloat() / l.progressMax).coerceIn(0f, 1f) else 0f
        if (known) {
            shownProgress += (target - shownProgress) * settle(0.15f)
            if (abs(target - shownProgress) > 0.003f) ringMoving = true
        }
        val percent = "${(target * 100).roundToInt()}%"
        val ringR = if (right.textBg) bh / 2 - dp(4.5f) else (h - dp(14f)) / 2
        val end = if (right.textBg) r.right - inset else outer
        val rcx = if (right.textBg) end - bh / 2 else outer - ringR
        val textEnd = rcx - if (right.textBg) bh / 2 else ringR + dp(6f)
        val start = when {
            !known -> if (right.textBg) end - bh else rcx - ringR
            else -> textEnd - boldWidth(percent, sp(11.5f)) - if (right.textBg) dp(9f) else 0f
        }
        c.save()
        keepSide(c, true, mp, cy, h)
        val ma = a * Motions.apply(c, mk, mp, true, (start + end) / 2, cy, end - start, h, dp(1f))
        SideArt.decorate(c, right, start, cy - bh / 2, end, cy + bh / 2, !right.textBg, ma, fxNow(), dp(1f)) { va ->
            if (right.textBg) SideArt.block(c, right, start, cy - bh / 2, end, cy + bh / 2, bh / 2, va, fxNow(), dp(1f))
            strokePaint.strokeWidth = dp(2.6f)
            strokePaint.color = alphaOf(if (right.textBg) ink else Color.WHITE, va * 0.25f)
            c.drawCircle(rcx, cy, ringR, strokePaint)
            strokePaint.color = alphaOf(ink, va)
            tmp2.set(rcx - ringR, cy - ringR, rcx + ringR, cy + ringR)
            if (!known) {
                val from = (SystemClock.uptimeMillis() % 1000L) / 1000f * 360f
                c.drawArc(tmp2, from, 90f, false, strokePaint)
            } else {
                c.drawArc(tmp2, -90f, 360f * shownProgress, false, strokePaint)
                text.typeface = bold
                text.textSize = sp(11.5f)
                text.color = alphaOf(ink, va)
                text.textAlign = Paint.Align.RIGHT
                c.drawText(percent, textEnd, cy - (text.ascent() + text.descent()) / 2, text)
                text.textAlign = Paint.Align.LEFT
            }
        }
        c.restore()
    }

    /** The accent of whatever is on the island now, with its item colour applied. */
    private fun itemAccent(): Int = when (to.kind) {
        Kind.ALERT -> (to.payload as? AlertInfo)?.color ?: Color.WHITE
        Kind.LIVE -> liveColor(to.payload as? LiveActivity)
        else -> accentNow()
    }

    /** Draws the small icon for an alert, returns its width. */
    private fun drawAlertIcon(c: Canvas, kind: AlertKind, x: Float, cy: Float, size: Float, color: Int, a: Float, since: Long): Float {
        val col = alphaOf(color, a)
        return when (kind) {
            AlertKind.CHARGING, AlertKind.UNPLUGGED -> {
                drawBolt(c, RectF(x, cy - size / 2, x + size * 0.7f, cy + size / 2), col)
                size * 0.7f
            }
            AlertKind.LOW_BATTERY, AlertKind.FULL -> {
                drawBatteryIcon(c, RectF(x, cy - size * 0.34f, x + size * 1.3f, cy + size * 0.34f),
                    if (kind == AlertKind.FULL) 1f else 0.15f, col)
                size * 1.3f
            }
            AlertKind.DND -> {
                drawMoon(c, x + size / 2, cy, size / 2, col)
                size
            }
            AlertKind.TORCH -> {
                iconFill.color = col
                iconPath.reset()
                iconPath.moveTo(x, cy - size * 0.5f)
                iconPath.lineTo(x + size * 0.7f, cy - size * 0.5f)
                iconPath.lineTo(x + size * 0.55f, cy - size * 0.1f)
                iconPath.lineTo(x + size * 0.55f, cy + size * 0.5f)
                iconPath.lineTo(x + size * 0.15f, cy + size * 0.5f)
                iconPath.lineTo(x + size * 0.15f, cy - size * 0.1f)
                iconPath.close()
                c.drawPath(iconPath, iconFill)
                size * 0.7f
            }
            AlertKind.NETWORK -> {
                strokePaint.color = col
                strokePaint.strokeWidth = dp(1.8f)
                for (i in 1..3) {
                    val rr = size * 0.3f * i
                    tmp2.set(x + size * 0.5f - rr, cy + size * 0.45f - rr, x + size * 0.5f + rr, cy + size * 0.45f + rr)
                    c.drawArc(tmp2, 225f, 90f, false, strokePaint)
                }
                size
            }
            AlertKind.HEADSET -> {
                strokePaint.color = col
                strokePaint.strokeWidth = dp(1.8f)
                tmp2.set(x + size * 0.1f, cy - size * 0.45f, x + size * 0.9f, cy + size * 0.35f)
                c.drawArc(tmp2, 180f, 180f, false, strokePaint)
                fill.color = col
                tmp2.set(x, cy, x + size * 0.28f, cy + size * 0.5f)
                c.drawRoundRect(tmp2, dp(2f), dp(2f), fill)
                tmp2.set(x + size * 0.72f, cy, x + size, cy + size * 0.5f)
                c.drawRoundRect(tmp2, dp(2f), dp(2f), fill)
                size
            }
            AlertKind.BLUETOOTH -> {
                strokePaint.color = col
                strokePaint.strokeWidth = dp(1.7f)
                val l = x + size * 0.1f
                val m = x + size * 0.4f
                val rr = x + size * 0.7f
                iconPath.reset()
                iconPath.moveTo(l, cy - size * 0.25f)
                iconPath.lineTo(rr, cy + size * 0.25f)
                iconPath.lineTo(m, cy + size * 0.5f)
                iconPath.lineTo(m, cy - size * 0.5f)
                iconPath.lineTo(rr, cy - size * 0.25f)
                iconPath.lineTo(l, cy + size * 0.25f)
                c.drawPath(iconPath, strokePaint)
                size * 0.7f
            }
            AlertKind.UNLOCK -> {
                val p = smooth(0.25f, 0.6f, (now() - since) / 1300f)
                drawLock(c, x, cy, size, p, col)
                size * 0.8f
            }
            AlertKind.RAIN -> {
                drawWeatherIcon(c, x + size * 0.6f, cy - size * 0.15f, size * 0.62f, "rain", a)
                size * 1.2f
            }
            AlertKind.RINGER -> {
                fill.color = col
                c.drawCircle(x + dp(4f), cy, dp(4f), fill)
                dp(8f)
            }
            AlertKind.SAVER, AlertKind.WIFI, AlertKind.HOTSPOT, AlertKind.VPN, AlertKind.AIRPLANE, AlertKind.LOCATION,
            AlertKind.BRIGHTNESS, AlertKind.THEME, AlertKind.ROTATE, AlertKind.USB, AlertKind.NOTE, AlertKind.SCREEN_TIME -> {
                Glyphs.draw(c, glyphFor(kind), x, cy, size, col)
                size
            }
        }
    }

    private fun glyphFor(kind: AlertKind): String = when (kind) {
        AlertKind.SAVER -> "saver"
        AlertKind.WIFI -> "wifi"
        AlertKind.HOTSPOT -> "hotspot"
        AlertKind.VPN -> "vpn"
        AlertKind.AIRPLANE -> "plane"
        AlertKind.LOCATION -> "location"
        AlertKind.BRIGHTNESS -> "sun"
        AlertKind.THEME -> "theme"
        AlertKind.ROTATE -> "rotate"
        AlertKind.USB -> "usb"
        AlertKind.NOTE -> "note"
        AlertKind.SCREEN_TIME -> "timer"
        else -> ""
    }

    private fun drawAlert(c: Canvas, r: RectF, al: AlertInfo, a: Float) {
        val h = r.height()
        val cy = r.centerY()
        val inset = (h - SideArt.tileSize(h, dp(1f))) / 2 + dp(1f)
        val l = resolveSide(leftSpec, al.item, false, al.color, al.label, al.value, al.glyph, null, false)
        val rs = resolveSide(rightSpec, al.item, true, al.color, al.label, al.value, al.glyph, null, false)
        // Detailed icons everywhere; only the unlock padlock keeps its own animation.
        val native: ((Canvas, Float, Float, Float, Int) -> Unit)? = if (al.kind == AlertKind.UNLOCK) { cv, x, y, size, col ->
            drawAlertIcon(cv, al.kind, x, y, size, col, a, transientAt)
            Unit
        } else null
        drawSide(c, l, r.left + inset, cy, h, a, al.item, false, native)
        val rw = SideArt.width(rs, h, dp(1f), text, sp(13f))
        drawSide(c, rs, r.right - inset - rw, cy, h, a, al.item, true, native)
    }

    /** The entry animation around the island as something arrives. Returns true while it plays. */
    private fun drawEntry(c: Canvas, isl: RectF, r: Float, a: Float): Boolean {
        val p = (now() - entryAt) / (EntryArt.MS / entrySpeed)
        if (p < 0f) return true
        if (p > 1f || entryStyle == "none") {
            entryAt = 0
            return false
        }
        EntryArt.draw(c, entryStyle, isl, r, entryColor, p, a, dp(1f), now())
        return true
    }

    private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val notifHits = ArrayList<Pair<RectF, NotifAction>>()

    private fun notifTextWidth(): Float = fullWidth() - 2 * dp(16f) - notifIcon() - dp(12f)
    private fun notifIcon() = dp(if (compact) 40f else 48f)

    private fun bodyLayout(textStr: String, width: Int, lines: Int = 2): android.text.StaticLayout {
        bodyPaint.typeface = regular
        bodyPaint.textSize = sp(14f)
        return android.text.StaticLayout.Builder.obtain(textStr, 0, textStr.length, bodyPaint, max(1, width))
            .setMaxLines(lines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 1.05f)
            .build()
    }

    /** Card height from its real content: header, title, up to two lines, buttons. */
    private fun notifHeight(n: NotifInfo): Float {
        val pad = dp(16f)
        val topInset = if (dropCards) 0f else barH * 0.85f
        val titleH = sp(16f) * 1.25f
        val bodyH = if (n.text.isNotEmpty()) bodyLayout(n.text, notifTextWidth().toInt(), if (compact) 1 else 2).height.toFloat() else 0f
        val content = max(notifIcon(), titleH + bodyH + dp(2f))
        val actionsH = if (n.actions.isNotEmpty()) dp(12f) + dp(38f) else 0f
        return topInset + pad + (if (compact) 0f else dp(20f) + dp(10f)) + content + actionsH + pad + dp(4f)
    }

    private fun agoLabel(t: Long): String {
        val s = (System.currentTimeMillis() - t) / 1000
        return when {
            s < 60 -> "now"
            s < 3600 -> "${s / 60}m ago"
            else -> "${s / 3600}h ago"
        }
    }

    /** Notification card: app row, sender picture, title, two lines, buttons, and a line that runs down. */
    private fun drawNotif(c: Canvas, r: RectF, n: NotifInfo, a: Float, record: Boolean = true) {
        val pad = dp(16f)
        drawTint(c, r, n.accent, a * 0.55f)
        val top0 = r.top + (if (dropCards) 0f else barH * 0.85f) + pad

        // App row.
        val small = n.appIcon
        val hx = r.left + pad
        if (small != null && !compact) drawBitmapRounded(c, small, RectF(hx, top0 + dp(1f), hx + dp(18f), top0 + dp(19f)), dp(5f), a)
        text.typeface = medium
        text.textSize = sp(12.5f)
        text.color = alphaOf(Color.WHITE, a * 0.62f)
        val rowBase = top0 + dp(10f) - (text.ascent() + text.descent()) / 2
        val time = agoLabel(n.postedAt)
        val timeW = text.measureText(time)
        if (showAppName && !compact) {
            val app = TextUtils.ellipsize(n.appName, text, max(0f, r.right - pad - timeW - dp(12f) - (hx + dp(26f))), TextUtils.TruncateAt.END)
            c.drawText(app, 0, app.length, hx + dp(26f), rowBase, text)
        }
        text.textAlign = Paint.Align.RIGHT
        // Compact cards have no app row, so the time sits on the title's line.
        c.drawText(time, r.right - pad, if (compact) top0 + sp(14f) else rowBase, text)
        text.textAlign = Paint.Align.LEFT

        // Picture + words.
        val c0 = if (compact) top0 else top0 + dp(30f)
        val iconS = notifIcon()
        val iconRect = RectF(r.left + pad, c0, r.left + pad + iconS, c0 + iconS)
        val bmp = n.icon
        if (bmp != null) {
            drawBitmapRounded(c, bmp, iconRect, if (n.iconIsAvatar) iconS / 2 else dp(13f), a)
            if (n.iconIsAvatar && small != null) {
                val ss = dp(18f)
                val badge = RectF(iconRect.right - ss + dp(3f), iconRect.bottom - ss + dp(3f), iconRect.right + dp(3f), iconRect.bottom + dp(3f))
                fill.color = alphaOf(cardFill(island.height()) or 0xFF000000.toInt(), a)
                c.drawCircle(badge.centerX(), badge.centerY(), ss / 2 + dp(2f), fill)
                drawBitmapRounded(c, small, badge, ss / 2, a)
            }
        } else {
            fill.color = alphaOf(n.accent, a * 0.5f)
            c.drawRoundRect(iconRect, dp(13f), dp(13f), fill)
        }
        val tx = iconRect.right + dp(12f)
        val tw = r.right - pad - tx
        text.typeface = bold
        text.textSize = sp(16f)
        text.color = alphaOf(Color.WHITE, a)
        val titleBase = c0 - text.ascent()
        val title = TextUtils.ellipsize(n.title, text, max(0f, if (compact) tw - timeW - dp(10f) else tw), TextUtils.TruncateAt.END)
        c.drawText(title, 0, title.length, tx, titleBase, text)
        var contentBottom = max(iconRect.bottom, titleBase + text.descent())
        if (n.text.isNotEmpty()) {
            val layout = bodyLayout(n.text, tw.toInt(), if (compact) 1 else 2)
            bodyPaint.color = alphaOf(Color.WHITE, a * 0.78f)
            c.save()
            c.translate(tx, titleBase + text.descent() + dp(2f))
            layout.draw(c)
            c.restore()
            contentBottom = max(contentBottom, titleBase + text.descent() + dp(2f) + layout.height)
        }

        // Buttons.
        if (record) notifHits.clear()
        if (n.actions.isNotEmpty()) {
            val by = max(contentBottom, iconRect.bottom) + dp(12f)
            val gap = dp(8f)
            val count = n.actions.size
            val bw = (r.width() - 2 * pad - gap * (count - 1)) / count
            for ((i, act) in n.actions.withIndex()) {
                val b = RectF(r.left + pad + i * (bw + gap), by, r.left + pad + i * (bw + gap) + bw, by + dp(38f))
                val isReply = act.remoteInput != null
                fill.color = if (isReply) alphaOf(n.accent, a * 0.32f) else alphaOf(Color.WHITE, a * 0.12f)
                c.drawRoundRect(b, dp(19f), dp(19f), fill)
                text.typeface = bold
                text.textSize = sp(13.5f)
                text.color = alphaOf(Color.WHITE, a)
                text.textAlign = Paint.Align.CENTER
                val lab = TextUtils.ellipsize(act.title, text, bw - dp(14f), TextUtils.TruncateAt.END)
                c.drawText(lab, 0, lab.length, b.centerX(), b.centerY() - (text.ascent() + text.descent()) / 2, text)
                text.textAlign = Paint.Align.LEFT
                if (record) notifHits.add(b to act)
            }
        }

        // A thin line that runs down while the card is up.
        val left = ((notifMs - (now() - transientAt)).toFloat() / notifMs).coerceIn(0f, 1f)
        val lx0 = r.left + dp(28f)
        val lx1 = r.right - dp(28f)
        strokePaint.strokeWidth = dp(2.5f)
        strokePaint.color = alphaOf(if (n.accent == Color.WHITE) Color.WHITE else n.accent, a * 0.7f)
        val ly = r.bottom - dp(5f)
        if (left > 0f) c.drawLine(lx0, ly, lx0 + (lx1 - lx0) * left, ly, strokePaint)
    }

    private fun drawPlayer(c: Canvas, r: RectF, m: MediaInfo, a: Float, record: Boolean) {
        val pad = dp(20f)
        val ts = 0.85f + 0.15f * textScale

        // Backdrop: soft blurred album art under a dark wash, or a colour tint.
        val blur = m.blur
        if (cardLook != "classic") {
            // The card's own color is the backdrop.
        } else if (playerBg == "blur" && blur != null) {
            tmp.set(r.left, r.top - cardPush(), r.right, r.bottom)
            bmpPaint.alpha = (255 * a * 0.95f).toInt()
            c.drawBitmap(blur, null, tmp, bmpPaint)
            overlayPaint.shader = LinearGradient(
                0f, r.top, 0f, r.bottom,
                intArrayOf(Color.argb(120, 0, 0, 0), Color.argb(200, 0, 0, 0)), null, Shader.TileMode.CLAMP,
            )
            overlayPaint.alpha = (255 * a).toInt()
            c.drawRect(tmp, overlayPaint)
        } else if (playerBg != "plain") {
            tmp.set(r.left, r.top - cardPush(), r.right, r.bottom)
            drawTint(c, tmp, m.accent, a)
        }

        // Artwork with a soft shadow.
        val artS = dp(78f) * ts
        val artRect = RectF(r.left + pad, r.top + pad, r.left + pad + artS, r.top + pad + artS)
        shadowPaint.color = Color.argb((120 * a).toInt(), 0, 0, 0)
        tmp.set(artRect)
        tmp.offset(0f, dp(4f))
        c.drawRoundRect(tmp, dp(18f), dp(18f), shadowPaint)
        if (m.art != null) {
            if (spinArt) {
                val angle = if (m.playing) (fxNow() % 12000L) / 12000f * 360f else 0f
                drawBitmapRounded(c, m.art, artRect, artS / 2, a, angle)
                fill.color = alphaOf(Color.BLACK, a)
                c.drawCircle(artRect.centerX(), artRect.centerY(), artS * 0.09f, fill)
            } else drawBitmapRounded(c, m.art, artRect, dp(18f), a)
        } else {
            fill.color = alphaOf(m.accent, a * 0.9f)
            c.drawRoundRect(artRect, dp(18f), dp(18f), fill)
            drawNote(c, artRect, alphaOf(Color.BLACK, a))
        }

        // Title, artist, playing-on chip; live waveform in the corner.
        val tx = artRect.right + dp(16f)
        val waveRight = r.right - pad
        val tRight = if (waveform) waveRight - dp(34f) else waveRight
        text.typeface = bold
        text.textSize = sp(17.5f)
        text.color = alphaOf(Color.WHITE, a)
        val titleBase = artRect.top + dp(6f) - text.ascent()
        val title = TextUtils.ellipsize(m.title, text, max(0f, tRight - tx), TextUtils.TruncateAt.END)
        c.drawText(title, 0, title.length, tx, titleBase, text)
        text.typeface = regular
        text.textSize = sp(14.5f)
        text.color = alphaOf(Color.WHITE, a * 0.68f)
        val artist = TextUtils.ellipsize(m.artist.ifEmpty { " " }, text, max(0f, waveRight - tx), TextUtils.TruncateAt.END)
        c.drawText(artist, 0, artist.length, tx, titleBase + sp(21f), text)
        if (waveform) drawWave(c, waveRight, artRect.top + dp(14f), dp(20f), waveColor(m), m.playing, a)

        val chipY = artRect.bottom - dp(12f)
        val appIcon = m.appIcon
        var chipX = tx
        if (appIcon != null) {
            drawBitmapRounded(c, appIcon, RectF(chipX, chipY - dp(8f), chipX + dp(16f), chipY + dp(8f)), dp(8f), a)
            chipX += dp(22f)
        }
        text.typeface = medium
        text.textSize = sp(12f)
        text.color = alphaOf(Color.WHITE, a * 0.5f)
        val appLabel = TextUtils.ellipsize(m.appName, text, max(0f, waveRight - chipX), TextUtils.TruncateAt.END)
        c.drawText(appLabel, 0, appLabel.length, chipX, chipY - (text.ascent() + text.descent()) / 2, text)
        if (record) hitHeader.set(artRect.left, artRect.top, waveRight, artRect.bottom)

        // Scrubber.
        val barY = artRect.bottom + dp(28f)
        val bx0 = r.left + pad
        val bx1 = r.right - pad
        val dur = m.duration
        val pos = if (scrubbing && dur > 0) (dur * scrubFrac).toLong() else m.currentPosition()
        val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val bh = if (scrubbing) dp(9f) else dp(5f)
        fill.color = alphaOf(Color.WHITE, a * 0.22f)
        tmp2.set(bx0, barY - bh / 2, bx1, barY + bh / 2)
        c.drawRoundRect(tmp2, bh / 2, bh / 2, fill)
        fill.color = alphaOf(Color.WHITE, a)
        tmp2.set(bx0, barY - bh / 2, bx0 + max(bh, (bx1 - bx0) * frac), barY + bh / 2)
        c.drawRoundRect(tmp2, bh / 2, bh / 2, fill)
        text.typeface = medium
        text.textSize = sp(11.5f)
        text.fontFeatureSettings = "tnum"
        text.color = alphaOf(Color.WHITE, a * 0.55f)
        val timeBase = barY + dp(10f) - text.ascent()
        c.drawText(formatTime(pos), bx0, timeBase, text)
        text.textAlign = Paint.Align.RIGHT
        c.drawText(if (dur > 0) "-" + formatTime(dur - pos) else "--:--", bx1, timeBase, text)
        text.textAlign = Paint.Align.LEFT
        text.fontFeatureSettings = null

        // Controls: queue · previous · play · next · app.
        val cy = timeBase + dp(36f)
        val cx = r.centerX()
        val gapX = dp(78f)
        val white = alphaOf(Color.WHITE, a)
        val playR = dp(30f)
        if (pressed == Btn.PREV || pressed == Btn.NEXT) {
            fill.color = alphaOf(Color.WHITE, a * 0.14f)
            c.drawCircle(if (pressed == Btn.PREV) cx - gapX else cx + gapX, cy, dp(26f), fill)
        }
        drawSkip(c, cx - gapX, cy, dp(11.5f), forward = false, color = white)
        drawSkip(c, cx + gapX, cy, dp(11.5f), forward = true, color = white)
        fill.color = white
        c.drawCircle(cx, cy, if (pressed == Btn.PLAY) playR * 0.9f else playR, fill)
        val black = alphaOf(Color.BLACK, a)
        if (m.playing) drawPause(c, cx, cy, dp(11f), black) else drawPlay(c, cx + dp(2f), cy, dp(11.5f), black)

        val hasQueue = playerQueue && m.queue.isNotEmpty()
        val qx = bx0 + dp(14f)
        if (playerQueue) {
            if (queueOpen && hasQueue) {
                fill.color = alphaOf(Color.WHITE, a * 0.18f)
                c.drawCircle(qx, cy, dp(18f), fill)
            }
            drawQueueIcon(c, qx, cy, dp(9f), alphaOf(Color.WHITE, a * if (hasQueue) 0.9f else 0.3f))
        }
        val ax = bx1 - dp(14f)
        if (appIcon != null) {
            drawBitmapRounded(c, appIcon, RectF(ax - dp(11f), cy - dp(11f), ax + dp(11f), cy + dp(11f)), dp(11f), a * 0.9f)
        }

        // Volume.
        var bottom = cy + playR
        if (playerVolume) {
            val vy = cy + playR + dp(26f)
            val vx0 = bx0 + dp(24f)
            val vx1 = bx1 - dp(24f)
            val maxVol = audioMgr?.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC) ?: 15
            val cur = audioMgr?.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) ?: 0
            val vf = if (volDragging) volFrac else cur / maxVol.toFloat().coerceAtLeast(1f)
            drawSpeaker(c, bx0 + dp(6f), vy, dp(6f), 0, alphaOf(Color.WHITE, a * 0.6f))
            drawSpeaker(c, bx1 - dp(10f), vy, dp(6f), 2, alphaOf(Color.WHITE, a * 0.6f))
            val vh = if (volDragging) dp(9f) else dp(5f)
            fill.color = alphaOf(Color.WHITE, a * 0.22f)
            tmp2.set(vx0, vy - vh / 2, vx1, vy + vh / 2)
            c.drawRoundRect(tmp2, vh / 2, vh / 2, fill)
            fill.color = alphaOf(Color.WHITE, a * 0.85f)
            tmp2.set(vx0, vy - vh / 2, vx0 + max(vh, (vx1 - vx0) * vf), vy + vh / 2)
            c.drawRoundRect(tmp2, vh / 2, vh / 2, fill)
            if (record) {
                hitVol.set(vx0 - dp(12f), vy - dp(16f), vx1 + dp(12f), vy + dp(16f))
                volX0 = vx0
                volX1 = vx1
            }
            bottom = vy + dp(6f)
        } else if (record) hitVol.setEmpty()

        // Extras row: where it's playing, lyrics, the app's own buttons, sleep timer.
        if (record) {
            actionHits.clear()
            hitLyrics.setEmpty()
            hitOutput.setEmpty()
            hitSleep.setEmpty()
        }
        if (hasExtrasRow()) {
            val ey = bottom + dp(32f)
            var x = bx0
            if (outputChip) {
                val name = host.outputName()
                text.typeface = medium
                text.textSize = sp(12.5f)
                val tw = min(text.measureText(name), dp(110f))
                val chip = RectF(x, ey - dp(17f), x + dp(34f) + tw + dp(12f), ey + dp(17f))
                fill.color = alphaOf(Color.WHITE, a * 0.12f)
                c.drawRoundRect(chip, dp(17f), dp(17f), fill)
                drawOutputIcon(c, chip.left + dp(18f), ey, dp(7f), alphaOf(Color.WHITE, a))
                text.color = alphaOf(Color.WHITE, a)
                val nm = TextUtils.ellipsize(name, text, tw, TextUtils.TruncateAt.END)
                c.drawText(nm, 0, nm.length, chip.left + dp(32f), ey - (text.ascent() + text.descent()) / 2, text)
                if (record) hitOutput.set(chip)
                x = chip.right + dp(8f)
            }
            // Right-aligned round buttons.
            var rx = bx1
            fun roundBtn(on: Boolean): RectF {
                val b = RectF(rx - dp(34f), ey - dp(17f), rx, ey + dp(17f))
                fill.color = alphaOf(if (on) Color.WHITE else Color.WHITE, a * if (on) 0.9f else 0.12f)
                c.drawRoundRect(b, dp(17f), dp(17f), fill)
                rx -= dp(42f)
                return b
            }
            val sleepLeft = host.sleepLeft()
            val sb = roundBtn(sleepLeft > 0)
            drawMoon(c, sb.centerX(), ey, dp(7f), alphaOf(if (sleepLeft > 0) Color.BLACK else Color.WHITE, a))
            if (sleepLeft > 0) {
                text.typeface = bold
                text.textSize = sp(10f)
                text.color = alphaOf(Color.WHITE, a)
                text.textAlign = Paint.Align.CENTER
                c.drawText("${(sleepLeft / 60_000L) + 1}m", sb.centerX(), sb.bottom + dp(12f), text)
                text.textAlign = Paint.Align.LEFT
            }
            if (record) hitSleep.set(sb)
            if (lyricsOn) {
                val lb = roundBtn(lyricsOpen)
                drawQuote(c, lb.centerX(), ey, dp(7f), alphaOf(if (lyricsOpen) Color.BLACK else Color.WHITE, a))
                if (record) hitLyrics.set(lb)
            }
            if (playerActions) {
                for (act in m.customActions.take(2)) {
                    if (rx - dp(34f) < x) break
                    val b = roundBtn(false)
                    val ic = act.icon
                    if (ic != null) drawBitmapRounded(c, ic, RectF(b.centerX() - dp(9f), ey - dp(9f), b.centerX() + dp(9f), ey + dp(9f)), 0f, a)
                    else {
                        text.typeface = bold
                        text.textSize = sp(11f)
                        text.color = alphaOf(Color.WHITE, a)
                        text.textAlign = Paint.Align.CENTER
                        c.drawText(act.name.take(1).uppercase(), b.centerX(), ey - (text.ascent() + text.descent()) / 2, text)
                        text.textAlign = Paint.Align.LEFT
                    }
                    if (record) actionHits.add(b to act.action)
                }
            }
            bottom = ey + dp(17f)
        }

        // Synced lyrics.
        if (lyricsOpen) {
            val lines = Lyrics.get(m.title, m.artist, m.duration) { evaluate(); invalidate() }
            val ts = 0.85f + 0.15f * textScale
            var y = bottom + dp(20f)
            if (lines == null) {
                text.typeface = medium
                text.textSize = sp(14f)
                text.color = alphaOf(Color.WHITE, a * 0.6f)
                val msg = if (Lyrics.isMissing(m.title, m.artist)) "No synced lyrics for this song" else "Finding lyrics…"
                c.drawText(msg, bx0, y + dp(30f), text)
            } else {
                drawLyricsSmooth(c, lines, m, bx0, bx1, bottom + dp(14f), 5 * dp(34f) * ts, a, small = true)
            }
        }

        // Up next.
        if (record) queueHits.clear()
        if (queueOpen && hasQueue && !lyricsOpen) {
            var y = bottom + dp(26f)
            text.typeface = bold
            text.textSize = sp(13f)
            text.color = alphaOf(Color.WHITE, a * 0.6f)
            c.drawText("Up next", bx0, y - (text.ascent() + text.descent()) / 2, text)
            y += dp(18f)
            for (q in m.queue.take(4)) {
                val row = RectF(bx0, y, bx1, y + dp(52f))
                val ic = RectF(row.left, row.centerY() - dp(20f), row.left + dp(40f), row.centerY() + dp(20f))
                val qi = q.icon
                if (qi != null) drawBitmapRounded(c, qi, ic, dp(10f), a)
                else {
                    fill.color = alphaOf(Color.WHITE, a * 0.12f)
                    c.drawRoundRect(ic, dp(10f), dp(10f), fill)
                    drawNote(c, ic, alphaOf(Color.WHITE, a * 0.5f))
                }
                val qx0 = ic.right + dp(12f)
                text.typeface = medium
                text.textSize = sp(14f)
                text.color = alphaOf(Color.WHITE, a)
                val qt = TextUtils.ellipsize(q.title, text, max(0f, row.right - qx0), TextUtils.TruncateAt.END)
                c.drawText(qt, 0, qt.length, qx0, row.centerY() - dp(2f), text)
                text.typeface = regular
                text.textSize = sp(12.5f)
                text.color = alphaOf(Color.WHITE, a * 0.55f)
                val qs = TextUtils.ellipsize(q.subtitle, text, max(0f, row.right - qx0), TextUtils.TruncateAt.END)
                c.drawText(qs, 0, qs.length, qx0, row.centerY() + sp(15f), text)
                if (record) queueHits.add(row to q.id)
                y += dp(56f)
            }
        }

        if (record) {
            val hs = dp(30f)
            hitPrev.set(cx - gapX - hs, cy - hs, cx - gapX + hs, cy + hs)
            hitPlay.set(cx - hs, cy - hs, cx + hs, cy + hs)
            hitNext.set(cx + gapX - hs, cy - hs, cx + gapX + hs, cy + hs)
            hitQueueBtn.set(qx - dp(22f), cy - dp(22f), qx + dp(22f), cy + dp(22f))
            if (!playerQueue) hitQueueBtn.setEmpty()
            hitAppBtn.set(ax - dp(22f), cy - dp(22f), ax + dp(22f), cy + dp(22f))
            hitBar.set(bx0 - dp(10f), barY - dp(18f), bx1 + dp(10f), barY + dp(14f))
            barX0 = bx0
            barX1 = bx1
        }
    }

    private val hitBack15 = RectF()
    private val hitFwd15 = RectF()
    private val hitCollapse = RectF()
    private val glowPaint2 = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun clearPlayerHits() {
        for (h in listOf(hitPrev, hitPlay, hitNext, hitBar, hitHeader, hitQueueBtn, hitAppBtn, hitVol,
            hitLyrics, hitOutput, hitSleep, hitBack15, hitFwd15, hitCollapse)) h.setEmpty()
        actionHits.clear()
        queueHits.clear()
    }

    private fun drawArtBox(c: Canvas, m: MediaInfo, rect: RectF, radius: Float, a: Float) {
        val art = m.art
        val st = styleFor(Prefs.MEDIA).left
        if (art != null && (st.shape != null || (st.effect ?: "none") != "none")) {
            val cover = coverSpec()
            SideArt.drawCover(c, cover, art, rect, a, fxNow(), dp(1f))
            if (SideArt.animates(cover)) frameAgain = true
        } else if (art != null) drawBitmapRounded(c, art, rect, radius, a)
        else {
            fill.color = alphaOf(m.accent, a * 0.9f)
            c.drawRoundRect(rect, radius, radius, fill)
            drawNote(c, rect, alphaOf(Color.BLACK, a))
        }
    }

    private fun drawGlow(c: Canvas, x: Float, y: Float, radius: Float, color: Int, a: Float) {
        glowPaint2.shader = android.graphics.RadialGradient(x, y, radius, alphaOf(color, a), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, radius, glowPaint2)
    }

    private fun shiftHue(color: Int, deg: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[0] = (hsv[0] + deg + 360f) % 360f
        if (hsv[1] < 0.2f) hsv[1] = 0.6f
        return Color.HSVToColor(hsv)
    }

    private fun scrubber(c: Canvas, m: MediaInfo, x0: Float, x1: Float, y: Float, a: Float, accent: Int, record: Boolean): Float {
        val dur = m.duration
        val pos = if (scrubbing && dur > 0) (dur * scrubFrac).toLong() else m.currentPosition()
        val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val bh = if (scrubbing) dp(9f) else dp(4.5f)
        fill.color = alphaOf(Color.WHITE, a * 0.22f)
        tmp2.set(x0, y - bh / 2, x1, y + bh / 2)
        c.drawRoundRect(tmp2, bh / 2, bh / 2, fill)
        fill.color = alphaOf(accent, a)
        tmp2.set(x0, y - bh / 2, x0 + max(bh, (x1 - x0) * frac), y + bh / 2)
        c.drawRoundRect(tmp2, bh / 2, bh / 2, fill)
        text.typeface = medium
        text.textSize = sp(11.5f)
        text.fontFeatureSettings = "tnum"
        text.color = alphaOf(Color.WHITE, a * 0.6f)
        val base = y + dp(9f) - text.ascent()
        c.drawText(formatTime(pos), x0, base, text)
        text.textAlign = Paint.Align.RIGHT
        c.drawText(if (dur > 0) "-" + formatTime(dur - pos) else "--:--", x1, base, text)
        text.textAlign = Paint.Align.LEFT
        text.fontFeatureSettings = null
        if (record) {
            hitBar.set(x0 - dp(10f), y - dp(18f), x1 + dp(10f), y + dp(14f))
            barX0 = x0
            barX1 = x1
        }
        return base
    }

    private fun drawRewind(c: Canvas, cx: Float, cy: Float, s: Float, forward: Boolean, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = dp(2f)
        tmp2.set(cx - s, cy - s, cx + s, cy + s)
        if (forward) c.drawArc(tmp2, -60f, 300f, false, strokePaint) else c.drawArc(tmp2, -120f, -300f, false, strokePaint)
        val tipA = if (forward) -60.0 else -120.0
        val tx = cx + s * kotlin.math.cos(Math.toRadians(tipA)).toFloat()
        val ty = cy + s * kotlin.math.sin(Math.toRadians(tipA)).toFloat()
        iconFill.color = color
        iconPath.reset()
        val d = if (forward) 1f else -1f
        iconPath.moveTo(tx + d * dp(4f), ty)
        iconPath.lineTo(tx - d * dp(3f), ty - dp(4f))
        iconPath.lineTo(tx - d * dp(3f), ty + dp(4f))
        iconPath.close()
        c.drawPath(iconPath, iconFill)
        text.typeface = bold
        text.textSize = sp(8.5f)
        text.color = color
        text.textAlign = Paint.Align.CENTER
        c.drawText("15", cx, cy - (text.ascent() + text.descent()) / 2, text)
        text.textAlign = Paint.Align.LEFT
    }

    private fun drawChevronDown(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = dp(2.2f)
        iconPath.reset()
        iconPath.moveTo(cx - s, cy - s * 0.45f)
        iconPath.lineTo(cx, cy + s * 0.5f)
        iconPath.lineTo(cx + s, cy - s * 0.45f)
        c.drawPath(iconPath, strokePaint)
    }

    private fun drawQueueBlock(c: Canvas, m: MediaInfo, x0: Float, x1: Float, y0: Float, a: Float, record: Boolean) {
        var y = y0 + dp(26f)
        text.typeface = bold
        text.textSize = sp(13f)
        text.color = alphaOf(Color.WHITE, a * 0.6f)
        c.drawText("Up next", x0, y - (text.ascent() + text.descent()) / 2, text)
        y += dp(18f)
        for (q in m.queue.take(4)) {
            val row = RectF(x0, y, x1, y + dp(52f))
            val ic = RectF(row.left, row.centerY() - dp(20f), row.left + dp(40f), row.centerY() + dp(20f))
            val qi = q.icon
            if (qi != null) drawBitmapRounded(c, qi, ic, dp(10f), a)
            else {
                fill.color = alphaOf(Color.WHITE, a * 0.12f)
                c.drawRoundRect(ic, dp(10f), dp(10f), fill)
                drawNote(c, ic, alphaOf(Color.WHITE, a * 0.5f))
            }
            val qx0 = ic.right + dp(12f)
            text.typeface = medium
            text.textSize = sp(14f)
            text.color = alphaOf(Color.WHITE, a)
            val qt = TextUtils.ellipsize(q.title, text, max(0f, row.right - qx0), TextUtils.TruncateAt.END)
            c.drawText(qt, 0, qt.length, qx0, row.centerY() - dp(2f), text)
            text.typeface = regular
            text.textSize = sp(12.5f)
            text.color = alphaOf(Color.WHITE, a * 0.55f)
            val qs = TextUtils.ellipsize(q.subtitle, text, max(0f, row.right - qx0), TextUtils.TruncateAt.END)
            c.drawText(qs, 0, qs.length, qx0, row.centerY() + sp(15f), text)
            if (record) queueHits.add(row to q.id)
            y += dp(56f)
        }
    }

    private fun playButtons(c: Canvas, m: MediaInfo, cx: Float, cy: Float, gapX: Float, playR: Float, a: Float, bg: Int, iconColor: Int, square: Boolean, record: Boolean) {
        val white = alphaOf(Color.WHITE, a)
        if (pressed == Btn.PREV || pressed == Btn.NEXT) {
            fill.color = alphaOf(Color.WHITE, a * 0.14f)
            c.drawCircle(if (pressed == Btn.PREV) cx - gapX else cx + gapX, cy, dp(24f), fill)
        }
        drawSkip(c, cx - gapX, cy, dp(11.5f), forward = false, color = white)
        drawSkip(c, cx + gapX, cy, dp(11.5f), forward = true, color = white)
        fill.color = alphaOf(bg, a)
        val pr = if (pressed == Btn.PLAY) playR * 0.92f else playR
        if (square) {
            tmp2.set(cx - pr, cy - pr, cx + pr, cy + pr)
            c.drawRoundRect(tmp2, pr * 0.66f, pr * 0.66f, fill)
        } else c.drawCircle(cx, cy, pr, fill)
        val ic = alphaOf(iconColor, a)
        if (m.playing) drawPause(c, cx, cy, playR * 0.37f, ic) else drawPlay(c, cx + dp(2f), cy, playR * 0.38f, ic)
        if (record) {
            val hs = dp(30f)
            hitPrev.set(cx - gapX - hs, cy - hs, cx - gapX + hs, cy + hs)
            hitPlay.set(cx - max(hs, playR), cy - max(hs, playR), cx + max(hs, playR), cy + max(hs, playR))
            hitNext.set(cx + gapX - hs, cy - hs, cx + gapX + hs, cy + hs)
        }
    }

    // ---------------------------------------------------------------- Smooth lyrics

    private var lyricIdx = -1
    private var lyricPrev = -1
    private var lyricAt = 0L
    private var lyricSong = ""
    private var fastFrame = false

    /**
     * Lyrics that glide: when the line changes, everything slides up one row, the new line
     * grows and brightens while the old one shrinks and dims, and the edges fade out.
     */
    private fun drawLyricsSmooth(c: Canvas, lines: List<LyricLine>, m: MediaInfo, x0: Float, x1: Float, y0: Float, h: Float, a: Float, small: Boolean) {
        val pos = m.currentPosition() + 250
        var idx = lines.indexOfLast { it.timeMs <= pos }
        if (idx < 0) idx = 0
        val songKey = m.title + m.artist
        if (songKey != lyricSong) {
            lyricSong = songKey
            lyricIdx = idx
            lyricPrev = idx
            lyricAt = 0L
        }
        if (idx != lyricIdx) {
            lyricPrev = lyricIdx
            lyricIdx = idx
            lyricAt = now()
        }
        val p = smoothEase.getInterpolation(((now() - lyricAt) / 520f).coerceIn(0f, 1f))
        if (p < 1f) fastFrame = true
        val big = sp(if (small) 19f else 22f)
        val dim = sp(if (small) 15.5f else 17f)
        val slot = big * 1.5f
        // How far the list is still sliding (in rows).
        val jump = (lyricIdx - lyricPrev).coerceIn(-3, 3)
        val slide = (1f - p) * jump
        // The current line sits a third of the way down.
        val anchor = y0 + h * 0.36f
        c.save()
        c.clipRect(x0, y0, x1, y0 + h)
        for (k in -3..4) {
            val li = idx + k
            if (li !in lines.indices) continue
            val rowY = anchor + (k + slide) * slot
            if (rowY < y0 - slot || rowY > y0 + h + slot) continue
            // 1 for the line that is current, easing between old and new.
            val focus = when (li) {
                lyricIdx -> p
                lyricPrev -> 1f - p
                else -> 0f
            }.let { if (lyricIdx == lyricPrev && li == lyricIdx) 1f else it }
            val size = dim + (big - dim) * focus
            text.typeface = bold
            text.textSize = size
            val edgeFade = (1f - (abs(rowY - anchor) / (h * 0.75f))).coerceIn(0.15f, 1f)
            val alpha = (0.42f + 0.58f * focus) * edgeFade
            text.color = alphaOf(Color.WHITE, a * alpha)
            val str = TextUtils.ellipsize(lines[li].text.ifEmpty { "♪" }, text, x1 - x0, TextUtils.TruncateAt.END)
            c.drawText(str, 0, str.length, x0, rowY - (text.ascent() + text.descent()) / 2, text)
        }
        c.restore()
    }

    // ---------------------------------------------------------------- Style 2: Lyrics

    /** One row: cover, song, and the three buttons, with a line for how far along it is. */
    private fun drawPlayerCompact(c: Canvas, r: RectF, m: MediaInfo, a: Float, record: Boolean) {
        if (record) clearPlayerHits()
        if (playerBg != "plain") {
            tmp.set(r.left, r.top - cardPush(), r.right, r.bottom)
            drawTint(c, tmp, m.accent, a * 0.8f)
        }
        val pad = dp(16f)
        val left = r.left + pad
        val right = r.right - pad
        val art = RectF(left, r.top + pad, left + dp(52f), r.top + pad + dp(52f))
        drawArtBox(c, m, art, dp(14f), a)
        val cy = art.centerY()
        val nx = right - dp(18f)
        val px = nx - dp(46f)
        val bx = px - dp(46f)
        val tx = art.right + dp(12f)
        val room = bx - dp(24f) - tx
        text.typeface = bold
        text.textSize = sp(16f)
        text.color = alphaOf(Color.WHITE, a)
        ellipsized(c, m.title, tx, cy - dp(3f), room)
        text.typeface = regular
        text.textSize = sp(13f)
        text.color = alphaOf(Color.WHITE, a * 0.65f)
        ellipsized(c, m.artist.ifEmpty { m.appName }, tx, cy + sp(15f), room)
        val white = alphaOf(Color.WHITE, a)
        if (pressed == Btn.PREV || pressed == Btn.NEXT) {
            fill.color = alphaOf(Color.WHITE, a * 0.14f)
            c.drawCircle(if (pressed == Btn.PREV) bx else nx, cy, dp(20f), fill)
        }
        drawSkip(c, bx, cy, dp(9f), forward = false, color = white)
        drawSkip(c, nx, cy, dp(9f), forward = true, color = white)
        fill.color = white
        c.drawCircle(px, cy, dp(if (pressed == Btn.PLAY) 20f else 22f), fill)
        val black = alphaOf(Color.BLACK, a)
        if (m.playing) drawPause(c, px, cy, dp(8.5f), black) else drawPlay(c, px + dp(1.5f), cy, dp(9f), black)
        val by = art.bottom + dp(16f)
        val dur = m.duration
        val pos = if (scrubbing && dur > 0) (dur * scrubFrac).toLong() else m.currentPosition()
        val bh = if (scrubbing) dp(8f) else dp(4f)
        fill.color = alphaOf(Color.WHITE, a * 0.2f)
        c.drawRoundRect(left, by - bh / 2, right, by + bh / 2, bh / 2, bh / 2, fill)
        fill.color = white
        val f = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        c.drawRoundRect(left, by - bh / 2, left + max(bh, (right - left) * f), by + bh / 2, bh / 2, bh / 2, fill)
        if (record) {
            val h = dp(23f)
            hitPrev.set(bx - h, cy - h, bx + h, cy + h)
            hitPlay.set(px - h, cy - h, px + h, cy + h)
            hitNext.set(nx - h, cy - h, nx + h, cy + h)
            hitHeader.set(art.left, art.top, max(art.right, bx - h), art.bottom)
            hitBar.set(left - dp(8f), by - dp(9f), right + dp(8f), by + dp(16f))
            barX0 = left
            barX1 = right
        }
    }

    private fun drawPlayerLyrics(c: Canvas, r: RectF, m: MediaInfo, a: Float, record: Boolean) {
        if (record) clearPlayerHits()
        val pad = dp(22f)
        val ts = 0.85f + 0.15f * textScale
        // Backdrop: the album's colours, softly lit.
        if (cardLook == "classic") {
            tmp.set(r.left, r.top - cardPush(), r.right, r.bottom)
            fill.color = alphaOf(Color.rgb(20, 12, 34), a)
            c.drawRect(tmp, fill)
            val blur = m.blur
            if (blur != null) {
                bmpPaint.alpha = (150 * a).toInt()
                c.drawBitmap(blur, null, tmp, bmpPaint)
            }
        }
        drawGlow(c, r.left + dp(40f), r.top + dp(30f), dp(220f), m.accent, a * 0.55f)
        drawGlow(c, r.right - dp(20f), r.bottom - dp(20f), dp(200f), shiftHue(m.accent, 140f), a * 0.4f)

        val art = RectF(r.left + pad, r.top + dp(20f), r.left + pad + dp(48f), r.top + dp(68f))
        drawArtBox(c, m, art, dp(12f), a)
        val cb = RectF(r.right - pad - dp(40f), art.centerY() - dp(20f), r.right - pad, art.centerY() + dp(20f))
        fill.color = alphaOf(Color.WHITE, a * 0.14f)
        c.drawOval(cb, fill)
        drawChevronDown(c, cb.centerX(), cb.centerY(), dp(6f), alphaOf(Color.WHITE, a))
        val tx = art.right + dp(12f)
        text.typeface = bold
        text.textSize = sp(16f)
        text.color = alphaOf(Color.WHITE, a)
        val t = TextUtils.ellipsize(m.title, text, max(0f, cb.left - dp(10f) - tx), TextUtils.TruncateAt.END)
        c.drawText(t, 0, t.length, tx, art.centerY() - dp(3f), text)
        text.typeface = regular
        text.textSize = sp(13f)
        text.color = alphaOf(Color.WHITE, a * 0.68f)
        val ar = TextUtils.ellipsize(m.artist.ifEmpty { m.appName }, text, max(0f, cb.left - dp(10f) - tx), TextUtils.TruncateAt.END)
        c.drawText(ar, 0, ar.length, tx, art.centerY() + sp(15f), text)

        // Lyrics.
        val ly0 = art.bottom + dp(16f)
        val lh = dp(150f) * ts
        val bx0 = r.left + pad
        val bx1 = r.right - pad
        c.save()
        c.clipRect(bx0, ly0, bx1, ly0 + lh)
        val lines = Lyrics.get(m.title, m.artist, m.duration) { invalidate() }
        if (lines == null) {
            text.typeface = bold
            text.textSize = sp(20f)
            text.color = alphaOf(Color.WHITE, a * 0.85f)
            val msg = if (Lyrics.isMissing(m.title, m.artist)) "No synced lyrics for this one" else "Finding lyrics…"
            c.drawText(msg, bx0, ly0 + lh / 2, text)
            if (Lyrics.isMissing(m.title, m.artist) && waveform) drawWave(c, bx0 + dp(60f), ly0 + lh / 2 + dp(30f), dp(26f), Color.WHITE, m.playing, a * 0.7f)
        } else {
            drawLyricsSmooth(c, lines, m, bx0, bx1, ly0, lh, a, small = false)
        }
        c.restore()

        val barY = ly0 + lh + dp(18f)
        val timeBase = scrubber(c, m, bx0, bx1, barY, a, Color.WHITE, record)
        val cy = timeBase + dp(40f)
        playButtons(c, m, r.centerX(), cy, dp(92f), dp(32f), a, Color.WHITE, Color.rgb(27, 15, 46), false, record)
        if (record) {
            hitHeader.set(art.left, art.top, cb.left - dp(4f), art.bottom)
            hitCollapse.set(cb.left - dp(6f), cb.top - dp(6f), cb.right + dp(6f), cb.bottom + dp(6f))
        }
    }

    // ---------------------------------------------------------------- Style 3: Waveform scrubber

    private fun drawPlayerWaveform(c: Canvas, r: RectF, m: MediaInfo, a: Float, record: Boolean) {
        if (record) clearPlayerHits()
        val pad = dp(22f)
        val accent = m.accent.let { if (it == Color.WHITE) 0xFFA3E635.toInt() else it }
        val art = RectF(r.left + pad, r.top + pad, r.left + pad + dp(64f), r.top + pad + dp(64f))
        drawArtBox(c, m, art, dp(16f), a)
        // App chip on the right.
        text.typeface = bold
        text.textSize = sp(12f)
        val chipLabel = m.appName.ifEmpty { "Playing" }
        val cw = min(text.measureText(chipLabel) + dp(20f), dp(110f))
        val chip = RectF(r.right - pad - cw, art.centerY() - dp(13f), r.right - pad, art.centerY() + dp(13f))
        fill.color = alphaOf(accent, a * 0.16f)
        c.drawRoundRect(chip, dp(10f), dp(10f), fill)
        text.color = alphaOf(accent, a)
        text.textAlign = Paint.Align.CENTER
        val cl = TextUtils.ellipsize(chipLabel, text, cw - dp(16f), TextUtils.TruncateAt.END)
        c.drawText(cl, 0, cl.length, chip.centerX(), chip.centerY() - (text.ascent() + text.descent()) / 2, text)
        text.textAlign = Paint.Align.LEFT
        val tx = art.right + dp(14f)
        text.typeface = bold
        text.textSize = sp(19f)
        text.color = alphaOf(Color.WHITE, a)
        val t = TextUtils.ellipsize(m.title, text, max(0f, chip.left - dp(10f) - tx), TextUtils.TruncateAt.END)
        c.drawText(t, 0, t.length, tx, art.centerY() - dp(2f), text)
        text.typeface = regular
        text.textSize = sp(14f)
        text.color = alphaOf(Color.WHITE, a * 0.62f)
        val ar = TextUtils.ellipsize(m.artist.ifEmpty { m.appName }, text, max(0f, chip.left - dp(10f) - tx), TextUtils.TruncateAt.END)
        c.drawText(ar, 0, ar.length, tx, art.centerY() + sp(18f), text)

        // The song as a waveform you can drag across.
        val bx0 = r.left + pad
        val bx1 = r.right - pad
        val wTop = art.bottom + dp(18f)
        val wH = dp(60f)
        val n = 48
        val gap = dp(3f)
        val bw = (bx1 - bx0 - gap * (n - 1)) / n
        val dur = m.duration
        val pos = if (scrubbing && dur > 0) (dur * scrubFrac).toLong() else m.currentPosition()
        val played = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val seed = m.title.hashCode()
        for (i in 0 until n) {
            val f = i / n.toFloat()
            val env = 0.35f + 0.65f * sin(PI.toFloat() * min(1f, f * 1.15f))
            val wob = 0.55f + 0.45f * abs(sin(i * 1.7f + seed * 0.001f) * cos(i * 0.6f + seed * 0.0007f))
            var hh = max(dp(5f), wH * env * wob)
            if (audioLive && m.playing && abs(f - played) < 0.04f) hh = max(hh, wH * (0.4f + 0.6f * levelAt(i % 6, 6, 0f)))
            val x = bx0 + i * (bw + gap)
            fill.color = if (f < played) alphaOf(accent, a) else alphaOf(Color.WHITE, a * 0.22f)
            tmp2.set(x, wTop + wH / 2 - hh / 2, x + bw, wTop + wH / 2 + hh / 2)
            c.drawRoundRect(tmp2, bw / 2, bw / 2, fill)
        }
        if (record) {
            hitBar.set(bx0 - dp(8f), wTop - dp(6f), bx1 + dp(8f), wTop + wH + dp(6f))
            barX0 = bx0
            barX1 = bx1
        }
        text.typeface = bold
        text.textSize = sp(13f)
        text.fontFeatureSettings = "tnum"
        val timeBase = wTop + wH + dp(8f) - text.ascent()
        text.color = alphaOf(accent, a)
        c.drawText(formatTime(pos), bx0, timeBase, text)
        text.color = alphaOf(Color.WHITE, a * 0.6f)
        text.textAlign = Paint.Align.RIGHT
        c.drawText(if (dur > 0) formatTime(dur) else "--:--", bx1, timeBase, text)
        text.textAlign = Paint.Align.LEFT
        text.fontFeatureSettings = null

        // Controls: −15 · prev · play · next · +15.
        val cy = timeBase + dp(46f)
        val cx = r.centerX()
        val g = (bx1 - bx0) / 4.6f
        playButtons(c, m, cx, cy, g, dp(36f), a, accent, Color.rgb(5, 46, 22), true, record)
        drawRewind(c, cx - g * 2, cy, dp(11f), false, alphaOf(Color.WHITE, a * 0.8f))
        drawRewind(c, cx + g * 2, cy, dp(11f), true, alphaOf(Color.WHITE, a * 0.8f))
        if (record) {
            hitBack15.set(cx - g * 2 - dp(26f), cy - dp(26f), cx - g * 2 + dp(26f), cy + dp(26f))
            hitFwd15.set(cx + g * 2 - dp(26f), cy - dp(26f), cx + g * 2 + dp(26f), cy + dp(26f))
        }

        // Chips: where it's playing · up next · sleep.
        val chy = cy + dp(36f) + dp(30f)
        val cgap = dp(8f)
        val chw = (bx1 - bx0 - 2 * cgap) / 3
        val labels = listOf(host.outputName(), "Up next", host.sleepLeft().let { if (it > 0) "${it / 60_000 + 1}m" else "Sleep" })
        for (i in 0..2) {
            val b = RectF(bx0 + i * (chw + cgap), chy - dp(22f), bx0 + i * (chw + cgap) + chw, chy + dp(22f))
            val on = (i == 1 && queueOpen) || (i == 2 && host.sleepLeft() > 0)
            val dim = i == 1 && m.queue.isEmpty()
            fill.color = alphaOf(if (on) accent else Color.WHITE, a * if (on) 0.3f else 0.08f)
            c.drawRoundRect(b, dp(14f), dp(14f), fill)
            val ic = alphaOf(Color.WHITE, a * if (dim) 0.35f else 1f)
            val ix = b.left + dp(18f)
            when (i) {
                0 -> drawOutputIcon(c, ix, chy, dp(6.5f), ic)
                1 -> drawQueueIcon(c, ix, chy, dp(6.5f), ic)
                else -> drawMoon(c, ix, chy, dp(6.5f), ic)
            }
            text.typeface = bold
            text.textSize = sp(12.5f)
            text.color = ic
            val lab = TextUtils.ellipsize(labels[i], text, b.right - dp(8f) - (ix + dp(14f)), TextUtils.TruncateAt.END)
            c.drawText(lab, 0, lab.length, ix + dp(14f), chy - (text.ascent() + text.descent()) / 2, text)
            if (record) when (i) {
                0 -> hitOutput.set(b)
                1 -> hitQueueBtn.set(b)
                else -> hitSleep.set(b)
            }
        }
        if (record) hitHeader.set(art)
        if (queueOpen && m.queue.isNotEmpty()) drawQueueBlock(c, m, bx0, bx1, chy + dp(22f), a, record)
    }

    // ---------------------------------------------------------------- Style 4: Glass control centre

    private fun drawPlayerGlass(c: Canvas, r: RectF, m: MediaInfo, a: Float, record: Boolean) {
        if (record) clearPlayerHits()
        val pad = dp(14f)
        val accent = m.accent.let { if (it == Color.WHITE) 0xFFFBBF24.toInt() else it }
        val tile = alphaOf(Color.WHITE, a * 0.08f)
        // Big playback tile.
        val ta = RectF(r.left + pad, r.top + pad, r.right - pad, r.top + pad + dp(164f))
        fill.color = tile
        c.drawRoundRect(ta, dp(28f), dp(28f), fill)
        val art = RectF(ta.left + dp(14f), ta.top + dp(14f), ta.left + dp(70f), ta.top + dp(70f))
        drawArtBox(c, m, art, dp(14f), a)
        val tx = art.right + dp(12f)
        val tr = ta.right - dp(14f) - (if (waveform) dp(26f) else 0f)
        text.typeface = bold
        text.textSize = sp(16f)
        text.color = alphaOf(Color.WHITE, a)
        val t = TextUtils.ellipsize(m.title, text, max(0f, tr - tx), TextUtils.TruncateAt.END)
        c.drawText(t, 0, t.length, tx, art.centerY() - dp(2f), text)
        text.typeface = regular
        text.textSize = sp(13f)
        text.color = alphaOf(Color.WHITE, a * 0.62f)
        val ar = TextUtils.ellipsize(m.artist.ifEmpty { m.appName }, text, max(0f, tr - tx), TextUtils.TruncateAt.END)
        c.drawText(ar, 0, ar.length, tx, art.centerY() + sp(16f), text)
        if (waveform) drawWave(c, ta.right - dp(14f), art.centerY(), dp(20f), accent, m.playing, a, compact = true)
        val by = art.bottom + dp(14f)
        val dur = m.duration
        val pos = if (scrubbing && dur > 0) (dur * scrubFrac).toLong() else m.currentPosition()
        val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        fill.color = alphaOf(Color.WHITE, a * 0.2f)
        tmp2.set(art.left, by - dp(2f), ta.right - dp(14f), by + dp(2f))
        c.drawRoundRect(tmp2, dp(2f), dp(2f), fill)
        fill.color = alphaOf(Color.WHITE, a)
        tmp2.set(art.left, by - dp(2f), art.left + (ta.right - dp(14f) - art.left) * frac, by + dp(2f))
        c.drawRoundRect(tmp2, dp(2f), dp(2f), fill)
        if (record) {
            hitBar.set(art.left - dp(6f), by - dp(14f), ta.right - dp(8f), by + dp(12f))
            barX0 = art.left
            barX1 = ta.right - dp(14f)
            hitHeader.set(art)
        }
        playButtons(c, m, ta.centerX(), by + dp(42f), dp(84f), dp(28f), a, Color.WHITE, Color.BLACK, false, record)

        // Lower tiles.
        val top2 = ta.bottom + dp(10f)
        val half = (ta.width() - dp(10f)) / 2
        val vol = RectF(ta.left, top2, ta.left + half, top2 + dp(150f))
        fill.color = tile
        c.drawRoundRect(vol, dp(28f), dp(28f), fill)
        drawSpeaker(c, vol.left + dp(22f), vol.top + dp(26f), dp(6f), 2, alphaOf(Color.WHITE, a * 0.8f))
        text.typeface = bold
        text.textSize = sp(13f)
        text.color = alphaOf(Color.WHITE, a * 0.8f)
        c.drawText("Volume", vol.left + dp(36f), vol.top + dp(26f) - (text.ascent() + text.descent()) / 2, text)
        val maxVol = audioMgr?.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC) ?: 15
        val cur = audioMgr?.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) ?: 0
        val vf = if (volDragging) volFrac else cur / maxVol.toFloat().coerceAtLeast(1f)
        val vb = RectF(vol.left + dp(14f), vol.bottom - dp(14f) - dp(44f), vol.right - dp(14f), vol.bottom - dp(14f))
        fill.color = alphaOf(Color.WHITE, a * 0.14f)
        c.drawRoundRect(vb, dp(14f), dp(14f), fill)
        c.save()
        iconPath.reset()
        iconPath.addRoundRect(vb, dp(14f), dp(14f), Path.Direction.CW)
        c.clipPath(iconPath)
        fill.color = alphaOf(Color.WHITE, a)
        c.drawRect(vb.left, vb.top, vb.left + vb.width() * vf, vb.bottom, fill)
        c.restore()
        text.textSize = sp(13f)
        text.color = alphaOf(if (vf > 0.82f) Color.BLACK else Color.WHITE, a * 0.85f)
        text.textAlign = Paint.Align.RIGHT
        c.drawText("${(vf * 100).roundToInt()}", vb.right - dp(12f), vb.centerY() - (text.ascent() + text.descent()) / 2, text)
        text.textAlign = Paint.Align.LEFT
        if (record) {
            hitVol.set(vb.left - dp(6f), vb.top - dp(10f), vb.right + dp(6f), vb.bottom + dp(10f))
            volX0 = vb.left
            volX1 = vb.right
        }

        val rx = vol.right + dp(10f)
        val out = RectF(rx, top2, ta.right, top2 + dp(70f))
        fill.color = alphaOf(accent, a)
        c.drawRoundRect(out, dp(22f), dp(22f), fill)
        val dark = alphaOf(Color.rgb(28, 17, 3), a)
        drawOutputIcon(c, out.left + dp(24f), out.centerY(), dp(7.5f), dark)
        text.typeface = bold
        text.textSize = sp(13f)
        text.color = dark
        val on = TextUtils.ellipsize(host.outputName(), text, out.right - dp(10f) - (out.left + dp(42f)), TextUtils.TruncateAt.END)
        c.drawText(on, 0, on.length, out.left + dp(42f), out.centerY() - dp(2f), text)
        text.typeface = regular
        text.textSize = sp(12f)
        c.drawText("Playing here", out.left + dp(42f), out.centerY() + sp(14f), text)
        if (record) hitOutput.set(out)

        val sw = (ta.right - rx - dp(10f)) / 2
        val s1 = RectF(rx, out.bottom + dp(10f), rx + sw, vol.bottom)
        val s2 = RectF(s1.right + dp(10f), s1.top, ta.right, vol.bottom)
        val sleepOn = host.sleepLeft() > 0
        fill.color = if (sleepOn) alphaOf(accent, a * 0.35f) else tile
        c.drawRoundRect(s1, dp(20f), dp(20f), fill)
        drawMoon(c, s1.centerX(), s1.centerY() - (if (sleepOn) dp(6f) else 0f), dp(8f), alphaOf(Color.WHITE, a))
        if (sleepOn) {
            text.typeface = bold
            text.textSize = sp(11f)
            text.color = alphaOf(Color.WHITE, a)
            text.textAlign = Paint.Align.CENTER
            c.drawText("${host.sleepLeft() / 60_000 + 1}m", s1.centerX(), s1.centerY() + dp(16f), text)
            text.textAlign = Paint.Align.LEFT
        }
        if (record) hitSleep.set(s1)
        val act = if (playerActions) m.customActions.firstOrNull() else null
        fill.color = if (queueOpen && act == null) alphaOf(accent, a * 0.35f) else tile
        c.drawRoundRect(s2, dp(20f), dp(20f), fill)
        if (act != null) {
            val ic = act.icon
            if (ic != null) drawBitmapRounded(c, ic, RectF(s2.centerX() - dp(10f), s2.centerY() - dp(10f), s2.centerX() + dp(10f), s2.centerY() + dp(10f)), 0f, a)
            if (record) actionHits.add(s2 to act.action)
        } else {
            drawQueueIcon(c, s2.centerX(), s2.centerY(), dp(8f), alphaOf(Color.WHITE, a * if (m.queue.isEmpty()) 0.35f else 1f))
            if (record) hitQueueBtn.set(s2)
        }
        if (queueOpen && m.queue.isNotEmpty()) drawQueueBlock(c, m, ta.left, ta.right, vol.bottom, a, record)
    }

    // ---------------------------------------------------------------- Style 5: Up next carousel

    private fun drawPlayerCarousel(c: Canvas, r: RectF, m: MediaInfo, a: Float, record: Boolean) {
        if (record) clearPlayerHits()
        val pad = dp(20f)
        val accent = m.accent.let { if (it == Color.WHITE) 0xFF38BDF8.toInt() else it }
        val pc = RectF(r.right - pad - dp(56f), r.top + pad + dp(4f), r.right - pad, r.top + pad + dp(60f))
        fill.color = alphaOf(Color.WHITE, a * if (pressed == Btn.PLAY) 0.85f else 1f)
        c.drawOval(pc, fill)
        val black = alphaOf(Color.BLACK, a)
        if (m.playing) drawPause(c, pc.centerX(), pc.centerY(), dp(10f), black) else drawPlay(c, pc.centerX() + dp(2f), pc.centerY(), dp(10.5f), black)
        if (record) hitPlay.set(pc)
        text.typeface = bold
        text.textSize = sp(11.5f)
        text.letterSpacing = 0.08f
        text.color = alphaOf(accent, a)
        c.drawText("NOW PLAYING", r.left + pad, r.top + pad - text.ascent(), text)
        text.letterSpacing = 0f
        text.textSize = sp(20f)
        text.color = alphaOf(Color.WHITE, a)
        val tw = pc.left - dp(12f) - (r.left + pad)
        val t = TextUtils.ellipsize(m.title, text, tw, TextUtils.TruncateAt.END)
        c.drawText(t, 0, t.length, r.left + pad, r.top + pad + dp(40f), text)
        text.typeface = regular
        text.textSize = sp(14f)
        text.color = alphaOf(Color.WHITE, a * 0.62f)
        val ar = TextUtils.ellipsize(m.artist.ifEmpty { m.appName }, text, tw, TextUtils.TruncateAt.END)
        c.drawText(ar, 0, ar.length, r.left + pad, r.top + pad + dp(60f), text)

        // Big cover + progress, then the queue as covers.
        val rowTop = r.top + dp(96f)
        val big = RectF(r.left + pad, rowTop, r.left + pad + dp(150f), rowTop + dp(150f))
        shadowPaint.color = alphaOf(accent, a * 0.35f)
        tmp.set(big)
        tmp.offset(0f, dp(8f))
        c.drawRoundRect(tmp, dp(22f), dp(22f), shadowPaint)
        drawArtBox(c, m, big, dp(22f), a)
        if (record) hitHeader.set(big)
        val py = big.bottom + dp(10f)
        val dur = m.duration
        val pos = if (scrubbing && dur > 0) (dur * scrubFrac).toLong() else m.currentPosition()
        val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        fill.color = alphaOf(Color.WHITE, a * 0.2f)
        tmp2.set(big.left, py - dp(2f), big.right, py + dp(2f))
        c.drawRoundRect(tmp2, dp(2f), dp(2f), fill)
        fill.color = alphaOf(Color.WHITE, a)
        tmp2.set(big.left, py - dp(2f), big.left + big.width() * frac, py + dp(2f))
        c.drawRoundRect(tmp2, dp(2f), dp(2f), fill)
        if (record) {
            hitBar.set(big.left - dp(6f), py - dp(12f), big.right + dp(6f), py + dp(12f))
            barX0 = big.left
            barX1 = big.right
        }
        var x = big.right + dp(12f)
        if (m.queue.isEmpty()) {
            bodyPaint.typeface = medium
            bodyPaint.textSize = sp(13f)
            bodyPaint.color = alphaOf(Color.WHITE, a * 0.55f)
            val msg = "Up next shows here when the app shares its queue."
            val lay = android.text.StaticLayout.Builder.obtain(msg, 0, msg.length, bodyPaint, max(1, (r.right - pad - x).toInt())).setMaxLines(5).build()
            c.save()
            c.translate(x, big.centerY() - lay.height / 2f)
            lay.draw(c)
            c.restore()
        } else {
            for ((i, q) in m.queue.take(3).withIndex()) {
                if (x > r.right) break
                val fade = if (i == 0) 1f else 0.8f
                val cov = RectF(x, big.bottom - dp(96f) - dp(36f), x + dp(96f), big.bottom - dp(36f))
                val qi = q.icon
                if (qi != null) drawBitmapRounded(c, qi, cov, dp(16f), a * fade)
                else {
                    fill.color = alphaOf(shiftHue(accent, 60f * (i + 1)), a * fade * 0.8f)
                    c.drawRoundRect(cov, dp(16f), dp(16f), fill)
                    drawNote(c, cov, alphaOf(Color.BLACK, a * fade * 0.6f))
                }
                text.typeface = bold
                text.textSize = sp(12f)
                text.color = alphaOf(Color.WHITE, a * fade)
                val qt = TextUtils.ellipsize(q.title, text, dp(96f), TextUtils.TruncateAt.END)
                c.drawText(qt, 0, qt.length, cov.left, cov.bottom + dp(6f) - text.ascent(), text)
                text.typeface = regular
                text.textSize = sp(11f)
                text.color = alphaOf(Color.WHITE, a * fade * 0.65f)
                val qs = TextUtils.ellipsize(q.subtitle, text, dp(96f), TextUtils.TruncateAt.END)
                c.drawText(qs, 0, qs.length, cov.left, cov.bottom + dp(24f) - text.ascent(), text)
                if (record) queueHits.add(RectF(cov.left, cov.top, cov.right, cov.bottom + dp(36f)) to q.id)
                x += dp(108f)
            }
        }

        // Bottom row: time · prev · next · full queue.
        val cy = big.bottom + dp(44f)
        text.typeface = medium
        text.textSize = sp(12f)
        text.fontFeatureSettings = "tnum"
        text.color = alphaOf(Color.WHITE, a * 0.6f)
        c.drawText(formatTime(pos) + " / " + (if (dur > 0) formatTime(dur) else "--:--"), r.left + pad, cy - (text.ascent() + text.descent()) / 2, text)
        text.fontFeatureSettings = null
        val qx = r.right - pad - dp(20f)
        val nx = qx - dp(48f)
        val px = nx - dp(48f)
        val white = alphaOf(Color.WHITE, a)
        drawSkip(c, px, cy, dp(10f), forward = false, color = white)
        drawSkip(c, nx, cy, dp(10f), forward = true, color = white)
        if (queueOpen) {
            fill.color = alphaOf(accent, a * 0.3f)
            c.drawCircle(qx, cy, dp(18f), fill)
        }
        drawQueueIcon(c, qx, cy, dp(8f), alphaOf(accent, a * if (m.queue.isEmpty()) 0.4f else 1f))
        if (record) {
            hitPrev.set(px - dp(22f), cy - dp(22f), px + dp(22f), cy + dp(22f))
            hitNext.set(nx - dp(22f), cy - dp(22f), nx + dp(22f), cy + dp(22f))
            hitQueueBtn.set(qx - dp(22f), cy - dp(22f), qx + dp(22f), cy + dp(22f))
        }
        if (queueOpen && m.queue.isNotEmpty()) drawQueueBlock(c, m, r.left + pad, r.right - pad, cy + dp(20f), a, record)
    }

    private var volFrac = 0f
    private var volX0 = 0f
    private var volX1 = 1f

    private fun drawQueueIcon(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        fill.color = color
        for (i in -1..1) {
            val y = cy + i * s * 0.7f
            tmp2.set(cx - s * 0.55f, y - dp(1f), cx + s, y + dp(1f))
            c.drawRoundRect(tmp2, dp(1f), dp(1f), fill)
            c.drawCircle(cx - s, y, dp(1.4f), fill)
        }
    }

    private fun drawSpeaker(c: Canvas, x: Float, cy: Float, s: Float, waves: Int, color: Int) {
        iconFill.color = color
        iconPath.reset()
        iconPath.moveTo(x - s * 0.6f, cy - s * 0.35f)
        iconPath.lineTo(x - s * 0.1f, cy - s * 0.35f)
        iconPath.lineTo(x + s * 0.45f, cy - s * 0.9f)
        iconPath.lineTo(x + s * 0.45f, cy + s * 0.9f)
        iconPath.lineTo(x - s * 0.1f, cy + s * 0.35f)
        iconPath.lineTo(x - s * 0.6f, cy + s * 0.35f)
        iconPath.close()
        c.drawPath(iconPath, iconFill)
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.4f)
        for (i in 1..waves) {
            val rr = s * 0.45f * i
            tmp2.set(x + s * 0.5f - rr, cy - rr, x + s * 0.5f + rr, cy + rr)
            c.drawArc(tmp2, -45f, 90f, false, strokePaint)
        }
    }

    private fun drawTint(c: Canvas, r: RectF, accent: Int, a: Float) {
        // Tonal and glass cards are already the right color all over.
        if (cardLook != "classic") return
        val key = "${r.left},${r.top},${r.right},${r.bottom},$accent"
        if (key != tintKey) {
            tintKey = key
            tintShader = LinearGradient(
                r.left, r.top, r.right, r.bottom,
                intArrayOf(alphaOf(accent, 0.42f), alphaOf(accent, 0.12f), Color.TRANSPARENT),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        tintPaint.shader = tintShader
        tintPaint.alpha = (255 * a).toInt()
        c.drawRect(r, tintPaint)
    }

    private fun tempLabel(cDeg: Float?): String {
        if (cDeg == null) return "—"
        return if (fahrenheit) "${(cDeg * 9f / 5f + 32f).roundToInt()}°F" else "${"%.1f".format(cDeg)}°C"
    }

    /** The charging card: level, speed, temperature and more, updated every second. */
    private fun drawBatteryCard(c: Canvas, r: RectF, a: Float) {
        val d = battery ?: host.batteryDetails().also { battery = it }
        val pad = dp(20f)
        drawTint(c, r, GREEN, a * 0.7f)

        // Battery icon that fills up when the card opens, with a light moving inside while charging.
        val open = smooth(0f, 1f, (now() - cardOpenedAt) / 900f)
        val level = max(0, d.level)
        val iw = dp(50f)
        val ih = dp(24f)
        val iTop = r.top + cardInset() + dp(7f)
        val body = RectF(r.left + pad, iTop, r.left + pad + iw, iTop + ih)
        val col = if (level <= 20 && !d.charging) RED else GREEN
        strokePaint.color = alphaOf(Color.WHITE, a * 0.55f)
        strokePaint.strokeWidth = dp(1.6f)
        c.drawRoundRect(body, dp(6f), dp(6f), strokePaint)
        fill.color = alphaOf(Color.WHITE, a * 0.55f)
        tmp2.set(body.right + dp(2f), body.centerY() - dp(4f), body.right + dp(4.5f), body.centerY() + dp(4f))
        c.drawRoundRect(tmp2, dp(1.5f), dp(1.5f), fill)
        val inner = RectF(body.left + dp(3f), body.top + dp(3f), body.right - dp(3f), body.bottom - dp(3f))
        val fillW = inner.width() * (level / 100f) * open
        fill.color = alphaOf(col, a)
        tmp2.set(inner.left, inner.top, inner.left + max(dp(3f), fillW), inner.bottom)
        c.drawRoundRect(tmp2, dp(3.5f), dp(3.5f), fill)
        if (d.charging && !d.full) {
            val p = if (saving) -1f else (now() % 1600L) / 1600f
            val x = inner.left + fillW * p
            sweepPaint.shader = LinearGradient(
                x - dp(10f), 0f, x + dp(10f), 0f,
                intArrayOf(Color.TRANSPARENT, alphaOf(Color.WHITE, 0.6f * a), Color.TRANSPARENT), null, Shader.TileMode.CLAMP,
            )
            c.save()
            c.clipRect(tmp2)
            c.drawRect(tmp2, sweepPaint)
            c.restore()
            drawBolt(c, RectF(body.centerX() - dp(5f), body.top + dp(4f), body.centerX() + dp(5f), body.bottom - dp(4f)), alphaOf(Color.WHITE, a))
        }

        // Big percentage + status.
        val tx = body.right + dp(16f)
        text.typeface = bold
        text.textSize = sp(30f)
        text.color = alphaOf(Color.WHITE, a)
        val shown = (level * open).roundToInt()
        val bigBase = body.centerY() - (text.ascent() + text.descent()) / 2
        c.drawText("$shown%", tx, bigBase, text)
        val bigW = text.measureText("100%")

        val sx = tx + bigW + dp(14f)
        text.typeface = medium
        text.textSize = sp(13.5f)
        text.color = alphaOf(col, a)
        val status = TextUtils.ellipsize(BatteryReader.speedLabel(d), text, max(0f, r.right - pad - sx), TextUtils.TruncateAt.END)
        c.drawText(status, 0, status.length, sx, body.centerY() - dp(2f), text)
        text.typeface = regular
        text.textSize = sp(12.5f)
        text.color = alphaOf(Color.WHITE, a * 0.6f)
        val sub = when {
            d.full -> d.source
            d.charging && d.timeToFullMs > 0 -> "Full in ${BatteryReader.formatDuration(d.timeToFullMs)}"
            else -> d.source
        }
        val subE = TextUtils.ellipsize(sub, text, max(0f, r.right - pad - sx), TextUtils.TruncateAt.END)
        c.drawText(subE, 0, subE.length, sx, body.centerY() + sp(15f), text)

        // Stat tiles.
        val stats = listOf(
            "Power" to (d.watts?.let { "%.1f W".format(it) } ?: "—"),
            "Temperature" to tempLabel(d.tempC),
            "Voltage" to (d.voltage?.let { "%.2f V".format(it) } ?: "—"),
            "Current" to (d.currentMa?.let { "$it mA" } ?: "—"),
            "Health" to d.health,
            "Cycles" to (if (d.cycles >= 0) d.cycles.toString() else "—"),
        )
        var y = r.top + cardInset() + dp(38f + 14f)
        for ((i, row) in stats.chunked(3).take(if (compact) 1 else 2).withIndex()) {
            y = drawTiles(c, row, listOf(1f, 1f, 1f), r.left + pad, r.right - pad, y, a, now(), i * 3) + dp(8f)
        }
    }

    // ---- tiny vector icons ----

    private fun drawPlay(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        iconFill.color = color
        iconPath.reset()
        iconPath.moveTo(cx - s * 0.75f, cy - s)
        iconPath.lineTo(cx + s, cy)
        iconPath.lineTo(cx - s * 0.75f, cy + s)
        iconPath.close()
        c.drawPath(iconPath, iconFill)
    }

    private fun drawPause(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        fill.color = color
        val bw = s * 0.55f
        val rr = bw * 0.35f
        tmp2.set(cx - s * 0.7f, cy - s, cx - s * 0.7f + bw, cy + s)
        c.drawRoundRect(tmp2, rr, rr, fill)
        tmp2.set(cx + s * 0.7f - bw, cy - s, cx + s * 0.7f, cy + s)
        c.drawRoundRect(tmp2, rr, rr, fill)
    }

    private fun drawSkip(c: Canvas, cx: Float, cy: Float, s: Float, forward: Boolean, color: Int) {
        iconFill.color = color
        val d = if (forward) 1f else -1f
        for (i in 0..1) {
            val ox = cx - d * s + d * i * s
            iconPath.reset()
            iconPath.moveTo(ox, cy - s * 0.85f)
            iconPath.lineTo(ox + d * s * 1.05f, cy)
            iconPath.lineTo(ox, cy + s * 0.85f)
            iconPath.close()
            c.drawPath(iconPath, iconFill)
        }
    }

    private fun drawBolt(c: Canvas, r: RectF, color: Int) {
        iconFill.color = color
        iconPath.reset()
        iconPath.moveTo(r.left + r.width() * 0.62f, r.top)
        iconPath.lineTo(r.left, r.top + r.height() * 0.58f)
        iconPath.lineTo(r.left + r.width() * 0.46f, r.top + r.height() * 0.58f)
        iconPath.lineTo(r.left + r.width() * 0.36f, r.bottom)
        iconPath.lineTo(r.right, r.top + r.height() * 0.4f)
        iconPath.lineTo(r.left + r.width() * 0.54f, r.top + r.height() * 0.4f)
        iconPath.close()
        c.drawPath(iconPath, iconFill)
    }

    private fun drawBatteryIcon(c: Canvas, r: RectF, level: Float, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.3f)
        val body = RectF(r.left, r.top, r.right - dp(2.5f), r.bottom)
        c.drawRoundRect(body, dp(3f), dp(3f), strokePaint)
        fill.color = color
        tmp2.set(body.right + dp(0.8f), r.centerY() - r.height() * 0.2f, r.right, r.centerY() + r.height() * 0.2f)
        c.drawRoundRect(tmp2, dp(1f), dp(1f), fill)
        tmp2.set(body.left + dp(2f), body.top + dp(2f), body.left + dp(2f) + (body.width() - dp(4f)) * level, body.bottom - dp(2f))
        c.drawRoundRect(tmp2, dp(1.5f), dp(1.5f), fill)
    }

    /** Padlock whose shackle lifts and swings open as [open] goes 0→1. */
    private fun drawLock(c: Canvas, x: Float, cy: Float, size: Float, open: Float, color: Int) {
        val bw = size * 0.8f
        val bodyTop = cy - size * 0.05f
        fill.color = color
        tmp2.set(x, bodyTop, x + bw, cy + size * 0.5f)
        c.drawRoundRect(tmp2, dp(2.5f), dp(2.5f), fill)
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.9f)
        val lift = size * 0.22f * open
        val sw = bw * 0.62f
        val sx = x + (bw - sw) / 2
        c.save()
        c.rotate(-28f * open, sx, bodyTop - lift)
        iconPath.reset()
        iconPath.moveTo(sx, bodyTop - lift)
        iconPath.lineTo(sx, bodyTop - size * 0.25f - lift)
        tmp.set(sx, bodyTop - size * 0.5f - lift, sx + sw, bodyTop - lift)
        iconPath.arcTo(tmp, 180f, 180f, false)
        iconPath.lineTo(sx + sw, bodyTop - size * 0.25f - lift + size * 0.12f * open)
        c.drawPath(iconPath, strokePaint)
        c.restore()
    }

    private fun drawNote(c: Canvas, r: RectF, color: Int) {
        fill.color = color
        val s = r.width()
        c.drawCircle(r.left + s * 0.38f, r.top + s * 0.68f, s * 0.12f, fill)
        tmp2.set(r.left + s * 0.46f, r.top + s * 0.24f, r.left + s * 0.54f, r.top + s * 0.70f)
        c.drawRect(tmp2, fill)
        tmp2.set(r.left + s * 0.46f, r.top + s * 0.24f, r.left + s * 0.70f, r.top + s * 0.34f)
        c.drawRect(tmp2, fill)
    }

    // ================= touch =================

    private var tappedNow = false
    private var swipeDownX = 0f
    private var swipeDownY = 0f
    private var swipeFired = false

    private val doubleTapListener = object : GestureDetector.OnDoubleTapListener {
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (tappedNow) {
                tappedNow = false
                return true
            }
            onTap(e.x, e.y)
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (tappedNow) {
                // The first tap already did its job on a pill; treat this one as another tap.
                tappedNow = false
                return true
            }
            if (isOwnCard(to.kind)) {
                onTap(e.x, e.y)
                return true
            }
            when (doubleTap) {
                "playpause" -> host.media()?.playPause()
                "torch" -> host.toggleTorch()
                "note" -> host.openNote()
                "toggles", "dock", "calc" -> host.openToggles(doubleTap)
            }
            ripple()
            buzz()
            return true
        }

        override fun onDoubleTapEvent(e: MotionEvent) = false
    }

    private val gestures: GestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            // Pills answer at once. Only the resting island (and double-tap play/pause on music)
            // waits to see if a second tap is coming.
            val waits = doubleTap != "none" &&
                (to.kind == Kind.IDLE || (doubleTap == "playpause" && to.kind == Kind.MEDIA))
            if (!waits) {
                tappedNow = true
                onTap(e.x, e.y)
            }
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            pressTarget = 1f
            when (to.kind) {
                Kind.MEDIA, Kind.SPLIT -> {
                    if (mediaLongPress == "note") host.openNote() else host.media()?.openApp()
                }
                Kind.PLAYER -> {
                    host.media()?.openApp()
                    closeCard()
                }
                Kind.LIVE -> {
                    (to.payload as? LiveActivity)?.let { dismissedLive.add(it.key) }
                    evaluate()
                }
                else -> when (longPress) {
                    "settings" -> host.openSettings()
                    "note" -> host.openNote()
                    "toggles", "dock", "calc" -> host.openToggles(longPress)
                    else -> return
                }
            }
            buzz()
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            if (abs(velocityY) < abs(velocityX)) {
                // Swipe sideways on the music pill: next / previous track.
                val onMusic = to.kind == Kind.MEDIA || to.kind == Kind.SPLIT && media != null
                if (swipeSkip && onMusic && abs(velocityX) > dp(250f)) {
                    val m = host.media() ?: return false
                    if (velocityX < 0) m.next() else m.previous()
                    skipNudgeAt = now()
                    skipNudgeDir = if (velocityX < 0) -1f else 1f
                    buzz()
                    invalidate()
                    return true
                }
                return false
            }
            if (velocityY < 0) {
                when (to.kind) {
                    Kind.NOTIF, Kind.ALERT -> dismissTransient()
                    Kind.PLAYER, Kind.BATTERY_INFO, Kind.DOWNLOAD, Kind.TIMER, Kind.NAV, Kind.WEATHER -> closeCard()
                    Kind.CALL -> {
                        (to.payload as? LiveActivity)?.let { if (it.incoming) dismissedLive.add(it.key) }
                        closeCard()
                    }
                    else -> Unit
                }
            } else if (to.kind == Kind.IDLE && togglesDrawer) {
                // The resting island always opens the toggles, even if paused music is around.
                if (!swipeFired) {
                    swipeFired = true
                    buzz()
                    host.openToggles("")
                }
            } else if (to.kind == Kind.MEDIA || to.kind == Kind.SPLIT || (to.kind == Kind.IDLE && media != null && showMedia)) {
                openCard(Kind.PLAYER)
            } else if ((to.kind == Kind.BATTERY || isChargeAlert()) && batteryDetailsOn) {
                openCard(Kind.BATTERY_INFO)
            } else if (to.kind == Kind.LIVE) {
                (to.payload as? LiveActivity)?.let { cardFor(it) }?.let { openLiveCard(it) }
            }
            return true
        }
    })

    private fun isChargeAlert(): Boolean {
        val k = (to.payload as? AlertInfo)?.kind ?: return false
        return to.kind == Kind.ALERT && (k == AlertKind.CHARGING || k == AlertKind.UNPLUGGED ||
            k == AlertKind.FULL || k == AlertKind.LOW_BATTERY)
    }

    private fun ripple() {
        if (tapRipple) {
            rippleAt = now()
            invalidate()
        }
    }

    private fun dismissTransient() {
        main.removeCallbacks(clearTransient)
        transient = null
        evaluate()
    }

    private fun openCard(k: Kind) {
        if (k == Kind.PLAYER && media == null) return
        card = k
        cardOpenedAt = now()
        transient = null
        main.removeCallbacks(clearTransient)
        if (k == Kind.BATTERY_INFO) {
            battery = host.batteryDetails()
            main.removeCallbacks(batteryPoll)
            main.postDelayed(batteryPoll, 1000L)
        }
        bumpCollapse()
        evaluate()
        buzz()
    }

    private fun closeCard() {
        card = null
        main.removeCallbacks(collapse)
        queueOpen = false
        lyricsOpen = false
        main.removeCallbacks(batteryPoll)
        evaluate()
    }

    private fun bumpCollapse() {
        main.removeCallbacks(collapse)
        // Some cards are worth watching for a while, so they stay much longer.
        main.postDelayed(
            collapse,
            when (card) {
                Kind.DOWNLOAD, Kind.TIMER, Kind.NAV -> 90_000L
                Kind.WEATHER -> 30_000L
                else -> playerMs
            },
        )
    }

    private fun onTap(x: Float, y: Float) {
        ripple()
        when (to.kind) {
            Kind.MEDIA -> when (tapMusic) {
                "playpause" -> {
                    host.media()?.playPause()
                    buzz()
                }
                "app" -> host.media()?.openApp()
                else -> openCard(Kind.PLAYER)
            }
            Kind.BATTERY -> if (batteryDetailsOn) openCard(Kind.BATTERY_INFO)
            Kind.SPLIT -> {
                @Suppress("UNCHECKED_CAST")
                val pair = to.payload as? Pair<Pair<Kind, Any>, Pair<Kind, Any>>
                if (pair != null) itemTap(if (x < centerX - loc[0]) pair.first else pair.second)
            }
            Kind.ALERT -> if ((to.payload as? AlertInfo)?.onTap != null) {
                val go = (to.payload as AlertInfo).onTap
                // The weather alert opens a card in its place; anything else just puts the alert away.
                transient = null
                go?.invoke()
                evaluate()
                buzz()
            } else if (isChargeAlert() && batteryDetailsOn) openCard(Kind.BATTERY_INFO) else dismissTransient()
            Kind.LIVE -> {
                val l = to.payload as? LiveActivity
                val own = l?.onTap
                if (own != null) {
                    own()
                    buzz()
                } else if (l != null && l.isCall) {
                    callKey = l.key
                    openCard(Kind.CALL)
                } else if (l != null) openLive(l)
            }
            Kind.CALL -> {
                val hit = callHits.firstOrNull { it.first.contains(x, y) }
                if (hit != null) {
                    try {
                        hit.second.intent.send()
                    } catch (_: Exception) {
                    }
                    buzz()
                } else {
                    (to.payload as? LiveActivity)?.intent?.let { sendPendingIntent(context, it) }
                }
                closeCard()
            }
            Kind.NOTIF -> {
                val n = to.payload as? NotifInfo
                val hit = notifHits.firstOrNull { it.first.contains(x, y) }
                dismissTransient()
                if (n != null && hit != null) {
                    val act = hit.second
                    if (act.remoteInput != null) host.openReply(n, act)
                    else try {
                        act.intent.send()
                    } catch (_: Exception) {
                    }
                    buzz()
                } else {
                    n?.intent?.let { sendPendingIntent(context, it) }
                }
            }
            Kind.BATTERY_INFO, Kind.WEATHER -> closeCard()
            Kind.DOWNLOAD, Kind.TIMER, Kind.NAV -> {
                val hit = cardHits.firstOrNull { it.first.contains(x, y) }
                val act = hit?.second
                if (hit == null) closeCard()
                else if (act == null) {
                    closeCard()
                    (to.payload as? LiveActivity)?.intent?.let { sendPendingIntent(context, it) }
                    buzz()
                } else {
                    // Pause and Cancel leave the card open, so you can see that they worked.
                    sendPendingIntent(context, act.intent)
                    (to.payload as? LiveActivity)?.takeIf { it.isTimer }?.let {
                        // Clock apps' notifications are tucked away, so follow along here and then ask for the real thing.
                        clockButton(it.pkg, act.title.lowercase())
                        IslandBus.refresh(it.key)
                    }
                    bumpCollapse()
                    buzz()
                }
            }
            Kind.PLAYER -> {
                val mw = host.media()
                bumpCollapse()
                val queueRow = queueHits.firstOrNull { it.first.contains(x, y) }
                val actionBtn = actionHits.firstOrNull { it.first.contains(x, y) }
                when {
                    actionBtn != null -> mw?.sendAction(actionBtn.second)
                    !hitLyrics.isEmpty && hitLyrics.contains(x, y) -> {
                        lyricsOpen = !lyricsOpen
                        if (lyricsOpen) queueOpen = false
                        evaluate()
                    }
                    !hitOutput.isEmpty && hitOutput.contains(x, y) -> host.openOutputSwitcher()
                    !hitSleep.isEmpty && hitSleep.contains(x, y) -> host.cycleSleepTimer()
                    queueRow != null -> mw?.skipTo(queueRow.second)
                    hitPlay.contains(x, y) -> mw?.playPause()
                    hitPrev.contains(x, y) -> mw?.previous()
                    hitNext.contains(x, y) -> mw?.next()
                    hitQueueBtn.contains(x, y) -> {
                        if ((media?.queue ?: emptyList()).isNotEmpty()) {
                            queueOpen = !queueOpen
                            if (queueOpen) lyricsOpen = false
                            evaluate()
                        }
                    }
                    !hitBack15.isEmpty && hitBack15.contains(x, y) -> media?.let { mw?.seekTo(max(0L, it.currentPosition() - 15_000L)) }
                    !hitFwd15.isEmpty && hitFwd15.contains(x, y) -> media?.let { mw?.seekTo(it.currentPosition() + 15_000L) }
                    !hitCollapse.isEmpty && hitCollapse.contains(x, y) -> closeCard()
                    hitAppBtn.contains(x, y) || hitHeader.contains(x, y) -> {
                        closeCard()
                        mw?.openApp()
                    }
                    else -> Unit
                }
                buzz()
            }
            Kind.IDLE -> when {
                // Tapping the pet pokes it; the rest of the island works as usual.
                pet && petHit.contains(x, y) -> {
                    petPokeAt = now()
                    buzz()
                    invalidate()
                }
                idleShows == "weather" && weatherDetails && host.weather() != null && (media == null || !showMedia || x > centerX - loc[0]) -> openWeather()
                media != null && showMedia -> openCard(Kind.PLAYER)
                charging && batteryDetailsOn -> openCard(Kind.BATTERY_INFO)
            }
            Kind.HIDDEN -> Unit
        }
    }

    private fun setVolumeAt(x: Float) {
        volFrac = ((x - volX0) / max(1f, volX1 - volX0)).coerceIn(0f, 1f)
        val am = audioMgr ?: return
        val maxVol = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
        try {
            am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, (volFrac * maxVol).roundToInt(), 0)
        } catch (_: Exception) {
        }
    }

    private fun fracAt(x: Float) = ((x - barX0) / max(1f, barX1 - barX0)).coerceIn(0f, 1f)

    /** Touches arrive from the separate touch window, already in this view's coordinates. */
    fun handleTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> {
                if (isOwnCard(to.kind)) closeCard()
                return false
            }
            MotionEvent.ACTION_DOWN -> {
                if (bubTarget > 0f && !bubHit.isEmpty && bubHit.contains(e.x, e.y)) {
                    bubDown = true
                    return true
                }
                // A hidden idle island still listens over the camera (long-press for a quick note).
                val hiddenIdle = to.kind == Kind.IDLE && to.alpha <= 0f && (longPress != "none" || doubleTap != "none" || togglesDrawer)
                if (hiddenIdle) {
                    getLocationOnScreen(loc)
                    val w = pill(idleW)
                    tmp.set(centerX - w / 2 - loc[0], topY - loc[1], centerX + w / 2 - loc[0], topY + barH - loc[1])
                    tmp.inset(-dp(10f), -dp(10f))
                } else {
                    tmp.set(island)
                    tmp.inset(-dp(6f), -dp(6f))
                }
                if (!tmp.contains(e.x, e.y) || (to.alpha <= 0f && !hiddenIdle)) {
                    if (isOwnCard(to.kind)) closeCard()
                    return false
                }
                swipeDownX = e.rawX
                swipeDownY = e.rawY
                swipeFired = false
                if (pressSquish) {
                    pressTarget = if (isOwnCard(to.kind) || to.kind == Kind.NOTIF) 0.985f else 0.94f
                    invalidate()
                }
                if (to.kind == Kind.PLAYER && !animating) {
                    if (!hitVol.isEmpty && hitVol.contains(e.x, e.y)) {
                        volDragging = true
                        pressTarget = 1f
                        setVolumeAt(e.x)
                        bumpCollapse()
                        invalidate()
                        return true
                    }
                    if (hitBar.contains(e.x, e.y) && (media?.duration ?: 0L) > 0L) {
                        scrubbing = true
                        pressTarget = 1f
                        scrubFrac = fracAt(e.x)
                        bumpCollapse()
                        invalidate()
                        return true
                    }
                    pressed = when {
                        hitPlay.contains(e.x, e.y) -> Btn.PLAY
                        hitPrev.contains(e.x, e.y) -> Btn.PREV
                        hitNext.contains(e.x, e.y) -> Btn.NEXT
                        else -> Btn.NONE
                    }
                    if (pressed != Btn.NONE) {
                        pressTarget = 1f
                        invalidate()
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> if (bubDown) {
                return true
            } else if (!swipeFired && to.kind == Kind.IDLE && togglesDrawer &&
                e.rawY - swipeDownY > dp(28f) && abs(e.rawX - swipeDownX) < e.rawY - swipeDownY
            ) {
                // A slow drag down counts too, not just a quick flick.
                swipeFired = true
                pressTarget = 1f
                buzz()
                host.openToggles("")
                return true
            } else if (volDragging) {
                setVolumeAt(e.x)
                invalidate()
                return true
            } else if (scrubbing) {
                scrubFrac = fracAt(e.x)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (bubDown) {
                    bubDown = false
                    if (bubHit.contains(e.x, e.y)) bubbleTap()
                    return true
                }
                pressTarget = 1f
                invalidate()
                if (volDragging) {
                    setVolumeAt(e.x)
                    volDragging = false
                    bumpCollapse()
                    return true
                }
                if (scrubbing) {
                    scrubFrac = fracAt(e.x)
                    val d = media?.duration ?: 0L
                    if (d > 0) host.media()?.seekTo((d * scrubFrac).toLong())
                    scrubbing = false
                    bumpCollapse()
                    buzz()
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                bubDown = false
                volDragging = false
                scrubbing = false
                pressed = Btn.NONE
                pressTarget = 1f
                invalidate()
            }
        }
        val handled = gestures.onTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_UP && pressed != Btn.NONE) {
            pressed = Btn.NONE
            invalidate()
        }
        return handled
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        main.removeCallbacksAndMessages(null)
    }

    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

    companion object {
        val GREEN = 0xFF34C759.toInt()
        val ORANGE = 0xFFFF9F0A.toInt()
        val BLUE = 0xFF0A84FF.toInt()
        val RED = 0xFFFF453A.toInt()
        /** How much of the screen a pill may use right of the camera when the icons there can't be read. */
        private const val UNKNOWN_RIGHT = 0.18f
        private const val NEVER = Long.MAX_VALUE / 4
    }
}
