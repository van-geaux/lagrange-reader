package com.vangeaux.lagrange

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class LocalReadingSessionEvent(
    val serverUrl: String,
    val bookId: String,
    val fileId: String,
    val title: String,
    val sessionId: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val durationSeconds: Long,
    val progressDelta: Double?,
    val endProgress: Double?
)

internal data class LocalReadingSessionKey(
    val serverUrl: String,
    val bookId: String,
    val fileId: String
)

internal fun trimLocalReadingSessionHistory(
    events: List<LocalReadingSessionEvent>,
    maxPerFile: Int
): List<LocalReadingSessionEvent> {
    if (maxPerFile <= 0) return emptyList()
    return events.groupBy { LocalReadingSessionKey(it.serverUrl, it.bookId, it.fileId) }
        .values.flatMap { it.sortedByDescending(LocalReadingSessionEvent::endedAtMillis).take(maxPerFile) }
        .sortedByDescending(LocalReadingSessionEvent::endedAtMillis)
}

@Entity(
    tableName = "local_reading_session_history",
    indices = [Index(value = ["serverUrl", "bookId", "fileId", "endedAtMillis"])]
)
internal data class LocalReadingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serverUrl: String,
    val bookId: String,
    val fileId: String,
    val title: String,
    val sessionId: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val durationSeconds: Long,
    val progressDelta: Double?,
    val endProgress: Double?
)

@Dao
internal interface LocalReadingSessionDao {
    @Query("SELECT * FROM local_reading_session_history WHERE serverUrl = :serverUrl AND bookId = :bookId AND fileId = :fileId ORDER BY endedAtMillis DESC")
    suspend fun read(serverUrl: String, bookId: String, fileId: String): List<LocalReadingSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: LocalReadingSessionEntity): Long

    @Query("DELETE FROM local_reading_session_history WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM local_reading_session_history WHERE serverUrl = :serverUrl")
    suspend fun clearServer(serverUrl: String)
}

@Database(entities = [LocalReadingSessionEntity::class], version = 1, exportSchema = false)
internal abstract class LocalReadingSessionDatabase : RoomDatabase() {
    abstract fun dao(): LocalReadingSessionDao
}

internal class LocalReadingSessionHistoryStore(context: Context) {
    private val dao = database(context).dao()
    private val mutex = Mutex()

    suspend fun read(serverUrl: String, book: BookSummary): List<LocalReadingSessionEvent> = mutex.withLock {
        book.fileId?.takeIf(String::isNotBlank)?.let { dao.read(serverUrl, book.id, it).map(LocalReadingSessionEntity::toModel) }
            .orEmpty()
    }

    suspend fun record(serverUrl: String, bookId: String, fileId: String, title: String, payload: ReadingSessionPayload) = mutex.withLock {
        if (serverUrl.isBlank() || bookId.isBlank() || fileId.isBlank()) return@withLock
        dao.insert(
            LocalReadingSessionEntity(
                serverUrl = serverUrl,
                bookId = bookId,
                fileId = fileId,
                title = title,
                sessionId = payload.sessionId,
                startedAtMillis = payload.startedAtMillis,
                endedAtMillis = payload.endedAtMillis,
                durationSeconds = payload.durationSeconds,
                progressDelta = payload.progressDelta,
                endProgress = payload.endProgress
            )
        )
        val events = dao.read(serverUrl, bookId, fileId)
        val retained = events.sortedByDescending { it.endedAtMillis }.take(MAX_PER_FILE).mapTo(mutableSetOf()) { it.id }
        val idsToDelete = events.map { it.id }.filterNot(retained::contains).takeIf { it.isNotEmpty() }
        if (idsToDelete != null) dao.deleteByIds(idsToDelete)
    }

    suspend fun clearServer(serverUrl: String) = mutex.withLock { dao.clearServer(serverUrl) }

    private companion object {
        const val MAX_PER_FILE = 20
        @Volatile private var instance: LocalReadingSessionDatabase? = null

        fun database(context: Context): LocalReadingSessionDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                LocalReadingSessionDatabase::class.java,
                "local-reading-session-history.db"
            ).build().also { instance = it }
        }
    }
}

private fun LocalReadingSessionEntity.toModel() = LocalReadingSessionEvent(
    serverUrl = serverUrl,
    bookId = bookId,
    fileId = fileId,
    title = title,
    sessionId = sessionId,
    startedAtMillis = startedAtMillis,
    endedAtMillis = endedAtMillis,
    durationSeconds = durationSeconds,
    progressDelta = progressDelta,
    endProgress = endProgress
)
