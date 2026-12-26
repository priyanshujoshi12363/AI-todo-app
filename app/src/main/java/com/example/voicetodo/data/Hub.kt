package com.example.voicetodo.data

import com.example.voicetodo.schedule.Schedule.runsOn
import java.time.LocalDate
import androidx.room.Transaction
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The day you design for yourself, and the periods your school sets. */
enum class Table { MY_DAY, SCHOOL }

/** What kind of time a block is. Goals reuse this so colours mean the same thing everywhere. */
enum class Area(val label: String) {
    BUILD("Build"), SCHOOL("School"), STUDY("Study"), SKILL("Skill"),
    HEALTH("Health"), REST("Rest"), OTHER("Other")
}

/** Weekdays as a bitmask, bit 0 = Monday. */
const val EVERY_DAY = 0b1111111
const val WEEKDAYS = 0b0011111

@Entity(tableName = "blocks")
data class Block(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** Minutes from midnight. An end at or before the start runs past midnight. */
    val startMin: Int,
    val endMin: Int,
    val days: Int = EVERY_DAY,
    val kind: Table = Table.MY_DAY,
    val area: Area = Area.OTHER,
    val vibrate: Boolean = true,
    val note: String = ""
) {
    val lengthMin: Int get() = if (endMin > startMin) endMin - startMin else endMin + 1440 - startMin
}

@Entity(tableName = "block_logs", primaryKeys = ["blockId", "day"])
data class BlockLog(val blockId: Long, val day: Long)

@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val why: String = "",
    val strategy: String = "",
    val area: Area = Area.BUILD,
    /** Epoch day, or null when open-ended. */
    val deadline: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "milestones")
data class Milestone(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val title: String,
    val position: Int = 0,
    val doneAt: Long? = null
)

@Entity(tableName = "habits")
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val days: Int = EVERY_DAY,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "habit_logs", primaryKeys = ["habitId", "day"])
data class HabitLog(val habitId: Long, val day: Long)

enum class ProblemKind { MATH, AI, ADVANCED }

@Entity(tableName = "problems")
data class Problem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: ProblemKind,
    val title: String,
    val question: String,
    val hint: String = "",
    val answer: String = "",
    val solution: String = "",
    /** 1 = warm-up, 2 = hard, 3 = brutal. */
    val difficulty: Int = 2,
    val solvedAt: Long? = null
)

@Entity(tableName = "chess_solves")
data class ChessSolve(@PrimaryKey val puzzleId: String, val solvedAt: Long, val clean: Boolean)

@Entity(tableName = "channels")
data class Channel(@PrimaryKey val channelId: String, val name: String, val topic: String, val position: Int = 0)

@Dao
interface HubDao {
    @Query("SELECT * FROM blocks ORDER BY startMin") fun blocks(): Flow<List<Block>>
    @Query("SELECT * FROM blocks ORDER BY startMin") suspend fun blocksNow(): List<Block>
    @Upsert suspend fun save(block: Block)
    @Insert suspend fun insertBlocks(blocks: List<Block>)
    @Query("DELETE FROM blocks WHERE id = :id") suspend fun deleteBlock(id: Long)
    @Query("DELETE FROM blocks WHERE kind = :kind") suspend fun clearTable(kind: Table)
    @Transaction suspend fun replaceTable(kind: Table, blocks: List<Block>): List<Block> {
        val old = blocksNow().filter { it.kind == kind }
        clearTable(kind); insertBlocks(blocks)
        return old
    }

