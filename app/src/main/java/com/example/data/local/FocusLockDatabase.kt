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
    @androidx.room.PrimaryKey(autoGenerate = true) val id: Long = 0L,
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

data class AppLimitWithMembers(
    @Embedded val limit: AppLimitEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "limitId",
    )
    val members: List<LimitMemberEntity>,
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

@Database(
    entities = [
        DailyUsageEntity::class,
        AppLimitEntity::class,
        LimitMemberEntity::class,
        WarningEventEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class FocusLockDatabase : RoomDatabase() {
    abstract fun dailyUsageDao(): DailyUsageDao
    abstract fun limitDao(): LimitDao
    abstract fun warningEventDao(): WarningEventDao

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

        fun create(context: Context): FocusLockDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                FocusLockDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
