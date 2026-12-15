package com.supplicaste.guitarchords.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supplicaste.guitarchords.data.ChordSheet
import com.supplicaste.guitarchords.data.ChordsApi
import com.supplicaste.guitarchords.data.HistorySong
import com.supplicaste.guitarchords.data.MonthlyRecap
import com.supplicaste.guitarchords.data.SavedSong
import com.supplicaste.guitarchords.data.SearchLogEntry
import com.supplicaste.guitarchords.data.SongSearchResult
import com.supplicaste.guitarchords.data.SongStore
import com.supplicaste.guitarchords.data.buildHistory
import com.supplicaste.guitarchords.data.buildRecap
import com.supplicaste.guitarchords.data.currentMonthKey
import com.supplicaste.guitarchords.data.filterResultsForIdentity
import com.supplicaste.guitarchords.music.Instrument
import com.supplicaste.guitarchords.music.SheetLine
import com.supplicaste.guitarchords.music.SongPlan
import com.supplicaste.guitarchords.music.buildSongPlan
import com.supplicaste.guitarchords.music.extractChords
import com.supplicaste.guitarchords.music.parseSheet
import com.supplicaste.guitarchords.platform.nowMillis
import com.supplicaste.guitarchords.platform.utcOffsetMinutes
import com.supplicaste.guitarchords.util.shiftMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class AppTab { SEARCH, HISTORY, SAVED, RECAP, SETTINGS }

data class OpenSong(
    val result: SongSearchResult,
    val sheet: ChordSheet? = null,
    val plan: SongPlan? = null,
    val lines: List<SheetLine> = emptyList(),
)

