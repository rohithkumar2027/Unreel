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
package com.unreel.app.feature.home.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.unreel.app.feature.home.R
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/**
 * "Take a breath" screen shown before a Pause starts. The Pause button only unlocks after
 * [seconds] have passed; leaving the app cancels it, so the wait can't be skipped by switching away.
 *
 * @param pausesLeft Pauses left today after this one, or null when unlimited.
 */
@Composable
fun PauseCountdownDialog(seconds: Int, pauseMinutes: Int, pausesLeft: Int?, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var remaining by remember { mutableIntStateOf(seconds) }

    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(1.seconds)
            remaining--
        }
    }
    // Waiting only counts while the user stays here.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { onDismiss() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pause_countdown_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.pause_countdown_message),
                    textAlign = TextAlign.Center,
                )
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { if (seconds > 0) remaining / seconds.toFloat() else 0f },
                        modifier = Modifier.size(72.dp),
                    )
                    Text(
                        text = remaining.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (pausesLeft != null) {
                    Text(
                        text = pluralStringResource(R.plurals.pause_left_after, pausesLeft, pausesLeft),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = remaining == 0) {
                Text(
                    if (remaining == 0) {
                        pluralStringResource(R.plurals.pause_for_minutes, pauseMinutes, pauseMinutes)
                    } else {
                        stringResource(R.string.pause_wait_seconds, remaining)
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.pause_never_mind)) }
        },
    )
}

/** Shown instead of pausing once all of today's pauses are used. */
@Composable
fun PauseLimitReachedDialog(maxPerDay: Int, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pause_limit_title)) },
        text = { Text(pluralStringResource(R.plurals.pause_limit_message, maxPerDay, maxPerDay)) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.pause_limit_ok)) }
        },
    )
}
