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
import org.isoron.uhabits.core.BaseUnitTest
import org.isoron.uhabits.core.models.Frequency
import org.isoron.uhabits.core.models.Habit
import org.isoron.uhabits.core.models.HabitList
import org.isoron.uhabits.core.models.HabitType
import org.isoron.uhabits.core.models.NumericalHabitType
import org.isoron.uhabits.core.models.PaletteColor
import org.isoron.uhabits.core.models.Reminder
import org.isoron.uhabits.core.models.WeekdayList
import org.isoron.uhabits.core.models.memory.MemoryModelFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Regression suite built around `assets/test/all-types.json`: one bundle that
 * exercises every schedule variant the model allows — habit types, targets,
 * frequencies, reminder masks, archive state, unicode text and unknown
 * fields. Mirrors the "kitchen sink" bundle that was verified on a device.
 */
class ScheduleBundleKitchenSinkTest : BaseUnitTest() {

    private fun newList(): HabitList = MemoryModelFactory().buildHabitList()

    private fun importer(target: HabitList) = ScheduleBundleImporter(target, modelFactory)

    private suspend fun fixtureText(): String =
        fileOpener.openResourceFile("all-types.json").lines().joinToString("\n")

    private suspend fun importedFixture(): HabitList {
        val target = newList()
        val report = importer(target).import(fixtureText())
        assertEquals(12, report.created.size)
        assertTrue(report.updated.isEmpty())
        return target
    }

    private fun HabitList.byUuid(id: String): Habit = getByUUID("a10000000000000000000000000000$id")!!

    // --- fixture is well formed -------------------------------------------

    @Test
    fun fixtureDecodesAsVersion1Bundle() = runTest {
        val bundle = ScheduleBundleJson.decodeFromString<ScheduleBundle>(fixtureText())
        assertEquals(SCHEDULE_BUNDLE_FORMAT, bundle.format)
        assertEquals(1, bundle.version)
        assertEquals(12, bundle.habits.size)
        assertEquals(12, bundle.habits.map { it.uuid }.toSet().size)
    }

    // --- every variant lands correctly ------------------------------------

    @Test
    fun yesNoDailyWithCategoryAndText() = runTest {
        val list = importedFixture()
        val h = list.byUuid("01")
        assertEquals("Meditate", h.name)
        assertEquals("Mind", h.category)
        assertEquals("Did you meditate today?", h.question)
        assertEquals("10 minutes of breathing", h.description)
        assertEquals(HabitType.YES_NO, h.type)
        assertEquals(Frequency.DAILY, h.frequency)
        assertEquals(PaletteColor(8), h.color)
        assertNull(h.reminder)
        assertFalse(h.isArchived)
    }

    @Test
    fun threeTimesPerWeekWithDailyReminder() = runTest {
        val h = importedFixture().byUuid("02")
        assertEquals("Read 30 pages", h.name)
        assertEquals("Learning", h.category)
        assertEquals(Frequency(3, 7), h.frequency)
        assertEquals(Reminder(20, 30, WeekdayList(127)), h.reminder)
        assertEquals(PaletteColor(11), h.color)
    }

    @Test
    fun weekdayMaskReminder() = runTest {
        val h = importedFixture().byUuid("03")
        assertEquals("Gym", h.name)
        assertEquals(Frequency(3, 7), h.frequency)
        assertEquals(Reminder(7, 0, WeekdayList(62)), h.reminder)
        assertEquals(62, h.reminder!!.days.toInteger())
        val expectedMask = BooleanArray(7) { it in 1..5 }
        assertEquals(expectedMask.toList(), h.reminder!!.days.toArray().toList())
    }

    @Test
    fun numericalAtLeastWithTargetAndUnit() = runTest {
        val h = importedFixture().byUuid("04")
        assertEquals("Run", h.name)
        assertEquals(HabitType.NUMERICAL, h.type)
        assertEquals(NumericalHabitType.AT_LEAST, h.targetType)
        assertEquals(5.0, h.targetValue)
        assertEquals("km", h.unit)
        assertEquals(Frequency(3, 7), h.frequency)
        assertEquals(Reminder(18, 0, WeekdayList(62)), h.reminder)
    }

