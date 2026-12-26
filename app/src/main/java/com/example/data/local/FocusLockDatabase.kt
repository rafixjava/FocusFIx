package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "daily_usage",
    primaryKeys = ["dayKey", "packageName"],
)
data class DailyUsageEntity(
    val dayKey: String,
    val packageName: String,
    val usedMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "app_limits")
data class AppLimitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val isGroup: Boolean,
    val dailyLimitMs: Long,
    val isPaused: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "limit_members",
    primaryKeys = ["limitId", "packageName"],
    foreignKeys = [
        ForeignKey(
            entity = AppLimitEntity::class,
            parentColumns = ["id"],
            childColumns = ["limitId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["limitId"]),
        Index(value = ["packageName"]),
    ],
)
data class LimitMemberEntity(
    val limitId: Long,
    val packageName: String,
)

@Entity(
    tableName = "warning_events",
    primaryKeys = ["dayKey", "limitId", "threshold"],
)
data class WarningEventEntity(
    val dayKey: String,
    val limitId: Long,
    val threshold: String,
    val sentAtEpochMs: Long,
)

@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val kind: String,
    val daysOfWeekMask: Int,
    val startMinutesOfDay: Int,
    val endMinutesOfDay: Int,
    val isPaused: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "schedule_members",
    primaryKeys = ["scheduleId", "packageName"],
    foreignKeys = [
        ForeignKey(
            entity = ScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["scheduleId"]),
        Index(value = ["packageName"]),
    ],
)
data class ScheduleMemberEntity(
    val scheduleId: Long,
    val packageName: String,
)

@Entity(tableName = "strict_mode_reasons")
data class StrictModeReasonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val actionKind: String,
    val targetName: String,
    val reason: String,
    val createdAtEpochMs: Long,
)

data class AppLimitWithMembers(
    @Embedded val limit: AppLimitEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "limitId",
    )
    val members: List<LimitMemberEntity>,
)

data class ScheduleWithMembers(
    @Embedded val schedule: ScheduleEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "scheduleId",
    )
    val members: List<ScheduleMemberEntity>,
)

@Dao
interface DailyUsageDao {
    @Query("SELECT * FROM daily_usage WHERE dayKey = :dayKey ORDER BY usedMs DESC")
    fun observeUsageForDay(dayKey: String): Flow<List<DailyUsageEntity>>

    @Query("SELECT * FROM daily_usage WHERE dayKey >= :fromDayKey ORDER BY dayKey ASC")
    fun observeUsageSince(fromDayKey: String): Flow<List<DailyUsageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<DailyUsageEntity>)

    @Query("DELETE FROM daily_usage WHERE dayKey < :oldestDayKeyToKeep")
    suspend fun pruneOlderThan(oldestDayKeyToKeep: String)

    @Query("DELETE FROM daily_usage")
    suspend fun deleteAll()
}

@Dao
interface LimitDao {
    @Transaction
    @Query("SELECT * FROM app_limits ORDER BY createdAtEpochMs DESC")
    fun observeAllLimitsWithMembers(): Flow<List<AppLimitWithMembers>>

    @Transaction
    @Query("SELECT * FROM app_limits ORDER BY createdAtEpochMs DESC")
    suspend fun getAllLimitsWithMembers(): List<AppLimitWithMembers>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLimit(limit: AppLimitEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMembers(members: List<LimitMemberEntity>)

    @Query("DELETE FROM limit_members WHERE limitId = :limitId")
    suspend fun deleteMembersForLimit(limitId: Long)

    @Query("UPDATE app_limits SET isPaused = :isPaused WHERE id = :limitId")
    suspend fun setPaused(limitId: Long, isPaused: Boolean)

    @Query("DELETE FROM app_limits WHERE id = :limitId")
    suspend fun deleteLimitById(limitId: Long)

    @Query("DELETE FROM app_limits")
    suspend fun deleteAllLimits()

    @Transaction
    suspend fun saveLimitWithMembers(
        limitId: Long,
        name: String,
        isGroup: Boolean,
        dailyLimitMs: Long,
        isPaused: Boolean,
        packageNames: List<String>,
        createdAtEpochMs: Long,
    ): Long {
        val savedId = insertLimit(
            AppLimitEntity(
                id = limitId,
                name = name,
                isGroup = isGroup,
                dailyLimitMs = dailyLimitMs,
                isPaused = isPaused,
                createdAtEpochMs = createdAtEpochMs,
            ),
        )
        deleteMembersForLimit(savedId)
        val distinctPackages = packageNames.distinct().filter { it.isNotBlank() }
        if (distinctPackages.isNotEmpty()) {
            insertMembers(distinctPackages.map { LimitMemberEntity(savedId, it) })
        }
        return savedId
    }
}

@Dao
interface WarningEventDao {
    @Query("SELECT * FROM warning_events WHERE dayKey = :dayKey")
    suspend fun getSentForDay(dayKey: String): List<WarningEventEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markSent(events: List<WarningEventEntity>)

