package org.gsaryann.modeuswidget.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import org.gsaryann.modeuswidget.domain.TimetableEvent
import java.time.Instant

interface TimetableCache {
    fun replace(events: List<TimetableEvent>, syncedAt: Instant = Instant.now())
    fun read(): List<TimetableEvent>
    fun lastSyncedAt(): Instant?
    fun clear()
}

class SqliteTimetableCache(context: Context) : SQLiteOpenHelper(context, DATABASE, null, VERSION), TimetableCache {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE events (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                starts_at TEXT NOT NULL,
                ends_at TEXT NOT NULL,
                room TEXT,
                teacher TEXT
            )"""
        )
        db.execSQL("CREATE INDEX events_start_idx ON events(starts_at)")
        db.execSQL("CREATE TABLE metadata (\"key\" TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS events")
        db.execSQL("DROP TABLE IF EXISTS metadata")
        onCreate(db)
    }

    @Synchronized override fun replace(events: List<TimetableEvent>, syncedAt: Instant) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("events", null, null)
            events.forEach { event ->
                val values = ContentValues().apply {
                    put("id", event.id)
                    put("title", event.title)
                    put("starts_at", event.startsAt.toString())
                    put("ends_at", event.endsAt.toString())
                    put("room", event.room)
                    put("teacher", event.teacher)
                }
                db.insertOrThrow("events", null, values)
            }
            db.insertWithOnConflict(
                "metadata",
                null,
                ContentValues().apply { put("key", LAST_SYNC_KEY); put("value", syncedAt.toString()) },
                SQLiteDatabase.CONFLICT_REPLACE
            )
            db.setTransactionSuccessful()
            Log.i("TimetableCache", "saved events=${events.size}")
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized override fun read(): List<TimetableEvent> {
        val result = mutableListOf<TimetableEvent>()
        readableDatabase.query(
            "events",
            arrayOf("id", "title", "starts_at", "ends_at", "room", "teacher"),
            null, null, null, null, "starts_at ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += TimetableEvent(
                    id = cursor.getString(0),
                    title = cursor.getString(1),
                    startsAt = Instant.parse(cursor.getString(2)),
                    endsAt = Instant.parse(cursor.getString(3)),
                    room = if (cursor.isNull(4)) null else cursor.getString(4),
                    teacher = if (cursor.isNull(5)) null else cursor.getString(5)
                )
            }
        }
        Log.i("TimetableCache", "read events=${result.size}")
        return result
    }

    @Synchronized override fun lastSyncedAt(): Instant? =
        readableDatabase.query("metadata", arrayOf("value"), "\"key\"=?", arrayOf(LAST_SYNC_KEY), null, null, null)
            .use { cursor -> if (cursor.moveToFirst()) Instant.parse(cursor.getString(0)) else null }

    @Synchronized override fun clear() {
        writableDatabase.delete("events", null, null)
        writableDatabase.delete("metadata", null, null)
    }

    private companion object {
        @Suppress("SpellCheckingInspection")
        const val DATABASE = "modeus_timetable.db"
        const val VERSION = 1
        const val LAST_SYNC_KEY = "last_sync"
    }
}
