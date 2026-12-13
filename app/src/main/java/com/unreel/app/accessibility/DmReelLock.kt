/*
 * Copyright (C) 2026 Scrolless
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.unreel.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.annotation.ChecksSdkIntAtLeast
import com.unreel.app.core.model.ResolvedBlockableApp
import com.unreel.app.ui.overlay.ContentCoverTarget
import com.unreel.app.ui.overlay.WindowAttachedContentOverlay
import kotlin.math.abs
import timber.log.Timber

/**
 * Lets the user watch a reel a friend sent in a DM during locked time, but only that one reel.
 *
 * While engaged, a transparent layer covers the reel player (above the reply bar) and swallows swipes,
 * so the user can't scroll on to suggested reels. Taps are not lost: each tap is passed to the button
 * under the finger (like, share, mute, back...) using an accessibility click.
 *
 * If the user still reaches another reel (for example by swiping from an uncovered edge), the service
 * sees the reel viewer scroll and sends the user back to the chat; see [isScrollAway].
 */
internal class DmReelLock(
    private val service: AccessibilityService,
    private val windowAttached: () -> Boolean,
) {
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private val useWindowAttachedCover
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && windowAttached()

    private val windowManager: WindowManager by lazy { service.getSystemService(WindowManager::class.java) }

    private var app: ResolvedBlockableApp? = null
    private var engagedAtMillis = 0L
    private var shownTarget: ContentCoverTarget? = null
    private var screenView: View? = null
    private var windowOverlay: WindowAttachedContentOverlay? = null

    val isEngaged: Boolean get() = app != null

    /** Starts locking the reel that is open in [reelApp]. Calling it again for the same app just repositions the layer. */
    fun engage(reelApp: ResolvedBlockableApp) {
        if (app != reelApp) {
            release()
            app = reelApp
            engagedAtMillis = SystemClock.uptimeMillis()
            Timber.i("DM reel lock engaged for %s", reelApp.packageId)
        }
        refresh()
    }

    /** Re-measures the reel player, e.g. after the keyboard opened or the layout changed. */
    fun refresh() {
        val reelApp = app ?: return
        val target = try {
            findLockTarget(reelApp)
        } catch (e: RuntimeException) {
            Timber.v(e, "Could not measure the DM reel")
            null
        }
        if (target == null) {
            removeLayer()
            return
        }
        showLayer(target)
    }

    /** Stops locking and removes the layer. */
    fun release() {
        if (app != null) Timber.i("DM reel lock released")
        app = null
        removeLayer()
    }

    /**
     * True when [scrolled] is the reel viewer itself (not e.g. the comments list), meaning the user moved
     * away from the friend's reel. Scrolls right after opening (the viewer settling on the reel) are ignored.
     */
    fun isScrollAway(scrolled: AccessibilityNodeInfo): Boolean {
        val reelApp = app ?: return false
        if (scrolled.packageName?.toString() != reelApp.packageId) return false
        if (SystemClock.uptimeMillis() - engagedAtMillis <= OPENING_GRACE_MS) return false
        val viewerId = reelApp.getViewId(REEL_VIEWER_ID)
        // ViewPager2 reports scrolls from its inner list, whose parent is the viewer.
        return scrolled.viewIdResourceName == viewerId || scrolled.parent?.viewIdResourceName == viewerId
    }

    private fun findLockTarget(reelApp: ResolvedBlockableApp): ContentCoverTarget? {
        val windows = service.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        for (window in windows) {
            val root = window.root ?: continue
            if (root.packageName?.toString() != reelApp.packageId) continue
            val pager = root.findAccessibilityNodeInfosByViewId(reelApp.getViewId(REEL_VIEWER_ID)).firstOrNull(::isOnScreen) ?: continue
            val pagerRect = pager.rect()
            // Keep the reply bar (and the keyboard above it) free so the user can still answer their friend.
            val replyTop = root.findAccessibilityNodeInfosByViewId(reelApp.getViewId(REPLY_BAR_ID))
                .firstOrNull(::isOnScreen)
                ?.rect()?.top
                ?.minus(dpToPx(REPLY_BAR_MARGIN_DP))
            val bottom = replyTop?.takeIf { it in (pagerRect.top + 1)..pagerRect.bottom } ?: pagerRect.bottom
            val bounds = ContentBounds(pagerRect.left, pagerRect.top, pagerRect.right, bottom)
            if (!bounds.isVisible) continue
            return if (useWindowAttachedCover) {
                ContentCoverTarget.Window(window.id, window.displayId, bounds)
            } else {
                ContentCoverTarget.Screen(bounds)
            }
        }
        return null
    }

    private fun showLayer(target: ContentCoverTarget) {
        val previous = shownTarget
        if (previous != null && (previous is ContentCoverTarget.Window) != (target is ContentCoverTarget.Window)) removeLayer()
        val current = shownTarget
        if (current == target) return

        when (target) {
            is ContentCoverTarget.Screen -> showScreenLayer(target)

            is ContentCoverTarget.Window -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
                val overlay = windowOverlay ?: WindowAttachedContentOverlay(service) { createTouchLayer(it) }.also {
                    windowOverlay = it
                }
                if (!overlay.show(target, current as? ContentCoverTarget.Window, refreshAttachment = current == null)) {
                    removeLayer()
                    return
                }
            }
        }
        shownTarget = target
    }

    @SuppressLint("RtlHardcoded")
    private fun showScreenLayer(target: ContentCoverTarget.Screen) {
        val bounds = target.bounds
        val params = WindowManager.LayoutParams(
            bounds.width,
            bounds.height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = bounds.left
            y = bounds.top
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setFitInsetsTypes(0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        try {
            val existing = screenView
            if (existing == null) {
                val view = createTouchLayer(service)
                windowManager.addView(view, params)
                screenView = view
            } else {
                windowManager.updateViewLayout(existing, params)
            }
        } catch (e: RuntimeException) {
            Timber.w(e, "Failed to show DM reel lock")
            screenView = null
        }
    }

    private fun removeLayer() {
        screenView?.let {
            try {
                windowManager.removeViewImmediate(it)
            } catch (e: RuntimeException) {
                Timber.w(e, "Failed to remove DM reel lock")
            }
        }
        screenView = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            windowOverlay?.hide()
        }
        windowOverlay = null
        shownTarget = null
    }

    /** Transparent view that eats swipes and turns taps / long presses into accessibility clicks. */
    @SuppressLint("ClickableViewAccessibility")
    private fun createTouchLayer(context: Context): View = View(context).apply {
        setBackgroundColor(Color.TRANSPARENT)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var downAt = 0L
        var moved = false
        setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    downAt = event.eventTime
                    moved = false
                }

                MotionEvent.ACTION_MOVE -> {
                    if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) moved = true
                }

                MotionEvent.ACTION_UP -> if (!moved) {
                    val longPress = event.eventTime - downAt >= ViewConfiguration.getLongPressTimeout()
                    forwardTap(event.x.toInt(), event.y.toInt(), longPress)
                }
            }
            true // Consume everything: the reel viewer never sees a swipe.
        }
    }

    /** Clicks the smallest clickable view of the reel under ([x], [y]), given relative to the layer. */
    private fun forwardTap(x: Int, y: Int, longPress: Boolean) {
        val target = shownTarget ?: return
        val reelApp = app ?: return
        val pointX = target.bounds.left + x
        val pointY = target.bounds.top + y
        try {
            val root = rootFor(target, reelApp) ?: return
            val node = findClickableAt(root, pointX, pointY, longPress) ?: return
            val action = if (longPress) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
            node.performAction(action)
        } catch (e: RuntimeException) {
            Timber.v(e, "Could not pass tap to the reel")
        }
    }

    private fun rootFor(target: ContentCoverTarget, reelApp: ResolvedBlockableApp): AccessibilityNodeInfo? =
        service.windows.firstOrNull { window ->
            window.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                (target !is ContentCoverTarget.Window || window.id == target.windowId) &&
                window.root?.packageName?.toString() == reelApp.packageId
        }?.root

    private fun findClickableAt(root: AccessibilityNodeInfo, x: Int, y: Int, longPress: Boolean): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = Long.MAX_VALUE
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES_SEARCHED) {
            val node = queue.removeFirst()
            visited++
            if (!node.isVisibleToUser) continue
            val rect = node.rect()
            if (!rect.contains(x, y)) continue
            val accepts = if (longPress) node.isLongClickable || node.isClickable else node.isClickable
            val area = rect.width().toLong() * rect.height()
            if (accepts && area in 1 until bestArea) {
                best = node
                bestArea = area
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::addLast)
        }
        return best
    }

    // The rectangle must use the same origin as the layer (window coordinates when attached to the app window).
    private fun AccessibilityNodeInfo.rect(): Rect = Rect().also {
        if (useWindowAttachedCover && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            getBoundsInWindow(it)
        } else {
            getBoundsInScreen(it)
        }
    }

    private fun isOnScreen(node: AccessibilityNodeInfo): Boolean {
        val rect = Rect().also(node::getBoundsInScreen)
        return node.isVisibleToUser && rect.width() > 0 && rect.height() > 0
    }

    private fun dpToPx(dp: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, service.resources.displayMetrics).toInt()

    private companion object {
        /** Instagram's full-screen reel viewer (the same view used to detect Reels). */
        const val REEL_VIEWER_ID = "clips_viewer_view_pager"

        /** The "Reply to …" box shown under a reel opened from a DM. */
        const val REPLY_BAR_ID = "reply_bar_edittext"
        const val REPLY_BAR_MARGIN_DP = 12f

        /** The reel viewer can settle with a small scroll right after it opens. */
        const val OPENING_GRACE_MS = 1_500L
        const val MAX_NODES_SEARCHED = 400
    }
}