class AppState(
    private val scope: CoroutineScope,
    private val api: ChordsApi = ChordsApi(),
    private val store: SongStore = SongStore(),
) {
    private var data by mutableStateOf(store.load())

    var tab by mutableStateOf(AppTab.SEARCH)
    var query by mutableStateOf("")
    var results by mutableStateOf<List<SongSearchResult>>(emptyList())
    var searching by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var selected by mutableStateOf<OpenSong?>(null)
    var loadingSheet by mutableStateOf(false)
    var savedFilter by mutableStateOf("")
    var recapMonth by mutableStateOf(currentMonthKey())
    var recapPrompt by mutableStateOf<MonthlyRecap?>(null)
    var message by mutableStateOf<String?>(null)

    val darkTheme: Boolean get() = data.darkTheme
    val instrument: Instrument get() = data.instrument
    val savedSongs: List<SavedSong> get() = data.saved.sortedByDescending { it.lastOpenedAt }
    val historySongs: List<HistorySong> get() = buildHistory(data)

    init {
        showPendingRecap()
    }

    private fun showPendingRecap() {
        val current = currentMonthKey()
        if (data.lastRecapSeen == current) return
        val previous = shiftMonth(current, -1)
        val recap = buildRecap(data, previous, utcOffsetMinutes())
        if (recap.totalRequests > 0) recapPrompt = recap
        data = data.copy(lastRecapSeen = current)
        store.save(data)
    }

    fun dismissRecapPrompt() {
        recapPrompt = null
    }

    fun selectTab(value: AppTab) {
        tab = value
        if (value == AppTab.RECAP) recapMonth = currentMonthKey()
    }

    /** Cambia de instrumento y vuelve a calcular cejilla, afinación y acordes. */
    fun setInstrument(value: Instrument) {
        if (data.instrument == value) return
        data = data.copy(instrument = value)
        store.save(data)
        val current = selected ?: return
        val chords = current.plan?.originalChords ?: return
        selected = current.copy(plan = buildSongPlan(chords, value))
        message = "Instrumento: ${value.label}"
    }

    fun onQueryChange(value: String) {
        query = value
    }

    fun search(text: String = query) {
        val input = text.trim()
        if (input.isEmpty() || searching) return
        query = input
        searching = true
        error = null
        scope.launch {
            try {
                val resolved = api.resolveSearch(input)
                val phrases = resolved.phrases.ifEmpty { listOf(input) }
                val shown = phrases.firstOrNull().orEmpty()
                if (shown.isNotBlank() && shown != input) query = shown

                // Si el enlace ya identifica canción y artista, basta con probar
                // la consulta concreta y la del título; el resultado se filtra.
                val attempts = if (resolved.songTitle != null) {
                    phrases.take(2)
                } else {
                    phrases.take(4)
                }
                var found = emptyList<SongSearchResult>()
                for (phrase in attempts) {
                    val candidates = api.search(phrase)
                    found = filterResultsForIdentity(
                        results = candidates,
                        songTitle = resolved.songTitle,
                        artistTokens = resolved.artistTokens,
                    )
                    if (found.isNotEmpty()) break
                }
                results = found
                error = when {
                    found.isNotEmpty() -> null
                    resolved.songTitle != null && !resolved.artist.isNullOrBlank() ->
                        "No hay acordes de «${resolved.songTitle}» de ${resolved.artist} " +
                            "en free-chords.com. La fuente no tiene esa canción; prueba con otra."
                    else -> "No hay versiones para «$shown». Prueba con el nombre del artista."
                }
            } catch (throwable: Throwable) {
                error = "No se pudo conectar con free-chords.com. Revisa tu conexión."
                results = emptyList()
            } finally {
                searching = false
            }
        }
    }

    fun openSong(result: SongSearchResult) {
        selected = OpenSong(result = result)
        loadingSheet = true
        error = null
        scope.launch {
            try {
                val sheet = api.sheet(result.tabId)
                val content = sheet.content.ifBlank { sheet.plainText }
                val lines = parseSheet(content)
                val chords = sheet.chords.ifEmpty { extractChords(lines) }
                val plan = buildSongPlan(chords, data.instrument)
                selected = OpenSong(result = result, sheet = sheet, plan = plan, lines = lines)
                registerOpen(result)
            } catch (throwable: Throwable) {
                selected = null
                error = "No se pudo cargar la canción. Inténtalo otra vez."
            } finally {
                loadingSheet = false
            }
        }
    }

    fun openSaved(saved: SavedSong) {
        openSong(
            SongSearchResult(
                tabId = saved.tabId,
                song = saved.title,
                artist = saved.artist,
                contentType = "chord",
                url = saved.url,
            ),
        )
    }

    fun openHistory(song: HistorySong) {
        if (song.tabId > 0) {
            openSong(
                SongSearchResult(
                    tabId = song.tabId,
                    song = song.title,
                    artist = song.artist,
                    contentType = "chord",
                    url = song.url,
                ),
            )
        } else {
            selectTab(AppTab.SEARCH)
            search(listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" "))
        }
    }

    fun closeSong() {
        selected = null
    }

    private fun registerOpen(result: SongSearchResult) {
        val at = nowMillis()
        val entry = SearchLogEntry(
            title = result.song.ifBlank { selected?.sheet?.song.orEmpty() },
            artist = result.artist.ifBlank { selected?.sheet?.artist.orEmpty() },
            at = at,
            saved = data.saved.any { it.tabId == result.tabId },
            tabId = result.tabId,
            url = result.url.ifBlank { selected?.sheet?.url.orEmpty() },
        )
        val updatedSaved = data.saved.map { song ->
            if (song.tabId == result.tabId) {
                song.copy(lastOpenedAt = at, openCount = song.openCount + 1)
            } else {
                song
            }
        }
        data = data.copy(log = (data.log + entry).takeLast(4000), saved = updatedSaved)
        store.save(data)
    }

    fun isCurrentSaved(): Boolean {
        val current = selected ?: return false
        return data.saved.any { it.tabId == current.result.tabId }
    }

    fun toggleSaveCurrent() {
        val current = selected ?: return
        val existing = data.saved.firstOrNull { it.tabId == current.result.tabId }
        val at = nowMillis()
        data = if (existing != null) {
            message = "Quitada de guardadas"
            data.copy(saved = data.saved - existing)
        } else {
            message = "Guardada en tus canciones"
            data.copy(
                saved = data.saved + SavedSong(
                    id = "${current.result.tabId}-$at",
                    tabId = current.result.tabId,
                    title = current.result.song.ifBlank { current.sheet?.song.orEmpty() },
                    artist = current.result.artist.ifBlank { current.sheet?.artist.orEmpty() },
                    url = current.result.url.ifBlank { current.sheet?.url.orEmpty() },
                    keyLabel = current.plan?.key?.label.orEmpty(),
                    capoFret = current.plan?.capo?.fret ?: 0,
                    savedAt = at,
                    lastOpenedAt = at,
                ),
            )
        }
        store.save(data)
    }

    fun deleteSaved(id: String) {
        data = data.copy(saved = data.saved.filterNot { it.id == id })
        store.save(data)
        message = "Canción eliminada"
    }

    fun deleteHistory() {
        data = data.copy(log = emptyList())
        store.save(data)
        message = "Historial borrado"
    }

    fun setDarkTheme(value: Boolean) {
        data = data.copy(darkTheme = value)
        store.save(data)
    }

    fun clearMessage() {
        message = null
    }

    fun recapFor(monthKey: String): MonthlyRecap = buildRecap(data, monthKey, utcOffsetMinutes())

    fun historyCount(): Int = historySongs.size

    val savedCount: Int get() = data.saved.size
}
