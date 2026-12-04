package com.fritzzz.videodownloader

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val url: String,
    val displayUrl: String,
    val audio: Boolean,
    val status: String,
    val progress: Int = 0,
    val speed: String = "",
    val etaSeconds: Long = 0,
    val errorMessage: String = "",
    val outputLocation: String = "",
    val formatId: String = "",
    val formatHasAudio: Boolean = false,
    val audioFormat: String = "mp3",
    val audioQuality: String = "192K",
    val includePlaylist: Boolean = false,
    val trimStart: String = "",
    val trimEnd: String = "",
    val includeSubtitles: Boolean = false,
    val subtitleLanguages: String = "",
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface DownloadDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DownloadEntity>)

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' ORDER BY createdAt ASC, id ASC")
    suspend fun getQueued(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED','RUNNING','PAUSED') ORDER BY createdAt ASC")
    suspend fun getPending(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status = :status ORDER BY updatedAt DESC")
    fun observeStatus(status: String): Flow<List<DownloadEntity>>

    @Query("UPDATE downloads SET status = :status, updatedAt = :updatedAt, errorMessage = :error WHERE id = :id")
    suspend fun setStatus(id: String, status: String, updatedAt: Long, error: String = "")

    @Query("UPDATE downloads SET progress = :progress, speed = :speed, etaSeconds = :eta, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setProgress(id: String, progress: Int, speed: String, eta: Long, updatedAt: Long)

    @Query("UPDATE downloads SET status = 'QUEUED', progress = 0, speed = '', etaSeconds = 0, errorMessage = '', updatedAt = :updatedAt WHERE status = 'RUNNING'")
    suspend fun markInterrupted(updatedAt: Long): Int

    @Query("UPDATE downloads SET status = 'CANCELLED', speed = '', etaSeconds = 0, updatedAt = :updatedAt WHERE id = :id AND status IN ('QUEUED','PAUSED')")
    suspend fun cancelQueued(id: String, updatedAt: Long): Int

    @Query("UPDATE downloads SET status = 'PAUSED', speed = '', etaSeconds = 0, updatedAt = :updatedAt WHERE id = :id AND status = 'QUEUED'")
    suspend fun pauseQueued(id: String, updatedAt: Long): Int

    @Query("UPDATE downloads SET status = 'RUNNING', updatedAt = :updatedAt WHERE id = :id AND status = 'QUEUED'")
    suspend fun startQueued(id: String, updatedAt: Long): Int

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED','FAILED','CANCELLED')")
    suspend fun clearFinished()
}

@Database(entities = [DownloadEntity::class], version = 1, exportSchema = false)
abstract class DownloadDatabase : RoomDatabase() {
    abstract fun downloads(): DownloadDao

    companion object {
        @Volatile private var instance: DownloadDatabase? = null

        fun get(context: Context): DownloadDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DownloadDatabase::class.java,
                    "vidsave-downloads.db"
                ).build().also { instance = it }
            }
    }
}
