package com.emill21.nesos

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Looks at the system status bar (only the status bar) to find where its icons are,
 * so the island can stay in the empty space around the camera.
 */
class StatusBarScanner(private val svc: AccessibilityService) {

    data class Result(
        /** Right edge of the closest icon left of the camera (px), or 0. */
        val left: Int,
        /** Left edge of the closest icon right of the camera (px), or screen width. */
        val right: Int,
        val statusBarVisible: Boolean,
        val shadeOpen: Boolean,
        val icons: Int,
    )

    private val statusBarHeight: Int by lazy {
        val id = svc.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id > 0) svc.resources.getDimensionPixelSize(id) else (svc.resources.displayMetrics.density * 40).toInt()
    }

    /** Returns null when it can't tell (e.g. window access not available). */
    fun scan(camX: Int, screenW: Int, screenH: Int, locked: Boolean): Result? {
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
        val wr = Rect()
        val br = Rect()
        val sbH = statusBarHeight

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
            if (wr.top <= 0 && wr.height() <= sbH * 2 && wr.width() >= screenW / 2) {
                statusBar = true
                // Walk the status bar's views and note every icon/text near the camera.
                val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
                stack.addLast(root to 0)
                var visited = 0
                while (stack.isNotEmpty() && visited < 1500) {
                    val (node, depth) = stack.removeLast()
                    visited++
                    if (!node.isVisibleToUser) continue
                    val count = node.childCount
                    // Newer status bars group an icon's parts under one labelled view (and
                    // some draw icons without any child views), so a labelled group counts too.
                    val labelled = !node.text.isNullOrEmpty() || !node.contentDescription.isNullOrEmpty()
                    if (labelled && count > 0) {
                        node.getBoundsInScreen(br)
                        if (br.width() in 1..(screenW / 3) && br.height() > 0 && br.top <= sbH) {
                            icons++
                            when {
                                br.right <= camX -> left = maxOf(left, br.right)
                                br.left >= camX -> right = minOf(right, br.left)
                                else -> Unit
                            }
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
                    node.getBoundsInScreen(br)
                    if (br.width() <= 0 || br.height() <= 0) continue
                    if (br.top > sbH || br.width() > screenW / 3) continue
                    // Icons drawn by Compose show up as plain Views with no label, so a small,
                    // roughly icon-sized leaf counts too. Wide unlabelled leaves are empty areas.
                    if (br.height() < 4) continue
                    val cls = node.className?.toString() ?: ""
                    val meaningful = !node.text.isNullOrEmpty() || !node.contentDescription.isNullOrEmpty() ||
                        cls.endsWith("ImageView") || cls.endsWith("TextView") || br.width() <= sbH * 2
                    if (!meaningful) continue
                    icons++
                    when {
                        br.right <= camX -> left = maxOf(left, br.right)
                        br.left >= camX -> right = minOf(right, br.left)
                        else -> Unit // straddles the camera (cutout spacer) — ignore
                    }
                }
            } else if (wr.top <= 0 && wr.height() >= screenH * 0.6f && !locked) {
                // The notification shade / quick settings is pulled down.
                shade = true
            }
        }
        if (!sawSystemUi) return null
        return Result(left, right, statusBar, shade, icons)
    }
}
