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
package com.unreel.app.core.data.database.model

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.unreel.app.core.model.BlockOption
import com.unreel.app.core.model.BlockedHours
import com.unreel.app.core.model.BlockingConfig
import com.unreel.app.core.model.BlockingSettings
import com.unreel.app.core.model.IntervalUsage

/**
 * The single row that holds every user setting.
 */
@Entity(
    tableName = "user_settings",
    indices = [
        Index("id", unique = true),
    ],
)
@Immutable
data class UserSettingsEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: Int = 1, // Single row for settings
    @ColumnInfo(name = "active_block_option") val activeBlockOption: BlockOption,
    @ColumnInfo(name = "daily_limit") val dailyLimit: Long = 0L,
    @ColumnInfo(name = "interval_allowance") val intervalAllowance: Long = 0L,
    @ColumnInfo(name = "interval_length") val intervalLength: Long = 0L,
    @ColumnInfo(name = "interval_window_start_at") val intervalWindowStartAt: Long = 0L,
    @ColumnInfo(name = "interval_usage") val intervalUsage: Long = 0L,
    @ColumnInfo(name = "timer_overlay_enabled") val timerOverlayEnabled: Boolean = true,
    @ColumnInfo(name = "timer_overlay_x") val timerOverlayX: Int = 0,
    @ColumnInfo(name = "timer_overlay_y") val timerOverlayY: Int = 100,
    @ColumnInfo(name = "waiting_for_accessibility") val waitingForAccessibility: Boolean = false,
    @ColumnInfo(name = "has_seen_accessibility_explainer") val hasSeenAccessibilityExplainer: Boolean = false,
    @ColumnInfo(name = "pause_until_at") val pauseUntilAt: Long = 0L,
    @ColumnInfo(name = "first_launch_at", defaultValue = "0") val firstLaunchAt: Long = 0L,
    @ColumnInfo(name = "has_seen_review_prompt", defaultValue = "0") val hasSeenReviewPrompt: Boolean = false,
    @ColumnInfo(name = "review_prompt_attempt_count", defaultValue = "0") val reviewPromptAttemptCount: Int = 0,
    @ColumnInfo(name = "review_prompt_last_attempt_at", defaultValue = "0") val reviewPromptLastAttemptAt: Long = 0L,
    @ColumnInfo(name = "pause_duration_millis", defaultValue = "300000") val pauseDurationMillis: Long = 5 * 60 * 1000L,
    @ColumnInfo(name = "include_stories", defaultValue = "0") val includeStories: Boolean = false,
    @ColumnInfo(name = "except_reels_sent_by_dm", defaultValue = "0") val allowVideosSentByDm: Boolean = true,
    @ColumnInfo(name = "has_seen_background_setup", defaultValue = "0") val hasSeenBackgroundSetup: Boolean = false,
    @ColumnInfo(name = "blocked_hours", defaultValue = "0") val blockedHours: Long = 0L,
    @ColumnInfo(name = "hide_short_form_tabs", defaultValue = "1") val hideShortFormTabs: Boolean = true,
    @ColumnInfo(name = "reel_history_enabled", defaultValue = "1") val reelHistoryEnabled: Boolean = true,
    @ColumnInfo(name = "pause_countdown_seconds", defaultValue = "15") val pauseCountdownSeconds: Int = 15,
    @ColumnInfo(name = "max_pauses_per_day", defaultValue = "3") val maxPausesPerDay: Int = 3,
    @ColumnInfo(name = "pauses_used_day", defaultValue = "0") val pausesUsedDay: Long = 0L,
    @ColumnInfo(name = "pauses_used_count", defaultValue = "0") val pausesUsedCount: Int = 0,
)

fun UserSettingsEntity.toBlockingConfig(): BlockingConfig = BlockingConfig(
    activeOption = activeBlockOption,
    settings = BlockingSettings(
        dailyLimitMillis = dailyLimit,
        intervalAllowanceMillis = intervalAllowance,
        intervalLengthMillis = intervalLength,
        blockedHours = BlockedHours(blockedHours),
    ),
    intervalUsage = IntervalUsage(startMillis = intervalWindowStartAt, usageMillis = intervalUsage),
)
