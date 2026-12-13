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
import com.unreel.app.core.model.BlockableApp
import com.unreel.app.core.model.ReelCount
import java.time.LocalDate

/** One row per day and app with the number of reels watched. */
@Entity(tableName = "reel_history", primaryKeys = ["date", "app"])
@Immutable
data class ReelCountEntity(
    @ColumnInfo(name = "date") val date: LocalDate,
    @ColumnInfo(name = "app") val app: BlockableApp,
    @ColumnInfo(name = "count") val count: Int,
)

fun ReelCountEntity.toReelCount(): ReelCount = ReelCount(date = date, app = app, count = count)
