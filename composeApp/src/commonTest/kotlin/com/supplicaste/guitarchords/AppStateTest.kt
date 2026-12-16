package com.supplicaste.guitarchords

import com.supplicaste.guitarchords.data.ChordSheet
import com.supplicaste.guitarchords.data.ChordsSource
import com.supplicaste.guitarchords.data.ResolvedSearch
import com.supplicaste.guitarchords.data.SOURCE_FREE_CHORDS
import com.supplicaste.guitarchords.data.SOURCE_LACUERDA
import com.supplicaste.guitarchords.data.SavedSong
import com.supplicaste.guitarchords.data.SongSearchResult
import com.supplicaste.guitarchords.data.SongStorage
import com.supplicaste.guitarchords.data.StoreData
import com.supplicaste.guitarchords.ui.AppState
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
    private val chordUHits: List<SongSearchResult> = emptyList(),
    private val sheet: ChordSheet? = null,
    private val failLoading: Boolean = false,
) : ChordsSource {
    var freeChordsCalls = 0
    var laCuerdaCalls = 0
    var acordesWebCalls = 0
    var chordUCalls = 0
    var sheetLoads = 0

    override suspend fun resolveSearch(input: String): ResolvedSearch =
        ResolvedSearch(phrases = listOf(input))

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
) = SongSearchResult(
    tabId = tabId,
    song = song,
    artist = artist,
    contentType = "chord",
    url = "https://example.com/$tabId",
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
        assertTrue(xml.contains("<words>Cuando la noche cae sobre la ciudad</words>"))
        assertEquals("Tristeza - Los Rivera.musicxml", app.currentMusicXmlFileName())
        assertFalse(app.exporting)
    }
}
