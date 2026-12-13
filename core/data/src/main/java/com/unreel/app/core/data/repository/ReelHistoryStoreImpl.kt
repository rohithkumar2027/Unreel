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
package com.unreel.app.core.data.repository

import com.unreel.app.core.data.database.dao.ReelHistoryDao
import com.unreel.app.core.data.database.model.toReelCount
import com.unreel.app.core.model.BlockableApp
import com.unreel.app.core.model.ReelCount
import com.unreel.app.core.repository.ReelHistoryStore
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReelHistoryStoreImpl @Inject constructor(private val reelHistoryDao: ReelHistoryDao) : ReelHistoryStore {
    override suspend fun recordReel(app: BlockableApp, date: LocalDate) = reelHistoryDao.increment(date, app)

    override fun observeCounts(fromDate: LocalDate): Flow<List<ReelCount>> =
        reelHistoryDao.observeFrom(fromDate).map { rows -> rows.map { it.toReelCount() } }

    override suspend fun clear() = reelHistoryDao.clear()
}
