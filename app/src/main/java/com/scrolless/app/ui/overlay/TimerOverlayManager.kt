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
package com.scrolless.app.ui.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.scrolless.app.core.model.IntervalUsage
import com.scrolless.app.designsystem.theme.timerOverlayBackgroundColor
import com.scrolless.app.designsystem.util.formatAsTime
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * The usage counter shown while watching Reels / Shorts.
 *
 * It is a small pill pinned to the top-centre of the screen, over the top of the reel, showing how many
 * reels have been watched today and the time used in the current day or interval:
 *
 * ```
 *        ( ● 13  ·  04:32 )
 * ```
 *
 * The pill ignores touches, so taps and swipes go straight through to the video underneath.
 * It uses Android Views instead of Compose to keep it light inside the accessibility service.
 */
class TimerOverlayManager @Inject constructor() {

    private var rootView: LinearLayout? = null
    private var countTextView: TextView? = null
    private var timerTextView: TextView? = null
    private var windowManager: WindowManager? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var wiggleAnimator: ObjectAnimator? = null
    private val enterAnimationRunnable = Runnable { startEnterAnimation() }

    private lateinit var serviceContext: Context
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var sessionStartTime = 0L
    private var usage = IntervalUsage.NOT_STARTED
    private var windowLengthMillis = 0L
    private var reelCount = 0
    private var timerJob: Job? = null
    private var exitAnimationJob: Job? = null

