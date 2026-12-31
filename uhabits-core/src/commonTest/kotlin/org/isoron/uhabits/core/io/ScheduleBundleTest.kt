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

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.isoron.platform.time.LocalDate
import org.isoron.uhabits.core.BaseUnitTest
import org.isoron.uhabits.core.models.Entry
import org.isoron.uhabits.core.models.Frequency
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.models.HabitType
import org.isoron.uhabits.core.models.NumericalHabitType
import org.isoron.uhabits.core.models.Reminder
import org.isoron.uhabits.core.models.WeekdayList
import org.isoron.uhabits.core.models.memory.MemoryModelFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScheduleBundleTest : BaseUnitTest() {

    private fun newList(): HabitList = MemoryModelFactory().buildHabitList()

    private fun export(): String =
        ScheduleBundleExporter(habitList).export(exportedAt = "2026-12-31T00:00:00Z")

    private fun importInto(target: HabitList, json: String): ImportReport =
        ScheduleBundleImporter(target, modelFactory).import(json)

    private fun bundleOf(vararg habits: HabitSchedule): String =
        ScheduleBundleJson.encodeToString(ScheduleBundle(habits = habits.toList()))

    @Test
    fun roundTrip() = runTest {
        val daily = fixtures.createEmptyHabit(name = "Meditate")
        habitList.add(daily)

        val weekly = fixtures.createEmptyHabit(name = "Gym", category = "Health")
        weekly.frequency = Frequency(3, 7)
        weekly.reminder = Reminder(20, 30, WeekdayList(62))
        weekly.recompute()
        habitList.add(weekly)

        val numerical = fixtures.createNumericalHabit()
        habitList.add(numerical)

        val archived = fixtures.createEmptyHabit(name = "Old habit")
        archived.isArchived = true
        habitList.add(archived)

        val target = newList()
        val report = importInto(target, export())
        assertEquals(4, report.created.size)
        assertTrue(report.updated.isEmpty())
        assertEquals(4, target.size())

        val importedWeekly = target.getByUUID(weekly.uuid)!!
        assertEquals("Gym", importedWeekly.name)
        assertEquals("Health", importedWeekly.category)
        assertEquals(Frequency(3, 7), importedWeekly.frequency)
        assertEquals(Reminder(20, 30, WeekdayList(62)), importedWeekly.reminder)
        assertEquals(weekly.color, importedWeekly.color)

        val importedNumerical = target.getByUUID(numerical.uuid)!!
        assertEquals(HabitType.NUMERICAL, importedNumerical.type)
        assertEquals(NumericalHabitType.AT_LEAST, importedNumerical.targetType)
        assertEquals(2.0, importedNumerical.targetValue)
        assertEquals("miles", importedNumerical.unit)

        val importedArchived = target.getByUUID(archived.uuid)!!
        assertTrue(importedArchived.isArchived)
    }

    @Test
    fun reimportUpdatesInPlaceAndKeepsHistory() = runTest {
        val habit = fixtures.createEmptyHabit(name = "Gym")
        habit.frequency = Frequency(1, 7)
        habitList.add(habit)

        val date = LocalDate(2015, 1, 20)
        habit.originalEntries.add(Entry(date, Entry.YES_MANUAL))
        habit.recompute()

        val edited = habit.toSchedule().copy(
            name = "Gym (updated)",
            frequency = FrequencyDto(3, 7)
        )
        val report = importInto(habitList, bundleOf(edited))

        assertEquals(listOf("Gym (updated)"), report.updated)
        assertTrue(report.created.isEmpty())
        assertEquals(1, habitList.size())

        val after = habitList.getByUUID(habit.uuid)!!
        assertEquals(Frequency(3, 7), after.frequency)
        assertEquals("Gym (updated)", after.name)
        assertEquals(Entry.YES_MANUAL, after.originalEntries.get(date).value)
    }

    @Test
    fun unknownUuidIsCreated() = runTest {
        val existing = fixtures.createEmptyHabit(name = "Existing")
        habitList.add(existing)

        val newcomer = existing.toSchedule().copy(uuid = "brand-new-uuid", name = "Newcomer")
        val report = importInto(habitList, bundleOf(newcomer))

        assertEquals(listOf("Newcomer"), report.created)
        assertTrue(report.updated.isEmpty())
        assertEquals(2, habitList.size())
    }

    @Test
    fun futureVersionIsRefused() = runTest {
        val habit = fixtures.createEmptyHabit()
        habitList.add(habit)

        val json = ScheduleBundleJson.encodeToString(
            ScheduleBundle(version = 2, habits = listOf(habit.toSchedule()))
        )
        val e = assertFailsWith<ScheduleBundleException> { importInto(habitList, json) }
        assertTrue(e.message!!.contains("newer"))
        assertEquals(1, habitList.size())
    }

    @Test
    fun invalidEntriesAreRefused() = runTest {
        val habit = fixtures.createEmptyHabit(name = "Meditate")
        habitList.add(habit)
        val base = habit.toSchedule()

        val badBundles = listOf(
            base.copy(reminder = ReminderDto(24, 0, 127)) to "invalid reminder",
            base.copy(frequency = FrequencyDto(8, 7)) to "invalid frequency",
            base.copy(name = "  ") to "empty name",
            base.copy(uuid = " ") to "no uuid"
        )
        for ((bad, expected) in badBundles) {
            val e = assertFailsWith<ScheduleBundleException> { importInto(habitList, bundleOf(bad)) }
            assertTrue(e.message!!.contains(expected), "expected '$expected' in '${e.message}'")
        }

        val dup = bundleOf(base, base.copy(name = "Twin"))
        val e = assertFailsWith<ScheduleBundleException> { importInto(habitList, dup) }
        assertTrue(e.message!!.contains("duplicate"))

        assertEquals(1, habitList.size())
    }

    @Test
    fun unknownFieldsAreIgnored() = runTest {
        val json = """
            {
              "format": "loop-schedule-bundle",
              "version": 1,
              "futureField": true,
              "habits": [
                { "uuid": "abc-123", "name": "Stretch", "unknownNested": { "x": 1 } }
              ]
            }
        """.trimIndent()

        val report = importInto(habitList, json)
        assertEquals(listOf("Stretch"), report.created)
        val habit = habitList.getByUUID("abc-123")!!
        assertEquals("Stretch", habit.name)
        assertEquals(Frequency.DAILY, habit.frequency)
        assertNull(habit.reminder)
    }

    @Test
    fun fileImporterHandlesBundleJson() = runTest {
        val habit = fixtures.createEmptyHabit(name = "Meditate")
        habitList.add(habit)

        val file = fileOpener.openUserFile("bundle.json")
        file.writeString(export())

        val target = newList()
        val fileImporter = ScheduleBundleFileImporter(target, modelFactory)
        assertTrue(fileImporter.canHandle(file))
        fileImporter.importHabitsFromFile(file)
        assertEquals("Meditate", target.getByUUID(habit.uuid)!!.name)
        assertEquals(listOf("Meditate"), fileImporter.lastReport?.created)

        val other = fileOpener.openUserFile("other.json")
        other.writeString("{\"a\": 1}")
        assertTrue(!fileImporter.canHandle(other))
    }

    @Test
    fun byteOrderMarkIsTolerated() = runTest {
        val habit = fixtures.createEmptyHabit(name = "BOM habit")
        habitList.add(habit)

        val target = newList()
        val report = importInto(target, "\uFEFF" + export())
        assertEquals(listOf("BOM habit"), report.created)
        assertEquals("BOM habit", target.getByUUID(habit.uuid)!!.name)
    }

    @Test
    fun nullAndZeroDayReminders() = runTest {
        val daily = fixtures.createEmptyHabit(name = "No reminder")
        habitList.add(daily)

        val json = export()
        assertTrue(json.contains("\"reminder\": null"))

        val zeroDays = daily.toSchedule().copy(
            uuid = "zero-days",
            reminder = ReminderDto(8, 0, 0)
        )
        importInto(habitList, bundleOf(zeroDays))
        assertNull(habitList.getByUUID("zero-days")!!.reminder)
    }
}