    @Query("DELETE FROM warning_events WHERE dayKey < :oldestDayKeyToKeep")
    suspend fun pruneOlderThan(oldestDayKeyToKeep: String)

    @Query("DELETE FROM warning_events")
    suspend fun deleteAll()
}

@Dao
interface ScheduleDao {
    @Transaction
    @Query("SELECT * FROM schedules ORDER BY createdAtEpochMs DESC")
    suspend fun getAllSchedulesWithMembers(): List<ScheduleWithMembers>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: ScheduleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMembers(members: List<ScheduleMemberEntity>)

    @Query("DELETE FROM schedule_members WHERE scheduleId = :scheduleId")
    suspend fun deleteMembersForSchedule(scheduleId: Long)

    @Query("UPDATE schedules SET isPaused = :isPaused WHERE id = :scheduleId")
    suspend fun setPaused(scheduleId: Long, isPaused: Boolean)

    @Query("DELETE FROM schedules WHERE id = :scheduleId")
    suspend fun deleteScheduleById(scheduleId: Long)

    @Query("DELETE FROM schedules")
    suspend fun deleteAllSchedules()

    @Transaction
    suspend fun saveScheduleWithMembers(
        scheduleId: Long,
        name: String,
        kind: String,
        daysOfWeekMask: Int,
        startMinutesOfDay: Int,
        endMinutesOfDay: Int,
        isPaused: Boolean,
        packageNames: List<String>,
        createdAtEpochMs: Long,
    ): Long {
        val savedId = insertSchedule(
            ScheduleEntity(
                id = scheduleId,
                name = name,
                kind = kind,
                daysOfWeekMask = daysOfWeekMask,
                startMinutesOfDay = startMinutesOfDay,
                endMinutesOfDay = endMinutesOfDay,
                isPaused = isPaused,
                createdAtEpochMs = createdAtEpochMs,
            ),
        )
        deleteMembersForSchedule(savedId)
        val distinctPackages = packageNames.distinct().filter { it.isNotBlank() }
        if (distinctPackages.isNotEmpty()) {
            insertMembers(distinctPackages.map { ScheduleMemberEntity(savedId, it) })
        }
        return savedId
    }
}

@Dao
interface StrictModeReasonDao {
    @Query("SELECT COUNT(*) FROM strict_mode_reasons")
    suspend fun count(): Int

    @Insert
    suspend fun insert(entry: StrictModeReasonEntity)

    @Query("DELETE FROM strict_mode_reasons")
    suspend fun deleteAll()
}

@Database(
    entities = [
        DailyUsageEntity::class,
        AppLimitEntity::class,
        LimitMemberEntity::class,
        WarningEventEntity::class,
        ScheduleEntity::class,
        ScheduleMemberEntity::class,
        StrictModeReasonEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class FocusLockDatabase : RoomDatabase() {
    abstract fun dailyUsageDao(): DailyUsageDao
    abstract fun limitDao(): LimitDao
    abstract fun warningEventDao(): WarningEventDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun strictModeReasonDao(): StrictModeReasonDao

    companion object {
        const val DATABASE_NAME = "focuslock.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_limits` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `isGroup` INTEGER NOT NULL,
                        `dailyLimitMs` INTEGER NOT NULL,
                        `isPaused` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `limit_members` (
                        `limitId` INTEGER NOT NULL,
                        `packageName` TEXT NOT NULL,
                        PRIMARY KEY(`limitId`, `packageName`),
                        FOREIGN KEY(`limitId`) REFERENCES `app_limits`(`id`) ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_limit_members_limitId` ON `limit_members` (`limitId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_limit_members_packageName` ON `limit_members` (`packageName`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `warning_events` (
                        `dayKey` TEXT NOT NULL,
                        `limitId` INTEGER NOT NULL,
                        `threshold` TEXT NOT NULL,
                        `sentAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`dayKey`, `limitId`, `threshold`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `schedules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `daysOfWeekMask` INTEGER NOT NULL,
                        `startMinutesOfDay` INTEGER NOT NULL,
                        `endMinutesOfDay` INTEGER NOT NULL,
                        `isPaused` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `schedule_members` (
                        `scheduleId` INTEGER NOT NULL,
                        `packageName` TEXT NOT NULL,
                        PRIMARY KEY(`scheduleId`, `packageName`),
                        FOREIGN KEY(`scheduleId`) REFERENCES `schedules`(`id`) ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_schedule_members_scheduleId` ON `schedule_members` (`scheduleId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_schedule_members_packageName` ON `schedule_members` (`packageName`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `strict_mode_reasons` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `actionKind` TEXT NOT NULL,
                        `targetName` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        fun create(context: Context): FocusLockDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                FocusLockDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
