package com.example.voicetodo.ui

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.voicetodo.net.Candle
import com.example.voicetodo.net.Frame
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** Zoom, scroll and crosshair of a chart. [scroll] is how many candles it is pulled back from the newest one. */
@Stable
class ChartState(initialWidth: Float) {
    var width by mutableFloatStateOf(initialWidth)
    var scroll by mutableFloatStateOf(0f)
    var cross by mutableStateOf<Offset?>(null)
    /** Index of the candle under the crosshair. */
    var picked by mutableStateOf<Int?>(null)
}

fun ema(values: List<Double>, period: Int): DoubleArray {
    val out = DoubleArray(values.size)
    val k = 2.0 / (period + 1)
    values.forEachIndexed { i, v -> out[i] = if (i == 0) v else v * k + out[i - 1] * (1 - k) }
    return out
}

/** Round steps (1, 2, 5 x 10^n) giving about [count] grid lines. */
internal fun niceStep(span: Double, count: Int): Double {
    if (span <= 0) return 1.0
    val raw = span / count
    val mag = 10.0.pow(floor(log10(raw)))
    return when { raw / mag <= 1 -> 1.0; raw / mag <= 2 -> 2.0; raw / mag <= 5 -> 5.0; else -> 10.0 } * mag
}

/** Candles between time labels: at least [min], and landing on whole hours and midnights so no date shows twice. */
internal fun timeStep(min: Int, frameSeconds: Long): Int {
    val steps = longArrayOf(300, 900, 1800, 3600, 7200, 10_800, 14_400, 21_600, 43_200, 86_400, 172_800, 432_000, 864_000)
    return steps.firstOrNull { it % frameSeconds == 0L && it / frameSeconds >= min }?.let { (it / frameSeconds).toInt() } ?: min.coerceAtLeast(1)
}

