package com.stellar.musicplayer.data

import android.os.Build
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LyricLine(val timeMs: Long, val text: String)

data class Lyrics(val lines: List<LyricLine>, val synced: Boolean) {
    /** Índice de la línea que corresponde a la posición actual. */
    fun indexAt(positionMs: Long): Int {
        if (!synced) return -1
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) idx = i else break
        }
        return idx
    }
}

object LrcParser {
    private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val offsetTag = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val metaTag = Regex("""^\[[a-zA-Z]+:.*]$""")

    fun parse(text: String): Lyrics {
        var offset = 0L
        val synced = ArrayList<LyricLine>()
        val plain = ArrayList<String>()

        for (raw in text.lineSequence()) {
            val line = raw.trim().removePrefix("﻿")
            if (line.isEmpty()) continue
            val offsetMatch = offsetTag.find(line)
            if (offsetMatch != null) {
                offset = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }
            val tags = timeTag.findAll(line).toList()
            if (tags.isEmpty()) {
                if (!metaTag.matches(line)) plain += line
                continue
            }
            val content = line.substring(tags.last().range.last + 1).trim()
            for (m in tags) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val fracStr = m.groupValues[3]
                val frac = when (fracStr.length) {
                    0 -> 0L
                    1 -> fracStr.toLong() * 100
                    2 -> fracStr.toLong() * 10
                    else -> fracStr.take(3).toLong()
                }
                // Offset positivo = la letra aparece antes
                synced += LyricLine((min * 60_000 + sec * 1000 + frac - offset).coerceAtLeast(0), content)
            }
        }
        return if (synced.isNotEmpty()) Lyrics(synced.sortedBy { it.timeMs }, true)
        else Lyrics(plain.map { LyricLine(-1, it) }, false)
    }
}

object LyricsLoader {
    /** En Android 11+ leer un .lrc requiere "Acceso a todos los archivos". */
    fun canReadFiles(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else true

    suspend fun load(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        if (!canReadFiles()) return@withContext null
        runCatching {
            val base = song.path.substringBeforeLast('.')
            val file = listOf("$base.lrc", "$base.LRC", "$base.txt")
                .map(::File)
                .firstOrNull { it.exists() && it.canRead() }
                ?: return@runCatching null
            LrcParser.parse(file.readText()).takeIf { it.lines.isNotEmpty() }
        }.getOrNull()
    }
}

/** Guarda letras como .lrc junto a la canción. */
object LyricsWriter {
    fun formatTime(ms: Long): String {
        val t = ms.coerceAtLeast(0)
        return "%02d:%02d.%02d".format(t / 60_000, (t / 1000) % 60, (t % 1000) / 10)
    }

    /** Arma el texto LRC. Las líneas sin tiempo se guardan como letra simple si ninguna tiene tiempo. */
    fun build(song: Song, lines: List<String>, times: List<Long?>): String = buildString {
        appendLine("[ti:${song.title}]")
        appendLine("[ar:${song.artist}]")
        appendLine("[al:${song.album}]")
        appendLine("[by:Stellar Music Player]")
        val anyTimed = times.any { it != null }
        lines.forEachIndexed { i, line ->
            val t = times.getOrNull(i)
            when {
                t != null -> appendLine("[${formatTime(t)}]$line")
                !anyTimed -> appendLine(line)
            }
        }
    }

    suspend fun save(song: Song, content: String): Boolean = withContext(Dispatchers.IO) {
        if (!LyricsLoader.canReadFiles()) return@withContext false
        runCatching {
            File(song.path.substringBeforeLast('.') + ".lrc").writeText(content)
            true
        }.getOrDefault(false)
    }
}
