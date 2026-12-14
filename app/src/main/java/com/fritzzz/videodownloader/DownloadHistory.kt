package com.fritzzz.videodownloader

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class HistoryEntry(
    val id: String = "",
    val url: String,
    val sourceUrl: String = url,
    val status: String,
    val timeMillis: Long,
    val mode: DownloadMode = DownloadMode.Video,
    val fileName: String = "",
    val progress: Int = 0,
    val etaSeconds: Long = 0L,
    val outputUri: String = "",
    val outputPath: String = "",
    val sizeBytes: Long = 0L,
    val formatId: String = "",
    val formatHasAudio: Boolean = false,
    val maxHeight: Int? = null,
    val destinationUri: String = "",
    val trimStart: String = "",
    val trimEnd: String = "",
    val exactCut: Boolean = false,
    val statusDetail: String = "",
    val estimatedBytes: Long = 0L,
    /** Bytes transferred so far for an active job. */
    val downloadedBytes: Long = 0L,
    /** Rolling transfer rate for an active job. */
    val speedBytesPerSecond: Long = 0L
)

/**
 * Persistent history backed by SQLite rather than one ever-growing
 * SharedPreferences JSON value. The old JSON store is imported once on first
 * access so existing installations keep their history.
 */
object DownloadHistory {
    private const val DATABASE_NAME = "download_history.db"
    private const val DATABASE_VERSION = 4
    private const val TABLE = "downloads"
    private const val PREFS = "download_history_store"
    private const val LEGACY_KEY = "items"
    private const val MIGRATED_KEY = "sqlite_migrated"

    private var helper: HistoryDb? = null
    private var database: SQLiteDatabase? = null
    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes.asStateFlow()

    @Synchronized
    private fun db(context: Context): SQLiteDatabase {
        database?.let { return it }
        val newHelper = helper ?: HistoryDb(context.applicationContext).also { helper = it }
        return newHelper.writableDatabase.also {
            database = it
            migrateLegacy(context.applicationContext, it)
        }
    }

    @Synchronized
    fun create(context: Context, spec: DownloadSpec): HistoryEntry {
        val entry = HistoryEntry(
            id = spec.id,
            url = DownloadRules.sanitizeForHistory(spec.url),
            sourceUrl = DownloadRules.sourceUrlForStorage(spec.url),
            status = DownloadStatuses.QUEUED,
            timeMillis = System.currentTimeMillis(),
            mode = spec.mode,
            fileName = spec.fileName,
            formatId = spec.formatId,
            formatHasAudio = spec.formatHasAudio,
            maxHeight = spec.maxHeight,
            destinationUri = spec.destinationUri,
            trimStart = spec.trimStart,
            trimEnd = spec.trimEnd,
            exactCut = spec.exactCut,
            estimatedBytes = spec.estimatedBytes
        )
        upsert(context, entry)
        return entry
    }

    @Synchronized
    fun upsert(context: Context, entry: HistoryEntry) {
        db(context).insertWithOnConflict(
            TABLE,
            null,
            entry.toValues(),
            SQLiteDatabase.CONFLICT_REPLACE
        )
        _changes.value = _changes.value + 1L
    }

    @Synchronized
    fun update(context: Context, id: String, transform: (HistoryEntry) -> HistoryEntry) {
        val current = find(context, id) ?: return
        upsert(context, transform(current).copy(id = id))
    }

    @Synchronized
    fun find(context: Context, id: String): HistoryEntry? {
        val cursor = db(context).query(
            TABLE,
            null,
            "id = ?",
            arrayOf(id),
            null,
            null,
            null,
            "1"
        )
        return cursor.use { if (it.moveToFirst()) it.toEntry() else null }
    }

    @Synchronized
    fun latest(context: Context, limit: Int = AppSettings.historyLimit.value): List<HistoryEntry> {
        val cursor = db(context).query(
            TABLE,
            null,
            null,
            null,
            null,
            null,
            "time DESC",
            limit.takeIf { it < Int.MAX_VALUE }?.toString()
        )
        return cursor.use { it.readEntries() }
    }

