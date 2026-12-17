package com.supplicaste.guitarchords

import com.supplicaste.guitarchords.data.ChordSheet
import com.supplicaste.guitarchords.data.ChordsSource
import com.supplicaste.guitarchords.data.HistorySong
import com.supplicaste.guitarchords.data.ResolvedSearch
import com.supplicaste.guitarchords.data.SOURCE_FREE_CHORDS
import com.supplicaste.guitarchords.data.SOURCE_GUITARETAB
import com.supplicaste.guitarchords.data.SOURCE_LACUERDA
import com.supplicaste.guitarchords.data.SOURCE_MANUAL
import com.supplicaste.guitarchords.data.SavedSong
import com.supplicaste.guitarchords.data.SearchLogEntry
import com.supplicaste.guitarchords.data.SongSearchResult
import com.supplicaste.guitarchords.data.SongStorage
import com.supplicaste.guitarchords.data.StoreData
import com.supplicaste.guitarchords.platform.ExportFile
import com.supplicaste.guitarchords.ui.AppState
import com.supplicaste.guitarchords.ui.OpenSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Fuente de acordes simulada: no toca la red y cuenta cuántas veces se usa
 * cada paso de la cascada.
 */
private class FakeSource(
    private val searchHits: List<SongSearchResult> = emptyList(),
    private val laCuerdaHits: List<SongSearchResult> = emptyList(),
    private val acordesWebHits: List<SongSearchResult> = emptyList(),
    private val guitareTabHits: List<SongSearchResult> = emptyList(),
    private val chordUHits: List<SongSearchResult> = emptyList(),
    private val sheet: ChordSheet? = null,
    private val failLoading: Boolean = false,
    private val resolved: ResolvedSearch? = null,
) : ChordsSource {
    var freeChordsCalls = 0
    var laCuerdaCalls = 0
    var acordesWebCalls = 0
    var guitareTabCalls = 0
    var chordUCalls = 0
    var sheetLoads = 0

    override suspend fun resolveSearch(input: String): ResolvedSearch =
        resolved ?: ResolvedSearch(phrases = listOf(input))

    override suspend fun search(query: String, limit: Int): List<SongSearchResult> {
        freeChordsCalls++
        return searchHits
    }

    override suspend fun searchLaCuerda(query: String, limit: Int): List<SongSearchResult> {
        laCuerdaCalls++
        return laCuerdaHits
    }

    override suspend fun searchAcordesWeb(query: String, limit: Int): List<SongSearchResult> {
        acordesWebCalls++
        return acordesWebHits
    }

    override suspend fun searchGuitareTab(query: String, limit: Int): List<SongSearchResult> {
        guitareTabCalls++
        return guitareTabHits
    }

    override suspend fun searchChordU(query: String, limit: Int): List<SongSearchResult> {
        chordUCalls++
        return chordUHits
    }

    override suspend fun chordUYouTube(
        videoId: String,
        resolved: ResolvedSearch,
    ): List<SongSearchResult> {
        chordUCalls++
        return chordUHits
    }

    override suspend fun loadSheet(result: SongSearchResult): ChordSheet {
        sheetLoads++
        if (failLoading) error("sin conexión")
        return sheet ?: error("la fuente no tiene hoja")
    }
}

/** Almacenamiento en memoria para no escribir en disco durante los tests. */
private class MemoryStorage(initial: StoreData = StoreData()) : SongStorage {
    var data: StoreData = initial
    var saves = 0

    override fun load(): StoreData = data

    override fun save(data: StoreData) {
        this.data = data
        saves++
    }
}

private fun sampleResult(
    tabId: Long = 1,
    song: String = "Tristeza",
    artist: String = "Los Rivera",
    source: String = SOURCE_FREE_CHORDS,
    url: String = "https://example.com/$tabId",
) = SongSearchResult(
    tabId = tabId,
    song = song,
    artist = artist,
    contentType = "chord",
    url = url,
    source = source,
)

private const val SAMPLE_CONTENT = "C  G  Am  F\nCuando la noche cae sobre la ciudad"

private fun sampleSheet(content: String = SAMPLE_CONTENT) = ChordSheet(
    tabId = 1,
    song = "Tristeza",
    artist = "Los Rivera",
    content = content,
    plainText = content,
    chords = emptyList(),
    url = "https://example.com/1",
    source = SOURCE_FREE_CHORDS,
)

private fun state(
    source: ChordsSource,
    storage: SongStorage = MemoryStorage(),
): AppState = AppState(CoroutineScope(Dispatchers.Unconfined), source, storage)

