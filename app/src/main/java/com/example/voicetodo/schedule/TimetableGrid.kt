package com.example.voicetodo.schedule

import com.example.voicetodo.data.Area
import com.example.voicetodo.data.Block
import com.example.voicetodo.data.Table
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Rebuilds a printed timetable from words and their positions on the page. Works for PDFs and photos,
 * with days across the top or down the side. Cells like "3AIML15:1:DSA:(DSA-F13):L-506" are split into
 * subject, faculty, room and batch; plain cells ("Maths") are used as they are.
 *
 * Based on the parser from the owner's Class Compass project, plus the table's ruled lines, which tell
 * how many periods a merged cell (usually a lab) really covers.
 */
object TimetableGrid {
    /** Position in pixels, y growing downwards. */
    data class Word(val text: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float) {
        val cx get() = (x0 + x1) / 2; val cy get() = (y0 + y1) / 2; val h get() = y1 - y0
    }
    /** The page as brightness, 0 (black) to 255. */
    class Page(val width: Int, val height: Int, val light: (Int, Int) -> Int)

    data class Entry(val day: Int, val start: Int, val end: Int, val title: String, val note: String, val batch: String?)
    data class Result(val label: String, val entries: List<Entry>) {
        val batches: List<String> get() = entries.mapNotNull { it.batch }.distinct().sorted()

        /** School blocks for one batch, with back-to-back periods of the same class joined into one. */
        fun blocks(batch: String?): List<Block> {
            val joined = mutableListOf<Entry>()
            entries.filter { it.batch == null || it.batch == batch }.sortedWith(compareBy({ it.day }, { it.start })).forEach { e ->
                val p = joined.lastOrNull()
                if (p != null && p.day == e.day && p.end == e.start && p.title == e.title && p.note == e.note) joined[joined.lastIndex] = p.copy(end = e.end)
                else joined += e
            }
            return joined.groupBy { listOf(it.start, it.end, it.title, it.note) }.values.map { same ->
                val e = same.first()
                Block(title = e.title, startMin = e.start, endMin = e.end, days = same.fold(0) { m, s -> m or (1 shl s.day) }, kind = Table.SCHOOL, area = Area.SCHOOL, note = e.note)
            }
        }
    }
    class Unreadable(message: String) : Exception(message)

    private val DAY = Regex("(mon(day)?|tue(s(day)?)?|wed(s|nesday)?|thu(r(s(day)?)?)?|fri(day)?|sat(urday)?|sun(day)?)\\.?", RegexOption.IGNORE_CASE)
    private val DAYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
    private val TIME = Regex("(\\d{1,2})\\s*[:.]\\s*(\\d{2})\\s*(am|pm)?\\s*(?:-|–|—|to)\\s*(\\d{1,2})\\s*[:.]\\s*(\\d{2})\\s*(am|pm)?", RegexOption.IGNORE_CASE)
    private val ROOM = Regex("\\b[A-Z]{1,3}-?\\d{3,4}\\b")
    private val FREE = Regex("RECESS|LUNCH|BREAK|HOLIDAY|FREE", RegexOption.IGNORE_CASE)
    private val LIBRARY = Regex("LIBRARY|SELF.?STUDY", RegexOption.IGNORE_CASE)

    /** Text seen along the table: u runs across the days, v runs along the times. */
    private class Bit(val w: Word, val u: Float, val v: Float) { val text get() = w.text }
    private class Row(val v: Float, var start: Int, var end: Int)

