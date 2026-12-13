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

import com.unreel.app.core.model.BlockableApp
import com.unreel.app.core.model.ReelCount
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HarderPauseModelsTest {

    @Test
    fun `unlimited pauses never reach the limit`() {
        val rules = PauseRules(countdownSeconds = 15, maxPerDay = 0, usedToday = 50)
        assertNull(rules.pausesLeft)
        assertFalse(rules.limitReached)
    }

    @Test
    fun `limit is reached once all daily pauses are used`() {
        assertEquals(1, PauseRules(maxPerDay = 3, usedToday = 2).pausesLeft)
        assertFalse(PauseRules(maxPerDay = 3, usedToday = 2).limitReached)
        assertTrue(PauseRules(maxPerDay = 3, usedToday = 3).limitReached)
        assertEquals(0, PauseRules(maxPerDay = 3, usedToday = 7).pausesLeft)
    }

    @Test
    fun `reel history fills missing days and sums apps`() {
        val today = LocalDate.of(2026, 12, 13)
        val counts = listOf(
            ReelCount(today.minusDays(2), BlockableApp.REELS, 4),
            ReelCount(today, BlockableApp.REELS, 5),
            ReelCount(today, BlockableApp.SHORTS, 8),
        )

        val history = buildReelHistory(today, dayCount = 7, counts = counts)

        assertEquals(7, history.days.size)
        assertEquals(today.minusDays(6), history.days.first().date)
        assertEquals(today, history.days.last().date)
        assertEquals(4, history.days[4].total)
        assertEquals(0, history.days[5].total)
        assertEquals(13, history.todayTotal)
        assertEquals(17, history.periodTotal)
        assertEquals(listOf(BlockableApp.SHORTS to 8, BlockableApp.REELS to 5), history.todayByApp)
    }
}