class AppStateTest {

    @Test
    fun busca_en_cascada_y_se_queda_con_la_primera_fuente_que_acierta() {
        val source = FakeSource(laCuerdaHits = listOf(sampleResult(source = SOURCE_LACUERDA)))
        val app = state(source)

        app.search("tristeza")

        assertEquals(1, app.results.size)
        assertEquals(SOURCE_LACUERDA, app.results.first().source)
        assertNull(app.error)
        assertFalse(app.searching)
        assertEquals(1, source.freeChordsCalls)
        assertEquals(1, source.laCuerdaCalls)
        assertEquals(0, source.acordesWebCalls)
        assertEquals(0, source.chordUCalls)
    }

    @Test
    fun explica_cuando_ninguna_fuente_tiene_la_cancion() {
        val app = state(FakeSource())

        app.search("canción inexistente")

        assertTrue(app.results.isEmpty())
        assertNotNull(app.error)
        assertTrue(app.error!!.contains("No hay versiones"))
        assertTrue(app.error!!.contains("hoja manual"))
    }

    @Test
    fun abre_la_hoja_y_transpone_solo_los_acordes() {
        val source = FakeSource(sheet = sampleSheet())
        val app = state(source)

        app.openSong(sampleResult())

        val opened = assertNotNull(app.selected)
        assertNotNull(opened.sheet)
        assertFalse(app.loadingSheet)
        assertTrue(opened.lines.first().text.contains("C"))

        app.transposeBy(2)

        val transposed = assertNotNull(app.selected)
        assertEquals(2, app.transposeSteps)
        assertTrue(transposed.lines.first().text.contains("D"))
        // La letra no cambia.
        assertEquals(SAMPLE_CONTENT.substringAfter('\n'), transposed.lines[1].text)
        assertTrue(transposed.plan!!.originalChords.contains("D"))
    }

    @Test
    fun la_cejilla_manual_manda_sobre_la_sugerida() {
        val app = state(FakeSource(sheet = sampleSheet()))
        app.openSong(sampleResult())

        app.setCapo(3)

        assertEquals(3, app.selected!!.plan!!.capo.fret)
        assertEquals(3, app.capoForControls())

        app.setCapo(null)

        assertEquals(app.selected!!.plan!!.capo.fret, app.capoForControls())
        assertNull(app.capoOverride)
    }

    @Test
    fun restablecer_vuelve_al_tono_original() {
        val app = state(FakeSource(sheet = sampleSheet()))
        app.openSong(sampleResult())

        app.transposeBy(4)
        app.setCapo(5)
        assertTrue(app.transposeSteps != 0)
        assertNotNull(app.capoOverride)

        app.resetToneAndCapo()

        assertEquals(0, app.transposeSteps)
        assertNull(app.capoOverride)
        assertTrue(app.selected!!.lines.first().text.contains("C"))
    }

    @Test
    fun guarda_y_quita_la_cancion_abierta_con_su_texto() {
        val storage = MemoryStorage()
        val app = state(FakeSource(sheet = sampleSheet()), storage)
        app.openSong(sampleResult())

        assertFalse(app.isCurrentSaved())
        app.toggleSaveCurrent()

        assertTrue(app.isCurrentSaved())
        assertEquals(1, app.savedCount)
        val saved = storage.data.saved.first()
        assertEquals("Tristeza", saved.title)
        assertTrue(saved.content.contains("Cuando la noche cae"))

        app.toggleSaveCurrent()

        assertFalse(app.isCurrentSaved())
        assertEquals(0, app.savedCount)
    }

    @Test
    fun abre_una_cancion_guardada_sin_usar_la_red() {
        val saved = SavedSong(
            id = "1",
            tabId = 9,
            title = "Guardada",
            artist = "Los Rivera",
            url = "https://example.com/9",
            source = SOURCE_FREE_CHORDS,
            content = "D  A  Bm  G\nletra guardada",
            savedAt = 1,
            lastOpenedAt = 1,
        )
        val source = FakeSource()
        val app = state(source, MemoryStorage(StoreData(saved = listOf(saved))))

        app.openSaved(saved)

        val opened = assertNotNull(app.selected)
        assertEquals("Guardada", opened.sheet!!.song)
        assertTrue(opened.lines.first().text.contains("D"))
        assertEquals(0, source.sheetLoads)
        assertFalse(app.loadingSheet)
    }

