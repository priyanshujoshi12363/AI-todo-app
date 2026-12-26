package com.example.voicetodo.schedule

import com.example.voicetodo.data.Area
import com.example.voicetodo.data.Block
import com.example.voicetodo.data.Table
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/** One block on one actual date. */
data class Slot(val block: Block, val date: LocalDate) {
    val start: LocalDateTime = date.atStartOfDay().plusMinutes(block.startMin.toLong())
    val end: LocalDateTime = start.plusMinutes(block.lengthMin.toLong())
    fun contains(t: LocalDateTime) = !t.isBefore(start) && t.isBefore(end)
}

/** Pure timetable maths: no Android, so it can be unit tested. */
object Schedule {
    fun runsOn(days: Int, dow: DayOfWeek) = days and (1 shl (dow.value - 1)) != 0

    /** Real classes replace a general "School" block from My day on the days they happen. */
    fun slotsOn(blocks: List<Block>, date: LocalDate): List<Slot> {
        val today = blocks.filter { runsOn(it.days, date.dayOfWeek) }
        val classes = today.any { it.kind == Table.SCHOOL }
        return today.filter { !(classes && it.kind == Table.MY_DAY && it.area == Area.SCHOOL) }.map { Slot(it, date) }.sortedBy { it.start }
    }

    /** What should be happening right now. A school period is more specific than a "School" block, so it wins. */
    fun nowAt(blocks: List<Block>, now: LocalDateTime): Slot? =
        (slotsOn(blocks, now.toLocalDate().minusDays(1)) + slotsOn(blocks, now.toLocalDate()))
            .filter { it.contains(now) }
            .maxWithOrNull(compareBy<Slot> { it.block.kind == Table.SCHOOL }.thenBy { it.start })

    fun nextAfter(blocks: List<Block>, now: LocalDateTime): Slot? =
        (0L..7L).firstNotNullOfOrNull { d ->
            slotsOn(blocks, now.toLocalDate().plusDays(d)).firstOrNull { it.start.isAfter(now) }
        }

    /** The whole time spent at school on a day, from the first class to the last. In My day it's time to think and learn. */
    fun schoolHours(blocks: List<Block>, date: LocalDate): Slot? {
        val classes = slotsOn(blocks, date).filter { it.block.kind == Table.SCHOOL }
        if (classes.isEmpty()) return null
        val start = classes.minOf { it.block.startMin }; val end = classes.maxOf { it.block.startMin + it.block.lengthMin }
        return Slot(Block(id = -1, title = LEARNING, startMin = start, endMin = end % 1440, area = Area.STUDY, vibrate = false), date)
    }

    const val LEARNING = "Thinking and learning"

    /** [nowAt], with the breaks between classes counted as thinking and learning. */
    fun current(blocks: List<Block>, now: LocalDateTime): Slot? =
        nowAt(blocks, now) ?: schoolHours(blocks, now.toLocalDate())?.takeIf { it.contains(now) }

    fun nextDaily(minutes: List<Int>, now: LocalDateTime): LocalDateTime =
        (0L..1L).flatMap { d -> minutes.map { now.toLocalDate().plusDays(d).atStartOfDay().plusMinutes(it.toLong()) } }.filter { it.isAfter(now) }.min()

    /** The next moment anything changes: a start, an end, or midnight (when the day's progress resets). */
    fun nextBoundary(blocks: List<Block>, now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate()
        val midnight = today.plusDays(1).atStartOfDay()
        return (-1L..1L).flatMap { slotsOn(blocks, today.plusDays(it)) }
            .flatMap { listOf(it.start, it.end) }
            .filter { it.isAfter(now) }
            .plus(midnight)
            .min()
    }

    fun startingAt(blocks: List<Block>, at: LocalDateTime): List<Slot> =
        slotsOn(blocks, at.toLocalDate()).filter { it.start == at }
}

/** Streaks and the daily discipline number. */
object Discipline {
    /** Consecutive scheduled days completed, counting back from today. Today not being done yet doesn't break it. */
    fun streak(days: Int, done: Set<Long>, today: LocalDate): Int {
        if (days and 0b1111111 == 0) return 0
        var count = 0
        var d = today
        while (true) {
            if (Schedule.runsOn(days, d.dayOfWeek)) {
                if (d.toEpochDay() in done) count++ else if (d != today) return count
            }
            d = d.minusDays(1)
            if (count == 0 && d.isBefore(today.minusDays(8))) return 0
        }
    }

    fun percent(done: Int, planned: Int): Int = if (planned == 0) 0 else (done * 100 / planned).coerceIn(0, 100)
}
