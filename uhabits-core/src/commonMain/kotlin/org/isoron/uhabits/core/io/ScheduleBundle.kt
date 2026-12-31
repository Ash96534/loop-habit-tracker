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

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.isoron.uhabits.core.models.Frequency
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitType
import org.isoron.uhabits.core.models.NumericalHabitType
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.models.Reminder
import org.isoron.uhabits.core.models.WeekdayList

const val SCHEDULE_BUNDLE_FORMAT = "loop-schedule-bundle"
const val SCHEDULE_BUNDLE_VERSION = 1

const val HABIT_TYPE_YES_NO = "yes_no"
const val HABIT_TYPE_NUMERICAL = "numerical"

const val TARGET_AT_LEAST = "at_least"
const val TARGET_AT_MOST = "at_most"

/**
 * The single JSON codec used for schedule bundles: tolerant of unknown fields
 * (forward-compatible readers), defaults written out so that `format` and
 * `version` are always present, and human-readable.
 */
val ScheduleBundleJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
}

@Serializable
data class FrequencyDto(
    val numerator: Int,
    val denominator: Int
)

@Serializable
data class ReminderDto(
    val hour: Int,
    val minute: Int,
    val days: Int
)

@Serializable
data class ColorDto(
    val index: Int,
    val hex: String? = null
)

@Serializable
data class TargetDto(
    val type: String = TARGET_AT_LEAST,
    val value: Double = 0.0,
    val unit: String = ""
)

@Serializable
data class HabitSchedule(
    val uuid: String,
    val name: String,
    val question: String = "",
    val description: String = "",
    val category: String = "",
    val color: ColorDto = ColorDto(index = 8),
    val type: String = HABIT_TYPE_YES_NO,
    val target: TargetDto = TargetDto(),
    val frequency: FrequencyDto = FrequencyDto(numerator = 1, denominator = 1),
    val reminder: ReminderDto? = null,
    val archived: Boolean = false
)

@Serializable
data class ScheduleBundle(
    val format: String = SCHEDULE_BUNDLE_FORMAT,
    val version: Int = SCHEDULE_BUNDLE_VERSION,
    val exportedAt: String? = null,
    val habits: List<HabitSchedule> = emptyList()
)

fun Habit.toSchedule(): HabitSchedule = HabitSchedule(
    uuid = uuid ?: "",
    name = name,
    question = question,
    description = description,
    category = category,
    color = ColorDto(
        index = color.paletteIndex,
        hex = color.toCsvColor()
    ),
    type = if (type == HabitType.NUMERICAL) HABIT_TYPE_NUMERICAL else HABIT_TYPE_YES_NO,
    target = TargetDto(
        type = if (targetType == NumericalHabitType.AT_MOST) TARGET_AT_MOST else TARGET_AT_LEAST,
        value = targetValue,
        unit = unit
    ),
    frequency = FrequencyDto(
        numerator = frequency.numerator,
        denominator = frequency.denominator
    ),
    reminder = reminder?.let {
        ReminderDto(hour = it.hour, minute = it.minute, days = it.days.toInteger())
    },
    archived = isArchived
)

/**
 * Overwrites the schedule-definition fields of this habit with the ones in
 * [schedule]. Local-only fields (id, position, archive state) are untouched,
 * and so is the history (entries), which lives outside the Habit object.
 */
fun Habit.applySchedule(schedule: HabitSchedule) {
    uuid = schedule.uuid
    name = schedule.name
    question = schedule.question
    description = schedule.description
    category = schedule.category
    color = PaletteColor(schedule.color.index)
    type = if (schedule.type == HABIT_TYPE_NUMERICAL) HabitType.NUMERICAL else HabitType.YES_NO
    targetType = if (schedule.target.type == TARGET_AT_MOST) {
        NumericalHabitType.AT_MOST
    } else {
        NumericalHabitType.AT_LEAST
    }
    targetValue = schedule.target.value
    unit = schedule.target.unit
    frequency = Frequency(schedule.frequency.numerator, schedule.frequency.denominator)
    reminder = schedule.reminder?.let {
        if (it.days == 0) null else Reminder(it.hour, it.minute, WeekdayList(it.days))
    }
}
