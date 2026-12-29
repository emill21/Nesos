package com.emill21.nesos

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Remembers where the icons on the right begin. There is always something there (at least the battery),
 * so seeing nothing means it couldn't be read, not that the space is free.
 */
class RightEdge {
    private var known = -1
    private var freer = -1

    /** True when the last look needs a second one to be believed. */
    var unsure = false
        private set

    fun reset() {
        known = -1
        freer = -1
        unsure = false
    }

    /** Takes one look at the status bar and returns the edge to use, or MAX_VALUE if it isn't known. */
    fun feed(seen: Int?, visible: Boolean): Int {
        unsure = false
        if (!visible) return Int.MAX_VALUE
        if (seen == null) return if (known >= 0) known else Int.MAX_VALUE
        // Icons blink out for a moment while the status bar rearranges itself, so more
        // space has to be seen twice. Less space counts right away.
        if (known >= 0 && seen > known + 2 && kotlin.math.abs(seen - freer) > 2) {
            freer = seen
            unsure = true
            return known
        }
        known = seen
        freer = -1
        return known
    }
}

/**
 * Looks at the system status bar (only the status bar) to find where its icons are,
 * so the island can stay in the empty space around the camera.
 */
class StatusBarScanner(private val svc: AccessibilityService) {

    data class Result(
        /** Right edge of the closest icon left of the camera (px), or 0. */
        val left: Int,
        /** Left edge of the closest icon right of the camera (px), or null if none could be seen there. */
        val right: Int?,
        val statusBarVisible: Boolean,
        val shadeOpen: Boolean,
        val icons: Int,
        /** How far the notification shade is pulled down, 0 to 1. */
        val shadeFraction: Float = 0f,
    )

    private companion object {
        val ICON_BOXES = setOf("system_icons", "statusIcons", "battery")
    }

    private val statusBarHeight: Int by lazy {
        val id = svc.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id > 0) svc.resources.getDimensionPixelSize(id) else (svc.resources.displayMetrics.density * 40).toInt()
    }

    /** Returns null when it can't tell (e.g. window access not available). */
    fun scan(camX: Int, holeHalf: Int, screenW: Int, screenH: Int, locked: Boolean): Result? {
        val windows: List<AccessibilityWindowInfo> = try {
            svc.windows
        } catch (_: Exception) {
            return null
        }
        if (windows.isEmpty()) return null

        var left = 0
        var right = screenW
        var sawSystemUi = false
        var statusBar = false
        var shade = false
        var icons = 0
        var shadeBottom = 0
        val wr = Rect()
        val br = Rect()
        val sbH = statusBarHeight
        val dp = svc.resources.displayMetrics.density

        for (w in windows) {
            if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            val root = try {
                w.root
            } catch (_: Exception) {
                null
            } ?: continue
            if (root.packageName?.toString() != "com.android.systemui") continue
            sawSystemUi = true
            w.getBoundsInScreen(wr)
            if (wr.top > 0 || wr.width() < screenW / 2) continue
            // Newer Android versions can put the status bar inside a taller window, so look at
            // any top system window and only at what's inside the status bar's height.
            val tall = wr.height() >= screenH * 0.6f
            var found = 0
            var below = 0
            val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
            stack.addLast(root to 0)
            var visited = 0
            while (stack.isNotEmpty() && visited < 1500) {
                val (node, depth) = stack.removeLast()
                visited++
                if (!node.isVisibleToUser) continue
                node.getBoundsInScreen(br)
                if (br.top > sbH * 3) {
                    // Content well below the status bar: the shade is pulled down.
                    if (br.width() > 0 && br.height() > 0) {
                        below++
                        if (tall) shadeBottom = maxOf(shadeBottom, br.bottom)
                    }
                    continue
                }
                val count = node.childCount
                // The box around the right-hand icons. Newer status bars don't report every icon inside
                // it, but the box itself is as wide as all of them together.
                if (br.height() > 0 && br.top <= sbH && br.bottom <= sbH * 2 && br.width() > 0 && br.right >= screenW - 48 * dp) {
                    val id = node.viewIdResourceName?.substringAfterLast('/') ?: ""
                    // A box that starts right beside the camera is the whole half of the bar, icons or not.
                    val room = if (id in ICON_BOXES) 14 else 40
                    if (br.left >= camX + holeHalf + room * dp) {
                        found++
                        right = minOf(right, br.left)
                    }
                }
                // Newer status bars group an icon's parts under one labelled view (and
                // some draw icons without any child views), so a labelled group counts too.
                val labelled = !node.text.isNullOrEmpty() || !node.contentDescription.isNullOrEmpty()
                if (labelled && count > 0 && br.width() in 1..(screenW / 3) && br.height() > 0 && br.top <= sbH && br.bottom <= sbH * 2) {
                    found++
                    when {
                        br.right <= camX -> left = maxOf(left, br.right)
                        br.left >= camX -> right = minOf(right, br.left)
                        else -> Unit
                    }
                }
                if (count > 0 && depth < 24) {
                    for (k in 0 until count) {
                        val ch = try {
                            node.getChild(k)
                        } catch (_: Exception) {
                            null
                        } ?: continue
                        stack.addLast(ch to depth + 1)
                    }
                    continue
                }
                if (br.width() <= 0 || br.height() <= 0) continue
                if (br.top > sbH || br.bottom > sbH * 2 || br.width() > screenW / 3) continue
                // Icons drawn by Compose show up as plain Views with no label, so a small,
                // roughly icon-sized leaf counts too. Wide unlabelled leaves are empty areas.
                if (br.height() < 4) continue
                val cls = node.className?.toString() ?: ""
                val meaningful = labelled || cls.endsWith("ImageView") || cls.endsWith("TextView") || br.width() <= sbH * 2
                if (!meaningful) continue
                found++
                when {
                    br.right <= camX -> left = maxOf(left, br.right)
                    br.left >= camX -> right = minOf(right, br.left)
                    else -> Unit // straddles the camera (cutout spacer) — ignore
                }
            }
            icons += found
            if (!tall || found > 0 || below == 0) statusBar = true
            // Only call the shade open once it is about halfway down; until then the island just eases with it.
            if (tall && below > 6 && !locked && shadeBottom > screenH * 0.45f) shade = true
        }
        if (!sawSystemUi) return null
        val fraction = if (locked || shadeBottom <= statusBarHeight * 3) 0f
        else ((shadeBottom - statusBarHeight * 3).toFloat() / (screenH * 0.45f - statusBarHeight * 3)).coerceIn(0f, 1f)
        return Result(left, right.takeIf { it < screenW }, statusBar, shade, icons, fraction)
    }
}