    @Test
    fun numericalAtLeastWithQuestionAndNoReminder() = runTest {
        val h = importedFixture().byUuid("05")
        assertEquals("Drink water", h.name)
        assertEquals(HabitType.NUMERICAL, h.type)
        assertEquals(NumericalHabitType.AT_LEAST, h.targetType)
        assertEquals(2.0, h.targetValue)
        assertEquals("L", h.unit)
        assertEquals("How much water did you drink?", h.question)
        assertEquals(Frequency.DAILY, h.frequency)
        assertNull(h.reminder)
    }

    @Test
    fun numericalAtMostIsPreserved() = runTest {
        val h = importedFixture().byUuid("06")
        assertEquals("Limit social media", h.name)
        assertEquals(HabitType.NUMERICAL, h.type)
        assertEquals(NumericalHabitType.AT_MOST, h.targetType)
        assertEquals(1.0, h.targetValue)
        assertEquals("hours", h.unit)
        assertEquals(Reminder(21, 0, WeekdayList(127)), h.reminder)
        assertEquals("Digital", h.category)
    }

    @Test
    fun weeklyOnceWithWeekendMask() = runTest {
        val h = importedFixture().byUuid("07")
        assertEquals(Frequency(1, 7), h.frequency)
        assertEquals(Reminder(17, 0, WeekdayList(65)), h.reminder)
        assertEquals("Work", h.category)
    }

    @Test
    fun allDaysFrequencyNormalisesToDaily() = runTest {
        val h = importedFixture().byUuid("08")
        // fixture says 7/7; Frequency normalises numerator == denominator to 1/1
        assertEquals(Frequency.DAILY, h.frequency)
        assertEquals(1, h.frequency.numerator)
        assertEquals(1, h.frequency.denominator)
        assertEquals(PaletteColor(5), h.color)
    }

    @Test
    fun archivedHabitIsKeptArchived() = runTest {
        val h = importedFixture().byUuid("09")
        assertEquals("Old journal", h.name)
        assertTrue(h.isArchived)
        assertEquals("Did you journal?", h.question)
        assertEquals("Retired habit", h.description)
    }

    @Test
    fun unicodeTextSurvives() = runTest {
        val h = importedFixture().byUuid("10")
        assertEquals("冥想 🧘 unicode", h.name)
        assertEquals("你今天冥想了吗？", h.question)
        assertEquals("üñïçødé ✓", h.description)
        assertEquals("Mind 🧠", h.category)
        assertEquals(Frequency(2, 7), h.frequency)
        assertEquals(Reminder(8, 15, WeekdayList(127)), h.reminder)
    }

    @Test
    fun zeroDayReminderBecomesNoReminder() = runTest {
        val h = importedFixture().byUuid("11")
        assertEquals("Zero-day reminder", h.name)
        assertNull(h.reminder)
    }

    @Test
    fun unknownFieldsAreIgnoredAndCustomFractionKept() = runTest {
        val h = importedFixture().byUuid("12")
        assertEquals("Future fields", h.name)
        assertEquals(Frequency(2, 3), h.frequency)
        assertNull(h.reminder)
    }

    @Test
    fun allTwelveAreAppendedInOrder() = runTest {
        val list = importedFixture()
        assertEquals(12, list.size())
        // the memory list sorts by category, so assert positions via uuid
        for (i in 0 until 12) {
            val suffix = (i + 1).toString().padStart(2, '0')
            assertEquals(i, list.byUuid(suffix).position, "position of fixture entry $suffix")
        }
    }

    // --- round trip -------------------------------------------------------

    @Test
    fun fixtureSurvivesExportImportRoundTrip() = runTest {
        val list = importedFixture()
        val exported = ScheduleBundleExporter(list).export()
        val bundle = ScheduleBundleJson.decodeFromString<ScheduleBundle>(exported)
        assertEquals(12, bundle.habits.size)

        // Everything except the informational colour hex must match the
        // normalised fixture: 7/7 -> 1/1, days=0 -> null reminder.
        val original = ScheduleBundleJson.decodeFromString<ScheduleBundle>(fixtureText())
        val expected = original.habits.map { normalise(it) }.associateBy { it.uuid }
        val actual = bundle.habits
            .map { it.copy(color = it.color.copy(hex = null)) }
            .associateBy { it.uuid }
        assertEquals(expected, actual)
    }

