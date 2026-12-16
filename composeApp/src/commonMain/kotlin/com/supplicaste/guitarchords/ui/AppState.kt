package com.supplicaste.guitarchords.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supplicaste.guitarchords.data.ChordSheet
import com.supplicaste.guitarchords.data.ChordsApi
import com.supplicaste.guitarchords.data.HistorySong
import com.supplicaste.guitarchords.data.MonthlyRecap
import com.supplicaste.guitarchords.data.ResolvedSearch
import com.supplicaste.guitarchords.data.SOURCE_FREE_CHORDS
import com.supplicaste.guitarchords.data.SavedSong
import com.supplicaste.guitarchords.data.SearchLogEntry
import com.supplicaste.guitarchords.data.SongSearchResult
import com.supplicaste.guitarchords.data.SongStore
import com.supplicaste.guitarchords.data.buildHistory
import com.supplicaste.guitarchords.data.buildRecap
import com.supplicaste.guitarchords.data.currentMonthKey
import com.supplicaste.guitarchords.data.filterResultsForIdentity
import com.supplicaste.guitarchords.data.songResultKey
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
    var missingVideoUrl by mutableStateOf<String?>(null)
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
        missingVideoUrl = null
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
                var found = searchSource(attempts, resolved) { api.search(it) }
                if (found.isEmpty()) {
                    found = searchSource(attempts, resolved) { api.searchLaCuerda(it) }
                }
                if (found.isEmpty()) {
                    found = searchSource(attempts, resolved) { api.searchAcordesWeb(it) }
                }
                if (found.isEmpty() && resolved.videoId != null) {
                    found = api.chordUYouTube(resolved.videoId, resolved)
                }
                if (found.isEmpty()) {
                    found = searchSource(attempts, resolved) { api.searchChordU(it) }
                }
                results = found
                val videoUrl = resolved.videoId?.let { "https://www.youtube.com/watch?v=$it" }
                missingVideoUrl = if (found.isEmpty()) videoUrl else null
                error = when {
                    found.isNotEmpty() -> null
                    videoUrl != null ->
                        "ChordU todavía no tiene acordes generados para este vídeo y las demás " +
                            "fuentes no tienen la canción. Puedes abrir el vídeo o buscar la " +
                            "canción por su nombre."
                    resolved.songTitle != null && !resolved.artist.isNullOrBlank() ->
                        "No encontramos acordes de «${resolved.songTitle}» de ${resolved.artist} " +
                            "en free-chords.com, LaCuerda.net, AcordesWeb ni ChordU. " +
                            "Prueba con otra versión o con el nombre del artista."
                    else -> "No hay versiones para «$shown». Prueba con el nombre del artista."
                }
            } catch (throwable: Throwable) {
                error = "No se pudo conectar con las fuentes de acordes. Revisa tu conexión."
                results = emptyList()
            } finally {
                searching = false
            }
        }
    }

    private suspend fun searchSource(
        attempts: List<String>,
        resolved: ResolvedSearch,
        search: suspend (String) -> List<SongSearchResult>,
    ): List<SongSearchResult> {
        for (phrase in attempts) {
            val candidates = search(phrase)
            val filtered = filterResultsForIdentity(
                results = candidates,
                songTitle = resolved.songTitle,
                artistTokens = resolved.artistTokens,
            )
            if (filtered.isNotEmpty()) return filtered
        }
        return emptyList()
    }

    fun openSong(result: SongSearchResult) {
        selected = OpenSong(result = result)
        loadingSheet = true
        error = null
        scope.launch {
            try {
                val sheet = api.loadSheet(result)
                val content = sheet.content.ifBlank { sheet.plainText }
                val lines = parseSheet(content)
                val chords = sheet.chords.ifEmpty { extractChords(lines) }
                val plan = buildSongPlan(chords, data.instrument)
                selected = OpenSong(result = result, sheet = sheet, plan = plan, lines = lines)
                registerOpen(result)
            } catch (throwable: Throwable) {
                val cached = cachedSavedFor(result)
                if (cached != null) {
                    openCached(result, cached)
                    message = "Sin conexión: mostrando la copia guardada"
                    error = null
                } else {
                    selected = null
                    error = "No se pudo cargar la canción. Inténtalo otra vez."
                }
            } finally {
                loadingSheet = false
            }
        }
    }

    fun openSaved(saved: SavedSong) {
        val result = SongSearchResult(
            tabId = saved.tabId,
            song = saved.title,
            artist = saved.artist,
            contentType = "chord",
            url = saved.url,
            source = saved.source,
        )
        if (saved.content.isNotBlank()) {
            loadingSheet = false
            error = null
            openCached(result, saved)
        } else {
            openSong(result)
        }
    }

    private fun cachedSavedFor(result: SongSearchResult): SavedSong? {
        val source = result.source.ifBlank { SOURCE_FREE_CHORDS }
        val key = songResultKey(source, result.tabId, result.url)
        return data.saved.firstOrNull {
            it.content.isNotBlank() && songResultKey(it.source, it.tabId, it.url) == key
        }
    }

    /** Abre una canción guardada usando la copia del texto, sin pedir nada a la red. */
    private fun openCached(result: SongSearchResult, saved: SavedSong) {
        val content = saved.content
        val lines = parseSheet(content)
        val sheet = ChordSheet(
            tabId = saved.tabId,
            song = saved.title,
            artist = saved.artist,
            content = content,
            plainText = content,
            chords = extractChords(lines),
            url = saved.url,
            source = saved.source,
        )
        selected = OpenSong(
            result = result.copy(url = result.url.ifBlank { saved.url }, source = saved.source),
            sheet = sheet,
            plan = buildSongPlan(sheet.chords, data.instrument),
            lines = lines,
        )
        registerOpen(result)
    }

    fun openHistory(song: HistorySong) {
        if (song.source != SOURCE_FREE_CHORDS || song.tabId > 0) {
            openSong(
                SongSearchResult(
                    tabId = song.tabId,
                    song = song.title,
                    artist = song.artist,
                    contentType = "chord",
                    url = song.url,
                    source = song.source,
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
        val source = result.source.ifBlank { SOURCE_FREE_CHORDS }
        val url = result.url.ifBlank { selected?.sheet?.url.orEmpty() }
        val key = songResultKey(source, result.tabId, url)
        val entry = SearchLogEntry(
            title = result.song.ifBlank { selected?.sheet?.song.orEmpty() },
            artist = result.artist.ifBlank { selected?.sheet?.artist.orEmpty() },
            at = at,
            saved = data.saved.any { songResultKey(it.source, it.tabId, it.url) == key },
            tabId = result.tabId,
            url = url,
            source = source,
        )
        val updatedSaved = data.saved.map { song ->
            if (songResultKey(song.source, song.tabId, song.url) == key) {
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
        val key = songResultKey(current.result)
        return data.saved.any { songResultKey(it.source, it.tabId, it.url) == key }
    }

    fun toggleSaveCurrent() {
        val current = selected ?: return
        val source = current.result.source.ifBlank { SOURCE_FREE_CHORDS }
        val url = current.result.url.ifBlank { current.sheet?.url.orEmpty() }
        val key = songResultKey(source, current.result.tabId, url)
        val existing = data.saved.firstOrNull {
            songResultKey(it.source, it.tabId, it.url) == key
        }
        val at = nowMillis()
        data = if (existing != null) {
            message = "Quitada de guardadas"
            data.copy(saved = data.saved - existing)
        } else {
            message = "Guardada en tus canciones"
            data.copy(
                saved = data.saved + SavedSong(
                    id = "$key-$at",
                    tabId = current.result.tabId,
                    title = current.result.song.ifBlank { current.sheet?.song.orEmpty() },
                    artist = current.result.artist.ifBlank { current.sheet?.artist.orEmpty() },
                    url = url,
                    keyLabel = current.plan?.key?.label.orEmpty(),
                    capoFret = current.plan?.capo?.fret ?: 0,
                    savedAt = at,
                    lastOpenedAt = at,
                    source = source,
                    content = current.sheet?.content.orEmpty().ifBlank {
                        current.sheet?.plainText.orEmpty()
                    },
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
