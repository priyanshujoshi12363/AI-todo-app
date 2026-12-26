package com.example.voicetodo.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Todo::class, Note::class, Block::class, BlockLog::class, Goal::class, Milestone::class,
        Habit::class, HabitLog::class, Problem::class, ChessSolve::class, Channel::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun todoDao(): TodoDao
    abstract fun noteDao(): NoteDao
    abstract fun hubDao(): HubDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "voice-todo.db"
                )
                    .addMigrations(MIGRATION_4_5)
                    // Only pre-release versions may be reset. From v4 on, write a migration: this is real user data.
                    .fallbackToDestructiveMigrationFrom(1, 2, 3)
                    .build().also { INSTANCE = it }
            }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val pk = "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"
                listOf(
                    "ALTER TABLE `todos` ADD COLUMN `doneAt` INTEGER",
                    "CREATE TABLE IF NOT EXISTS `blocks` ($pk, `title` TEXT NOT NULL, `startMin` INTEGER NOT NULL, `endMin` INTEGER NOT NULL, `days` INTEGER NOT NULL, `kind` TEXT NOT NULL, `area` TEXT NOT NULL, `vibrate` INTEGER NOT NULL, `note` TEXT NOT NULL)",
                    "CREATE TABLE IF NOT EXISTS `block_logs` (`blockId` INTEGER NOT NULL, `day` INTEGER NOT NULL, PRIMARY KEY(`blockId`, `day`))",
                    "CREATE TABLE IF NOT EXISTS `goals` ($pk, `title` TEXT NOT NULL, `why` TEXT NOT NULL, `strategy` TEXT NOT NULL, `area` TEXT NOT NULL, `deadline` INTEGER, `createdAt` INTEGER NOT NULL)",
                    "CREATE TABLE IF NOT EXISTS `milestones` ($pk, `goalId` INTEGER NOT NULL, `title` TEXT NOT NULL, `position` INTEGER NOT NULL, `doneAt` INTEGER)",
                    "CREATE TABLE IF NOT EXISTS `habits` ($pk, `title` TEXT NOT NULL, `days` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
                    "CREATE TABLE IF NOT EXISTS `habit_logs` (`habitId` INTEGER NOT NULL, `day` INTEGER NOT NULL, PRIMARY KEY(`habitId`, `day`))",
                    "CREATE TABLE IF NOT EXISTS `problems` ($pk, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `question` TEXT NOT NULL, `hint` TEXT NOT NULL, `answer` TEXT NOT NULL, `solution` TEXT NOT NULL, `difficulty` INTEGER NOT NULL, `solvedAt` INTEGER)",
                    "CREATE TABLE IF NOT EXISTS `chess_solves` (`puzzleId` TEXT NOT NULL, `solvedAt` INTEGER NOT NULL, `clean` INTEGER NOT NULL, PRIMARY KEY(`puzzleId`))",
                    "CREATE TABLE IF NOT EXISTS `channels` (`channelId` TEXT NOT NULL, `name` TEXT NOT NULL, `topic` TEXT NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`channelId`))"
                ).forEach(db::execSQL)
            }
        }
    }
}
