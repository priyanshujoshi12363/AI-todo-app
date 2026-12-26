package com.example.voicetodo

import com.example.voicetodo.data.Area
import com.example.voicetodo.data.Block
import com.example.voicetodo.data.Table
import com.example.voicetodo.schedule.Schedule
import com.example.voicetodo.schedule.TimetableGrid
import com.example.voicetodo.schedule.TimetableGrid.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TimetableGridTest {
    private fun at(text: String, x: Int, y: Int) = Word(text, x - text.length * 3f, y - 5f, x + text.length * 3f, y + 5f)
    private val xs = listOf(60, 200, 400)

    /** Two days; Monday's last two periods are one merged lab cell. */
    private val words = listOf(
        at("DIVISION: CSE_3AB2", 300, 10), at("SEMESTER: 3RD", 100, 10),
        at("TIME", 60, 40), at("MONDAY", 200, 40), at("TUESDAY", 400, 40),
        at("07:30 - 8:25", 60, 80), at("8:25 - 9:20", 60, 120), at("12:20 - 1:15", 60, 200), at("1:15-2:1o", 60, 240),
        at("3AB2:OS:HP:NB-311", 200, 80), at("LIBRARY/ SELF STUDY", 200, 120),
        at("RECESS TIME: 9:20 - 12:20", 300, 160),
        at("3AB2:1:DDS:SK:L-301", 200, 214), at("3AB2:2:0S:HP:L-302", 200, 228),
        at("3AB2:FCS:PG:NB-311", 400, 80), at("3AB2:FCS:PG:NB-311", 400, 120), at("3AB2: OS: (HP): NB-", 400, 194), at("410", 400, 206), at("CODE CHEF", 400, 240),
        at("SUBJECT_CODE", 60, 290), at("SUBJECT_NAME", 200, 290), at("SHORT_NAME", 400, 290),
        at("Operating", 200, 306), at("System", 200, 318), at("OS", 400, 312), at("Data Structures", 200, 340), at("DDS", 400, 340),
        at("Data Structures Laboratory", 200, 360), at("DDS LAB", 400, 360)
    )
    private val rules = mapOf(200 to listOf(60, 100, 140, 180, 260), 400 to listOf(60, 100, 140, 180, 220, 260))
    private val page = TimetableGrid.Page(600, 400) { x, y -> if (y in rules.entries.minBy { kotlin.math.abs(it.key - x) }.value) 0 else 255 }

    @Test fun readsMergedLabsBatchesAndNames() {
        val r = TimetableGrid.read(words, page)
        assertEquals("3AB2, semester 3", r.label)
        assertEquals(listOf("1", "2"), r.batches)
        val b = r.blocks("1").associateBy { it.days to it.startMin }
        assertEquals(6, b.size)
        assertEquals("Library", b[1 to 505]!!.title)
        b[1 to 450]!!.let { assertEquals("Operating System", it.title); assertEquals("NB-311, HP", it.note); assertEquals(505, it.endMin) }
        b[1 to 740]!!.let { assertEquals("Data Structures lab", it.title); assertEquals(850, it.endMin) } // the lab covers both periods
        b[2 to 450]!!.let { assertEquals(560, it.endMin) } // back-to-back periods are joined
        assertEquals("NB-410, HP", b[2 to 740]?.note ?: "missing")
        assertTrue(r.blocks("2").any { it.title == "Operating System lab" && it.startMin == 740 })
    }

    @Test fun daysDownTheSideWork() {
        val t = listOf(at("9:00-9:45", 200, 40), at("9:45-10:30", 400, 40), at("Mon", 60, 80), at("Tue", 60, 120), at("Wed", 60, 160),
            at("Maths", 200, 80), at("Physics", 400, 80), at("Chemistry", 200, 120), at("Lunch", 400, 120), at("English", 400, 160))
        val b = TimetableGrid.read(t, null).blocks(null)
        assertEquals(setOf("Maths 1 540", "Physics 1 585", "Chemistry 2 540", "English 4 585"), b.map { "${it.title} ${it.days} ${it.startMin}" }.toSet())
    }

    @Test fun missingLineBetweenTwoClasses() {
        val t = words.map { if (it.text.startsWith("3AB2:1:DDS")) at("3AB2: DM:NRP :NB-411", 200, 200) else if (it.text.startsWith("3AB2:2:0S")) at("AB2:OS: (HP):NB-411", 200, 240) else it }
        val mon = TimetableGrid.read(t, page).blocks("1").filter { it.days == 1 && it.startMin >= 740 }.map { "${it.title} ${it.startMin}-${it.endMin}" }
        assertEquals(listOf("DM 740-795", "Operating System 795-850"), mon)
    }

    @Test fun schoolHoursAreForThinkingAndLearning() {
        fun b(s: Int, e: Int, kind: Table, area: Area = Area.OTHER) = Block(id = 1, title = "x", startMin = s, endMin = e, kind = kind, area = area)
        val general = b(480, 840, Table.MY_DAY, Area.SCHOOL)
        val blocks = listOf(general, b(450, 505, Table.SCHOOL), b(570, 680, Table.SCHOOL)); val day = LocalDate.of(2026, 12, 28)
        val school = Schedule.schoolHours(blocks, day)!!.block
        assertEquals(450 to 680, school.startMin to school.endMin)
        assertEquals(2, Schedule.slotsOn(blocks, day).size) // the general School block steps aside for real classes
        assertEquals(Schedule.LEARNING, Schedule.current(blocks, day.atTime(9, 0))?.block?.title)
        assertEquals("x", Schedule.current(blocks, day.atTime(7, 40))?.block?.title)
        assertEquals(null, Schedule.current(blocks, day.atTime(12, 0)))
        assertEquals(null, Schedule.schoolHours(listOf(general), day))
    }
}
