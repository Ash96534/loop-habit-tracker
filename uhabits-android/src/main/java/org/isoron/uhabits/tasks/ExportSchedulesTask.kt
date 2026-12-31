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
package org.isoron.uhabits.tasks

import android.content.Context
import org.isoron.uhabits.core.io.ScheduleBundleExporter
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.tasks.Task
import org.isoron.uhabits.inject.AppContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ExportSchedulesTask(
    @param:AppContext private val context: Context,
    private val habitList: HabitList,
    private val listener: Listener
) : Task {
    private var filename: String? = null

    override suspend fun doInBackground() {
        filename = null
        filename = try {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val file = File(context.cacheDir, "loop-schedules-$stamp.json")
            file.writeText(ScheduleBundleExporter(habitList).export(exportedAt = utcNow()))
            file.absolutePath
        } catch (e: IOException) {
            null
        }
    }

    override fun onPostExecute() {
        listener.onExportSchedulesFinished(filename)
    }

    private fun utcNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    fun interface Listener {
        fun onExportSchedulesFinished(filename: String?)
    }
}
