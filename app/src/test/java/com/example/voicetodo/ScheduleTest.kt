package com.example.voicetodo

import com.example.voicetodo.data.Block
import com.example.voicetodo.data.EVERY_DAY
import com.example.voicetodo.data.Table
import com.example.voicetodo.data.WEEKDAYS
import com.example.voicetodo.schedule.Discipline
import com.example.voicetodo.schedule.Schedule
import com.example.voicetodo.schedule.TimetableImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ScheduleTest {
    private val mon = LocalDate.of(2026, 1, 5)
    private val sleep = Block(1, "Sleep", 23 * 60, 6 * 60)
    private val school = Block(2, "School", 8 * 60, 14 * 60, WEEKDAYS)
    private val maths = Block(3, "Maths", 9 * 60, 10 * 60, WEEKDAYS, Table.SCHOOL)
    private val all = listOf(sleep, school, maths)

    @Test fun overnightBlockIsActiveAfterMidnight() =
        assertEquals("Sleep", Schedule.nowAt(all, mon.atTime(2, 0))?.block?.title)

    @Test fun schoolPeriodBeatsGenericBlock() {
        assertEquals("Maths", Schedule.nowAt(all, mon.atTime(9, 30))?.block?.title)
        assertEquals("School", Schedule.nowAt(all, mon.atTime(10, 0))?.block?.title)
        assertNull(Schedule.nowAt(all, mon.atTime(15, 0)))
    }

    @Test fun boundaries() {
        assertEquals(mon.atTime(6, 0), Schedule.nextBoundary(all, mon.atTime(2, 0)))
        assertEquals(mon.plusDays(1).atStartOfDay(), Schedule.nextBoundary(all, mon.atTime(23, 0)))
        assertEquals("Maths", Schedule.startingAt(all, mon.atTime(9, 0)).single().block.title)
    }

    @Test fun weekendSkipsToNextRun() {
        val sat = mon.plusDays(5)
        assertEquals(mon.plusDays(7), Schedule.nextAfter(listOf(maths), sat.atTime(12, 0))?.date)
    }

    @Test fun streakIgnoresOffDaysAndUnfinishedToday() {
        val done = setOf(mon.minusDays(3), mon.minusDays(4)).map { it.toEpochDay() }.toSet() // Fri, Thu
        assertEquals(2, Discipline.streak(WEEKDAYS, done, mon))
        assertEquals(0, Discipline.streak(EVERY_DAY, done, mon))
    }

    @Test fun importsPastedTimetable() {
        val r = TimetableImport.parse(
            """
            Monday
            9:00-9:45 Maths
            12:30 - 1:15 Lunch
            1:15-2:00 Physics
            Tue, Thu: 2-3pm Computer lab
            Mon-Fri 11-1pm English
            Principal: Mr X
            """.trimIndent(), Table.SCHOOL
        )
        assertEquals(listOf("Maths", "Lunch", "Physics", "Computer lab", "English"), r.blocks.map { it.title })
        assertEquals(listOf(540, 750, 795, 840, 660), r.blocks.map { it.startMin })
        assertEquals(listOf(585, 795, 840, 900, 780), r.blocks.map { it.endMin })
        assertEquals(listOf(1, 1, 1, 0b1010, WEEKDAYS), r.blocks.map { it.days })
        assertEquals(listOf("Principal: Mr X"), r.skipped)
    }
}