    fun read(words: List<Word>, page: Page?): Result {
        val chunks = join(words)
        val named = chunks.filter { DAY.matches(it.text.trim()) }
        fun line(pos: (Word) -> Float) = named.map { a -> named.filter { abs(pos(it) - pos(a)) < a.h * 1.2f }.distinctBy { dayOf(it.text) } }.maxByOrNull { it.size }.orEmpty()
        val across = line { it.cy }; val down = line { it.cx }
        val flip = down.size > across.size
        val headers = (if (flip) down else across).sortedBy { if (flip) it.cy else it.cx }
        if (headers.size < 2) throw Unreadable("Couldn't find the weekdays. Is the whole timetable visible?")

        val bits = chunks.map { if (flip) Bit(it, it.cy, it.cx) else Bit(it, it.cx, it.cy) }
        val centers = headers.map { if (flip) it.cy else it.cx }
        val headV = headers.map { if (flip) it.cx else it.cy }.average().toFloat()
        val h = headers.map { it.h }.average().toFloat()
        val gap = centers.zipWithNext { a, b -> b - a }.min()
        val timeHead = bits.find { it.text.trim().equals("time", true) && it.u < centers[0] }
        val left = timeHead?.let { (it.u + centers[0]) / 2 } ?: (centers[0] - gap / 2)
        val edges = listOf(left) + centers.zipWithNext { a, b -> (a + b) / 2 } + (centers.last() + gap * .75f)
        val legend = if (flip) null else bits.filter { it.v > headV && Regex("SUBJECT.?CODE.*", RegexOption.IGNORE_CASE).matches(it.text.trim()) }.minByOrNull { it.v }

        val rows = rows(bits.filter { it.u < left && it.v > headV + h / 2 && it.v < (legend?.v ?: Float.MAX_VALUE) }.sortedBy { it.v }, h)
        if (rows.isEmpty()) throw Unreadable("Found the weekdays but no times like 9:00 - 9:45.")
        val pitch = rows.zipWithNext { a, b -> b.v - a.v }.minOrNull() ?: (rows[0].v - headV)
        val bottom = min(legend?.v ?: Float.MAX_VALUE, rows.last().v + pitch * 1.6f)

        val ruled = centers.map { c -> page?.let { lines(it, flip, c, gap * .3f, headV + h * .7f, bottom, h) }.orEmpty() }
        val useLines = ruled.sumOf { it.size } >= rows.size * centers.size / 3
        val middles = rows.zipWithNext { a, b -> (a.v + b.v) / 2 }

        val header = bits.filter { it.w.cy < headers.minOf { d -> d.y0 } }.joinToString("  ") { it.text }
        val division = Regex("DIVISION\\s*:?\\s*([A-Z0-9_]+(?: \\d[A-Z]+\\d+)?)", RegexOption.IGNORE_CASE).find(header)?.groupValues?.get(1)?.split("_", " ")?.last { it.isNotEmpty() }
        val core = division?.let { Regex("[A-Za-z]+").findAll(it).lastOrNull()?.value }
        val names = legend?.let { names(bits, it, h) }.orEmpty()

        val entries = mutableListOf<Entry>()
        headers.forEachIndexed { c, head ->
            val column = bits.filter { it.u >= edges[c] && it.u < edges[c + 1] && it.v > headV + h / 2 && it.v < bottom }
            val cuts = listOf(headV + h / 2) + (if (useLines) ruled[c] else middles) + bottom
            val cells = cuts.zipWithNext { a, b -> rows.filter { it.v > a && it.v < b } to text(column.filter { it.v > a && it.v < b }.map { it.w }) }
                .filter { it.first.isNotEmpty() }
            fun add(p: Parsed, start: Int, end: Int) {
                val lab = p.batch != null || p.room?.startsWith("L-") == true
                val full = names[p.subject.uppercase()] ?: if (p.subject.length > 5 && p.subject == p.subject.uppercase()) p.subject.lowercase().replaceFirstChar(Char::uppercase) else p.subject
                entries += Entry(dayOf(head.text), start, end, full + if (lab && !full.contains("lab", true)) " lab" else "", listOfNotNull(p.room, p.faculty).joinToString(", "), p.batch)
            }
            cells.forEachIndexed { i, (covered, text) ->
                var end = covered.last().end
                var found = parse(text, core)
                if (found.size > 1 && found.all { it.batch == null }) {
                    // One class per period with the line between them missing, or else one per batch.
                    if (found.size == covered.size) {
                        found.zip(covered).forEach { (p, row) -> add(p, row.start, row.end) }
                        return@forEachIndexed
                    }
                    found = found.mapIndexed { n, p -> Parsed("${n + 1}", p.subject, p.faculty, p.room) }
                }
                // Without lines, a lab followed by an empty period is taken to be a double one.
                val next = cells.getOrNull(i + 1)
                if (!useLines && found.any { it.batch != null } && next != null && next.second.isBlank() && next.first.first().start == end) end = next.first.last().end
                found.forEach { add(it, covered.first().start, end) }
            }
        }
        if (entries.isEmpty()) throw Unreadable("Found the table but couldn't read any classes in it.")
        val semester = Regex("SEMESTER\\s*:?\\s*(\\d+)", RegexOption.IGNORE_CASE).find(header)?.groupValues?.get(1)
        return Result(listOfNotNull(division, semester?.let { "semester $it" }).joinToString(", "), entries)
    }

