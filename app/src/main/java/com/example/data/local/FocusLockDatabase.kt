package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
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

@Database(
    entities = [DailyUsageEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class FocusLockDatabase : RoomDatabase() {
    abstract fun dailyUsageDao(): DailyUsageDao

    companion object {
        const val DATABASE_NAME = "focuslock.db"

        fun create(context: Context): FocusLockDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                FocusLockDatabase::class.java,
                DATABASE_NAME,
            ).build()
    }
}