    @Insert suspend fun insertBlock(block: Block): Long
    @Query("SELECT * FROM block_logs WHERE blockId = :id") suspend fun logsOf(id: Long): List<BlockLog>
    /** Applies [change] to one timetable and returns how it was. A new block split off [splitFrom] keeps that block's ticks. */
    @Transaction suspend fun editTable(kind: Table, splitFrom: Long? = null, change: (List<Block>) -> List<Block>): List<Block> {
        val old = blocksNow().filter { it.kind == kind }
        val new = change(old)
        val kept = new.map { it.id }.toSet()
        old.filter { it.id !in kept }.forEach { deleteBlock(it.id) }
        for (b in new) {
            if (b.id != 0L) { if (b !in old) save(b) }
            else {
                val id = insertBlock(b)
                if (splitFrom != null) logsOf(splitFrom).filter { runsOn(b.days, LocalDate.ofEpochDay(it.day).dayOfWeek) }.forEach { log(BlockLog(id, it.day)) }
            }
        }
        return old
    }

    @Query("SELECT * FROM block_logs WHERE day >= :since") fun blockLogs(since: Long): Flow<List<BlockLog>>
    @Query("SELECT * FROM block_logs WHERE day = :day") suspend fun blockLogsOn(day: Long): List<BlockLog>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun log(log: BlockLog)
    @Query("DELETE FROM block_logs WHERE blockId = :id AND day = :day") suspend fun unlogBlock(id: Long, day: Long)

    @Query("SELECT * FROM goals ORDER BY createdAt") fun goals(): Flow<List<Goal>>
    @Query("SELECT * FROM goals ORDER BY createdAt") suspend fun goalsNow(): List<Goal>
    @Insert suspend fun insert(goal: Goal): Long
    @Upsert suspend fun save(goal: Goal)
    @Query("DELETE FROM goals WHERE id = :id") suspend fun deleteGoal(id: Long)

    @Query("SELECT * FROM milestones ORDER BY position, id") fun milestones(): Flow<List<Milestone>>
    @Query("SELECT * FROM milestones ORDER BY position, id") suspend fun milestonesNow(): List<Milestone>
    @Upsert suspend fun save(milestone: Milestone)
    @Insert suspend fun insertMilestones(items: List<Milestone>)
    @Query("DELETE FROM milestones WHERE id = :id") suspend fun deleteMilestone(id: Long)
    @Query("DELETE FROM milestones WHERE goalId = :goalId") suspend fun deleteMilestonesOf(goalId: Long)

    @Query("SELECT * FROM habits ORDER BY createdAt") fun habits(): Flow<List<Habit>>
    @Query("SELECT * FROM habits ORDER BY createdAt") suspend fun habitsNow(): List<Habit>
    @Upsert suspend fun save(habit: Habit)
    @Query("DELETE FROM habits WHERE id = :id") suspend fun deleteHabit(id: Long)
    @Query("SELECT * FROM habit_logs") fun habitLogs(): Flow<List<HabitLog>>
    @Query("SELECT * FROM habit_logs WHERE day = :day") suspend fun habitLogsOn(day: Long): List<HabitLog>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun log(log: HabitLog)
    @Query("DELETE FROM habit_logs WHERE habitId = :id AND day = :day") suspend fun unlogHabit(id: Long, day: Long)
    @Query("DELETE FROM habit_logs WHERE habitId = :id") suspend fun deleteHabitLogs(id: Long)

    @Query("SELECT * FROM problems ORDER BY id") fun problems(): Flow<List<Problem>>
    @Query("SELECT COUNT(*) FROM problems") suspend fun problemCount(): Int
    @Insert suspend fun insertProblems(items: List<Problem>)
    @Upsert suspend fun save(problem: Problem)
    @Query("DELETE FROM problems WHERE id = :id") suspend fun deleteProblem(id: Long)

    @Query("SELECT * FROM chess_solves") fun chessSolves(): Flow<List<ChessSolve>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun log(solve: ChessSolve)

    @Query("SELECT * FROM channels ORDER BY position, name") fun channels(): Flow<List<Channel>>
    @Upsert suspend fun save(channel: Channel)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertChannels(items: List<Channel>)
    @Query("DELETE FROM channels WHERE channelId = :id") suspend fun deleteChannel(id: String)
}
