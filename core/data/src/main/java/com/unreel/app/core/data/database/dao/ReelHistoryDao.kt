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
package com.unreel.app.core.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.unreel.app.core.data.database.model.ReelCountEntity
import com.unreel.app.core.model.BlockableApp
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ReelHistoryDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertIfMissing(entity: ReelCountEntity): Long

    @Query("UPDATE reel_history SET count = count + 1 WHERE date = :date AND app = :app")
    protected abstract suspend fun incrementExisting(date: LocalDate, app: BlockableApp): Int

    /** Adds one to the day's count, creating the row the first time. */
    @Transaction
    open suspend fun increment(date: LocalDate, app: BlockableApp) {
        if (incrementExisting(date, app) == 0) {
            insertIfMissing(ReelCountEntity(date = date, app = app, count = 1))
        }
    }

    @Query("SELECT * FROM reel_history WHERE date >= :fromDate ORDER BY date ASC")
    abstract fun observeFrom(fromDate: LocalDate): Flow<List<ReelCountEntity>>

    @Query("DELETE FROM reel_history")
    abstract suspend fun clear()
}
