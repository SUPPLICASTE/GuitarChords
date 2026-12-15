package com.supplicaste.guitarchords.data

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
)

@Serializable
data class SearchLogEntry(
    val title: String,
    val artist: String,
    val at: Long,
    val saved: Boolean = false,
)

@Serializable
data class StoreData(
    val saved: List<SavedSong> = emptyList(),
    val log: List<SearchLogEntry> = emptyList(),
    val lastRecapSeen: String = "",
    val darkTheme: Boolean = false,
)

/** Guarda los datos en un JSON dentro de la carpeta privada de la app. */
class SongStore(directory: String = storageDir()) {
    private val fileSystem = FileSystem.SYSTEM
    private val dir: Path = directory.toPath()
    private val file: Path = dir / "guitarchords.json"
    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun load(): StoreData {
        return runCatching {
            if (!fileSystem.exists(file)) {
                StoreData()
            } else {
                val text = fileSystem.read(file) { readUtf8() }
                json.decodeFromString<StoreData>(text)
            }
        }.getOrDefault(StoreData())
    }

    fun save(data: StoreData) {
        runCatching {
            fileSystem.createDirectories(dir)
            fileSystem.write(file) { writeUtf8(json.encodeToString(data)) }
        }
    }
}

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
        .groupBy { it.title.trim().lowercase() to it.artist.trim().lowercase() }
        .map { (key, entries) ->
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
        totalRequests = monthEntries.size,
        distinctSongs = grouped.size,
        distinctArtists = grouped.map { it.artist.lowercase() }.filter { it.isNotBlank() }.toSet().size,
        activeDays = days.size,
        newSaved = newSaved,
        songs = grouped,
    )
}

fun currentMonthKey(): String = monthKeyFromMillis(nowMillis(), utcOffsetMinutes())
