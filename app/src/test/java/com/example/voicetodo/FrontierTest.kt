package com.example.voicetodo

import com.example.voicetodo.practice.AiFacts
import com.example.voicetodo.practice.Frontier
import com.example.voicetodo.practice.ProblemBank
import com.example.voicetodo.schedule.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class FrontierTest {
    @Test fun answersAreAccepted() = Frontier.ALL.forEach { assertTrue(it.title, ProblemBank.isCorrect(it.answer, it.answer)) }

    @Test fun moreExactAnswersAreAcceptedToo() {
        fun check(title: String, given: String) = assertTrue(title, ProblemBank.isCorrect(given, Frontier.ALL.first { it.title == title }.answer))
        check("The size of an epidemic", "0.7968"); check("A three-page internet", "0.397"); check("Calmest portfolio", "9/13"); check("Hiring the best", "0.458")
    }

    @Test fun factsAreUniqueAndLinked() {
        assertEquals(AiFacts.ALL.size, AiFacts.ALL.distinctBy { it.big + it.topic }.size)
        assertTrue(AiFacts.ALL.all { it.link.startsWith("https://") })
    }

    @Test fun marketRemindersAlternate() {
        val day = LocalDateTime.of(2026, 12, 26, 0, 0); val times = listOf(300, 1080)
        assertEquals(day.plusHours(5), Schedule.nextDaily(times, day.plusHours(4)))
        assertEquals(day.plusHours(18), Schedule.nextDaily(times, day.plusHours(5)))
        assertEquals(day.plusHours(29), Schedule.nextDaily(times, day.plusHours(18)))
    }
}
