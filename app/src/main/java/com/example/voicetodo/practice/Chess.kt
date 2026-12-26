package com.example.voicetodo.practice

import kotlin.math.abs

data class Move(val from: Int, val to: Int, val promo: Char? = null) {
    val uci get() = square(from) + square(to) + (promo?.toString() ?: "")

    companion object {
        fun square(i: Int) = "${'a' + i % 8}${'1' + i / 8}"
        fun parse(uci: String) = Move(
            (uci[0] - 'a') + (uci[1] - '1') * 8, (uci[2] - 'a') + (uci[3] - '1') * 8, uci.getOrNull(4)
        )
    }
}

/** Immutable chess position with full legal move generation. Squares run a1 = 0 to h8 = 63; '.' is empty. */
class Position private constructor(
    private val board: CharArray, val whiteToMove: Boolean, private val castling: String, private val ep: Int
) {
    operator fun get(square: Int): Char = board[square]
    fun isWhite(square: Int) = board[square].isUpperCase()
    private fun mine(sq: Int) = board[sq] != '.' && board[sq].isUpperCase() == whiteToMove

    fun play(m: Move): Position {
        val b = board.copyOf()
        val p = b[m.from]
        val kind = p.lowercaseChar()
        b[m.to] = if (m.promo != null) (if (whiteToMove) m.promo.uppercaseChar() else m.promo.lowercaseChar()) else p
        b[m.from] = '.'
        if (kind == 'p' && m.to == ep) b[m.to + if (whiteToMove) -8 else 8] = '.'
        if (kind == 'k' && abs(m.to - m.from) == 2) {
            val (rf, rt) = if (m.to > m.from) m.from + 3 to m.from + 1 else m.from - 4 to m.from - 1
            b[rt] = b[rf]; b[rf] = '.'
        }
        val lost = buildString {
            for (sq in intArrayOf(m.from, m.to)) when (sq) {
                4 -> append("KQ"); 60 -> append("kq"); 0 -> append('Q'); 7 -> append('K'); 56 -> append('q'); 63 -> append('k')
            }
        }
        val newEp = if (kind == 'p' && abs(m.to - m.from) == 16) (m.from + m.to) / 2 else -1
        return Position(b, !whiteToMove, castling.filter { it !in lost }, newEp)
    }

    fun legalMoves(): List<Move> = pseudo().filter { !play(it).attacksKingOf(whiteToMove) }
    fun legalFrom(square: Int) = legalMoves().filter { it.from == square }
    val inCheck get() = attacksKingOf(whiteToMove)
    val isMate get() = inCheck && legalMoves().isEmpty()

    private fun attacksKingOf(white: Boolean): Boolean {
        val k = board.indexOf(if (white) 'K' else 'k')
        return k >= 0 && attacked(k, byWhite = !white)
    }

    private fun attacked(sq: Int, byWhite: Boolean): Boolean {
        fun at(s: Int, kinds: String) = board[s] != '.' && board[s].isUpperCase() == byWhite && board[s].lowercaseChar() in kinds
        for ((df, dr) in KNIGHT) step(sq, df, dr)?.let { if (at(it, "n")) return true }
        for ((df, dr) in KING) step(sq, df, dr)?.let { if (at(it, "k")) return true }
        val back = if (byWhite) -1 else 1
        for (df in intArrayOf(-1, 1)) step(sq, df, back)?.let { if (at(it, "p")) return true }
        for ((i, d) in KING.withIndex()) {
            var s = step(sq, d.first, d.second)
            while (s != null) {
                if (board[s] != '.') { if (at(s, if (i < 4) "rq" else "bq")) return true; break }
                s = step(s, d.first, d.second)
            }
        }
        return false
    }

    private fun pseudo(): List<Move> {
        val out = ArrayList<Move>(48)
        for (s in 0..63) if (mine(s)) when (board[s].lowercaseChar()) {
            'p' -> pawn(s, out)
            'n' -> for ((f, r) in KNIGHT) step(s, f, r)?.let { if (!mine(it)) out += Move(s, it) }
            'k' -> {
                for ((f, r) in KING) step(s, f, r)?.let { if (!mine(it)) out += Move(s, it) }
                castle(s, out)
            }
            'r' -> slide(s, KING.subList(0, 4), out)
            'b' -> slide(s, KING.subList(4, 8), out)
            'q' -> slide(s, KING, out)
        }
        return out
    }

    private fun slide(s: Int, dirs: List<Pair<Int, Int>>, out: MutableList<Move>) {
        for ((f, r) in dirs) {
            var t = step(s, f, r)
            while (t != null && !mine(t)) {
                out += Move(s, t)
                if (board[t] != '.') break
                t = step(t, f, r)
            }
        }
    }

    private fun pawn(s: Int, out: MutableList<Move>) {
        val up = if (whiteToMove) 1 else -1
        fun add(t: Int) { if (t / 8 == 0 || t / 8 == 7) "qrbn".forEach { out += Move(s, t, it) } else out += Move(s, t) }
        step(s, 0, up)?.takeIf { board[it] == '.' }?.let { one ->
            add(one)
            if (s / 8 == (if (whiteToMove) 1 else 6)) step(one, 0, up)?.let { if (board[it] == '.') out += Move(s, it) }
        }
        for (f in intArrayOf(-1, 1)) step(s, f, up)?.let { if ((board[it] != '.' && !mine(it)) || it == ep) add(it) }
    }

    private fun castle(s: Int, out: MutableList<Move>) {
        val home = if (whiteToMove) 4 else 60
        if (s != home || attacked(s, !whiteToMove)) return
        val (k, q) = if (whiteToMove) 'K' to 'Q' else 'k' to 'q'
        fun free(vararg sq: Int) = sq.all { board[it] == '.' }
        if (k in castling && free(s + 1, s + 2) && !attacked(s + 1, !whiteToMove)) out += Move(s, s + 2)
        if (q in castling && free(s - 1, s - 2, s - 3) && !attacked(s - 1, !whiteToMove)) out += Move(s, s - 2)
    }

    companion object {
        private val KING = listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0, 1 to 1, 1 to -1, -1 to 1, -1 to -1)
        private val KNIGHT = listOf(1 to 2, 2 to 1, -1 to 2, -2 to 1, 1 to -2, 2 to -1, -1 to -2, -2 to -1)
        private fun step(s: Int, df: Int, dr: Int): Int? {
            val f = s % 8 + df; val r = s / 8 + dr
            return if (f in 0..7 && r in 0..7) r * 8 + f else null
        }

        fun fromFen(fen: String): Position {
            val p = fen.split(" ")
            val b = CharArray(64) { '.' }
            p[0].split("/").forEachIndexed { i, row ->
                var f = 0
                for (c in row) if (c.isDigit()) f += c - '0' else b[(7 - i) * 8 + f++] = c
            }
            val ep = if (p[3] == "-") -1 else (p[3][0] - 'a') + (p[3][1] - '1') * 8
            return Position(b, p[1] == "w", p[2], ep)
        }
    }
}

/** Lichess format: the first move is the opponent's; the solver answers from the second. */
data class ChessPuzzle(val id: String, val fen: String, val moves: List<Move>, val rating: Int, val themes: List<String>) {
    val solverIsWhite get() = " b " in fen
}
