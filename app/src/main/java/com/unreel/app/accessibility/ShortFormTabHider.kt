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
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.annotation.ChecksSdkIntAtLeast
import com.unreel.app.core.model.BlockableApp
import com.unreel.app.core.model.ResolvedBlockableApp
import com.unreel.app.ui.overlay.ContentCoverTarget
import com.unreel.app.ui.overlay.WindowAttachedContentOverlay
import timber.log.Timber

/**
 * Hides the Reels / Shorts entry point (the bottom navigation tab) inside supported apps, so the
 * short-form feed looks like it does not exist in the app at all.
 *
 * Android does not let one app change another app's layout, so the tab is hidden by drawing an
 * opaque patch in the navigation bar's colour exactly over the tab button. The patch also swallows
 * taps, so the hidden tab can't be opened by accident. The user can turn this off in Settings to
 * show the tabs again.
 *
 * On Android 14+ the patch is attached to the app's own window, so it moves together with the app
 * during animations and app switching. Older versions use a screen overlay that is removed as soon
 * as the app leaves the foreground.
 */
internal class ShortFormTabHider(
    private val service: AccessibilityService,
    private val windowAttached: () -> Boolean,
) {
    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private val useWindowAttachedCover
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && windowAttached()

    private val windowManager: WindowManager by lazy { service.getSystemService(WindowManager::class.java) }

    /** Whether the user wants the tabs hidden (Settings toggle). */
    var enabled: Boolean = true
        set(value) {
            field = value
            if (!value) hide()
        }

    private var shownTarget: ContentCoverTarget? = null
    private var shownColor: Int? = null
    private var screenView: View? = null
    private var windowOverlay: WindowAttachedContentOverlay? = null
    private var lastPackage: String? = null
    private var lastFound: FoundTab? = null
    private var lastApp: ResolvedBlockableApp? = null

    /** Navigation bar colours read from the screen, per app and light/dark mode. */
    private val sampledColors = mutableMapOf<String, Int>()
    private var lastSampleAtMillis = 0L
    private var sampleInFlight = false

    /** A tab cover position plus the tab's rectangle on the screen (used to read the bar colour next to it). */
    private data class FoundTab(val target: ContentCoverTarget, val screenRect: Rect, val displayId: Int)

    /**
     * Re-checks the screen of [foregroundApp] and places (or removes) the patch over its short-form tab.
     * Call this on every accessibility event; unchanged positions are ignored cheaply.
     */
    fun update(foregroundApp: ResolvedBlockableApp?) {
        val rule = foregroundApp?.let { TAB_RULES[it.app] }
        if (!enabled || foregroundApp == null || rule == null) {
            lastPackage = foregroundApp?.packageId
            hide()
            return
        }
        // Coming back to the app (e.g. from Recents) can give it a new drawing surface; reattach once.
        val appReentered = lastPackage != foregroundApp.packageId
        lastPackage = foregroundApp.packageId

        val found = try {
            findTabTarget(foregroundApp, rule)
        } catch (e: RuntimeException) {
            // Nodes can go stale between the lookup and reading their bounds.
            Timber.v(e, "Could not read the short-form tab")
            null
        }
        if (found == null) {
            hide()
            return
        }
        lastFound = found
        lastApp = foregroundApp
        show(found.target, colorFor(foregroundApp), refreshAttachment = appReentered)
        sampleBarColorIfDue(foregroundApp, found)
    }

    /** Removes the patch, e.g. when the app is closed, the screen turns off, or the setting is turned off. */
    fun hide() {
        lastFound = null
        removePatch()
    }

    private fun removePatch() {
        screenView?.let {
            try {
                windowManager.removeViewImmediate(it)
            } catch (e: RuntimeException) {
                Timber.w(e, "Failed to remove tab cover")
            }
        }
        screenView = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            windowOverlay?.hide()
        }
        windowOverlay = null
        shownTarget = null
        shownColor = null
    }

    private fun show(target: ContentCoverTarget, color: Int, refreshAttachment: Boolean) {
        // A new colour (theme change) or a different overlay type needs a fresh view.
        val previous = shownTarget
        if (shownColor != color || (previous != null && (previous is ContentCoverTarget.Window) != (target is ContentCoverTarget.Window))) {
            removePatch()
        }
        val current = shownTarget
        if (current == target && !refreshAttachment) return

        when (target) {
            is ContentCoverTarget.Screen -> showScreenCover(target, color)

            is ContentCoverTarget.Window -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
                val overlay = windowOverlay ?: WindowAttachedContentOverlay(service) { createCoverView(it, color) }.also {
                    windowOverlay = it
                }
                if (!overlay.show(target, current as? ContentCoverTarget.Window, refreshAttachment || current == null)) {
                    removePatch()
                    return
                }
            }
        }
        shownTarget = target
        shownColor = color
    }

    @SuppressLint("RtlHardcoded")
    private fun showScreenCover(target: ContentCoverTarget.Screen, color: Int) {
        val bounds = target.bounds
        val params = WindowManager.LayoutParams(
            bounds.width,
            bounds.height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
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
                val view = createCoverView(service, color)
                windowManager.addView(view, params)
                screenView = view
            } else {
                windowManager.updateViewLayout(existing, params)
            }
        } catch (e: RuntimeException) {
            Timber.w(e, "Failed to show tab cover")
            screenView = null
        }
    }

    /** A plain patch in the navigation bar colour that eats taps so the tab cannot be opened. */
    private fun createCoverView(context: Context, color: Int): View = View(context).apply {
        setBackgroundColor(color)
        isClickable = true
        isLongClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        setOnClickListener { }
        setOnLongClickListener { true }
    }

    /** Looks through the app's visible windows for its short-form tab button. */
    private fun findTabTarget(app: ResolvedBlockableApp, rule: TabRule): FoundTab? {
        val windows = service.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        for (window in windows) {
            val root = window.root ?: continue
            if (root.packageName?.toString() != app.packageId) continue
            val windowBounds = Rect().also(window::getBoundsInScreen)
            val tab = findTabNode(root, app, rule, windowBounds) ?: continue
            val bounds = tab.boundsFor(useWindowAttachedCover)
            if (!bounds.isVisible) continue
            val target = if (useWindowAttachedCover) {
                ContentCoverTarget.Window(window.id, window.displayId, bounds)
            } else {
                ContentCoverTarget.Screen(bounds)
            }
            val displayId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) window.displayId else Display.DEFAULT_DISPLAY
            return FoundTab(target, Rect().also(tab::getBoundsInScreen), displayId)
        }
        return null
    }

    private fun findTabNode(root: AccessibilityNodeInfo, app: ResolvedBlockableApp, rule: TabRule, windowBounds: Rect): AccessibilityNodeInfo? {
        // 1. Stable view IDs of the tab itself.
        rule.tabViewIds.forEach { id ->
            root.findAccessibilityNodeInfosByViewId(app.getViewId(id)).firstOrNull(::isOnScreen)?.let { return it }
        }

        // 2. Inside a known navigation bar, the item labelled like the tab.
        rule.navBarViewIds.forEach { id ->
            root.findAccessibilityNodeInfosByViewId(app.getViewId(id)).filter(::isOnScreen).forEach { bar ->
                bar.findLabelled(rule.labels)?.let { return it }
            }
        }

        // 3. Fallback: a button labelled exactly like the tab, sitting in the bottom navigation area.
        val navAreaTop = windowBounds.bottom - (windowBounds.height() * NAV_AREA_HEIGHT_FRACTION).toInt()
        return root.findLabelled(rule.labels) { node ->
            val rect = Rect().also(node::getBoundsInScreen)
            rect.top >= navAreaTop && rect.height() <= windowBounds.height() * NAV_AREA_HEIGHT_FRACTION
        }
    }

    /** Finds a node whose text or description is exactly one of [labels], returned as its clickable tab button. */
    private fun AccessibilityNodeInfo.findLabelled(
        labels: Set<String>,
        accept: (AccessibilityNodeInfo) -> Boolean = { true },
    ): AccessibilityNodeInfo? = labels.asSequence()
        .flatMap { label -> findAccessibilityNodeInfosByText(label).asSequence().map { label to it } }
        .filter { (label, node) -> node.isLabelled(label) && isOnScreen(node) }
        .map { (_, node) -> node.clickableSelfOrAncestor() }
        .firstOrNull { isOnScreen(it) && accept(it) }

    private fun AccessibilityNodeInfo.isLabelled(label: String): Boolean {
        val description = contentDescription?.toString()?.trim()
        val text = text?.toString()?.trim()
        // Instagram/YouTube describe tabs as e.g. "Reels" or "Shorts"; allow a trailing state like "Reels, Tab 4 of 5".
        return listOfNotNull(description, text).any { it.equals(label, ignoreCase = true) || it.startsWith("$label,", ignoreCase = true) }
    }

    /** The tab's label usually sits inside the clickable button; cover the whole button. */
    private fun AccessibilityNodeInfo.clickableSelfOrAncestor(): AccessibilityNodeInfo {
        var node: AccessibilityNodeInfo? = this
        var depth = 0
        while (node != null && depth < MAX_ANCESTOR_DEPTH) {
            if (node.isClickable) return node
            node = node.parent
            depth++
        }
        return this
    }

    private fun isOnScreen(node: AccessibilityNodeInfo): Boolean {
        val rect = Rect().also(node::getBoundsInScreen)
        return node.isVisibleToUser && rect.width() > 0 && rect.height() > 0
    }

    // The rectangle must use the same origin as the overlay that draws it.
    private fun AccessibilityNodeInfo.boundsFor(inWindow: Boolean): ContentBounds {
        val rect = Rect()
        if (inWindow && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            getBoundsInWindow(rect)
        } else {
            getBoundsInScreen(rect)
        }
        return ContentBounds(rect.left, rect.top, rect.right, rect.bottom)
    }

    private fun isNightMode(): Boolean =
        (service.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun colorKey(app: ResolvedBlockableApp): String = "${app.packageId}:${isNightMode()}"

    /**
     * The patch colour: the real bar colour read from the screen when available (Android 11+),
     * otherwise a guess from the system light/dark theme, which the apps follow by default.
     */
    private fun colorFor(app: ResolvedBlockableApp): Int = sampledColors[colorKey(app)] ?: guessedColor(app.app)

    private fun guessedColor(app: BlockableApp): Int {
        val night = isNightMode()
        return when (app) {
            BlockableApp.SHORTS -> if (night) YOUTUBE_DARK else LIGHT
            else -> if (night) INSTAGRAM_DARK else LIGHT
        }
    }

    /**
     * Reads the navigation bar colour right next to the hidden tab from a screenshot, so the patch matches even
     * when the app uses its own theme. The screenshot is only read in memory for those few pixels; it is never
     * saved or sent anywhere. Re-checked now and then to follow theme changes.
     */
    private fun sampleBarColorIfDue(app: ResolvedBlockableApp, found: FoundTab) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || sampleInFlight) return
        val now = SystemClock.uptimeMillis()
        val known = sampledColors.containsKey(colorKey(app))
        if (now - lastSampleAtMillis < if (known) RESAMPLE_INTERVAL_MS else MIN_SAMPLE_INTERVAL_MS) return
        lastSampleAtMillis = now
        sampleInFlight = true
        val key = colorKey(app)
        val rect = Rect(found.screenRect)
        try {
            service.takeScreenshot(
                found.displayId,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        sampleInFlight = false
                        val color = readBarColor(screenshot, rect) ?: return
                        if (sampledColors[key] != color) {
                            sampledColors[key] = color
                            // Repaint the patch with the real colour if it is still showing this app's tab.
                            val tab = lastFound
                            val shownApp = lastApp
                            if (enabled && tab != null && shownApp != null && colorKey(shownApp) == key) {
                                show(tab.target, color, refreshAttachment = false)
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        sampleInFlight = false
                        Timber.v("Tab colour screenshot failed: %d", errorCode)
                    }
                },
            )
        } catch (e: RuntimeException) {
            sampleInFlight = false
            Timber.w(e, "Could not request tab colour screenshot")
        }
    }

    /** Most common colour just outside the tab's left and right edges (the bar background between buttons). */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun readBarColor(screenshot: AccessibilityService.ScreenshotResult, tab: Rect): Int? {
        val buffer = screenshot.hardwareBuffer
        try {
            val hardware = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace) ?: return null
            val bitmap = hardware.copy(Bitmap.Config.ARGB_8888, false)
            hardware.recycle()
            try {
                val offset = SAMPLE_OFFSET_PX
                val points = listOf(
                    tab.left - offset to tab.centerY(),
                    tab.right + offset to tab.centerY(),
                    tab.left - offset to tab.top + offset,
                    tab.right + offset to tab.top + offset,
                    tab.left - offset to tab.bottom - offset,
                    tab.right + offset to tab.bottom - offset,
                ).filter { (x, y) -> x in 0 until bitmap.width && y in 0 until bitmap.height }
                if (points.isEmpty()) return null
                return points.map { (x, y) -> bitmap.getPixel(x, y) or OPAQUE }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
            } finally {
                bitmap.recycle()
            }
        } finally {
            buffer.close()
        }
    }

    /**
     * How to find an app's short-form tab.
     *
     * @property tabViewIds View IDs (without package) of the tab button itself.
     * @property navBarViewIds View IDs of the bottom navigation bar that contains the tab.
     * @property labels Accessibility labels of the tab, used inside the nav bar or as a bottom-area fallback.
     */
    private data class TabRule(
        val tabViewIds: List<String> = emptyList(),
        val navBarViewIds: List<String> = emptyList(),
        val labels: Set<String>,
    )

    private companion object {
        val TAB_RULES = mapOf(
            BlockableApp.REELS to TabRule(
                tabViewIds = listOf("clips_tab"),
                navBarViewIds = listOf("tab_bar"),
                labels = setOf("Reels"),
            ),
            BlockableApp.SHORTS to TabRule(
                navBarViewIds = listOf("pivot_bar"),
                labels = setOf("Shorts"),
            ),
        )

        /** Bottom part of the window where a navigation bar can be. */
        const val NAV_AREA_HEIGHT_FRACTION = 0.12f
        const val MAX_ANCESTOR_DEPTH = 4

        /** How often a known bar colour is re-checked (to follow theme changes), and the minimum gap between tries. */
        const val RESAMPLE_INTERVAL_MS = 15_000L
        const val MIN_SAMPLE_INTERVAL_MS = 1_000L

        /** How far outside the tab's edge the bar colour is read. */
        const val SAMPLE_OFFSET_PX = 4
        const val OPAQUE = 0xFF000000.toInt()

        const val LIGHT = 0xFFFFFFFF.toInt()
        const val INSTAGRAM_DARK = 0xFF000000.toInt()
        const val YOUTUBE_DARK = 0xFF0F0F0F.toInt()
    }
}
