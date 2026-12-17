package com.supplicaste.guitarchords.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.supplicaste.guitarchords.data.ChordSheet
import com.supplicaste.guitarchords.data.ChordsApi
import com.supplicaste.guitarchords.data.ChordsSource
import com.supplicaste.guitarchords.data.HistorySong
import com.supplicaste.guitarchords.data.MonthlyRecap
import com.supplicaste.guitarchords.data.ResolvedSearch
import com.supplicaste.guitarchords.data.SOURCE_FREE_CHORDS
import com.supplicaste.guitarchords.data.SOURCE_MANUAL
import com.supplicaste.guitarchords.data.SavedSong
import com.supplicaste.guitarchords.data.SearchLogEntry
import com.supplicaste.guitarchords.data.SongSearchResult
import com.supplicaste.guitarchords.data.SongStorage
import com.supplicaste.guitarchords.data.SongStore
import com.supplicaste.guitarchords.data.buildHistory
import com.supplicaste.guitarchords.data.buildRecap
import com.supplicaste.guitarchords.data.currentMonthKey
import com.supplicaste.guitarchords.data.filterResultsForIdentity
import com.supplicaste.guitarchords.data.songResultKey
import com.supplicaste.guitarchords.data.sourceDisplayName
import com.supplicaste.guitarchords.music.Instrument
import com.supplicaste.guitarchords.music.MusicXmlMeter
import com.supplicaste.guitarchords.music.SheetLine
import com.supplicaste.guitarchords.music.SongPlan
import com.supplicaste.guitarchords.music.buildMusicXml
import com.supplicaste.guitarchords.music.buildSongPlan
import com.supplicaste.guitarchords.music.extractChords
import com.supplicaste.guitarchords.music.musicXmlFileName
import com.supplicaste.guitarchords.music.parseSheet
import com.supplicaste.guitarchords.music.pickingPatterns
import com.supplicaste.guitarchords.music.prefersFlatNotation
import com.supplicaste.guitarchords.music.transposeChord
import com.supplicaste.guitarchords.music.transposeSheetLines
import com.supplicaste.guitarchords.platform.ExportFile
import com.supplicaste.guitarchords.platform.canShareMusicXml as platformCanShareMusicXml
import com.supplicaste.guitarchords.platform.exportMusicXmlFiles
import com.supplicaste.guitarchords.platform.nowMillis
import com.supplicaste.guitarchords.platform.saveMusicXml
import com.supplicaste.guitarchords.platform.shareMusicXml as platformShareMusicXml
import com.supplicaste.guitarchords.platform.uniqueFileName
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
    private val api: ChordsSource = ChordsApi(),
    private val store: SongStorage = SongStore(),
    private val saveXml: suspend (String, String) -> String? = { fileName, content ->
        saveMusicXml(fileName, content)
    },
    private val shareXml: suspend (String, String) -> String? = { fileName, content ->
        platformShareMusicXml(fileName, content)
    },
    private val exportXmlBatch: suspend (List<ExportFile>) -> String? = { files ->
        exportMusicXmlFiles(files)
    },
    canShare: Boolean = platformCanShareMusicXml(),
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
    var exporting by mutableStateOf(false)
        private set

    /** Si la plataforma permite compartir archivos con otras apps. */
    val canShareMusicXml: Boolean = canShare

    /** Semitonos que el usuario ha subido o bajado la canción. */
    var transposeSteps by mutableStateOf(0)
        private set

    /** Cejilla elegida a mano; null significa la sugerida por la app. */
    var capoOverride by mutableStateOf<Int?>(null)
        private set

    /** Patrón de punteo elegido para la canción abierta. */
    var pickingPatternIndex by mutableStateOf(0)
        private set

    /** Compás manual para MusicXML; null significa automático (Vals → 3/4). */
    var musicXmlMeterOverride by mutableStateOf<MusicXmlMeter?>(null)
        private set

    private val sheetCache = mutableMapOf<String, ChordSheet>()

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
        refreshView()
        message = "Instrumento: ${value.label}"
    }

    /** Sube o baja la canción de tono. */
    fun transposeBy(delta: Int) {
        val next = (transposeSteps + delta).coerceIn(-6, 6)
        if (next == transposeSteps) return
        transposeSteps = next
        refreshView()
        message = when {
            next == 0 -> "Tono original"
            next > 0 -> "Tono +$next semitonos"
            else -> "Tono $next semitonos"
        }
    }

    /** Fija la cejilla a mano; null vuelve a la cejilla sugerida. */
    fun setCapo(fret: Int?) {
        val next = fret?.coerceIn(0, 7)
        if (next == capoOverride) return
        capoOverride = next
        refreshView()
        message = when (next) {
            null -> "Cejilla automática"
            0 -> "Sin cejilla"
            else -> "Cejilla en el traste $next"
        }
    }

    /** Vuelve al tono original y a la cejilla sugerida. */
    fun resetToneAndCapo() {
        if (transposeSteps == 0 && capoOverride == null) return
        transposeSteps = 0
        capoOverride = null
        refreshView()
        message = "Tono y cejilla automáticos"
    }

    fun selectPickingPattern(index: Int) {
        val size = pickingPatterns(data.instrument).size
        pickingPatternIndex = index.coerceIn(0, (size - 1).coerceAtLeast(0))
    }

    /** Cambia el compás de MusicXML; null vuelve al automático. */
    fun setMusicXmlMeter(meter: MusicXmlMeter?) {
        musicXmlMeterOverride = meter
    }

    fun capoForControls(): Int = capoOverride ?: selected?.plan?.capo?.fret ?: 0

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
                val strictAttempts = if (resolved.songTitle != null) {
                    phrases.take(2)
                } else {
                    phrases.take(4)
                }
                var found = searchAllSources(strictAttempts, resolved, strict = true)
                if (found.isEmpty() && (
                        resolved.songTitle != null ||
                            resolved.artistTokens.isNotEmpty() ||
                            phrases.size > strictAttempts.size
                        )
                ) {
                    // Segunda pasada sin filtro: a veces la fuente titula la
                    // versión de otra forma (directo, acústico, remix…).
                    found = searchAllSources(phrases, resolved, strict = false)
                }
                results = found
                val videoUrl = resolved.videoId?.let { "https://www.youtube.com/watch?v=$it" }
                missingVideoUrl = if (found.isEmpty()) videoUrl else null
                error = when {
                    found.isNotEmpty() -> null
                    videoUrl != null ->
                        "ChordU todavía no tiene acordes generados para este vídeo y las demás " +
                            "fuentes no tienen la canción. Puedes abrir el vídeo, buscar la " +
                            "canción por su nombre o crear una hoja manual."
                    resolved.songTitle != null && !resolved.artist.isNullOrBlank() ->
                        "No encontramos acordes de «${resolved.songTitle}» de ${resolved.artist} " +
                            "en free-chords.com, LaCuerda.net, AcordesWeb, GuitareTab ni ChordU. " +
                            "Prueba con otra versión, con el nombre del artista o crea una hoja manual."
                    else -> "No hay versiones para «$shown» en free-chords.com, LaCuerda.net, " +
                        "AcordesWeb, GuitareTab ni ChordU. Prueba con el nombre del artista " +
                        "o crea una hoja manual."
                }
            } catch (throwable: Throwable) {
                error = "No se pudo conectar con las fuentes de acordes. Revisa tu conexión."
                results = emptyList()
            } finally {
                searching = false
            }
        }
    }

    /**
     * Prueba las fuentes en cascada. En la pasada estricta solo acepta
     * resultados que coincidan con la canción y el artista del enlace.
     */
    private suspend fun searchAllSources(
        attempts: List<String>,
        resolved: ResolvedSearch,
        strict: Boolean,
    ): List<SongSearchResult> {
        suspend fun fromSource(search: suspend (String) -> List<SongSearchResult>): List<SongSearchResult> {
            for (phrase in attempts) {
                val candidates = search(phrase)
                val filtered = if (strict) {
                    filterResultsForIdentity(
                        results = candidates,
                        songTitle = resolved.songTitle,
                        artistTokens = resolved.artistTokens,
                    )
                } else {
                    candidates
                }
                if (filtered.isNotEmpty()) return filtered
            }
            return emptyList()
        }

        fromSource { api.search(it) }.takeIf { it.isNotEmpty() }?.let { return it }
        fromSource { api.searchLaCuerda(it) }.takeIf { it.isNotEmpty() }?.let { return it }
        fromSource { api.searchAcordesWeb(it) }.takeIf { it.isNotEmpty() }?.let { return it }
        fromSource { api.searchGuitareTab(it) }.takeIf { it.isNotEmpty() }?.let { return it }
        fromSource { api.searchChordU(it) }.takeIf { it.isNotEmpty() }?.let { return it }
        val videoId = resolved.videoId
        if (videoId != null) {
            val byVideo = api.chordUYouTube(videoId, resolved)
            val filtered = if (strict) {
                filterResultsForIdentity(byVideo, resolved.songTitle, resolved.artistTokens)
            } else {
                byVideo
            }
            if (filtered.isNotEmpty()) return filtered
        }
        return emptyList()
    }

    fun openSong(result: SongSearchResult) {
        selected = OpenSong(result = result)
        loadingSheet = true
        error = null
        resetTone()
        scope.launch {
            try {
                val sheet = loadSheet(result)
                selected = buildView(result, sheet)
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

    private fun resetTone() {
        transposeSteps = 0
        capoOverride = null
        pickingPatternIndex = 0
        musicXmlMeterOverride = null
    }

    private suspend fun loadSheet(result: SongSearchResult): ChordSheet =
        cachedSheet(result) ?: api.loadSheet(result).also { rememberSheet(result, it) }

    private fun sheetKey(result: SongSearchResult): String =
        songResultKey(result.source, result.tabId, result.url)

    private fun cachedSheet(result: SongSearchResult): ChordSheet? = sheetCache[sheetKey(result)]

    private fun rememberSheet(result: SongSearchResult, sheet: ChordSheet) {
        if (sheetCache.size > 24) sheetCache.clear()
        sheetCache[sheetKey(result)] = sheet
    }

    /** Aplica el tono y la cejilla elegidos sobre la hoja original. */
    private fun buildView(result: SongSearchResult, sheet: ChordSheet): OpenSong {
        val content = sheet.content.ifBlank { sheet.plainText }
        val baseLines = parseSheet(content)
        val flat = prefersFlatNotation(baseLines)
        val baseChords = sheet.chords.ifEmpty { extractChords(baseLines, flat) }
        val lines = transposeSheetLines(baseLines, transposeSteps, flat)
        val chords = if (transposeSteps == 0) {
            baseChords
        } else {
            baseChords.map { transposeChord(it, transposeSteps, flat) }
        }
        val plan = buildSongPlan(chords, data.instrument, capoOverride)
        return OpenSong(result = result, sheet = sheet, plan = plan, lines = lines)
    }

    private fun refreshView() {
        val open = selected ?: return
        val sheet = open.sheet ?: return
        selected = buildView(open.result, sheet)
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
        val sheet = ChordSheet(
            tabId = saved.tabId,
            song = saved.title,
            artist = saved.artist,
            content = content,
            plainText = content,
            url = saved.url,
            source = saved.source,
        )
        resetTone()
        selected = buildView(
            result = result.copy(url = result.url.ifBlank { saved.url }, source = saved.source),
            sheet = sheet,
        )
        registerOpen(result)
    }

    fun openHistory(song: HistorySong) {
        val source = song.source.ifBlank { SOURCE_FREE_CHORDS }
        val key = songResultKey(source, song.tabId, song.url)
        val saved = data.saved.firstOrNull {
            it.content.isNotBlank() && songResultKey(it.source, it.tabId, it.url) == key
        }
        if (saved != null) {
            val result = SongSearchResult(
                tabId = saved.tabId,
                song = saved.title,
                artist = saved.artist,
                contentType = "chord",
                url = saved.url,
                source = saved.source,
            )
            loadingSheet = false
            error = null
            openCached(result, saved)
            return
        }
        if (source != SOURCE_FREE_CHORDS || song.tabId > 0) {
            openSong(
                SongSearchResult(
                    tabId = song.tabId,
                    song = song.title,
                    artist = song.artist,
                    contentType = "chord",
                    url = song.url,
                    source = source,
                ),
            )
        } else {
            selectTab(AppTab.SEARCH)
            search(listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" "))
        }
    }

    /**
     * Crea una hoja manual local a partir del texto pegado por el usuario y la
     * abre ya guardada. Sirve para canciones que ninguna fuente tiene.
     */
    fun createManualSong(title: String, artist: String, content: String): Boolean {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val cleanContent = content
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
        if (cleanTitle.isEmpty() || cleanContent.isEmpty()) {
            message = "Escribe al menos el título y la letra o los acordes"
            return false
        }
        val at = nowMillis()
        var id = "manual-$at"
        var suffix = 1
        while (data.saved.any { it.id == id }) {
            suffix++
            id = "manual-$at-$suffix"
        }
        val url = "manual:$id"
        val saved = SavedSong(
            id = id,
            tabId = 0,
            title = cleanTitle,
            artist = cleanArtist,
            url = url,
            savedAt = at,
            lastOpenedAt = at,
            openCount = 0,
            source = SOURCE_MANUAL,
            content = cleanContent,
        )
        data = data.copy(saved = data.saved + saved)
        store.save(data)
        val result = SongSearchResult(
            tabId = 0,
            song = cleanTitle,
            artist = cleanArtist,
            contentType = "chord",
            tabType = "Acordes",
            url = url,
            source = SOURCE_MANUAL,
        )
        openCached(result, saved)
        message = "Hoja manual guardada"
        return true
    }

    fun closeSong() {
        selected = null
    }

    private fun currentTitle(): String =
        selected?.let { it.result.song.ifBlank { it.sheet?.song.orEmpty() } }
            .orEmpty()
            .ifBlank { "Canción" }

    private fun currentArtist(): String =
        selected?.let { it.result.artist.ifBlank { it.sheet?.artist.orEmpty() } }.orEmpty()

    private fun currentSourceUrl(): String {
        val open = selected ?: return ""
        val url = open.result.url.ifBlank { open.sheet?.url.orEmpty() }.trim()
        return if (url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
        ) {
            url
        } else {
            ""
        }
    }

    private fun currentSourceName(): String {
        val open = selected ?: return ""
        val source = open.result.source.ifBlank { open.sheet?.source.orEmpty() }
        return sourceDisplayName(source)
    }

    private fun meterFor(patternName: String?): MusicXmlMeter =
        musicXmlMeterOverride ?: if (patternName == "Vals") {
            MusicXmlMeter.THREE_FOUR
        } else {
            MusicXmlMeter.FOUR_FOUR
        }

    /** Nombre sugerido para la partitura MusicXML de la canción abierta. */
    fun currentMusicXmlFileName(): String = musicXmlFileName(currentTitle(), currentArtist())

    /** Partitura MusicXML de la canción abierta, o null si todavía no hay plan. */
    fun currentMusicXml(): String? {
        val open = selected ?: return null
        val plan = open.plan ?: return null
        val patterns = pickingPatterns(plan.instrument)
        val pattern = patterns.getOrNull(pickingPatternIndex.coerceIn(0, patterns.lastIndex))
        return buildMusicXml(
            title = currentTitle(),
            artist = currentArtist(),
            lines = open.lines,
            instrument = plan.instrument,
            plan = plan,
            pattern = pattern,
            meter = meterFor(pattern?.name),
            sourceName = currentSourceName(),
            sourceUrl = currentSourceUrl(),
        )
    }

    /** Pide dónde guardar la partitura MusicXML de la canción abierta. */
    fun exportMusicXml() {
        if (exporting) return
        val xml = currentMusicXml() ?: return
        val fileName = currentMusicXmlFileName()
        exporting = true
        scope.launch {
            try {
                message = saveXml(fileName, xml) ?: "Exportación cancelada"
            } catch (throwable: Throwable) {
                message = "No se pudo exportar la partitura"
            } finally {
                exporting = false
            }
        }
    }

    /** Comparte la partitura MusicXML de la canción abierta con otras apps. */
    fun shareMusicXml() {
        if (exporting || !canShareMusicXml) return
        val xml = currentMusicXml() ?: return
        val fileName = currentMusicXmlFileName()
        exporting = true
        scope.launch {
            try {
                message = shareXml(fileName, xml) ?: "No se pudo compartir la partitura"
            } catch (throwable: Throwable) {
                message = "No se pudo compartir la partitura"
            } finally {
                exporting = false
            }
        }
    }

    /** Exporta una partitura MusicXML por cada canción guardada con texto. */
    fun exportSavedSongs() {
        if (exporting) return
        val usedNames = mutableSetOf<String>()
        val files = data.saved
            .sortedByDescending { it.lastOpenedAt }
            .mapNotNull { saved ->
                val content = saved.content.replace("\r\n", "\n").replace('\r', '\n').trim()
                if (content.isEmpty()) return@mapNotNull null
                val lines = parseSheet(content)
                val chords = extractChords(lines, prefersFlatNotation(lines))
                val plan = buildSongPlan(chords, data.instrument, saved.capoFret)
                val patterns = pickingPatterns(plan.instrument)
                val pattern = patterns.firstOrNull()
                val meter = if (pattern?.name == "Vals") {
                    MusicXmlMeter.THREE_FOUR
                } else {
                    MusicXmlMeter.FOUR_FOUR
                }
                val url = saved.url.trim().takeIf {
                    it.startsWith("http://", ignoreCase = true) ||
                        it.startsWith("https://", ignoreCase = true)
                }.orEmpty()
                val xml = buildMusicXml(
                    title = saved.title.ifBlank { "Canción" },
                    artist = saved.artist,
                    lines = lines,
                    instrument = plan.instrument,
                    plan = plan,
                    pattern = pattern,
                    meter = meter,
                    sourceName = sourceDisplayName(saved.source),
                    sourceUrl = url,
                )
                val name = uniqueFileName(musicXmlFileName(saved.title, saved.artist), usedNames)
                usedNames += name.lowercase()
                ExportFile(fileName = name, content = xml)
            }
        if (files.isEmpty()) {
            message = "No hay canciones guardadas con hoja para exportar"
            return
        }
        exporting = true
        scope.launch {
            try {
                message = exportXmlBatch(files) ?: "Exportación cancelada"
            } catch (throwable: Throwable) {
                message = "No se pudo exportar ninguna partitura"
            } finally {
                exporting = false
            }
        }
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
