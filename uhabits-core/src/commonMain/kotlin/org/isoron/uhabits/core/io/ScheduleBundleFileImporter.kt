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

import me.tatarka.inject.annotations.Inject
import org.isoron.platform.io.UserFile
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.models.ModelFactory

/**
 * File-level adapter around [ScheduleBundleImporter] so that schedule bundles
 * can be imported through the same "Import data" flow as Loop DB backups,
 * Tickmate, HabitBull and Rewire files.
 */
@Inject
class ScheduleBundleFileImporter(
    private val habitList: HabitList,
    private val modelFactory: ModelFactory
) : AbstractImporter() {

    override suspend fun canHandle(file: UserFile): Boolean {
        return try {
            val text = readText(file)
            text.contains("\"format\"") && text.contains(SCHEDULE_BUNDLE_FORMAT)
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Outcome of the last bundle imported through this importer, so callers
     * can tell the user how many habits were created or updated.
     */
    var lastReport: ImportReport? = null
        private set

    override suspend fun importHabitsFromFile(file: UserFile) {
        lastReport = null
        lastReport = ScheduleBundleImporter(habitList, modelFactory).import(readText(file))
    }

    private suspend fun readText(file: UserFile): String = file.lines().joinToString("\n")
}
