package com.example.voicetodo.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.voicetodo.practice.Move
import com.example.voicetodo.practice.Position

private val LIGHT = Color(0xFF9A9AA2)
private val DARK = Color(0xFF55555D)
// U+FE0E keeps Android from swapping the pawn for its emoji.
private val GLYPH = mapOf('k' to "♚\uFE0E", 'q' to "♛\uFE0E", 'r' to "♜\uFE0E", 'b' to "♝\uFE0E", 'n' to "♞\uFE0E", 'p' to "♟\uFE0E")

@Composable
fun ChessBoard(
    position: Position, whiteAtBottom: Boolean, lastMove: Move?, hint: Int?, enabled: Boolean,
    onMove: (Move) -> Unit, modifier: Modifier = Modifier
) {
    var selected by remember(position) { mutableStateOf<Int?>(null) }
    val targets = remember(position, selected) { selected?.let(position::legalFrom).orEmpty() }
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val slide = remember { Animatable(1f) }
    LaunchedEffect(position, lastMove) { if (lastMove != null) { slide.snapTo(0f); slide.animateTo(1f, tween(220)) } }

    Canvas(
        modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
            .semantics { contentDescription = "Chess board, ${if (position.whiteToMove) "white" else "black"} to move" }
            .pointerInput(position, enabled, whiteAtBottom) {
                if (enabled) detectTapGestures { o ->
                    val c = size.width / 8f
                    val x = (o.x / c).toInt().coerceIn(0, 7); val y = (o.y / c).toInt().coerceIn(0, 7)
                    val sq = if (whiteAtBottom) (7 - y) * 8 + x else y * 8 + (7 - x)
                    val move = selected?.let { s -> position.legalFrom(s).firstOrNull { it.to == sq } } // queen is listed first
                    when {
                        move != null -> { selected = null; onMove(move) }
                        position[sq] != '.' && position.isWhite(sq) == position.whiteToMove -> selected = if (selected == sq) null else sq
                        else -> selected = null
                    }
                }
            }
    ) {
        val c = size.width / 8
        fun at(sq: Int) = if (whiteAtBottom) Offset(sq % 8 * c, (7 - sq / 8) * c) else Offset((7 - sq % 8) * c, sq / 8 * c)
        for (sq in 0..63) {
            drawRect(if ((sq % 8 + sq / 8) % 2 == 0) DARK else LIGHT, at(sq), Size(c, c))
            if (lastMove != null && (sq == lastMove.from || sq == lastMove.to)) drawRect(Color.White.copy(alpha = 0.28f), at(sq), Size(c, c))
            if (sq == selected || sq == hint) drawRect(Color.White, at(sq) + Offset(c * .04f, c * .04f), Size(c * .92f, c * .92f), style = Stroke(c * .08f))
        }
        for (sq in 0..63) if (position[sq] != '.') {
            val moving = lastMove?.to == sq && slide.value < 1f
            val o = if (moving) at(lastMove!!.from).let { it + (at(sq) - it) * slide.value } else at(sq)
            piece(measurer, position[sq], o, c)
        }
        targets.forEach { t ->
            val centre = at(t.to) + Offset(c / 2, c / 2)
            if (position[t.to] == '.') drawCircle(Color.Black.copy(alpha = 0.45f), c * .15f, centre)
            else drawCircle(Color.Black.copy(alpha = 0.55f), c * .45f, centre, style = Stroke(c * .07f))
        }
    }
}

private fun DrawScope.piece(measurer: TextMeasurer, p: Char, at: Offset, c: Float) {
    val white = p.isUpperCase()
    val layout = measurer.measure(GLYPH.getValue(p.lowercaseChar()), TextStyle(fontSize = (c * .78f).toSp()))
    val o = at + Offset((c - layout.size.width) / 2, (c - layout.size.height) / 2)
    drawText(layout, if (white) Color(0xFF111114) else Color(0xFFB8B8C0), o, drawStyle = Stroke(c * .06f, join = StrokeJoin.Round))
    drawText(layout, if (white) Color.White else Color(0xFF0B0B0D), o, drawStyle = Fill)
}