    @Test
    fun sin_conexion_muestra_la_copia_guardada() {
        val result = sampleResult()
        val saved = SavedSong(
            id = "1",
            tabId = result.tabId,
            title = result.song,
            artist = result.artist,
            url = result.url,
            source = result.source,
            content = SAMPLE_CONTENT,
            savedAt = 1,
            lastOpenedAt = 1,
        )
        val app = state(
            FakeSource(failLoading = true),
            MemoryStorage(StoreData(saved = listOf(saved))),
        )

        app.openSong(result)

        val opened = assertNotNull(app.selected)
        assertNotNull(opened.sheet)
        assertNull(app.error)
        assertTrue(app.message!!.contains("Sin conexión"))
        assertEquals(1, app.savedCount)
    }

    @Test
    fun reutiliza_la_hoja_ya_descargada_durante_la_sesion() {
        val source = FakeSource(sheet = sampleSheet())
        val app = state(source)
        val result = sampleResult()

        app.openSong(result)
        app.closeSong()
        app.openSong(result)

        assertEquals(1, source.sheetLoads)
        assertNotNull(app.selected)
    }

    @Test
    fun prepara_la_partitura_musicxml_de_la_cancion_abierta() {
        val app = state(FakeSource(sheet = sampleSheet()))
        assertNull(app.currentMusicXml())

        app.openSong(sampleResult())
        app.transposeBy(2)

        val xml = assertNotNull(app.currentMusicXml())
        assertTrue(xml.contains("<score-partwise version=\"4.0\">"))
        assertTrue(xml.contains("<kind>major</kind>"))
        assertTrue(xml.contains("<kind text=\"m\">minor</kind>"))
        assertTrue(xml.contains("<lyric number=\"1\"><syllabic>single</syllabic><text>Cuando</text></lyric>"))
        assertTrue(xml.contains("<text>noche cae sobre la ciudad</text>"))
        assertFalse(xml.contains("<words>"))
        assertEquals("Tristeza - Los Rivera.musicxml", app.currentMusicXmlFileName())
        assertFalse(app.exporting)
    }

    @Test
    fun busca_en_guitaretab_cuando_las_demas_fuentes_fallan() {
        val source = FakeSource(
            guitareTabHits = listOf(
                sampleResult(tabId = 0, source = SOURCE_GUITARETAB, url = "https://www.guitaretab.com/o/oasis/1.html"),
            ),
        )
        val app = state(source)

        app.search("tristeza")

        assertEquals(1, app.results.size)
        assertEquals(SOURCE_GUITARETAB, app.results.first().source)
        assertEquals(1, source.freeChordsCalls)
        assertEquals(1, source.laCuerdaCalls)
        assertEquals(1, source.acordesWebCalls)
        assertEquals(1, source.guitareTabCalls)
        assertEquals(0, source.chordUCalls)
    }

    @Test
    fun segunda_pasada_sin_filtro_si_la_estricta_no_encuentra() {
        val resolved = ResolvedSearch(
            phrases = listOf("Song Artist", "Song"),
            songTitle = "Song",
            artist = "Artist",
            artistTokens = setOf("artist"),
        )
        val liveVersion = sampleResult(tabId = 2, song = "Song", artist = "Other Band")
        val source = FakeSource(searchHits = listOf(liveVersion), resolved = resolved)
        val app = state(source)

        app.search("https://www.youtube.com/watch?v=dQw4w9WgXcQ")

        assertEquals(listOf(liveVersion), app.results)
        assertNull(app.error)
        // La pasada estricta rechaza el artista: 2 frases; la relajada acierta
        // en la primera frase. La espera final es un punto de corte prudente.
        assertEquals(3, source.freeChordsCalls)
    }