@Composable
fun CandleChart(
    candles: List<Candle>, frame: Frame, state: ChartState, showEma: Boolean, asLine: Boolean,
    format: (Double) -> String, onNearStart: () -> Unit, modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val up = Color.White; val down = scheme.error
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val label = MaterialTheme.typography.labelSmall
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val data by rememberUpdatedState(candles)
    val nearStart by rememberUpdatedState(onNearStart)
    val closes = remember(candles) { candles.map { it.close } }
    val fast = remember(closes, showEma) { if (showEma) ema(closes, 20) else null }
    val slow = remember(closes, showEma) { if (showEma) ema(closes, 50) else null }

    // When a new candle appears while looking at older ones, stay where the user is.
    var newest by remember(frame) { mutableStateOf(0L) }
    LaunchedEffect(candles.lastOrNull()?.time) {
        if (newest != 0L && state.scroll > 0.5f) state.scroll += candles.count { it.time > newest }
        newest = candles.lastOrNull()?.time ?: 0L
    }
    var plotWidth by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(frame) {
        snapshotFlow { data.size - state.scroll - plotWidth / state.width }.collect { if (data.isNotEmpty() && plotWidth > 0 && it < 60) nearStart() }
    }

    Canvas(
        modifier.semantics { contentDescription = candles.lastOrNull()?.let { "Price chart, last ${format(it.close)}" } ?: "Price chart" }
            .pointerInput(Unit) {
                val minW = 1.5.dp.toPx(); val maxW = 40.dp.toPx(); val axis = 60.dp.toPx()
                fun limit() { state.scroll = state.scroll.coerceIn(-(size.width - axis) / state.width * .5f, (data.size - 5f).coerceAtLeast(0f)) }
                var fling: Job? = null
                var lastTap = 0L
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fling?.cancel()
                    val velocity = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                    val hadCross = state.cross != null
                    var mode = 0 // 0 undecided, 1 pan or zoom, 2 crosshair
                    var moved = Offset.Zero
                    // Counted from the touch itself: a finger is never perfectly still, so waiting for silence would never end.
                    val holdAt = System.currentTimeMillis() + viewConfiguration.longPressTimeoutMillis
                    while (true) {
                        val event = if (mode == 0) withTimeoutOrNull((holdAt - System.currentTimeMillis()).coerceAtLeast(1)) { awaitPointerEvent() } else awaitPointerEvent()
                        if (event == null) {
                            mode = 2; state.cross = down.position
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            continue
                        }
                        val fingers = event.changes.count { it.pressed }
                        if (fingers == 0) break
                        if (fingers >= 2) {
                            mode = 1; state.cross = null
                            val zoom = event.calculateZoom(); val old = state.width
                            state.width = (old * zoom).coerceIn(minW, maxW)
                            // Keep the candle between the fingers where it is.
                            val right = (size.width - axis - event.calculateCentroid(useCurrent = false).x).coerceAtLeast(0f)
                            state.scroll += right / old - right / state.width + event.calculatePan().x / state.width
                            limit(); velocity.resetTracking()
                        } else {
                            val c = event.changes.first { it.pressed }
                            val d = c.position - c.previousPosition
                            moved += d
                            if (mode == 0 && moved.getDistance() > viewConfiguration.touchSlop) { mode = 1; state.cross = null }
                            if (mode == 1) { state.scroll += d.x / state.width; limit(); velocity.addPosition(c.uptimeMillis, c.position) }
                            if (mode == 2) state.cross = c.position
                        }
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                    if (mode == 0) {
                        if (hadCross) state.cross = null
                        else if (down.uptimeMillis - lastTap < 300) { state.scroll = 0f; state.width = 8.dp.toPx() } // double tap: back to now
                        lastTap = down.uptimeMillis
                    }
                    if (mode == 1) {
                        val v = velocity.calculateVelocity().x
                        if (abs(v) > 200) fling = scope.launch {
                            var last = 0f
                            AnimationState(0f, v).animateDecay(exponentialDecay(1.6f)) { state.scroll += (value - last) / state.width; last = value; limit() }
                        }
                    }
                }
            }
    ) {
        if (candles.isEmpty()) return@Canvas
        val axisW = 60.dp.toPx(); val axisH = 22.dp.toPx()
        val w = size.width - axisW; val h = size.height - axisH
        if (w <= 0 || h <= 0) return@Canvas
        plotWidth = w
        val cw = state.width; val n = candles.size
        val gap = 10.dp.toPx()
        fun x(i: Int) = w - gap - (n - 1 - i - state.scroll) * cw - cw / 2
        val from = floor(n - 1 - state.scroll - w / cw - 1).toInt().coerceIn(0, n - 1)
        val to = ceil(n - state.scroll + gap / cw).toInt().coerceIn(from, n - 1)

        var lo = Double.MAX_VALUE; var hi = -Double.MAX_VALUE; var maxVol = 0.0
        for (i in from..to) { val c = candles[i]; lo = minOf(lo, c.low); hi = maxOf(hi, c.high); maxVol = maxOf(maxVol, c.volume) }
        if (hi <= lo) { hi += abs(hi) * .001 + 1e-9; lo -= abs(lo) * .001 + 1e-9 }
        val top = 12.dp.toPx(); val volH = if (maxVol > 0) h * .16f else 0f
        val priceH = h - volH - top - 10.dp.toPx()
        fun y(p: Double) = top + ((hi - p) / (hi - lo) * priceH).toFloat()
        fun priceAt(py: Float) = hi - (py - top) / priceH * (hi - lo)

        // Grid and price labels
        val step = niceStep(hi - lo, 6)
        val lastY = y(candles.last().close)
        var p = ceil(lo / step) * step
        while (p <= hi) {
            val py = y(p)
            drawLine(scheme.outlineVariant.copy(alpha = .6f), Offset(0f, py), Offset(w, py))
            if (abs(py - lastY) > 16.dp.toPx()) text(measurer, format(p), label, scheme.onSurfaceVariant, Offset(w + 6.dp.toPx(), py), axisW)
            p += step
        }
        // Time labels: every k-th candle, aligned so they travel with the chart
        val every = timeStep(ceil(90.dp.toPx() / cw).toInt(), frame.seconds)
        val zone = ZoneId.systemDefault()
        val offset = zone.rules.getOffset(Instant.ofEpochSecond(candles.last().time)).totalSeconds
        for (i in from..to) if (((candles[i].time + offset) / frame.seconds) % every == 0L) {
            val cx = x(i)
            if (cx < 24.dp.toPx() || cx > w - 24.dp.toPx()) continue
            drawLine(scheme.outlineVariant.copy(alpha = .4f), Offset(cx, 0f), Offset(cx, h))
            val t = Instant.ofEpochSecond(candles[i].time).atZone(zone)
            val pattern = when {
                every * frame.seconds >= 30 * 86_400L -> "MMM yy"
                every * frame.seconds >= 86_400 || t.toLocalTime().toSecondOfDay() < frame.seconds -> "d MMM"
                else -> "HH:mm"
            }
            val l = measurer.measure(t.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)), label)
            drawText(l, scheme.onSurfaceVariant, Offset(cx - l.size.width / 2, h + 4.dp.toPx()))
        }

        clipRect(right = w) {
            val body = (cw * .7f).coerceAtLeast(1f); val wick = (cw * .1f).coerceIn(1f, 1.5.dp.toPx())
            for (i in from..to) {
                val c = candles[i]; val color = if (c.close >= c.open) up else down
                if (maxVol > 0) { val vh = (c.volume / maxVol * volH).toFloat(); drawRect(color.copy(alpha = .22f), Offset(x(i) - body / 2, h - vh), Size(body, vh)) }
            }
            if (asLine) drawPath(Path().apply { for (i in from..to) if (i == from) moveTo(x(i), y(candles[i].close)) else lineTo(x(i), y(candles[i].close)) }, up, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
            else for (i in from..to) {
                val c = candles[i]; val color = if (c.close >= c.open) up else down
                drawLine(color, Offset(x(i), y(c.high)), Offset(x(i), y(c.low)), wick)
                val a = y(maxOf(c.open, c.close)); val b = y(minOf(c.open, c.close))
                drawRect(color, Offset(x(i) - body / 2, a), Size(body, (b - a).coerceAtLeast(1f)))
            }
            fun average(v: DoubleArray?, color: Color, dash: Boolean) {
                if (v == null) return
                drawPath(
                    Path().apply { for (i in from..to) if (i == from) moveTo(x(i), y(v[i])) else lineTo(x(i), y(v[i])) }, color,
                    style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round, pathEffect = if (dash) PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) else null)
                )
            }
            average(fast, Color(0xFFA6A6AE), false)
            average(slow, Color(0xFF7C7C85), true)
        }

        // Last price
        val last = candles.last()
        val ly = y(last.close)
        if (ly in 0f..h - volH) {
            val color = if (last.close >= last.open) up else down
            drawLine(color.copy(alpha = .7f), Offset(0f, ly), Offset(w, ly), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
            tag(measurer, format(last.close), label, color, Color(0xFF111114), Offset(w, ly), axisW)
        }

        // Crosshair
        val cross = state.cross
        val index = cross?.let { (n - 1 - state.scroll - (w - gap - cw / 2 - it.x) / cw).roundToInt().coerceIn(from, to) }
        if (state.picked != index) state.picked = index
        if (cross != null && index != null) {
            val cx = x(index); val cy = cross.y.coerceIn(0f, h)
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
            drawLine(scheme.onSurfaceVariant, Offset(cx, 0f), Offset(cx, h), pathEffect = dash)
            drawLine(scheme.onSurfaceVariant, Offset(0f, cy), Offset(w, cy), pathEffect = dash)
            if (cy < h - volH) tag(measurer, format(priceAt(cy)), label, Color(0xFF3A3A40), Color.White, Offset(w, cy), axisW)
            val pattern = if (frame.seconds >= 86_400) "d MMM yyyy" else "d MMM, HH:mm"
            val l = measurer.measure(Instant.ofEpochSecond(candles[index].time).atZone(zone).format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)), label)
            val lx = (cx - l.size.width / 2).coerceIn(6.dp.toPx(), w - l.size.width - 6.dp.toPx())
            drawRoundRect(Color(0xFF3A3A40), Offset(lx - 6.dp.toPx(), h + 1.dp.toPx()), Size(l.size.width + 12.dp.toPx(), axisH - 2.dp.toPx()), CornerRadius(4.dp.toPx()))
            drawText(l, Color.White, Offset(lx, h + 4.dp.toPx()))
        }
    }
}

private fun DrawScope.text(m: TextMeasurer, s: String, style: TextStyle, color: Color, at: Offset, max: Float) {
    val l = m.measure(s, style, maxLines = 1, softWrap = false)
    if (l.size.width <= max) drawText(l, color, Offset(at.x, at.y - l.size.height / 2))
}

private fun DrawScope.tag(m: TextMeasurer, s: String, style: TextStyle, bg: Color, fg: Color, at: Offset, width: Float) {
    val l = m.measure(s, style, maxLines = 1, softWrap = false)
    val hgt = l.size.height + 6.dp.toPx()
    drawRoundRect(bg, Offset(at.x + 1.dp.toPx(), at.y - hgt / 2), Size(width - 1.dp.toPx(), hgt), CornerRadius(4.dp.toPx()))
    drawText(l, fg, Offset(at.x + 6.dp.toPx(), at.y - l.size.height / 2))
}
