package com.example.voicetodo

import com.example.voicetodo.data.Block
import com.example.voicetodo.data.EVERY_DAY
import com.example.voicetodo.data.WEEKDAYS
import com.example.voicetodo.schedule.DayEdit
import org.junit.Assert.assertEquals
import org.junit.Test

class DayEditTest {
    private val mon = 1; private val tue = 2; private val sat = 32; private val sun = 64
    private val gym = Block(id = 1, title = "Gym", startMin = 1020, endMin = 1080, days = EVERY_DAY)
    private val code = Block(id = 2, title = "Code", startMin = 540, endMin = 600, days = mon)
    private val week = listOf(gym, code)
    private fun on(blocks: List<Block>, day: Int) = blocks.filter { it.days and day != 0 }.sortedBy { it.startMin }.map { "${it.title} ${it.startMin}-${it.endMin}" }

    @Test fun deletingOnSaturdayKeepsTheWeek() {
        val r = DayEdit.remove(week, 1, sat)
        assertEquals(EVERY_DAY - sat, r.first { it.id == 1L }.days)
        assertEquals(listOf(gym), DayEdit.remove(week, 2, mon)) // its only day, so it goes
        assertEquals(WEEKDAYS, DayEdit.clear(week, sat or sun).first().days)
    }

    @Test fun changingOneDayLeavesTheOthers() {
        val r = DayEdit.changeOn(week, gym.copy(title = "Swim", startMin = 480, endMin = 540), sat)
        assertEquals(listOf("Swim 480-540"), on(r, sat))
        assertEquals(listOf("Code 540-600", "Gym 1020-1080"), on(r, mon))
        assertEquals(listOf(2L), DayEdit.changeOn(week, code.copy(title = "Ship"), mon).filter { it.title == "Ship" }.map { it.id })
    }

    @Test fun copyingABlock() {
        assertEquals(listOf("Code 540-600", "Gym 1020-1080"), on(DayEdit.copyBlock(week, code, tue or sat), sat))
        val evening = DayEdit.copyBlock(week, code, mon or tue, 1410)
        assertEquals(listOf("Code 540-600", "Gym 1020-1080", "Code 1410-30"), on(evening, mon))
        assertEquals(evening, DayEdit.copyBlock(evening, code, tue, 1410)) // already there
    }

    @Test fun copyingADay() {
        val own = week + Block(id = 3, title = "Read", startMin = 600, endMin = 660, days = sat)
        assertEquals(on(own, mon), on(DayEdit.copyDay(own, mon, sat, true), sat))
        assertEquals(listOf("Code 540-600", "Read 600-660", "Gym 1020-1080"), on(DayEdit.copyDay(own, mon, sat, false), sat))
        assertEquals(on(own, sun), on(DayEdit.copyDay(own, mon, sat, true), sun))
        assertEquals(own, DayEdit.copyDay(own, mon, mon, true))
    }
}