    private fun dayOf(s: String) = DAYS.indexOf(s.trim().take(3).lowercase())

    /** Joins words that sit next to each other on one line. */
    private fun join(words: List<Word>): List<Word> {
        val out = mutableListOf<Word>()
        words.filter { it.text.isNotBlank() }.sortedBy { it.x0 }.forEach { w ->
            val i = out.indexOfLast { abs(it.cy - w.cy) < min(it.h, w.h) * .5f && w.x0 - it.x1 < max(it.h, w.h) * .6f && w.x0 - it.x1 > -w.h * .5f }
            if (i < 0) out += w.copy(text = w.text.trim())
            else out[i].let { o -> out[i] = Word(o.text + " " + w.text.trim(), o.x0, min(o.y0, w.y0), max(o.x1, w.x1), max(o.y1, w.y1)) }
        }
        return out
    }

    /** Reading order inside a cell. */
    private fun text(cell: List<Word>): String {
        val lines = mutableListOf<MutableList<Word>>()
        cell.sortedBy { it.cy }.forEach { w -> lines.lastOrNull()?.takeIf { abs(it[0].cy - w.cy) < w.h * .5f }?.add(w) ?: lines.add(mutableListOf(w)) }
        return lines.joinToString(" ") { l -> l.sortedBy { it.x0 }.joinToString(" ") { it.text } }
    }

    private fun rows(column: List<Bit>, h: Float): List<Row> {
        val rows = mutableListOf<Row>()
        val buffer = mutableListOf<Bit>()
        var last = -1
        for (b in column) {
            if (buffer.isNotEmpty() && b.v - buffer.last().v > h * 3) buffer.clear()
            buffer += b
            // Photos: "2:1o" is 2:10.
            val clean = text(buffer.map { it.w }).replace(Regex("(?<=[\\d:.])[oO]"), "0").replace(Regex("(?<=[\\d:.])[lI|]"), "1")
            val m = TIME.find(clean) ?: continue
            val (h1, m1, a1, h2, m2, a2) = m.destructured
            var start = minutes(h1.toInt(), m1.toInt(), a1.ifEmpty { a2 }); var end = minutes(h2.toInt(), m2.toInt(), a2)
            // Without am/pm: a day never runs backwards, so 12:20 then 1:15 means afternoon.
            if (start < last && start < 720) start += 720
            if (end <= start && end < 720) end += 720
            if (end > start) { rows += Row(buffer.map { it.v }.average().toFloat(), start, end); last = start }
            buffer.clear()
        }
        return rows
    }

    private fun minutes(h: Int, m: Int, ap: String) = when {
        ap.equals("pm", true) && h < 12 -> h + 12; ap.equals("am", true) && h == 12 -> 0; else -> h
    } * 60 + m

    /** Where ruled lines cross the middle of one column. */
    private fun lines(page: Page, flip: Boolean, u: Float, half: Float, from: Float, to: Float, h: Float): List<Float> {
        fun light(a: Float, b: Int): Int {
            val x = if (flip) b else a.toInt(); val y = if (flip) a.toInt() else b
            return if (x in 0 until page.width && y in 0 until page.height) page.light(x, y) else 255
        }
        val away = max(4, (h * .5f).toInt())
        val found = mutableListOf<Float>()
        for (v in from.toInt()..to.toInt()) {
            var dark = 0; var lighter = 0; var darker = 0
            for (i in 0 until 60) {
                val a = u - half + 2 * half * i / 59
                val here = (-1..1).minOf { light(a, v + it) }
                val above = light(a, v - away); val below = light(a, v + away)
                if (here < min(above, below) - 30) dark++
                if (below - above > 60) lighter++ else if (above - below > 60) darker++
            }
            // A ruled line, or the edge of a coloured cell.
            if (maxOf(dark, lighter, darker) >= 51 && (found.isEmpty() || v - found.last() > h * .5f)) found += v.toFloat()
        }
        return found
    }

