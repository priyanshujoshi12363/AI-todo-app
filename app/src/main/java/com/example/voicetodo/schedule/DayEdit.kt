package com.example.voicetodo.schedule

import com.example.voicetodo.data.Block

/** Changes to a timetable where one block can repeat on several days. Days are bits, Monday first. */
object DayEdit {
    /** Takes a block off [days] and leaves its other days alone. */
    fun remove(blocks: List<Block>, id: Long, days: Int): List<Block> =
        blocks.mapNotNull { b -> if (b.id != id) b else b.copy(days = b.days and days.inv()).takeIf { it.days != 0 } }

    /** Takes everything off [days]. */
    fun clear(blocks: List<Block>, days: Int): List<Block> =
        blocks.mapNotNull { b -> b.copy(days = b.days and days.inv()).takeIf { it.days != 0 } }

    /** Saves [edited] for one [day] only. If the block repeats, that day gets its own copy. */
    fun changeOn(blocks: List<Block>, edited: Block, day: Int): List<Block> {
        val old = blocks.firstOrNull { it.id == edited.id }
        return if (old == null || old.days == day) blocks.map { if (it.id == edited.id) edited.copy(days = day) else it }
        else remove(blocks, edited.id, day) + edited.copy(id = 0, days = day)
    }

    /** Puts a block on more days, at [start]. Days that already have the same block at that time are skipped. */
    fun copyBlock(blocks: List<Block>, block: Block, to: Int, start: Int = block.startMin): List<Block> {
        val copy = block.copy(id = 0, startMin = start, endMin = (start + block.lengthMin) % 1440, days = 0)
        val days = blocks.filter { it.copy(id = 0, days = 0) == copy }.fold(to) { d, same -> d and same.days.inv() }
        return when {
            days == 0 -> blocks
            start == block.startMin -> blocks.map { if (it.id == block.id) it.copy(days = it.days or days) else it }
            else -> blocks + copy.copy(days = days)
        }
    }

    /** Copies everything on [from] to the days in [to], optionally emptying those days first. */
    fun copyDay(blocks: List<Block>, from: Int, to: Int, replace: Boolean): List<Block> {
        val days = to and from.inv()
        val start = if (replace) clear(blocks, days) else blocks
        return start.filter { it.days and from != 0 }.fold(start) { all, b -> copyBlock(all, all.first { it.id == b.id }, days) }
    }
}
