package com.supplicaste.guitarchords

import com.supplicaste.guitarchords.data.ChordSheet
import com.supplicaste.guitarchords.data.SearchLogEntry
import com.supplicaste.guitarchords.data.SOURCE_CHORDU
import com.supplicaste.guitarchords.data.SOURCE_FREE_CHORDS
import com.supplicaste.guitarchords.data.SOURCE_GUITARETAB
import com.supplicaste.guitarchords.data.SOURCE_LACUERDA
import com.supplicaste.guitarchords.data.SOURCE_MANUAL
import com.supplicaste.guitarchords.data.SavedSong
import com.supplicaste.guitarchords.data.SongSearchResult
import com.supplicaste.guitarchords.data.StoreData
import com.supplicaste.guitarchords.data.buildHistory
import com.supplicaste.guitarchords.data.buildRecap
import com.supplicaste.guitarchords.data.canonicalChordUUrl
import com.supplicaste.guitarchords.data.canonicalSpotifyUrl
import com.supplicaste.guitarchords.data.canonicalYouTubeUrl
import com.supplicaste.guitarchords.data.cleanArtistName
import com.supplicaste.guitarchords.data.cleanSongTitle
import com.supplicaste.guitarchords.data.convertInlineChordSheet
import com.supplicaste.guitarchords.data.distinctHistoryCount
import com.supplicaste.guitarchords.data.extractYouTubeId
import com.supplicaste.guitarchords.data.filterResultsForIdentity
import com.supplicaste.guitarchords.data.findMediaLink
import com.supplicaste.guitarchords.data.linkIdentity
import com.supplicaste.guitarchords.data.parseAcordesWebSearch
import com.supplicaste.guitarchords.data.parseAcordesWebSheet
import com.supplicaste.guitarchords.data.parseChordUSearch
import com.supplicaste.guitarchords.data.parseChordUSheet
import com.supplicaste.guitarchords.data.parseGuitareTabSearch
import com.supplicaste.guitarchords.data.parseGuitareTabSheet
import com.supplicaste.guitarchords.data.parseLaCuerdaSearch
import com.supplicaste.guitarchords.data.parseLaCuerdaSheet
import com.supplicaste.guitarchords.data.parseSearchResponse
import com.supplicaste.guitarchords.data.parseSheetResponse
import com.supplicaste.guitarchords.data.parseYouTubePageMetadata
import com.supplicaste.guitarchords.data.searchPhrases
import com.supplicaste.guitarchords.data.songResultKey
import com.supplicaste.guitarchords.data.sourceDisplayName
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
import com.supplicaste.guitarchords.music.prefersFlatNotation
import com.supplicaste.guitarchords.music.renderPickingTab
import com.supplicaste.guitarchords.music.shapeFor
import com.supplicaste.guitarchords.music.suggestCapo
import com.supplicaste.guitarchords.music.tuningAdvice
import com.supplicaste.guitarchords.music.transposeChord
import com.supplicaste.guitarchords.music.transposeSheetLines
import com.supplicaste.guitarchords.util.civilFromMillis
import com.supplicaste.guitarchords.util.monthKeyFromMillis
import com.supplicaste.guitarchords.util.shiftMonth
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
        assertEquals("F#m7b5", canonicalChordName("F#m7(b5)"))
        assertEquals("C6/9", canonicalChordName("C6/9"))
        assertEquals("A7sus4", canonicalChordName("A7(4)"))
        assertEquals("Bdim7", canonicalChordName("B°7"))
    }

    @Test
    fun dibuja_acordes_con_tensiones_y_poco_habituales() {
        // Semidisminuido: forma abierta y forma móvil con la raíz en la 5.ª.
        val halfDim = assertNotNull(shapeFor("F#m7b5"))
        assertEquals(listOf(2, -1, 2, 2, 1, -1), halfDim.frets)
        assertEquals("F#m7b5", halfDim.name)
        assertNotNull(shapeFor("C#m7b5"))

        // Sexta con novena: no hay forma abierta, pero sí transportable.
        val sixNine = assertNotNull(shapeFor("C6/9"))
        assertEquals("C6/9", sixNine.name)
        assertTrue(sixNine.frets.any { it > 0 })

        // Cejillas de séptima con cuarta, novenas y sextas.
        assertEquals(listOf(-1, 0, 2, 0, 3, 0), assertNotNull(shapeFor("A7sus4")).frets)
        assertEquals(listOf(-1, 3, 2, 3, 3, -1), assertNotNull(shapeFor("C9")).frets)
        assertEquals(listOf(-1, 3, 2, 2, 1, 0), assertNotNull(shapeFor("C6")).frets)
        assertNotNull(shapeFor("Em9"))
        assertNotNull(shapeFor("Am6"))

        // Disminuidos y aumentados, con su forma móvil.
        assertNotNull(shapeFor("Bdim7"))
        assertNotNull(shapeFor("F#dim"))
        assertNotNull(shapeFor("Eaug"))
        assertNotNull(shapeFor("A7(4)"))

        // Acordes con bajo: usan su forma propia.
        assertEquals(listOf(2, -1, 0, 2, 3, 2), assertNotNull(shapeFor("D/F#")).frets)

        // En ukelele también hay diagrama para los mismos acordes.
        assertNotNull(shapeFor("Bdim7", Instrument.UKULELE))
        assertNotNull(shapeFor("Eaug", Instrument.UKULELE))
        assertNotNull(shapeFor("F#m7b5", Instrument.UKULELE))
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

    @Test
    fun busca_en_lacuerda_y_descarta_artistas_homonimos() {
        val html = """
            <table id=s_main onclick='chOpen(event)'><col width=25%><col width=75%>
            <tr><td>
            <a href="/grupo_frontera/">Grupo Frontera</A></TD><td><ul class=b_main id=b_main0>
            <li id='r000' lcd='R-1'><a href="javascript:">Ojitos Rojos</a></li>
            </ul></td></tr>
            <tr><td>
            <a href="/estopa/">Estopa</A></TD><td><ul class=b_main id=b_main1>
            <li id='r001' lcd='RR-12'><a href="javascript:">Ojitos rojos</a></li>
            </ul></td></tr></table>
            <script>
            var hds=['grupo_frontera','estopa'];
            var fns=['ojitos_rojos','ojitos_rojos'];
            </script>
        """.trimIndent()

        val results = parseLaCuerdaSearch(html)
        assertEquals(2, results.size)
        val grupo = results.first { it.artist == "Grupo Frontera" }
        assertEquals("Ojitos Rojos", grupo.song)
        assertEquals("https://acordes.lacuerda.net/grupo_frontera/ojitos_rojos.shtml", grupo.url)
        assertEquals(SOURCE_LACUERDA, grupo.source)
        assertEquals(0L, grupo.tabId)

        val filtered = filterResultsForIdentity(
            results = results,
            songTitle = "Ojitos Rojos",
            artistTokens = setOf("grupo", "frontera"),
        )
        assertEquals(1, filtered.size)
        assertEquals("Grupo Frontera", filtered.first().artist)
    }

    @Test
    fun lee_la_ficha_de_un_artista_en_lacuerda() {
        val html = """
            <script>bName='Grupo Frontera'</script>
            <ul class=b_main id=b_main>
            <li id='r010'><a href="ojitos_rojos">Ojitos Rojos <em>acordes</em></A></li>
            <li id='r011'><a href="no_se_va">No se va <em>acordes</em></A></li>
            </ul>
        """.trimIndent()

        val results = parseLaCuerdaSearch(html)
        assertEquals(2, results.size)
        assertEquals(
            "https://acordes.lacuerda.net/grupo_frontera/ojitos_rojos.shtml",
            results.first().url,
        )
        assertEquals("Ojitos Rojos", results.first().song)
    }

    @Test
    fun convierte_la_hoja_de_lacuerda_en_texto_plano() {
        val html = """
            <html><head><meta charset="UTF-8"></head><body>
            <h1><a class=r href='ojitos_rojos'>Ojitos Rojos</a></h1>
            <h2><a href=./>Grupo Frontera</a></h2>
            <div id=t_body><PRE><div></div><A>B</A> <A>D#m</A> <A>C#m</A> <A>F#</A>

            <div></div><A>B</A>
            ¡Cuidado!
            <div></div>                  <A>D#m</A>
            Aquí un soldado caído
            </PRE></div>
            </body></html>
        """.trimIndent()

        val sheet = parseLaCuerdaSheet(
            html = html,
            url = "https://acordes.lacuerda.net/grupo_frontera/ojitos_rojos.shtml",
        )
        assertEquals("Ojitos Rojos", sheet.song)
        assertEquals("Grupo Frontera", sheet.artist)
        assertEquals(SOURCE_LACUERDA, sheet.source)
        assertTrue(sheet.content.contains("B D#m C#m F#"))
        assertTrue(sheet.content.contains("Aquí un soldado caído"))
        assertTrue(sheet.chords.contains("B"))
        assertTrue(sheet.chords.contains("D#m"))

        val lines = parseSheet(sheet.content)
        assertEquals(SheetLineKind.CHORDS, lines.first().kind)
        assertTrue(lines.any { it.kind == SheetLineKind.LYRICS && it.text.contains("Cuidado") })
    }

    @Test
    fun busca_y_lee_acordesweb() {
        val searchHtml = """
            <a class="card stretched-link" href="https://acordesweb.com/cancion/oasis/wonderwall">
                <div style="color:#ffc107;">Wonderwall</div>
                <div style="font-size:15px;">Oasis</div>
            </a>
        """.trimIndent()
        val results = parseAcordesWebSearch(searchHtml)
        assertEquals(1, results.size)
        assertEquals("Wonderwall", results.first().song)
        assertEquals("Oasis", results.first().artist)
        assertEquals("https://acordesweb.com/cancion/oasis/wonderwall", results.first().url)
        assertEquals("acordesweb.com", results.first().source)

        val sheetHtml = """
            <html><head><title>Wonderwall - Oasis: Acordes para Guitarra</title></head>
            <body><pre id="chordsPre">Em7&nbsp;&nbsp;G<br/>Today&nbsp;is&nbsp;gonna&nbsp;be&nbsp;the&nbsp;day<br/>D4&nbsp;&nbsp;A7(4)<br/>Throw&nbsp;it&nbsp;back&nbsp;to&nbsp;you</pre></body></html>
        """.trimIndent()
        val sheet = parseAcordesWebSheet(
            html = sheetHtml,
            url = "https://acordesweb.com/cancion/oasis/wonderwall",
        )
        assertEquals("Wonderwall", sheet.song)
        assertEquals("Oasis", sheet.artist)
        assertTrue(sheet.content.contains("Em7  G"))
        assertTrue(sheet.content.contains("Today is gonna be the day"))
        assertTrue(sheet.chords.contains("Em7"))
        assertTrue(sheet.chords.contains("G"))
    }

    @Test
    fun busca_en_chordu_y_convierte_acordes_en_linea() {
        val searchHtml = """
            <div class="style_track__I_xun" data-tid="bx1Bh8ZvH84">
                <a href="/tabs/wonderwall-chords-by-oasis-id_0x188fd">
                    <img alt="Oasis - Wonderwall (Official Video)" />
                </a>
                <span class="style_tname__by_uD style_link__9GN5t">Oasis - Wonderwall (Official Video)</span>
            </div>
        """.trimIndent()
        val results = parseChordUSearch(searchHtml)
        assertEquals(1, results.size)
        assertEquals("Wonderwall", results.first().song)
        assertEquals("Oasis", results.first().artist)
        assertEquals(SOURCE_CHORDU, results.first().source)
        assertEquals(canonicalChordUUrl("bx1Bh8ZvH84"), results.first().url)

        val sheetHtml = """
            <html><body><script>{"mt":"Wonderwall","ma":"Oasis"}</script>
            <section id="lyrics-chords-sheet"><div id="allChords"><div id="ac1"></div>
            Today <b>[G]</b> is gonna be the day <b>[A]</b><br>
            By <b>[F#m]</b> now you should've somehow <b>[Em]</b> realized what you gotta do
            </div></section></body></html>
        """.trimIndent()
        val sheet = parseChordUSheet(
            html = sheetHtml,
            url = canonicalChordUUrl("bx1Bh8ZvH84"),
        )
        assertEquals("Wonderwall", sheet.song)
        assertEquals("Oasis", sheet.artist)
        assertEquals(SOURCE_CHORDU, sheet.source)
        assertTrue(sheet.chords.containsAll(listOf("G", "A", "F#m")))
        val lines = parseSheet(sheet.content)
        assertEquals(SheetLineKind.CHORDS, lines.first().kind)
        assertTrue(lines.any { it.kind == SheetLineKind.LYRICS && it.text.contains("Today") })
    }

    @Test
    fun convierte_marcadores_de_acorde_sin_perder_la_letra() {
        val raw = "Si [G] de pronto alguien [E] tuvo un mal día\nSolo texto"
        val converted = convertInlineChordSheet(raw)
        val lines = parseSheet(converted)
        assertEquals(SheetLineKind.CHORDS, lines[0].kind)
        assertEquals(SheetLineKind.LYRICS, lines[1].kind)
        assertEquals("Si de pronto alguien tuvo un mal día", lines[1].text)
        assertTrue(extractChords(lines).contains("G"))
        assertTrue(extractChords(lines).contains("E"))
    }

    @Test
    fun guarda_la_fuente_y_lee_datos_antiguos() {
        val json = Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString<StoreData>(
            """{"saved":[{"id":"1","tabId":42,"title":"T","artist":"A"}],"log":[{"title":"T","artist":"A","at":1}]}""",
        )
        assertEquals(SOURCE_FREE_CHORDS, old.saved.first().source)
        assertEquals(SOURCE_FREE_CHORDS, old.log.first().source)

        val modern = StoreData(
            saved = listOf(
                SavedSong(
                    id = "x",
                    tabId = 0,
                    title = "Ojitos Rojos",
                    artist = "Grupo Frontera",
                    url = "https://acordes.lacuerda.net/grupo_frontera/ojitos_rojos.shtml",
                    source = SOURCE_LACUERDA,
                ),
            ),
            log = listOf(
                SearchLogEntry(
                    title = "Ojitos Rojos",
                    artist = "Grupo Frontera",
                    at = 1,
                    source = SOURCE_LACUERDA,
                ),
            ),
        )
        val text = json.encodeToString(modern)
        val back = json.decodeFromString<StoreData>(text)
        assertEquals(SOURCE_LACUERDA, back.saved.first().source)
        assertEquals(SOURCE_LACUERDA, back.log.first().source)
        assertEquals(
            "lacuerda.net:https://acordes.lacuerda.net/grupo_frontera/ojitos_rojos.shtml",
            songResultKey(
                back.saved.first().source,
                back.saved.first().tabId,
                back.saved.first().url,
            ),
        )
    }

    @Test
    fun convierte_notacion_latina_en_lineas_de_acordes() {
        val lines = parseSheet(
            """
            DO REm SOL
            Cuidado con el corazón
            LA LA LA
            SIb DO#m FA#7
            SOLO MILAGRO
            """.trimIndent(),
        )

        assertEquals(SheetLineKind.CHORDS, lines[0].kind)
        assertEquals(SheetLineKind.LYRICS, lines[1].kind)
        assertEquals("Cuidado con el corazón", lines[1].text)

        // «LA LA LA» es letra, no cuatro acordes de La.
        assertEquals(SheetLineKind.LYRICS, lines[2].kind)
        assertEquals("LA LA LA", lines[2].text)

        assertEquals(SheetLineKind.CHORDS, lines[3].kind)
        // Palabras que empiezan por una nota no se convierten en acordes.
        assertEquals(SheetLineKind.LYRICS, lines[4].kind)

        val chords = extractChords(lines)
        assertTrue(chords.containsAll(listOf("C", "Dm", "G", "C#m", "F#7")))
        // Los bemoles se muestran con sostenidos: SIb → A#.
        assertTrue(chords.any { it == "A#" || it == "Bb" })
        assertEquals(6, chords.size)
    }

    @Test
    fun respeta_los_acordes_ingleses_y_el_bajo_latino() {
        val english = parseSheet("Fadd9 F G7")
        assertEquals(SheetLineKind.CHORDS, english.first().kind)
        assertEquals("Fadd9 F G7", english.first().text)

        val latin = parseSheet("DO/MI LAm/DO")
        assertEquals(SheetLineKind.CHORDS, latin.first().kind)
        assertTrue(latin.first().text.contains("C/E"))
        assertTrue(latin.first().text.contains("Am/C"))
        // extractChords usa la raíz y la cualidad: el bajo se mantiene en el texto.
        assertTrue(extractChords(latin).containsAll(listOf("C", "Am")))
    }

    @Test
    fun guarda_el_texto_de_la_hoja_para_abrir_sin_conexion() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val data = StoreData(
            saved = listOf(
                SavedSong(
                    id = "1",
                    tabId = 0,
                    title = "Tristeza",
                    artist = "Joselo",
                    url = "https://acordesweb.com/cancion/joselo/tristeza",
                    source = "acordesweb.com",
                    content = "DO REm SOL\nYa no sé qué hacer",
                ),
            ),
        )
        val back = json.decodeFromString<StoreData>(json.encodeToString(data))
        assertEquals("DO REm SOL\nYa no sé qué hacer", back.saved.first().content)
        assertEquals(
            listOf("C", "Dm", "G"),
            extractChords(parseSheet(back.saved.first().content)),
        )

        val old = json.decodeFromString<StoreData>(
            """{"saved":[{"id":"1","tabId":2,"title":"T","artist":"A"}]}""",
        )
        assertEquals("", old.saved.first().content)
    }

    @Test
    fun transpone_solo_los_acordes_y_respeta_la_letra() {
        val lines = parseSheet("C  G  Am  F\nCuando la noche cae\n[Estribillo]")
        val up = transposeSheetLines(lines, 2)

        assertEquals(SheetLineKind.CHORDS, up[0].kind)
        assertTrue(up[0].text.contains("D"))
        assertTrue(up[0].text.contains("A"))
        assertTrue(up[0].text.contains("Bm"))
        // La letra y las secciones no se tocan.
        assertEquals(lines[1], up[1])
        assertEquals(SheetLineKind.SECTION, up[2].kind)

        val down = transposeSheetLines(lines, -2)
        assertTrue(down[0].text.contains("A#"))
        assertTrue(down[0].text.contains("Gm"))
    }

    @Test
    fun cejilla_manual_baja_los_acordes_que_se_tocan() {
        val plan = buildSongPlan(listOf("C", "G", "Am", "F"), Instrument.GUITAR, capoFret = 2)
        assertEquals(2, plan.capo.fret)
        assertEquals(listOf("A#", "F", "Gm", "D#"), plan.playChords)
        assertEquals(4, plan.playChords.size)

        val noCapo = buildSongPlan(listOf("C", "G"), Instrument.GUITAR, capoFret = 0)
        assertEquals(0, noCapo.capo.fret)
        assertEquals(listOf("C", "G"), noCapo.playChords)
    }

    @Test
    fun mantiene_los_bemoles_de_la_hoja() {
        val lines = parseSheet("Bb  Eb  F\nletra de la canción")
        assertTrue(prefersFlatNotation(lines))
        assertEquals(listOf("Bb", "Eb", "F"), extractChords(lines, preferFlat = true))

        val sharp = parseSheet("F#  C#  G#m")
        assertFalse(prefersFlatNotation(sharp))
        assertEquals(listOf("F#", "C#", "G#m"), extractChords(sharp))
    }

    @Test
    fun limpia_emojis_hashtags_y_sufijos_de_youtube() {
        assertEquals("Song", cleanSongTitle("Song 🎸🔥 (Official Video) #rock #live"))
        assertEquals("Canción", cleanSongTitle("Canción - En Vivo"))
        assertEquals("Song", cleanSongTitle("Song (Live at Wembley)"))
        assertEquals("Song", cleanSongTitle("Song - Acoustic Version"))
        assertEquals("Song", cleanSongTitle("Song | Video Oficial"))
        assertEquals("Canción", cleanSongTitle("Canción (feat. Otro)"))
        assertEquals("Canción", cleanSongTitle("Canción #Music #Rock"))
        assertEquals("Canción", cleanSongTitle("Canción | Audio Oficial"))

        assertEquals("Oasis", cleanArtistName("Oasis - Topic"))
        assertEquals("Oasis", cleanArtistName("Oasis Official"))
        assertEquals("Oasis", cleanArtistName("Oasis 🎸"))
    }

    @Test
    fun lee_titulo_y_canal_de_la_pagina_de_youtube() {
        val html = """
            <html><head>
            <meta property="og:title" content="Oasis - Wonderwall (Official Video)">
            <meta property="og:site_name" content="YouTube">
            </head><body>
            <script>var ytInitialPlayerResponse = {"videoDetails":{"title":"Oasis - Wonderwall"}};</script>
            <script>var data = {"ownerChannelName":"OasisVEVO","author":"Oasis"};</script>
            </body></html>
        """.trimIndent()
        val meta = parseYouTubePageMetadata(html)
        assertEquals("Oasis - Wonderwall (Official Video)", meta?.first)
        assertEquals("OasisVEVO", meta?.second)

        val jsonOnly = """
            <html><body><script>{"title":"Canci\u00f3n \"nueva\"","author":"Artista"}</script></body></html>
        """.trimIndent()
        val parsed = parseYouTubePageMetadata(jsonOnly)
        assertEquals("Canción \"nueva\"", parsed?.first)
        assertEquals("Artista", parsed?.second)

        assertEquals(null, parseYouTubePageMetadata("<html><body>Sin datos</body></html>"))
    }

    @Test
    fun lee_busqueda_y_hoja_de_guitaretab() {
        fun row(artist: String, href: String, title: String) = """
            <div class="gt-list__row">
                <div class="gt-list__cell gt-list__cell-subtitle">
                    <a href="/a/artista/" class="gt-link gt-link--secondary" title="$artist">$artist</a>
                </div>
                <div class="gt-list__cell gt-list__cell-title">
                    <a href="$href" class="gt-link gt-link--primary" title="$title">$title</a>
                </div>
                <div class="gt-list__cell gt-list__cell-meta">100 hits</div>
            </div>
        """.trimIndent()

        val searchHtml =
            row("Oasis", "/o/oasis/197130.html", "Wonderwall drum") +
                row("Oasis", "/o/oasis/13758.html", "Wonderwall tab (ver 3)") +
                row("Oasis", "/o/oasis/274688.html", "Wonderwall chords")
        val results = parseGuitareTabSearch(searchHtml)
        assertEquals(3, results.size)
        // Primero acordes, luego tablatura y al final batería.
        assertEquals(
            listOf(
                "https://www.guitaretab.com/o/oasis/274688.html",
                "https://www.guitaretab.com/o/oasis/13758.html",
                "https://www.guitaretab.com/o/oasis/197130.html",
            ),
            results.map { it.url },
        )
        assertTrue(results.all { it.song == "Wonderwall" && it.artist == "Oasis" })
        assertTrue(results.all { it.source == SOURCE_GUITARETAB })
        assertTrue(results[0].rating > results[1].rating && results[1].rating > results[2].rating)

        val sheetHtml = """
            <html><head>
            <title>Wonderwall chords with lyrics by Oasis for guitar and ukulele @ Guitaretab</title>
            </head><body>
            <h1 class="gt-hero__title">
                Oasis
                <span> &ndash; Wonderwall chords </span>
            </h1>
            <pre class="js-tab-fit-to-screen"><span class="js-tab-row" style="display: inline-block">Capo on 2</span>
            <span class="js-tab-row js-empty-tab-row" style="display: inline-block"></span>
            <span class="js-tab-row" style="display: inline-block">Intro: <span class="gt-chord js-tab-ch js-tapped">Em7</span>  <span class="gt-chord js-tab-ch js-tapped">G</span>  <span class="gt-chord js-tab-ch js-tapped">Dsus4</span>  <span class="gt-chord js-tab-ch js-tapped">A7sus4</span> (4x)</span>
            <span class="js-tab-row js-empty-tab-row" style="display: inline-block"></span>
            <div class="js-text-tab" style="display: inline-block"><span class="js-tab-row" style="display: block"><span class="gt-chord js-tab-ch js-tapped">Em7</span>        <span class="gt-chord js-tab-ch js-tapped">G</span>                             <span class="gt-chord js-tab-ch js-tapped">Dsus4</span>                  <span class="gt-chord js-tab-ch js-tapped">A7sus4</span></span><span class="js-tab-row" style="display: block">  Today is gonna be the day that they're gonna throw it back to you</span></div>
            </pre></body></html>
        """.trimIndent()
        val url = "https://www.guitaretab.com/o/oasis/274688.html"
        val sheet = parseGuitareTabSheet(sheetHtml, url)
        assertEquals("Wonderwall", sheet.song)
        assertEquals("Oasis", sheet.artist)
        assertEquals(SOURCE_GUITARETAB, sheet.source)
        assertEquals(url, sheet.url)
        assertTrue(sheet.content.contains("Today is gonna be the day"))
        assertTrue(sheet.content.contains("[Intro]"))
        assertTrue(sheet.content.contains("Em7"))
        assertFalse(sheet.content.contains("<span"))
        assertTrue(sheet.chords.contains("Em7"))
        assertTrue(sheet.chords.contains("G"))
        assertTrue(sheet.chords.contains("Dsus4"))
        assertTrue(sheet.chords.contains("A7sus4"))
        val contentLines = parseSheet(sheet.content)
        assertTrue(contentLines.any { it.kind == SheetLineKind.SECTION && it.text == "Intro" })
        assertTrue(contentLines.any { it.kind == SheetLineKind.CHORDS && it.text.contains("Em7") })
        assertTrue(contentLines.any { it.kind == SheetLineKind.CHORDS && it.text.contains("(4x)") })
    }

    @Test
    fun nombres_legibles_de_las_fuentes() {
        assertEquals("free-chords.com", sourceDisplayName(SOURCE_FREE_CHORDS))
        assertEquals("LaCuerda.net", sourceDisplayName(SOURCE_LACUERDA))
        assertEquals("GuitareTab", sourceDisplayName(SOURCE_GUITARETAB))
        assertEquals("ChordU", sourceDisplayName(SOURCE_CHORDU))
        assertEquals("Hoja manual", sourceDisplayName(SOURCE_MANUAL))
    }
}
