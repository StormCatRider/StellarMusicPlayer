package com.stellar.musicplayer.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.ZoneId

/** Resumen de reproducciones de una canción en un periodo. */
data class PlayAgg(
    val path: String,
    val plays: Int,
    val skips: Int,
    val listenedMs: Long,
    val firstPlayed: Long,
    val lastPlayed: Long,
)

/** Una fila del historial: cuándo empezó y cuánto se escuchó. */
data class PlayEvent(val path: String, val ts: Long, val listenedMs: Long, val skipped: Boolean)

/**
 * Historial de reproducciones en SQLite (100 % local).
 * Alimenta las mezclas del día, las estadísticas y el resumen del año.
 */
object StatsDb {
    private lateinit var helper: SQLiteOpenHelper

    /** Cambia cada vez que se registra algo (para refrescar pantallas). */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun init(context: Context) {
        helper = object : SQLiteOpenHelper(context, "stellar_stats.db", null, 1) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE plays (id INTEGER PRIMARY KEY AUTOINCREMENT, path TEXT NOT NULL, " +
                        "ts INTEGER NOT NULL, ms INTEGER NOT NULL, completed INTEGER NOT NULL, skipped INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX idx_plays_ts ON plays(ts)")
                db.execSQL("CREATE INDEX idx_plays_path ON plays(path)")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
    }

    fun record(path: String, startedAt: Long, listenedMs: Long, completed: Boolean, skipped: Boolean) {
        runCatching {
            helper.writableDatabase.insert("plays", null, ContentValues().apply {
                put("path", path)
                put("ts", startedAt)
                put("ms", listenedMs)
                put("completed", if (completed) 1 else 0)
                put("skipped", if (skipped) 1 else 0)
            })
            _version.value++
        }
    }

    /** Minutos escuchados en total (todas las reproducciones). */
    fun totalMinutes(): Long = runCatching {
        helper.readableDatabase.rawQuery("SELECT COALESCE(SUM(ms), 0) FROM plays", null).use { c ->
            if (c.moveToFirst()) c.getLong(0) / 60_000 else 0L
        }
    }.getOrDefault(0L)

    fun aggregates(from: Long = 0, to: Long = Long.MAX_VALUE): Map<String, PlayAgg> {
        val out = HashMap<String, PlayAgg>()
        runCatching {
            helper.readableDatabase.rawQuery(
                "SELECT path, SUM(CASE WHEN skipped = 0 THEN 1 ELSE 0 END), SUM(skipped), SUM(ms), MIN(ts), MAX(ts) " +
                    "FROM plays WHERE ts >= ? AND ts < ? GROUP BY path",
                arrayOf(from.toString(), to.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0)
                    out[path] = PlayAgg(path, c.getInt(1), c.getInt(2), c.getLong(3), c.getLong(4), c.getLong(5))
                }
            }
        }
        return out
    }

    fun events(from: Long = 0, to: Long = Long.MAX_VALUE): List<PlayEvent> {
        val out = ArrayList<PlayEvent>()
        runCatching {
            helper.readableDatabase.rawQuery(
                "SELECT path, ts, ms, skipped FROM plays WHERE ts >= ? AND ts < ? ORDER BY ts",
                arrayOf(from.toString(), to.toString())
            ).use { c ->
                while (c.moveToNext()) out += PlayEvent(c.getString(0), c.getLong(1), c.getLong(2), c.getInt(3) == 1)
            }
        }
        return out
    }

    /** Primera vez que se escuchó cada canción (para "descubrimientos"). */
    fun firstPlays(): Map<String, Long> {
        val out = HashMap<String, Long>()
        runCatching {
            helper.readableDatabase.rawQuery(
                "SELECT path, MIN(ts) FROM plays WHERE skipped = 0 GROUP BY path", null
            ).use { c -> while (c.moveToNext()) out[c.getString(0)] = c.getLong(1) }
        }
        return out
    }

    /** Canciones recientes (sin repetir), para "Continuar escuchando". */
    fun recentPaths(limit: Int): List<String> {
        val out = ArrayList<String>()
        runCatching {
            helper.readableDatabase.rawQuery(
                "SELECT path, MAX(ts) AS t FROM plays GROUP BY path ORDER BY t DESC LIMIT ?",
                arrayOf(limit.toString())
            ).use { c -> while (c.moveToNext()) out += c.getString(0) }
        }
        return out
    }

    fun hourOf(ts: Long): Int = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).hour
    fun dayOf(ts: Long): Long = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
}
