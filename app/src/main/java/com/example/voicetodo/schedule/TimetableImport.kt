package com.example.voicetodo.schedule

import com.example.voicetodo.data.Area
import com.example.voicetodo.data.Block
import com.example.voicetodo.data.EVERY_DAY
import com.example.voicetodo.data.Table
import com.example.voicetodo.data.WEEKDAYS

/**
 * Turns a pasted timetable into blocks. One entry per line, day names as headings or prefixes:
 *
 *   Monday
 *   9:00-9:45 Maths
 *   10 to 11am Physics
 *   Tue, Thu: 2-3pm Computer lab
 */
object TimetableImport {
    data class Result(val blocks: List<Block>, val skipped: List<String>)

    private val dayNames = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
    private const val DAY = "(?:mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun)(?:day|sday|nesday|rsday|urday)?"
    private val dayPrefix = Regex(
        "^((?:$DAY\\b[\\s,&/-]*(?:and\\s+|to\\s+)?)+|daily|every ?day|weekdays?|weekends?)\\s*[:\\-–]?\\s*", RegexOption.IGNORE_CASE
    )
    private const val T = "(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm)?"
    private val range = Regex("$T\\s*(?:-|–|—|to|till|until)\\s*$T\\b", RegexOption.IGNORE_CASE)

    fun parse(text: String, kind: Table): Result {
        var days = if (kind == Table.SCHOOL) WEEKDAYS else EVERY_DAY
        val blocks = mutableListOf<Block>()
        val skipped = mutableListOf<String>()
        var lastStart = -1

        for (raw in text.lines()) {
            var line = raw.trim().trimStart('•', '*', '|', '-').trim()
            if (line.isEmpty()) continue
            var lineDays = days
            dayPrefix.find(line)?.let { m ->
                lineDays = parseDays(m.groupValues[1])
                line = line.substring(m.range.last + 1).trim()
                lastStart = -1
                if (line.isEmpty()) days = lineDays
            }
            if (line.isEmpty()) continue

            val m = range.find(line)
            if (m == null) { skipped += raw.trim(); continue }
            val g = m.groupValues
            val apEnd = g[6].lowercase()
            // "2-3pm": the pm belongs to both, unless that puts the start after the end ("11-1pm").
            var apStart = g[3].lowercase()
            val h1 = g[1].toInt(); val h2 = g[4].toInt()
            if (apStart.isEmpty() && apEnd.isNotEmpty() && h1 % 12 <= h2 % 12) apStart = apEnd
            var start = minutes(h1, g[2], apStart)
            var end = minutes(h2, g[5], apEnd)
            if (start == null || end == null) { skipped += raw.trim(); continue }
            // No am/pm written: "12:30-1:15" or a list running 11, 12, 1, 2 means afternoon.
            if (apStart.isEmpty() && start < lastStart && start < 720) start += 720
            if (apEnd.isEmpty() && end <= start && end < 720 && end + 720 > start) end += 720
            if (start == end) { skipped += raw.trim(); continue }
            lastStart = start

            val title = line.removeRange(m.range).trim(' ', ':', '-', '–', '—', '|', ',', '\t').ifBlank { "Untitled" }
            blocks += Block(
                title = title, startMin = start, endMin = end % 1440, days = lineDays, kind = kind,
                area = if (kind == Table.SCHOOL) Area.SCHOOL else guessArea(title)
            )
        }
        return Result(blocks, skipped)
    }

    private fun minutes(h: Int, m: String, ap: String): Int? {
        val min = m.toIntOrNull() ?: 0
        if (h !in 0..24 || min !in 0..59) return null
        val hour = when {
            ap == "pm" && h in 1..11 -> h + 12
            ap == "am" && h == 12 -> 0
            else -> h % 24
        }
        return hour * 60 + min
    }

    private fun parseDays(s: String): Int {
        val t = s.lowercase()
        if (t.startsWith("daily") || t.startsWith("every")) return EVERY_DAY
        if (t.startsWith("weekday")) return WEEKDAYS
        if (t.startsWith("weekend")) return EVERY_DAY and WEEKDAYS.inv()
        val found = Regex("mon|tue|wed|thu|fri|sat|sun").findAll(t).map { it.value to it.range }.toList()
        val span = Regex("^\\s*$DAY\\s*(?:-|–|to)\\s*$DAY\\s*$").matches(t)
        if (span && found.size == 2) {
            val a = dayNames.indexOf(found[0].first); val b = dayNames.indexOf(found[1].first)
            var mask = 0; var i = a
            while (true) { mask = mask or (1 shl i); if (i == b) break; i = (i + 1) % 7 }
            return mask
        }
        return found.fold(0) { acc, (n, _) -> acc or (1 shl dayNames.indexOf(n)) }
    }

    fun guessArea(title: String): Area {
        val t = title.lowercase()
        fun has(vararg w: String) = w.any { it in t }
        return when {
            has("startup", "build", "code", "project", "ship", "deep work", "product", "founder") -> Area.BUILD
            has("school", "class", "college", "lecture") -> Area.SCHOOL
            has("study", "homework", "math", "physics", "chem", "revision", "read") -> Area.STUDY
            has("guitar", "chess", "practice", "piano", "english") -> Area.SKILL
            has("gym", "run", "workout", "exercise", "walk", "meditat", "yoga", "wake", "sleep") -> Area.HEALTH
            has("lunch", "dinner", "breakfast", "break", "rest", "free", "chill") -> Area.REST
            else -> Area.OTHER
        }
    }
}
