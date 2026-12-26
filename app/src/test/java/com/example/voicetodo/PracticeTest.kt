package com.example.voicetodo

import com.example.voicetodo.practice.Move
import com.example.voicetodo.practice.Position
import com.example.voicetodo.practice.ProblemBank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PracticeTest {
    private fun perft(p: Position, depth: Int): Long =
        if (depth == 0) 1 else p.legalMoves().sumOf { perft(p.play(it), depth - 1) }

    // Known node counts: any mistake in castling, en passant, promotion or pins changes them.
    @Test fun perftStart() = assertEquals(8902, perft(Position.fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"), 3))
    @Test fun perftKiwipete() = assertEquals(97862, perft(Position.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"), 3))
    @Test fun perftEnPassantPins() = assertEquals(43238, perft(Position.fromFen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"), 4))
    @Test fun perftPromotions() = assertEquals(9467, perft(Position.fromFen("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"), 3))

    @Test fun everyBundledPuzzleIsPlayable() {
        val json = File("src/main/assets/chess.json").readText()
        val items = Regex("\"fen\":\"([^\"]+)\",\"moves\":\"([^\"]+)\",\"rating\":\\d+,\"themes\":\\[([^]]*)]").findAll(json).toList()
        assertEquals(200, items.size)
        for (m in items) {
            var p = Position.fromFen(m.groupValues[1])
            for (u in m.groupValues[2].split(" ")) {
                val move = Move.parse(u)
                assertEquals(u, move.uci)
                assertTrue("$u in ${m.groupValues[1]}", move in p.legalMoves())
                p = p.play(move)
            }
            if ("\"mate\"" in m.groupValues[3]) assertTrue(p.isMate)
        }
    }

    @Test fun answers() {
        assertTrue(ProblemBank.isCorrect("0.75", "3/4"))
        assertTrue(ProblemBank.isCorrect("16.67%", "1/6"))
        assertTrue(ProblemBank.isCorrect("1,048,576", "1048576"))
        assertFalse(ProblemBank.isCorrect("48", "49"))
        assertFalse(ProblemBank.isCorrect("65535", "65536"))
        assertFalse(ProblemBank.isCorrect("", "0"))
        assertTrue(ProblemBank.ALL.all { ProblemBank.isCorrect(it.answer, it.answer) })
    }
}