    /** "DSA" -> "Data Structure & Algorithms", from the table under the timetable. */
    private fun names(bits: List<Bit>, legend: Bit, h: Float): Map<String, String> {
        val heads = bits.filter { abs(it.v - legend.v) < h }
        val full = heads.find { Regex("SUBJECT.?NAME", RegexOption.IGNORE_CASE).containsMatchIn(it.text) } ?: return emptyMap()
        val short = heads.find { Regex("SHORT.?NAME", RegexOption.IGNORE_CASE).containsMatchIn(it.text) && it !== full && !it.text.contains("FACULTY", true) } ?: return emptyMap()
        fun under(head: Bit) = bits.filter { b -> b.v > legend.v + h * .5f && heads.minBy { abs(it.u - b.u) } === head }
        val shorts = under(short).filter { Regex("[A-Z&]{1,8}( LAB.*)?").matches(it.text) }
        return under(full).filter { !it.text.trim().endsWith(":") }
            .mapNotNull { n -> shorts.minByOrNull { abs(it.v - n.v) }?.takeIf { abs(it.v - n.v) < h * 2.2f }?.let { it to n } }
            .groupBy({ it.first }, { it.second }).filterKeys { "LAB" !in it.text }
            .map { (s, parts) -> s.text to parts.sortedBy { it.v }.joinToString(" ") { it.text } }.toMap()
    }

    internal class Parsed(val batch: String?, val subject: String, val faculty: String?, val room: String?)

    internal fun parse(cell: String, core: String?): List<Parsed> {
        val clean = cell.replace(Regex("([A-Za-z])-\\s+"), "$1-").replace(Regex("\\s+"), " ").trim()
        if (clean.none(Char::isLetterOrDigit)) return emptyList()
        val pieces = clean.split(Regex("(?=\\b\\d?\\s?${core ?: "[A-Z]{2,}"}\\s?\\d+\\s?:)", RegexOption.IGNORE_CASE)).map { it.trim(' ', ',') }.filter { it.isNotEmpty() }
        val found = pieces.mapNotNull { one(it, core) }
        return found
    }

    private fun one(text: String, core: String?): Parsed? {
        if (":" !in text) {
            if (FREE.containsMatchIn(text)) return null
            if (LIBRARY.containsMatchIn(text)) return Parsed(null, "Library", null, ROOM.find(text)?.value)
            val room = ROOM.find(text)?.value
            val subject = (if (room != null) text.replace(room, "") else text).trim(' ', '-', ',', '(', ')')
            return if (subject.none(Char::isLetter)) null else Parsed(null, subject, null, room)
        }
        val parts = text.split(":").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        val division = Regex("\\d?\\s?${core ?: "[A-Z]{2,}"}\\s?\\d+", RegexOption.IGNORE_CASE)
        if (parts.isNotEmpty() && division.matches(parts[0])) parts.removeAt(0)
        val batch = parts.firstOrNull()?.takeIf { it.length == 1 && it[0].isDigit() }?.also { parts.removeAt(0) }
        val at = parts.indexOfLast { ROOM.containsMatchIn(it) }
        val room = if (at >= 0) ROOM.find(parts.removeAt(at))!!.value.let { r -> if ('-' in r) r else r.replace(Regex("(?<=[A-Z])(?=\\d)"), "-") } else null
        // Photos often turn the letter O into a zero.
        val subject = parts.removeFirstOrNull()?.let { s -> if (s.any(Char::isLetter) && s.none { it in '1'..'9' }) s.replace('0', 'O') else s.replace(Regex("^1(?=[A-Z])"), "I") }
            ?.let { s -> if (s.length <= 5 && s.count(Char::isUpperCase) >= 2) s.uppercase() else s } ?: return null
        if (FREE.containsMatchIn(subject)) return null
        val faculty = parts.map { it.filter { c -> c !in "()," }.trim() }.filter { it.isNotEmpty() && it.toIntOrNull() == null }.joinToString("/").ifEmpty { null }
        return Parsed(batch, subject, faculty, room)
    }
}
