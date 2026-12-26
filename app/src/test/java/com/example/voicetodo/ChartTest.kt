package com.example.voicetodo

import com.example.voicetodo.net.Candle
import com.example.voicetodo.net.Markets
import com.example.voicetodo.ui.ema
import com.example.voicetodo.ui.niceStep
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartTest {
    @Test fun gridStepsAreRound() {
        assertEquals(200.0, niceStep(1000.0, 6), 1e-9)
        assertEquals(0.005, niceStep(0.021, 6), 1e-12)
    }

    @Test fun emaFollowsTheFormula() {
        val e = ema(listOf(10.0, 20.0, 20.0), 3) // k = 0.5
        assertEquals(listOf(10.0, 15.0, 17.5), e.toList())
    }

    @Test fun hourlyCandlesGroupIntoFourHours() {
        val g = Markets.group((0L..4L).map { Candle(it * 3600, it + 1.0, it + 3.0, it.toDouble(), it + 2.0, 1.0) }, 14_400)
        assertEquals(listOf(Candle(0, 1.0, 6.0, 0.0, 5.0, 4.0), Candle(14_400, 5.0, 7.0, 4.0, 6.0, 1.0)), g)
    }
}
