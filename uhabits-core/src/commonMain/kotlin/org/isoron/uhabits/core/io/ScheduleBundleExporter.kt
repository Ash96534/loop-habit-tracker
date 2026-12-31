/*
 * Copyright (C) 2016-2025 Álinson Santos Xavier <git@axavier.org>
 *
 * This file is part of Loop Habit Tracker.
 *
 * Loop Habit Tracker is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or (at your
 * option) any later version.
 *
 * Loop Habit Tracker is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY
 * or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program. If not, see <http://www.gnu.org/licenses/>.
 */
package org.isoron.uhabits.core.io

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitList

/**
 * Exports the schedule definitions of all habits (archived ones included) as a
 * versioned JSON schedule bundle. History (entries, scores) is not included.
 */
class ScheduleBundleExporter(
    private val habitList: HabitList,
    private val json: Json = ScheduleBundleJson
) {
    fun export(exportedAt: String? = null): String = export(habitList.toList(), exportedAt)

    fun export(habits: List<Habit>, exportedAt: String? = null): String {
        val bundle = ScheduleBundle(
            exportedAt = exportedAt,
            habits = habits.map { it.toSchedule() }
        )
        return json.encodeToString(bundle)
    }
}