    @Synchronized
    fun activeCount(context: Context): Int {
        val statuses = arrayOf(
            DownloadStatuses.QUEUED,
            DownloadStatuses.DOWNLOADING,
            DownloadStatuses.PAUSED,
            DownloadStatuses.INTERRUPTED
        )
        val cursor = db(context).rawQuery(
            "SELECT COUNT(*) FROM $TABLE WHERE status IN (?, ?, ?, ?)",
            statuses
        )
        return cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    @Synchronized
    fun remove(context: Context, id: String) {
        db(context).delete(TABLE, "id = ?", arrayOf(id))
        _changes.value = _changes.value + 1L
    }

    @Synchronized
    fun clear(context: Context) {
        db(context).delete(TABLE, null, null)
        _changes.value = _changes.value + 1L
    }

    /** Mark in-flight work from a dead process as resumable. */
    @Synchronized
    fun reconcileInterrupted(context: Context) {
        val values = ContentValues().apply {
            put("status", DownloadStatuses.INTERRUPTED)
            put("speed_bps", 0L)
            put("eta", 0L)
            put("status_detail", "")
        }
        db(context).update(
            TABLE,
            values,
            "status IN (?, ?)",
            arrayOf(DownloadStatuses.QUEUED, DownloadStatuses.DOWNLOADING)
        )
        _changes.value = _changes.value + 1L
    }

    fun add(context: Context, url: String, status: String) {
        upsert(
            context,
            HistoryEntry(
                id = UUID.randomUUID().toString(),
                url = DownloadRules.sanitizeForHistory(url),
                sourceUrl = DownloadRules.sourceUrlForStorage(url),
                status = status,
                timeMillis = System.currentTimeMillis()
            )
        )
    }

    fun HistoryEntry.toSpec(): DownloadSpec? {
        val source = sourceUrl.takeIf(DownloadRules::isHttpUrl) ?: return null
        return DownloadSpec(
            id = id.ifBlank { UUID.randomUUID().toString() },
            url = source,
            mode = mode,
            formatId = formatId,
            formatHasAudio = formatHasAudio,
            maxHeight = maxHeight,
            destinationUri = destinationUri,
            trimStart = trimStart,
            trimEnd = trimEnd,
            exactCut = exactCut,
            fileName = fileName,
            estimatedBytes = estimatedBytes
        )
    }

    private fun HistoryEntry.toValues(): ContentValues = ContentValues().apply {
        put("id", id)
        put("url", url)
        put("source_url", sourceUrl)
        put("status", status)
        put("time", timeMillis)
        put("mode", mode.name)
        put("file_name", fileName)
        put("progress", progress.coerceIn(0, 100))
        put("eta", etaSeconds)
        put("output_uri", outputUri)
        put("output_path", outputPath)
        put("size", sizeBytes)
        put("format_id", formatId)
        put("format_has_audio", if (formatHasAudio) 1 else 0)
        if (maxHeight == null) putNull("max_height") else put("max_height", maxHeight)
        put("destination_uri", destinationUri)
        put("trim_start", trimStart)
        put("trim_end", trimEnd)
        put("exact_cut", if (exactCut) 1 else 0)
        put("status_detail", statusDetail)
        put("estimated_bytes", estimatedBytes)
        put("downloaded_bytes", downloadedBytes)
        put("speed_bps", speedBytesPerSecond)
    }

    private fun Cursor.readEntries(): List<HistoryEntry> {
        val entries = ArrayList<HistoryEntry>()
        while (moveToNext()) entries += toEntry()
        return entries
    }

    private fun Cursor.toEntry(): HistoryEntry {
        val displayUrl = getStringOrEmpty("url")
        val timeMillis = getLong(getColumnIndexOrThrow("time"))
        val stableId = UUID.nameUUIDFromBytes(
            "$displayUrl|$timeMillis".toByteArray(Charsets.UTF_8)
        ).toString()
        return HistoryEntry(
            id = getStringOrEmpty("id").ifBlank { stableId },
            url = DownloadRules.sanitizeForHistory(displayUrl),
            sourceUrl = getStringOrEmpty("source_url").ifBlank { displayUrl },
            status = getStringOrEmpty("status"),
            timeMillis = timeMillis,
            mode = runCatching { DownloadMode.valueOf(getStringOrEmpty("mode")) }
                .getOrDefault(DownloadMode.Video),
            fileName = getStringOrEmpty("file_name"),
            progress = getInt(getColumnIndexOrThrow("progress")).coerceIn(0, 100),
            etaSeconds = getLong(getColumnIndexOrThrow("eta")),
            outputUri = getStringOrEmpty("output_uri"),
            outputPath = getStringOrEmpty("output_path"),
            sizeBytes = getLong(getColumnIndexOrThrow("size")),
            formatId = getStringOrEmpty("format_id"),
            formatHasAudio = getInt(getColumnIndexOrThrow("format_has_audio")) != 0,
            maxHeight = if (isNull(getColumnIndexOrThrow("max_height"))) {
                null
            } else {
                getInt(getColumnIndexOrThrow("max_height")).takeIf { it > 0 }
            },
            destinationUri = getStringOrEmpty("destination_uri"),
            trimStart = getStringOrEmpty("trim_start"),
            trimEnd = getStringOrEmpty("trim_end"),
            exactCut = getIntOrZero("exact_cut") != 0,
            statusDetail = getStringOrEmpty("status_detail"),
            estimatedBytes = getLong(getColumnIndexOrThrow("estimated_bytes")),
            downloadedBytes = getLong(getColumnIndexOrThrow("downloaded_bytes")),
            speedBytesPerSecond = getLong(getColumnIndexOrThrow("speed_bps"))
        )
    }

    private fun Cursor.getStringOrEmpty(column: String): String =
        getColumnIndex(column).takeIf { it >= 0 }?.let { getString(it) }.orEmpty()

    private fun Cursor.getIntOrZero(column: String): Int =
        getColumnIndex(column).takeIf { it >= 0 }?.let { getInt(it) } ?: 0

    private fun migrateLegacy(context: Context, database: SQLiteDatabase) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(MIGRATED_KEY, false)) return
        val raw = prefs.getString(LEGACY_KEY, null)
        if (!raw.isNullOrBlank()) {
            runCatching {
                val array = JSONArray(raw)
                database.beginTransaction()
                try {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        database.insertWithOnConflict(
                            TABLE,
                            null,
                            item.toEntry().toValues(),
                            SQLiteDatabase.CONFLICT_IGNORE
                        )
                    }
                    database.setTransactionSuccessful()
                } finally {
                    database.endTransaction()
                }
            }
        }
        prefs.edit {
            putBoolean(MIGRATED_KEY, true)
            remove(LEGACY_KEY)
        }
    }

    private fun JSONObject.toEntry(): HistoryEntry {
        val displayUrl = DownloadRules.sanitizeForHistory(optString("url"))
        val timeMillis = optLong("time", 0L)
        val stableId = UUID.nameUUIDFromBytes(
            "$displayUrl|$timeMillis".toByteArray(Charsets.UTF_8)
        ).toString()
        return HistoryEntry(
            id = optString("id").ifBlank { stableId },
            url = displayUrl,
            sourceUrl = optString("source_url").ifBlank { optString("url") },
            status = optString("status"),
            timeMillis = timeMillis,
            mode = runCatching { DownloadMode.valueOf(optString("mode")) }
                .getOrDefault(DownloadMode.Video),
            fileName = optString("file_name"),
            progress = optInt("progress", 0).coerceIn(0, 100),
            etaSeconds = optLong("eta", 0L),
            outputUri = optString("output_uri"),
            outputPath = optString("output_path"),
            sizeBytes = optLong("size", 0L),
            formatId = optString("format_id"),
            formatHasAudio = optBoolean("format_has_audio", false),
            maxHeight = optInt("max_height", 0).takeIf { it > 0 },
            destinationUri = optString("destination_uri"),
            trimStart = optString("trim_start"),
            trimEnd = optString("trim_end"),
            estimatedBytes = optLong("estimated_bytes", 0L),
            downloadedBytes = optLong("downloaded_bytes", 0L),
            speedBytesPerSecond = optLong("speed_bps", 0L)
        )
    }

    private class HistoryDb(context: Context) :
        SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
        override fun onCreate(database: SQLiteDatabase) {
            database.execSQL(
                """
                CREATE TABLE $TABLE (
                    id TEXT PRIMARY KEY NOT NULL,
                    url TEXT NOT NULL,
                    source_url TEXT NOT NULL,
                    status TEXT NOT NULL,
                    time INTEGER NOT NULL,
                    mode TEXT NOT NULL,
                    file_name TEXT NOT NULL,
                    progress INTEGER NOT NULL,
                    eta INTEGER NOT NULL,
                    output_uri TEXT NOT NULL,
                    output_path TEXT NOT NULL,
                    size INTEGER NOT NULL,
                    format_id TEXT NOT NULL,
                    format_has_audio INTEGER NOT NULL,
                    max_height INTEGER,
                    destination_uri TEXT NOT NULL,
                    trim_start TEXT NOT NULL,
                    trim_end TEXT NOT NULL,
                    exact_cut INTEGER NOT NULL DEFAULT 0,
                    status_detail TEXT NOT NULL DEFAULT '',
                    estimated_bytes INTEGER NOT NULL,
                    downloaded_bytes INTEGER NOT NULL DEFAULT 0,
                    speed_bps INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            database.execSQL("CREATE INDEX downloads_time_idx ON $TABLE(time DESC)")
            database.execSQL("CREATE INDEX downloads_status_idx ON $TABLE(status)")
        }

        override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                database.execSQL(
                    "ALTER TABLE $TABLE ADD COLUMN downloaded_bytes INTEGER NOT NULL DEFAULT 0"
                )
                database.execSQL(
                    "ALTER TABLE $TABLE ADD COLUMN speed_bps INTEGER NOT NULL DEFAULT 0"
                )
            }
            if (oldVersion < 3) {
                database.execSQL(
                    "ALTER TABLE $TABLE ADD COLUMN exact_cut INTEGER NOT NULL DEFAULT 0"
                )
            }
            if (oldVersion < 4) {
                database.execSQL(
                    "ALTER TABLE $TABLE ADD COLUMN status_detail TEXT NOT NULL DEFAULT ''"
                )
            }
        }
    }
}
