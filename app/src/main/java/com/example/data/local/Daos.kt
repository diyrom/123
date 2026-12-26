package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StationDao {
    @Query("SELECT * FROM stations ORDER BY isHot DESC, name ASC")
    fun observeAll(): Flow<List<StationEntity>>

    @Query("SELECT COUNT(*) FROM stations")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<StationEntity>)
}

@Dao
interface PassengerDao {
    @Query("SELECT * FROM passengers ORDER BY isDefaultSelected DESC, isFrom12306 DESC, name ASC")
    fun observeAll(): Flow<List<PassengerEntity>>

    @Query("SELECT * FROM passengers")
    suspend fun getAll(): List<PassengerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PassengerEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PassengerEntity)

    @Query("UPDATE passengers SET isDefaultSelected = :selected WHERE id = :id")
    suspend fun setSelected(id: String, selected: Boolean)

    @Query("DELETE FROM passengers WHERE isFrom12306 = 1")
    suspend fun clearSyncedFrom12306()

    @Query("DELETE FROM passengers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface MonitorTaskDao {
    @Query("SELECT * FROM monitor_tasks ORDER BY isActive DESC, createdAt DESC")
    fun observeAll(): Flow<List<MonitorTaskEntity>>

    @Query("SELECT * FROM monitor_tasks WHERE isActive = 1")
    suspend fun getActiveTasks(): List<MonitorTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: MonitorTaskEntity): Long

    @Update
    suspend fun update(task: MonitorTaskEntity)

    @Query("UPDATE monitor_tasks SET isActive = :active, status = :status WHERE id = :id")
    suspend fun setActive(id: Long, active: Boolean, status: String)

    @Query("UPDATE monitor_tasks SET attemptCount = attemptCount + 1, lastCheckTime = :time, lastLatencyMs = :latency, status = :status, lastMatchedInfo = :matched WHERE id = :id")
    suspend fun recordCheck(id: Long, time: Long, latency: Long, status: String, matched: String)

    @Query("DELETE FROM monitor_tasks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MonitorLogDao {
    @Query("SELECT * FROM monitor_logs ORDER BY timestamp DESC LIMIT 120")
    fun observeRecent(): Flow<List<MonitorLogEntity>>

    @Insert
    suspend fun insert(log: MonitorLogEntity)

    @Query("DELETE FROM monitor_logs WHERE taskId = :taskId")
    suspend fun deleteForTask(taskId: Long)

    @Query("DELETE FROM monitor_logs")
    suspend fun clearAll()
}

@Dao
interface BookingStepLogDao {
    @Query("SELECT * FROM booking_step_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeRecent(): Flow<List<BookingStepLogEntity>>

    @Insert
    suspend fun insert(log: BookingStepLogEntity)

    @Query("DELETE FROM booking_step_logs")
    suspend fun clearAll()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT 8")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SearchHistoryEntity)
}