    fun attachServiceContext(context: Context) {
        serviceContext = context
        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    fun showDaily(sessionStartAt: Long, dailyUsageMillis: Long) {
        val zoneId = ZoneId.systemDefault()
        val currentDate = Instant.ofEpochMilli(sessionStartAt).atZone(zoneId).toLocalDate()
        val dayStartMillis = currentDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val nextDayStartMillis = currentDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        showOverlay(
            sessionStartAt = sessionStartAt,
            usage = IntervalUsage(dayStartMillis, dailyUsageMillis),
            windowLengthMillis = nextDayStartMillis - dayStartMillis,
        )
    }

    fun showInterval(sessionStartAt: Long, intervalUsage: IntervalUsage, intervalLengthMillis: Long) {
        showOverlay(sessionStartAt, intervalUsage, intervalLengthMillis)
    }

    /** Updates the number of reels / shorts watched today. Safe to call while the pill is hidden. */
    fun setReelCount(count: Int) {
        reelCount = count
        countTextView?.text = count.toString()
    }

    private fun showOverlay(sessionStartAt: Long, usage: IntervalUsage, windowLengthMillis: Long) {
        if (!::serviceContext.isInitialized) {
            Timber.w("Timer overlay requested before service context was attached")
            return
        }
        val wm = windowManager ?: return

        sessionStartTime = sessionStartAt
        this.usage = usage
        this.windowLengthMillis = windowLengthMillis

        val isNewView = rootView == null
        if (isNewView) createOverlayView()
        val view = rootView ?: return

        // New and reused pills start the session with the same text.
        stopOverlayAnimations(view)
        view.rotation = 0f
        view.translationY = 0f
        view.alpha = if (isNewView) 0f else 1f
        countTextView?.text = reelCount.toString()
        timerTextView?.text = displayedDurationAt(System.currentTimeMillis()).formatAsTime()

        try {
            if (isNewView) wm.addView(view, layoutParams)
            startTimer()
            if (isNewView) view.post(enterAnimationRunnable)
        } catch (e: Exception) {
            Timber.e(e, "Failed to show overlay")
            cleanupView()
        }
    }

    private fun createOverlayView() {
        val context = serviceContext
        val dotSize = dpToPx(10f)

        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COUNT_DOT_COLOR)
            }
        }
        countTextView = TextView(context).apply {
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            text = reelCount.toString()
        }
        val separator = TextView(context).apply {
            textSize = 16f
            setTextColor(SEPARATOR_COLOR)
            text = "·"
        }
        timerTextView = TextView(context).apply {
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }

        rootView = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val paddingH = dpToPx(16f)
            val paddingV = dpToPx(8f)
            setPadding(paddingH, paddingV, paddingH, paddingV)
            background = GradientDrawable().apply {
                setColor(timerOverlayBackgroundColor.toArgb())
                cornerRadius = dpToPx(24f).toFloat()
            }
            elevation = dpToPx(8f).toFloat()
            // Purely informational: screen readers should not stop on it while the user watches.
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS

            addView(dot, LinearLayout.LayoutParams(dotSize, dotSize).apply { marginEnd = dpToPx(8f) })
            addView(countTextView)
            addView(
                separator,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = dpToPx(8f)
                    marginEnd = dpToPx(8f)
                },
            )
            addView(timerTextView)
        }

        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // Not touchable: taps and swipes pass through to the reel below.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // Pinned to the top-centre of the reel, just below the status bar.
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = dpToPx(TOP_MARGIN_DP)
        }
    }

    fun hide(sessionStartAt: Long, sessionEndAt: Long) {
        Timber.d("Hiding overlay view")
        // A delayed exit from an older session must not hide the pill for a newer session.
        if (sessionStartTime != sessionStartAt) {
            Timber.v("Ignoring stale overlay hide for session=%d, current=%d", sessionStartAt, sessionStartTime)
            return
        }

        timerJob?.cancel()
        timerJob = null

        // Freeze at the actual exit time
        timerTextView?.text = displayedDurationAt(sessionEndAt).formatAsTime()

        startWiggleAnimation()

        exitAnimationJob?.cancel()
        exitAnimationJob = coroutineScope.launch {
            delay(SUMMARY_DISPLAY_DURATION_MS.milliseconds)
            startExitAnimation()
        }
    }

    /** Hide the pill when the video is covered, without leaving a summary on top of the blocker. */
    fun dismissImmediately() {
        cleanupView()
    }

    fun cleanup() {
        cleanupView()
        coroutineScope.cancel()
    }

    private fun cleanupView() {
        val view = rootView
        rootView = null // Repeated cleanup must not try to remove the same view twice.
        timerTextView = null
        countTextView = null

        stopOverlayAnimations(view)
        if (view != null) {
            try {
                view.visibility = View.GONE
                windowManager?.removeView(view)
            } catch (e: Exception) {
                Timber.e(e, "Failed to remove overlay")
            }
        }

        timerJob?.cancel()
        timerJob = null
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = coroutineScope.launch {
            while (true) {
                // showOverlay already displayed the current total.
                delay(1000.milliseconds)
                timerTextView?.text = displayedDurationAt(System.currentTimeMillis()).formatAsTime()
            }
        }
    }

    private fun stopOverlayAnimations(view: View?) {
        exitAnimationJob?.cancel()
        exitAnimationJob = null
        wiggleAnimator?.cancel()
        wiggleAnimator = null
        if (view == null) return
        view.removeCallbacks(enterAnimationRunnable)
        // Cancelling an exit animation also calls onAnimationEnd. Detach it before cancelling
        // so it cannot remove the pill we are about to reuse.
        view.animate().setListener(null)
        view.animate().cancel()
    }

    // Combine saved usage with this session, counting only the current day or interval.
    private fun displayedDurationAt(nowMillis: Long): Long = usage.plusSession(
        sessionStartMillis = sessionStartTime,
        sessionEndMillis = nowMillis,
        lengthMillis = windowLengthMillis,
    ).usageMillis

    private fun slideDistance(view: View): Float =
        ((view.height.takeIf { it > 0 } ?: view.measuredHeight) + dpToPx(TOP_MARGIN_DP)).toFloat().coerceAtLeast(1f)

    private fun startEnterAnimation() {
        val view = rootView ?: return
        view.translationY = -slideDistance(view)
        view.alpha = 0f

        view.animate()
            .translationY(0f)
            .alpha(1f)
            .setDuration(250)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun startExitAnimation() {
        val view = rootView ?: return
        view.animate()
            .translationY(-slideDistance(view))
            .alpha(0f)
            .setDuration(EXIT_ANIMATION_DURATION_MS)
            .setInterpolator(DecelerateInterpolator())
            .setListener(
                object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        cleanupView()
                    }
                },
            )
            .start()
    }

    private fun startWiggleAnimation() {
        val view = rootView ?: return
        // Draw attention to the final total before the pill disappears.
        wiggleAnimator?.cancel()
        wiggleAnimator = ObjectAnimator.ofFloat(view, View.ROTATION, 0f, 6f, -6f, 4f, -4f, 2f, -2f, 0f).apply {
            duration = 500
            start()
        }
    }

    private fun dpToPx(dp: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            serviceContext.resources.displayMetrics,
        ).toInt()
    }

    companion object {
        private const val EXIT_ANIMATION_DURATION_MS = 250L
        private const val SUMMARY_DISPLAY_DURATION_MS = 1200L
        private const val TOP_MARGIN_DP = 12f
        private const val COUNT_DOT_COLOR = 0xFFFF3B30.toInt()
        private const val SEPARATOR_COLOR = 0xB3FFFFFF.toInt()
    }
}
