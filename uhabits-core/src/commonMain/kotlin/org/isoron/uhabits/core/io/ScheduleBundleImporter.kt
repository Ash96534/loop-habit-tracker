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

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.isoron.uhabits.core.commands.CreateHabitCommand
import org.isoron.uhabits.core.commands.EditHabitCommand
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.models.ModelFactory

/**
 * Raised when a schedule bundle cannot be imported. The message is intended to
 * be shown to the user as-is (it always names the offending entry, if any).
 */
class ScheduleBundleException(message: String) : Exception(message)

data class ImportReport(
    val created: List<String>,
    val updated: List<String>
)

/**
 * Imports a schedule bundle produced by [ScheduleBundleExporter].
 *
 * Habits are matched by UUID: an existing habit gets its schedule-definition
 * fields (frequency, reminder, name, colour, target, ...) updated in place and
 * keeps its history, archive state and position; an unknown UUID creates a new
 * habit at the end of the list.
 *
 * The whole bundle is validated before anything is written, so a bad entry
 * leaves the habit list untouched.
 */
class ScheduleBundleImporter(
    private val habitList: HabitList,
    private val modelFactory: ModelFactory,
    private val json: Json = ScheduleBundleJson
) {
    fun import(text: String): ImportReport {
        val bundle = decode(text)
        validate(bundle)

        val created = ArrayList<String>()
        val updated = ArrayList<String>()

        for (schedule in bundle.habits) {
            val existing = habitList.getByUUID(schedule.uuid)
            if (existing == null) {
                val habit = modelFactory.buildHabit()
                habit.applySchedule(schedule)
                habit.isArchived = schedule.archived
                habit.position = habitList.size()
                CreateHabitCommand(modelFactory, habitList, habit).run()
                created.add(schedule.name)
            } else {
                val modified = modelFactory.buildHabit()
                modified.copyFrom(existing)
                modified.applySchedule(schedule)
                EditHabitCommand(habitList, existing.id!!, modified).run()
                updated.add(schedule.name)
            }
        }

        return ImportReport(created = created, updated = updated)
    }

    private fun decode(text: String): ScheduleBundle {
        val bundle = try {
            json.decodeFromString<ScheduleBundle>(text.trimStart('\uFEFF'))
        } catch (e: SerializationException) {
            throw ScheduleBundleException("Not a valid schedule bundle: ${e.message}")
        } catch (e: IllegalArgumentException) {
            throw ScheduleBundleException("Not a valid schedule bundle: ${e.message}")
        }
        if (bundle.format != SCHEDULE_BUNDLE_FORMAT) {
            throw ScheduleBundleException(
                "Not a schedule bundle: expected format \"$SCHEDULE_BUNDLE_FORMAT\" " +
                    "but found \"${bundle.format}\""
            )
        }
        if (bundle.version > SCHEDULE_BUNDLE_VERSION) {
            throw ScheduleBundleException(
                "Bundle version ${bundle.version} was made by a newer version of the app " +
                    "(this build understands up to version $SCHEDULE_BUNDLE_VERSION)"
            )
        }
        if (bundle.version < 1) {
            throw ScheduleBundleException("Unsupported bundle version ${bundle.version}")
        }
        return bundle
    }

    private fun validate(bundle: ScheduleBundle) {
        val seen = HashSet<String>()
        bundle.habits.forEachIndexed { index, s ->
            val where = "Habit #${index + 1}" + if (s.name.isNotBlank()) " (${s.name})" else ""
            if (s.uuid.isBlank()) throw ScheduleBundleException("$where has no uuid")
            if (!seen.add(s.uuid)) throw ScheduleBundleException("$where has a duplicate uuid")
            if (s.name.isBlank()) throw ScheduleBundleException("$where has an empty name")
            if (s.color.index !in 0..19) {
                throw ScheduleBundleException("$where has an invalid colour index ${s.color.index}")
            }
            if (s.type != HABIT_TYPE_YES_NO && s.type != HABIT_TYPE_NUMERICAL) {
                throw ScheduleBundleException("$where has an unknown habit type \"${s.type}\"")
            }
            if (s.target.type != TARGET_AT_LEAST && s.target.type != TARGET_AT_MOST) {
                throw ScheduleBundleException("$where has an unknown target type \"${s.target.type}\"")
            }
            if (s.target.value < 0.0 || s.target.value.isNaN() || s.target.value.isInfinite()) {
                throw ScheduleBundleException("$where has an invalid target value ${s.target.value}")
            }
            val f = s.frequency
            // numerator 0 is rejected: Habit.recompute() cannot schedule a
            // habit that is never due (it crashes recomputeFrom)
            if (f.denominator < 1 || f.numerator < 1 || f.numerator > f.denominator) {
                throw ScheduleBundleException(
                    "$where has an invalid frequency ${f.numerator}/${f.denominator}"
                )
            }
            s.reminder?.let { r ->
                if (r.hour !in 0..23 || r.minute !in 0..59 || r.days !in 0..127) {
                    throw ScheduleBundleException(
                        "$where has an invalid reminder ${r.hour}:${r.minute} (days=${r.days})"
                    )
                }
            }
        }
    }
}
