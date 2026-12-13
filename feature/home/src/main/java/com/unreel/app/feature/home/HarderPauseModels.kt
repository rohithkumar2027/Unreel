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
package com.unreel.app.feature.home

import androidx.compose.runtime.Immutable
import com.unreel.app.core.model.BlockableApp
import com.unreel.app.core.model.ReelCount
import java.time.LocalDate

/**
 * Rules that make Pause harder to reach for on impulse.
 *
 * @property countdownSeconds Seconds to wait on the "take a breath" screen before the pause starts; 0 skips it.
 * @property maxPerDay Pauses allowed per day; 0 means unlimited.
 * @property usedToday Pauses already used today.
 */
@Immutable
data class PauseRules(val countdownSeconds: Int = 0, val maxPerDay: Int = 0, val usedToday: Int = 0) {
    val isLimited: Boolean get() = maxPerDay > 0

    /** Pauses still available today, or null when unlimited. */
    val pausesLeft: Int? get() = if (isLimited) (maxPerDay - usedToday).coerceAtLeast(0) else null

    val limitReached: Boolean get() = pausesLeft == 0
}

/** Reels watched on one day. */
@Immutable
data class ReelHistoryDay(val date: LocalDate, val total: Int)

/**
 * Reel history shown on the home screen.
 *
 * @property days The last [days].size days, oldest first, ending today.
 * @property todayByApp Today's reels per app, most watched first.
 */
@Immutable
data class ReelHistoryUiState(val days: List<ReelHistoryDay>, val todayByApp: List<Pair<BlockableApp, Int>>) {
    val todayTotal: Int get() = days.lastOrNull()?.total ?: 0
    val periodTotal: Int get() = days.sumOf { it.total }
}

internal fun buildReelHistory(today: LocalDate, dayCount: Int, counts: List<ReelCount>): ReelHistoryUiState {
    val totals = counts.groupBy { it.date }.mapValues { (_, rows) -> rows.sumOf { it.count } }
    val days = (dayCount - 1 downTo 0).map { offset ->
        val date = today.minusDays(offset.toLong())
        ReelHistoryDay(date, totals[date] ?: 0)
    }
    val todayByApp = counts.filter { it.date == today && it.count > 0 }
        .groupBy { it.app }
        .map { (app, rows) -> app to rows.sumOf { it.count } }
        .sortedByDescending { it.second }
    return ReelHistoryUiState(days, todayByApp)
}