    @Test
    fun reimportingFixtureUpdatesAllInPlace() = runTest {
        val list = importedFixture()
        val report = importer(list).import(fixtureText())
        assertTrue(report.created.isEmpty())
        assertEquals(12, report.updated.size)
        assertEquals(12, list.size())
    }

    private fun normalise(s: HabitSchedule): HabitSchedule {
        val f = if (s.frequency.numerator == s.frequency.denominator) {
            FrequencyDto(1, 1)
        } else {
            s.frequency
        }
        val reminder = if (s.reminder?.days == 0) null else s.reminder
        return s.copy(
            color = s.color.copy(hex = null),
            frequency = f,
            reminder = reminder
        )
    }

    // --- validation edge cases -------------------------------------------

    @Test
    fun malformedAndForeignInputsAreRefused() = runTest {
        val list = newList()

        fun assertRefused(text: String, vararg expected: String) {
            val e = assertFailsWith<ScheduleBundleException> { importer(list).import(text) }
            val msg = e.message!!
            for (part in expected) assertTrue(msg.contains(part), "expected '$part' in '$msg'")
            assertEquals(0, list.size())
        }

        assertRefused("{", "Not a valid schedule bundle")
        assertRefused("""{"format":"something-else","version":1,"habits":[]}""", "Not a schedule bundle")
        assertRefused(
            """{"format":"loop-schedule-bundle","version":0,"habits":[]}""",
            "Unsupported bundle version"
        )
        assertRefused(
            """{"format":"loop-schedule-bundle","version":1,"habits":[{"name":"No uuid"}]}""",
            "Not a valid schedule bundle"
        )
    }

    @Test
    fun boundaryValuesAreEnforced() = runTest {
        val list = newList()
        val valid = HabitSchedule(uuid = "u1", name = "Base")
        fun encode(vararg habits: HabitSchedule) =
            ScheduleBundleJson.encodeToString(ScheduleBundle(habits = habits.toList()))

        val cases = listOf(
            valid.copy(color = ColorDto(20)) to "invalid colour index",
            valid.copy(color = ColorDto(-1)) to "invalid colour index",
            valid.copy(type = "counter") to "unknown habit type",
            valid.copy(target = TargetDto(type = "exactly", value = 1.0)) to "unknown target type",
            valid.copy(target = TargetDto(value = -1.0)) to "invalid target value",
            valid.copy(frequency = FrequencyDto(3, 0)) to "invalid frequency",
            valid.copy(frequency = FrequencyDto(-1, 7)) to "invalid frequency",
            valid.copy(frequency = FrequencyDto(0, 7)) to "invalid frequency",
            valid.copy(frequency = FrequencyDto(4, 3)) to "invalid frequency",
            valid.copy(reminder = ReminderDto(24, 0, 127)) to "invalid reminder",
            valid.copy(reminder = ReminderDto(0, 60, 127)) to "invalid reminder",
            valid.copy(reminder = ReminderDto(0, 0, 128)) to "invalid reminder"
        )
        for ((bad, expected) in cases) {
            val e = assertFailsWith<ScheduleBundleException> { importer(list).import(encode(bad)) }
            assertTrue(e.message!!.contains(expected), "expected '$expected' in '${e.message}'")
        }
        assertEquals(0, list.size())

        // the valid boundary values themselves are accepted
        val ok = valid.copy(
            color = ColorDto(19),
            frequency = FrequencyDto(1, 7),
            reminder = ReminderDto(23, 59, 127)
        )
        val report = importer(list).import(encode(ok))
        assertEquals(listOf("Base"), report.created)
        val h = list.getByUUID("u1")
        assertNotNull(h)
        assertEquals(PaletteColor(19), h.color)
        assertEquals(Reminder(23, 59, WeekdayList(127)), h.reminder)
        assertEquals(1, h.frequency.numerator)
        assertEquals(7, h.frequency.denominator)
    }

    @Test
    fun emptyBundleIsAcceptedAsNoOp() = runTest {
        val list = newList()
        val report = importer(list).import(
            """{"format":"loop-schedule-bundle","version":1,"habits":[]}"""
        )
        assertTrue(report.created.isEmpty())
        assertTrue(report.updated.isEmpty())
        assertEquals(0, list.size())
    }
}
