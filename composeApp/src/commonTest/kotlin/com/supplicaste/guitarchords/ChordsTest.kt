package com.supplicaste.guitarchords

import com.supplicaste.guitarchords.data.ChordSheet
import com.supplicaste.guitarchords.data.SearchLogEntry
import com.supplicaste.guitarchords.data.SavedSong
import com.supplicaste.guitarchords.data.SongSearchResult
import com.supplicaste.guitarchords.data.StoreData
import com.supplicaste.guitarchords.data.buildHistory
import com.supplicaste.guitarchords.data.buildRecap
import com.supplicaste.guitarchords.data.canonicalSpotifyUrl
import com.supplicaste.guitarchords.data.canonicalYouTubeUrl
import com.supplicaste.guitarchords.data.distinctHistoryCount
import com.supplicaste.guitarchords.data.extractYouTubeId
import com.supplicaste.guitarchords.data.filterResultsForIdentity
import com.supplicaste.guitarchords.data.findMediaLink
import com.supplicaste.guitarchords.data.linkIdentity
import com.supplicaste.guitarchords.data.parseSearchResponse
import com.supplicaste.guitarchords.data.parseSheetResponse
import com.supplicaste.guitarchords.data.searchPhrases
import com.supplicaste.guitarchords.music.ChordQuality
import com.supplicaste.guitarchords.music.Instrument
import com.supplicaste.guitarchords.music.PICKING_PATTERNS
import com.supplicaste.guitarchords.music.SheetLineKind
import com.supplicaste.guitarchords.music.buildSongPlan
import com.supplicaste.guitarchords.music.canonicalChordName
import com.supplicaste.guitarchords.music.detectKey
import com.supplicaste.guitarchords.music.extractChords
import com.supplicaste.guitarchords.music.parseChordName
import com.supplicaste.guitarchords.music.parseSheet
import com.supplicaste.guitarchords.music.pickingPatterns
import com.supplicaste.guitarchords.music.renderPickingTab
import com.supplicaste.guitarchords.music.shapeFor
import com.supplicaste.guitarchords.music.suggestCapo
import com.supplicaste.guitarchords.music.tuningAdvice
import com.supplicaste.guitarchords.music.transposeChord
import com.supplicaste.guitarchords.util.civilFromMillis
import com.supplicaste.guitarchords.util.monthKeyFromMillis
import com.supplicaste.guitarchords.util.shiftMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ChordsTest {

    @Test
    fun parsea_raices_y_calidades() {
        val cSharpMinor7 = parseChordName("C#m7")
        assertNotNull(cSharpMinor7)
        assertEquals(1, cSharpMinor7.root)
        assertEquals(ChordQuality.MIN7, cSharpMinor7.quality)

        val flat = parseChordName("Bb")
        assertNotNull(flat)
        assertEquals(10, flat.root)
        assertEquals(ChordQuality.MAJOR, flat.quality)

        val slash = parseChordName("G/F#")
        assertNotNull(slash)
        assertEquals(7, slash.root)
        assertEquals(6, slash.bass)
    }

    @Test
    fun transpone_conservando_el_sufijo() {
        assertEquals("D", transposeChord("C", 2))
        assertEquals("F#m", transposeChord("Am", -3))
        assertEquals("Bb", transposeChord("C", -2, preferFlat = true))
        assertEquals("A/C#", transposeChord("C/E", 9, preferFlat = false))
    }

    @Test
    fun detecta_tonalidad_mayor_y_menor() {
        val major = detectKey(listOf("C", "G", "Am", "F"))
        assertNotNull(major)
        assertEquals("C", major.tonicName)
        assertTrue(!major.minor)

        val minor = detectKey(listOf("Am", "Dm", "E7", "Am"))
        assertNotNull(minor)
        assertEquals("A", minor.tonicName)
        assertTrue(minor.minor)
    }

    @Test
    fun recomienda_no_usar_cejilla_si_ya_es_facil() {
        val chords = listOf("C", "G", "Am", "F")
        val key = detectKey(chords)
        val capo = suggestCapo(chords, key)
        assertEquals(0, capo.fret)
    }

    @Test
    fun propone_cejilla_para_tonalidades_con_cejillas() {
        val chords = listOf("Bb", "Eb", "F")
        val key = detectKey(chords)
        val capo = suggestCapo(chords, key)
        assertTrue(capo.fret in 0..5)
        // Con cejilla los acordes deben seguir siendo interpretables.
        assertTrue(capo.chords.isNotEmpty())
    }

    @Test
    fun formas_conocidas_y_cejilla() {
        val c = shapeFor("C")
        assertNotNull(c)
        assertEquals(listOf(-1, 3, 2, 0, 1, 0), c.frets)

        val fSharpMinor = shapeFor("F#m")
        assertNotNull(fSharpMinor)
        assertTrue(fSharpMinor.baseFret > 1)
        assertTrue(fSharpMinor.isBarre)

        val unknown = shapeFor("Cmaj7")
        assertNotNull(unknown)
    }

    @Test
    fun plan_completo_con_cejilla_y_afinacion() {
        val plan = buildSongPlan(listOf("F", "Bb", "C"))
        assertNotNull(plan.key)
        assertEquals("Estándar", plan.tuning.name)
        assertTrue(plan.playChords.isNotEmpty())
    }

    @Test
    fun afinacion_drop_d_para_re() {
        val chords = listOf("D", "A", "G")
        val key = detectKey(chords)
        val capo = suggestCapo(chords, key)
        val tuning = tuningAdvice(key, capo)
        assertEquals("Drop D", tuning.name)
    }

    @Test
    fun separa_secciones_acordes_y_letra() {
        val raw = """
            [Intro]
            Em7   G   Dsus4
            Today is gonna be the day
            [ch]C[/ch]  [ch]G[/ch]
        """.trimIndent()
        val sheet = parseSheet(raw)
        assertEquals(SheetLineKind.SECTION, sheet[0].kind)
        assertEquals(SheetLineKind.CHORDS, sheet[1].kind)
        assertEquals(SheetLineKind.LYRICS, sheet[2].kind)
        assertEquals(SheetLineKind.CHORDS, sheet[3].kind)
        assertEquals("C  G", sheet[3].text)

        val chords = extractChords(sheet)
        assertTrue(chords.contains("Em7"))
        assertTrue(chords.contains("C"))
    }

    @Test
    fun dibuja_patron_de_punteo() {
        val shape = shapeFor("Em7")
        assertNotNull(shape)
        val lines = renderPickingTab(shape, PICKING_PATTERNS.first())
        assertEquals(6, lines.size)
        assertTrue(lines.any { it.contains("0") })
    }

    @Test
    fun nombres_canonicos_para_buscar_formas() {
        assertEquals("Cmaj7", canonicalChordName("CM7"))
        assertEquals("Am7", canonicalChordName("Amin7"))
        assertEquals("Dsus4", canonicalChordName("Dsus4"))
    }

    @Test
    fun fecha_civil_desde_millis() {
        val epoch = civilFromMillis(0L, 0)
        assertEquals(1970, epoch.year)
        assertEquals(1, epoch.month)
        assertEquals(1, epoch.day)

        val day = 1_767_225_600_000L // 2026-01-01 00:00 UTC
        val date = civilFromMillis(day, 0)
        assertEquals(2026, date.year)
        assertEquals("2026-01", monthKeyFromMillis(day, 0))
        assertEquals("2026-02", shiftMonth("2026-01", 1))
        assertEquals("2025-12", shiftMonth("2026-01", -1))
    }

    @Test
    fun resumen_mensual_cuenta_canciones_y_artistas() {
        val january = 1_767_225_600_000L + 86_400_000L
        val data = StoreData(
            log = listOf(
                SearchLogEntry("Wonderwall", "Oasis", january),
                SearchLogEntry("Wonderwall", "Oasis", january + 1000),
                SearchLogEntry("Despacito", "Luis Fonsi", january + 2000),
                SearchLogEntry("Otra", "Otro", january - 86_400_000L * 60),
            ),
            saved = listOf(
                SavedSong(
                    id = "1",
                    tabId = 1,
                    title = "Wonderwall",
                    artist = "Oasis",
                    savedAt = january,
                ),
            ),
        )
        val recap = buildRecap(data, "2026-01", 0)
        // Wonderwall se pidió dos veces, pero cuenta una sola vez.
        assertEquals(2, recap.totalRequests)
        assertEquals(2, recap.distinctSongs)
        assertEquals(2, recap.distinctArtists)
        assertEquals(1, recap.newSaved)
        assertEquals("Wonderwall", recap.topSong?.title)
        assertEquals(2, recap.topSong?.times)
        assertEquals("Oasis", recap.topArtist)
    }

    @Test
    fun limpia_titulos_de_youtube() {
        assertEquals(
            "Song",
            com.supplicaste.guitarchords.data.cleanSongTitle("Song (Official Video)"),
        )
        assertEquals(
            "Song",
            com.supplicaste.guitarchords.data.cleanSongTitle("Song [Lyrics]"),
        )
    }

    @Test
    fun modelo_de_hoja_no_falla_con_texto_vacio() {
        val empty = ChordSheet()
        assertEquals("", empty.content)
        assertTrue(parseSheet("").isEmpty())
    }

    @Test
    fun decodifica_respuesta_real_de_busqueda() {
        val body = """{"source":"free-chords.com","query":"wonderwall","type":"chord","count":1,"next":null,"results":[{"tab_id":39144,"song":"Wonderwall","artist":"Oasis","content_type":"chord","tab_type":"Chords","rating":4.9,"pop":80,"url":"https://www.free-chords.com/song/1/","api_url":"https://api"}]}"""
        val results = parseSearchResponse(body)
        assertEquals(1, results.size)
        assertEquals(39144L, results.first().tabId)
        assertEquals("Oasis", results.first().artist)
        assertEquals("chord", results.first().contentType)
        assertEquals(4.9, results.first().rating)
    }

    @Test
    fun decodifica_hoja_real_con_campos_extra_y_nulos() {
        val body = """{"source":"free-chords.com","license_note":null,"tab_id":39144,"song":"Wonderwall","artist":"Oasis","content_type":"chord","rating":null,"pop":80,"content":"[ch]Em7[/ch]  [ch]G[/ch]\nToday is gonna be","plain_text":"Em7 G\nToday","chords":["G","Dsus4","Cadd9"],"chord_diagrams":[{"name":"G","frets":"3-x-0-0-3-3"}],"url":"https://x"}"""
        val sheet = parseSheetResponse(body)
        assertEquals("Wonderwall", sheet.song)
        assertEquals(3, sheet.chords.size)
        assertEquals("", sheet.licenseNote)
        assertTrue(sheet.content.contains("Em7"))
        val lines = parseSheet(sheet.content)
        assertEquals(SheetLineKind.CHORDS, lines.first().kind)
        assertEquals(SheetLineKind.LYRICS, lines[1].kind)
    }

    @Test
    fun detecta_todos_los_formatos_de_enlace_de_youtube() {
        val id = "dQw4w9WgXcQ"
        val urls = listOf(
            "https://www.youtube.com/watch?v=$id",
            "https://youtu.be/$id?si=abc123",
            "https://www.youtube.com/shorts/$id",
            "https://www.youtube.com/live/$id?feature=share",
            "https://music.youtube.com/watch?v=$id&list=RDAMVM",
            "https://m.youtube.com/watch?v=$id&t=42s",
            "youtube.com/watch?v=$id",
            "https://www.youtube.com/embed/$id",
        )
        urls.forEach { url ->
            assertEquals(id, extractYouTubeId(url), "No reconoció $url")
            assertEquals("https://www.youtube.com/watch?v=$id", canonicalYouTubeUrl(url))
        }

        assertEquals(null, extractYouTubeId("https://www.youtube.com/"))
        assertEquals(
            "https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT",
            canonicalSpotifyUrl("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=xyz"),
        )
    }

    @Test
    fun encuentra_el_enlace_dentro_del_texto_compartido() {
        val shared = "Mira esta canción https://youtu.be/dQw4w9WgXcQ?si=abc, está buenísima"
        assertEquals("https://youtu.be/dQw4w9WgXcQ?si=abc", findMediaLink(shared))
        assertEquals(null, findMediaLink("Wonderwall Oasis"))
    }

    @Test
    fun prepara_consultas_limpias_desde_un_titulo_de_youtube() {
        val phrases = searchPhrases(
            "Rick Astley - Never Gonna Give You Up (Official Video) (4K Remaster)",
            "Rick Astley",
        )
        assertEquals("Never Gonna Give You Up Rick Astley", phrases.first())
        assertTrue(phrases.contains("Never Gonna Give You Up"))

        val reversed = searchPhrases("Wonderwall - Oasis (Official Music Video)", "Oasis")
        assertEquals("Wonderwall Oasis", reversed.first())

        val feat = searchPhrases("Song (feat. Other) [Lyrics]", "Artist")
        assertTrue(feat.any { it.startsWith("Song") })
    }

    @Test
    fun identifica_ojitos_rojos_y_descarta_canciones_homonimas() {
        val identity = linkIdentity(
            "Grupo Frontera x Ke Personajes - OJITOS ROJOS (Video Oficial)",
            "Grupo Frontera",
        )
        assertEquals("OJITOS ROJOS", identity.songTitle)
        assertEquals("Grupo Frontera x Ke Personajes", identity.artist)
        assertTrue("grupo" in identity.artistTokens)
        assertTrue("frontera" in identity.artistTokens)
        assertTrue("ke" in identity.artistTokens)
        assertTrue("personajes" in identity.artistTokens)

        val phrases = searchPhrases(
            "Grupo Frontera x Ke Personajes - OJITOS ROJOS (Video Oficial)",
            "Grupo Frontera",
        )
        assertTrue(phrases.contains("OJITOS ROJOS"))

        val results = listOf(
            SongSearchResult(tabId = 1, song = "Ojitos Rojos", artist = "Estopa", contentType = "chord"),
            SongSearchResult(tabId = 2, song = "Ojitos Hechiceros", artist = "Los Diablos Rojos", contentType = "chord"),
            SongSearchResult(tabId = 3, song = "Ojitos Rojos", artist = "Ke Personajes", contentType = "chord"),
        )
        val filtered = filterResultsForIdentity(results, identity.songTitle, identity.artistTokens)
        assertEquals(listOf(3L), filtered.map { it.tabId })

        // Si la fuente solo tiene la canción homónima de otro artista, no se muestra.
        val onlyWrongArtist = filterResultsForIdentity(
            results = results.take(1),
            songTitle = identity.songTitle,
            artistTokens = identity.artistTokens,
        )
        assertTrue(onlyWrongArtist.isEmpty())
    }

    @Test
    fun identifica_cancion_y_artista_en_otros_formatos_de_titulo() {
        val rick = linkIdentity(
            "Rick Astley - Never Gonna Give You Up (Official Video) (4K Remaster)",
            "Rick Astley",
        )
        assertEquals("Never Gonna Give You Up", rick.songTitle)
        assertEquals("Rick Astley", rick.artist)

        val noDash = linkIdentity("Ojitos Rojos (Video Oficial)", "Grupo Frontera")
        assertEquals("Ojitos Rojos", noDash.songTitle)
        assertEquals("Grupo Frontera", noDash.artist)
    }

    @Test
    fun historial_cuenta_cada_cancion_una_sola_vez() {
        val day = 1_767_225_600_000L
        val data = StoreData(
            log = listOf(
                SearchLogEntry("Wonderwall", "Oasis", day),
                SearchLogEntry("Wonderwall", "Oasis", day + 1000),
                SearchLogEntry("Despacito", "Luis Fonsi", day + 2000),
                SearchLogEntry(" Wonderwall ", "OASIS", day + 3000),
            ),
        )
        val history = buildHistory(data)
        assertEquals(2, history.size)
        assertEquals(2, distinctHistoryCount(data))
        assertEquals("Wonderwall", history.first().title)
        assertEquals(day + 3000, history.first().at)
    }

    @Test
    fun acordes_y_punteo_adaptados_al_ukelele() {
        val c = shapeFor("C", Instrument.UKULELE)
        assertNotNull(c)
        assertEquals(4, c.frets.size)
        assertEquals(listOf(0, 0, 0, 3), c.frets)
        assertEquals(Instrument.UKULELE, c.instrument)

        val am = shapeFor("Am", Instrument.UKULELE)
        assertNotNull(am)
        assertEquals(4, am.frets.size)
        assertEquals(listOf(2, 0, 0, 0), am.frets)

        val fSharpMinor = shapeFor("F#m", Instrument.UKULELE)
        assertNotNull(fSharpMinor)
        assertEquals(4, fSharpMinor.frets.size)

        val patterns = pickingPatterns(Instrument.UKULELE)
        assertTrue(patterns.isNotEmpty())
        patterns.forEach { pattern ->
            assertTrue(pattern.steps.all { it in 0..3 })
            val lines = renderPickingTab(shapeFor("C", Instrument.UKULELE)!!, pattern)
            assertEquals(4, lines.size)
        }
    }

    @Test
    fun plan_completo_para_ukelele() {
        val plan = buildSongPlan(listOf("C", "G", "Am", "F"), Instrument.UKULELE)
        assertEquals(Instrument.UKULELE, plan.instrument)
        assertEquals("Estándar (GCEA)", plan.tuning.name)
        assertEquals(listOf("G", "C", "E", "A"), plan.tuning.strings)
        assertNotNull(plan.key)
        assertTrue(plan.playChords.isNotEmpty())
    }
}