    @Test
    fun crea_hoja_manual_y_la_abre_guardada_sin_usar_la_red() {
        val storage = MemoryStorage()
        val source = FakeSource()
        val app = state(source, storage)

        assertFalse(app.createManualSong("", "Yo", "C  G\nHola"))
        assertFalse(app.createManualSong("Título", "Yo", "   "))
        assertTrue(app.createManualSong("Mi canción", "Yo mismo", "C  G\r\nHola mundo\r\n"))

        val opened = assertNotNull(app.selected)
        assertEquals(SOURCE_MANUAL, opened.result.source)
        assertEquals(SOURCE_MANUAL, opened.sheet!!.source)
        assertTrue(opened.lines.any { it.text.contains("C") })
        assertEquals(1, app.savedCount)
        val saved = storage.data.saved.first()
        assertEquals(SOURCE_MANUAL, saved.source)
        assertEquals("C  G\nHola mundo", saved.content)
        assertEquals(1, saved.openCount)
        assertEquals(0, source.sheetLoads)
        assertTrue(app.isCurrentSaved())
        assertTrue(app.historySongs.any { it.source == SOURCE_MANUAL })

        val xml = assertNotNull(app.currentMusicXml())
        assertTrue(xml.contains("<work-title>Mi canción</work-title>"))
        assertTrue(xml.contains("<creator type=\"artist\">Yo mismo</creator>"))
        assertTrue(xml.contains("Acordes de Hoja manual. Uso personal."))
        assertFalse(xml.contains("manual:"))

        app.closeSong()
        app.openHistory(
            HistorySong(
                title = "Mi canción",
                artist = "Yo mismo",
                at = saved.lastOpenedAt,
                tabId = 0,
                url = saved.url,
                saved = true,
                source = SOURCE_MANUAL,
            ),
        )
        assertNotNull(app.selected)
        assertEquals(0, source.sheetLoads)
    }

    @Test
    fun exporta_comparte_y_exporta_lote_con_dependencias_inyectadas() {
        val savedCalls = mutableListOf<Pair<String, String>>()
        val sharedCalls = mutableListOf<Pair<String, String>>()
        val batchCalls = mutableListOf<List<ExportFile>>()
        val storage = MemoryStorage()
        val app = AppState(
            scope = CoroutineScope(Dispatchers.Unconfined),
            api = FakeSource(sheet = sampleSheet()),
            store = storage,
            saveXml = { name, content ->
                savedCalls += name to content
                "Guardada $name"
            },
            shareXml = { name, content ->
                sharedCalls += name to content
                "Compartida $name"
            },
            exportXmlBatch = { files ->
                batchCalls += files
                "Lote de ${files.size}"
            },
            canShare = true,
        )
        app.openSong(sampleResult())
        app.transposeBy(2)

        assertTrue(app.canShareMusicXml)
        app.exportMusicXml()
        assertEquals("Guardada Tristeza - Los Rivera.musicxml", app.message)
        assertEquals(1, savedCalls.size)
        assertEquals("Tristeza - Los Rivera.musicxml", savedCalls.first().first)
        assertTrue(savedCalls.first().second.contains("<lyric"))
        assertFalse(app.exporting)

        app.shareMusicXml()
        assertEquals("Compartida Tristeza - Los Rivera.musicxml", app.message)
        assertEquals(1, sharedCalls.size)
        assertFalse(app.exporting)

        app.toggleSaveCurrent()
        app.createManualSong("Otra", "Alguien", "D  A\nLetra")
        app.exportSavedSongs()

        assertEquals(1, batchCalls.size)
        assertEquals(2, batchCalls.first().size)
        assertEquals("Lote de 2", app.message)
        assertTrue(batchCalls.first().any { it.fileName == "Tristeza - Los Rivera.musicxml" })
        assertTrue(batchCalls.first().any { it.fileName == "Otra - Alguien.musicxml" })
        assertFalse(app.exporting)
    }

    @Test
    fun el_patron_y_el_compas_cambian_la_partitura() {
        val app = state(FakeSource(sheet = sampleSheet()))
        app.openSong(sampleResult())

        val fourFour = assertNotNull(app.currentMusicXml())
        assertTrue(fourFour.contains("<time><beats>4</beats><beat-type>4</beat-type></time>"))

        // El patrón Vals pasa automáticamente a 3/4.
        app.selectPickingPattern(3)
        val threeFour = assertNotNull(app.currentMusicXml())
        assertTrue(threeFour.contains("<time><beats>3</beats><beat-type>4</beat-type></time>"))
        assertEquals(6, threeFour.substringAfter("<measure number=\"1\">").substringBefore("</measure>").split("<note>").size - 1)

        // El compás manual manda sobre el automático.
        app.setMusicXmlMeter(com.supplicaste.guitarchords.music.MusicXmlMeter.SIX_EIGHT)
        val sixEight = assertNotNull(app.currentMusicXml())
        assertTrue(sixEight.contains("<time><beats>6</beats><beat-type>8</beat-type></time>"))

        // Al abrir otra canción se reinician patrón y compás.
        app.openSong(sampleResult(tabId = 2))
        assertEquals(0, app.pickingPatternIndex)
        assertNull(app.musicXmlMeterOverride)
    }
}
