package com.supplicaste.guitarchords.data

import com.supplicaste.guitarchords.music.Instrument
import com.supplicaste.guitarchords.platform.nowMillis
import com.supplicaste.guitarchords.platform.storageDir
import com.supplicaste.guitarchords.platform.utcOffsetMinutes
import com.supplicaste.guitarchords.util.civilFromMillis
import com.supplicaste.guitarchords.util.monthKeyFromMillis
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

@Serializable
data class SavedSong(
    val id: String,
    val tabId: Long,
    val title: String,
    val artist: String,
    val url: String = "",
    val keyLabel: String = "",
    val capoFret: Int = 0,
    val savedAt: Long = 0,
    val lastOpenedAt: Long = 0,
    val openCount: Int = 1,
    val source: String = SOURCE_FREE_CHORDS,
    /** Copia del texto de la hoja para poder abrirla sin conexión. */
    val content: String = "",
)

@Serializable
data class SearchLogEntry(
    val title: String,
    val artist: String,
    val at: Long,
    val saved: Boolean = false,
    val tabId: Long = 0,
    val url: String = "",
    val source: String = SOURCE_FREE_CHORDS,
)

@Serializable
data class StoreData(
    val saved: List<SavedSong> = emptyList(),
    val log: List<SearchLogEntry> = emptyList(),
    val lastRecapSeen: String = "",
    val darkTheme: Boolean = false,
    val instrument: Instrument = Instrument.GUITAR,
)

/** Guarda y recupera los datos del usuario. Se puede sustituir por memoria en tests. */
interface SongStorage {
    fun load(): StoreData
    fun save(data: StoreData)
}

/** Guarda los datos en un JSON dentro de la carpeta privada de la app. */
class SongStore(directory: String = storageDir()) : SongStorage {
    private val fileSystem = FileSystem.SYSTEM
    private val dir: Path = directory.toPath()
    private val file: Path = dir / "guitarchords.json"
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    override fun load(): StoreData {
        return runCatching {
            if (!fileSystem.exists(file)) {
                StoreData()
            } else {
                val text = fileSystem.read(file) { readUtf8() }
                json.decodeFromString<StoreData>(text)
            }
        }.getOrDefault(StoreData())
    }

    override fun save(data: StoreData) {
        runCatching {
            fileSystem.createDirectories(dir)
            fileSystem.write(file) { writeUtf8(json.encodeToString(data)) }
        }
    }
}

/** Clave normalizada para no contar dos veces la misma canción. */
fun songKey(title: String, artist: String): String =
    title.trim().lowercase().replace(Regex("\\s+"), " ") + "|" +
        artist.trim().lowercase().replace(Regex("\\s+"), " ")

private fun logKey(entry: SearchLogEntry): String {
    val key = songKey(entry.title, entry.artist)
    return when {
        key != "|" -> key
        entry.url.isNotBlank() -> songResultKey(entry.source, entry.tabId, entry.url)
        entry.tabId > 0 -> "tab:${entry.tabId}"
        else -> key
    }
}

data class HistorySong(
    val title: String,
    val artist: String,
    val at: Long,
    val tabId: Long,
    val url: String,
    val saved: Boolean,
    val source: String = SOURCE_FREE_CHORDS,
)

/** Historial sin repetidos: cada canción aparece solo una vez, la última vez que se abrió. */
fun buildHistory(data: StoreData): List<HistorySong> {
    val seen = mutableSetOf<String>()
    return data.log
        .sortedByDescending { it.at }
        .mapNotNull { entry ->
            if (!seen.add(logKey(entry))) {
                null
            } else {
                HistorySong(
                    title = entry.title.trim(),
                    artist = entry.artist.trim(),
                    at = entry.at,
                    tabId = entry.tabId,
                    url = entry.url,
                    saved = entry.saved,
                    source = entry.source,
                )
            }
        }
}

fun distinctHistoryCount(data: StoreData): Int = buildHistory(data).size

data class RecapSong(val title: String, val artist: String, val times: Int)

data class MonthlyRecap(
    val monthKey: String,
    val totalRequests: Int,
    val distinctSongs: Int,
    val distinctArtists: Int,
    val activeDays: Int,
    val newSaved: Int,
    val songs: List<RecapSong>,
) {
    val topSong: RecapSong? get() = songs.firstOrNull()
    val topArtist: String?
        get() = songs.groupingBy { it.artist }.eachCount()
            .maxByOrNull { it.value }?.key?.takeIf { it.isNotBlank() }
}

/** Resumen de las canciones pedidas en un mes concreto. */
fun buildRecap(data: StoreData, monthKey: String, offsetMinutes: Int): MonthlyRecap {
    val monthEntries = data.log.filter { monthKeyFromMillis(it.at, offsetMinutes) == monthKey }
    val grouped = monthEntries
        .groupBy { logKey(it) }
        .map { (_, entries) ->
            RecapSong(
                title = entries.last().title,
                artist = entries.last().artist,
                times = entries.size,
            )
        }
        .sortedWith(compareByDescending<RecapSong> { it.times }.thenBy { it.title })

    val days = monthEntries
        .map { civilFromMillis(it.at, offsetMinutes).dayKey }
        .toSet()
    val newSaved = data.saved.count {
        monthKeyFromMillis(it.savedAt, offsetMinutes) == monthKey
    }

    return MonthlyRecap(
        monthKey = monthKey,
        // Cada canción cuenta una sola vez, aunque se haya pedido varias veces.
        totalRequests = grouped.size,
        distinctSongs = grouped.size,
        distinctArtists = grouped.map { it.artist.lowercase() }.filter { it.isNotBlank() }.toSet().size,
        activeDays = days.size,
        newSaved = newSaved,
        songs = grouped,
    )
}

fun currentMonthKey(): String = monthKeyFromMillis(nowMillis(), utcOffsetMinutes())
