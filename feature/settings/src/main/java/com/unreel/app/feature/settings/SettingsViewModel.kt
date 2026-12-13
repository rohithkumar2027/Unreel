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
package com.unreel.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unreel.app.core.repository.ReelHistoryStore
import com.unreel.app.core.repository.UserSettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userSettingsStore: UserSettingsStore,
    private val reelHistoryStore: ReelHistoryStore,
) : ViewModel() {

    private val baseState = combine(
        userSettingsStore.getPauseDuration(),
        userSettingsStore.getAllowVideosSentByDm(),
        userSettingsStore.getTimerOverlayEnabled(),
        userSettingsStore.getIncludeStories(),
        userSettingsStore.getHideShortFormTabs(),
    ) { pauseDurationMillis, allowVideosSentByDm, timerOverlayEnabled, includeStories, hideShortFormTabs ->
        SettingsUiState(
            pauseDurationMinutes = (pauseDurationMillis / 60_000L).toInt().coerceIn(1, 60),
            allowVideosSentByDm = allowVideosSentByDm,
            timerOverlayEnabled = timerOverlayEnabled,
            includeStories = includeStories,
            hideShortFormTabs = hideShortFormTabs,
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        baseState,
        userSettingsStore.getReelHistoryEnabled(),
        userSettingsStore.getPauseCountdownSeconds(),
        userSettingsStore.getMaxPausesPerDay(),
    ) { base, reelHistoryEnabled, pauseCountdownSeconds, maxPausesPerDay ->
        base.copy(
            reelHistoryEnabled = reelHistoryEnabled,
            pauseCountdownSeconds = pauseCountdownSeconds,
            maxPausesPerDay = maxPausesPerDay,
        )
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState(),
        )

    fun onIncludeStoriesChange(enabled: Boolean) {
        viewModelScope.launch {
            userSettingsStore.setIncludeStories(enabled)
        }
    }

    fun onReelHistoryEnabledChange(enabled: Boolean) {
        viewModelScope.launch { userSettingsStore.setReelHistoryEnabled(enabled) }
    }

    fun onClearReelHistory() {
        viewModelScope.launch { reelHistoryStore.clear() }
    }

    fun onPauseCountdownChange(seconds: Int) {
        viewModelScope.launch { userSettingsStore.setPauseCountdownSeconds(seconds) }
    }

    fun onMaxPausesPerDayChange(max: Int) {
        viewModelScope.launch { userSettingsStore.setMaxPausesPerDay(max) }
    }

    fun onHideShortFormTabsChange(hidden: Boolean) {
        viewModelScope.launch {
            userSettingsStore.setHideShortFormTabs(hidden)
        }
    }

    fun onPauseDurationChange(minutes: Int) {
        viewModelScope.launch {
            userSettingsStore.setPauseDuration(minutes * 60_000L)
        }
    }

    fun onAllowVideosSentByDmChange(checked: Boolean) {
        viewModelScope.launch {
            userSettingsStore.setAllowVideosSentByDm(checked)
        }
    }

    fun onTimerOverlayEnabledChange(checked: Boolean) {
        viewModelScope.launch {
            userSettingsStore.setTimerOverlayToggle(checked)
        }
    }
}

data class SettingsUiState(
    val includeStories: Boolean = false,
    val pauseDurationMinutes: Int = 5,
    val allowVideosSentByDm: Boolean = true,
    val timerOverlayEnabled: Boolean = true,
    val hideShortFormTabs: Boolean = true,
    val reelHistoryEnabled: Boolean = true,
    val pauseCountdownSeconds: Int = 15,
    val maxPausesPerDay: Int = 3,
)
