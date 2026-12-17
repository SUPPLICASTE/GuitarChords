package com.supplicaste.guitarchords

import com.supplicaste.guitarchords.music.Instrument
import com.supplicaste.guitarchords.music.MusicXmlMeter
import com.supplicaste.guitarchords.music.TuningAdvice
import com.supplicaste.guitarchords.music.buildMusicXml
import com.supplicaste.guitarchords.music.buildSongPlan
import com.supplicaste.guitarchords.music.musicXmlFileName
import com.supplicaste.guitarchords.music.parseSheet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun String.occurrences(part: String): Int =
    Regex(Regex.escape(part)).findAll(this).count()

class MusicXmlTest {

    @Test
    fun genera_partitura_con_tablatura_acordes_diagramas_y_letra() {
        val lines = parseSheet(
            """
            [Intro]
            C  G
            Cuando la noche cae
            [Estribillo]
            Am  F
            Y vuelve a empezar
            """.trimIndent(),
        )
        val plan = buildSongPlan(listOf("C", "G", "Am", "F"), capoFret = 0)
        val xml = buildMusicXml("Tristeza", "Los Rivera", lines, Instrument.GUITAR, plan)

        assertTrue(xml.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"))
        assertTrue(xml.contains("<score-partwise version=\"4.0\">"))
        assertTrue(xml.contains("<work-title>Tristeza</work-title>"))
        assertTrue(xml.contains("<creator type=\"artist\">Los Rivera</creator>"))
        assertTrue(xml.contains("<part-name>Guitarra</part-name>"))

        // Atributos iniciales: 4/4, clave de tablatura, 6 cuerdas y tonalidad de Do.
        assertTrue(xml.contains("<divisions>2</divisions>"))
        assertTrue(xml.contains("<key><fifths>0</fifths><mode>major</mode></key>"))
        assertTrue(xml.contains("<time><beats>4</beats><beat-type>4</beat-type></time>"))
        assertTrue(xml.contains("<clef><sign>TAB</sign><line>5</line></clef>"))
        assertTrue(xml.contains("<staff-lines>6</staff-lines>"))
        assertEquals(6, xml.occurrences("<staff-tuning line="))
        assertTrue(xml.contains("<tuning-step>E</tuning-step>"))
        assertTrue(xml.contains("<tuning-octave>2</tuning-octave>"))
        assertTrue(xml.contains("<tuning-octave>4</tuning-octave>"))

        // Un compás de 4/4 por acorde, con su símbolo y su diagrama.
        assertEquals(4, xml.occurrences("<measure number="))
        assertTrue(xml.contains("<measure number=\"4\">"))
        assertFalse(xml.contains("<measure number=\"5\">"))
        assertEquals(4, xml.occurrences("<harmony>"))
        assertEquals(4, xml.occurrences("<frame-strings>"))
        assertTrue(xml.contains("<kind>major</kind>"))
        assertTrue(xml.contains("<kind text=\"m\">minor</kind>"))
        assertTrue(xml.contains("<frame-strings>6</frame-strings>"))
        assertTrue(xml.contains("<frame-note><string>6</string><fret>3</fret></frame-note>"))
        // C y Am tienen cuerdas mudas y se marcan como no pulsadas.
        assertTrue(xml.contains("<frame unplayed=\"x\">"))

        // Secciones como indicaciones y letra alineada con los acordes.
        assertTrue(xml.contains("<rehearsal>Intro</rehearsal>"))
        assertTrue(xml.contains("<rehearsal>Estribillo</rehearsal>"))
        assertTrue(xml.contains("<lyric number=\"1\"><syllabic>single</syllabic><text>Cuando</text></lyric>"))
        assertTrue(xml.contains("<text>la noche cae</text>"))
        assertTrue(xml.contains("<text>Y vuelve</text>"))
        assertTrue(xml.contains("<text>a empezar</text>"))
        assertFalse(xml.contains("<words>Cuando"))
        assertFalse(xml.contains("<words>Y vuelve"))

        // 8 corcheas por compás; las cuerdas mudas del patrón son silencios.
        assertEquals(4 * 8, xml.occurrences("<duration>1</duration>"))
        assertTrue(xml.contains("<rest/><duration>1</duration>"))
        // C y Am tienen la 6.ª cuerda muda: 6+8+6+8 notas con traste.
        assertEquals(28, xml.occurrences("<notations>"))
        assertTrue(xml.contains("<technical>"))
        assertTrue(xml.contains("<string>1</string>"))
        assertTrue(xml.contains("<fret>0</fret>"))

        assertTrue(xml.contains("<barline location=\"right\"><bar-style>light-heavy</bar-style></barline>"))
        assertTrue(xml.trimEnd().endsWith("</score-partwise>"))
    }

    @Test
    fun conserva_bemoles_y_bajos_en_los_simbolos() {
        val lines = parseSheet("Bb  Eb  D/F#  Am7b5  C6/9")
        val plan = buildSongPlan(listOf("Bb", "Eb", "D/F#", "Am7b5", "C6/9"), capoFret = 0)
        val xml = buildMusicXml("Bemoles", "Artista", lines, Instrument.GUITAR, plan)

        assertTrue(xml.contains("<root><root-step>B</root-step><root-alter>-1</root-alter></root>"))
        assertTrue(xml.contains("<root><root-step>E</root-step><root-alter>-1</root-alter></root>"))
        assertTrue(xml.contains("<key><fifths>-2</fifths><mode>major</mode></key>"))
        assertTrue(
            xml.contains(
                "<root><root-step>D</root-step></root>\n" +
                    "        <kind>major</kind>\n" +
                    "        <bass><bass-step>F</bass-step><bass-alter>1</bass-alter></bass>",
            ),
        )
        assertTrue(xml.contains("<kind text=\"m7b5\">half-diminished</kind>"))
        assertTrue(xml.contains("<kind text=\"6/9\">major-sixth</kind>"))
        assertEquals(5, xml.occurrences("<harmony>"))
    }

    @Test
    fun adapta_la_tablatura_al_ukelele() {
        val lines = parseSheet("C  Am")
        val plan = buildSongPlan(listOf("C", "Am"), Instrument.UKULELE, capoFret = 0)
        val xml = buildMusicXml("Isla", "", lines, Instrument.UKULELE, plan)

        assertTrue(xml.contains("<part-name>Ukelele</part-name>"))
        assertTrue(xml.contains("<staff-lines>4</staff-lines>"))
        assertEquals(4, xml.occurrences("<staff-tuning line="))
        assertTrue(xml.contains("<tuning-step>G</tuning-step>"))
        assertTrue(xml.contains("<tuning-step>C</tuning-step>"))
        assertTrue(xml.contains("<tuning-step>A</tuning-step>"))
        assertTrue(xml.contains("<frame-strings>4</frame-strings>"))
        assertTrue(xml.contains("<frame-note>"))
        // 2 compases de 8 corcheas sin cuerdas mudas en C ni Am.
        assertEquals(16, xml.occurrences("<notations>"))
        assertTrue(xml.contains("<string>4</string>"))
        assertTrue(xml.contains("<string>1</string>"))
    }

    @Test
    fun escapa_el_texto_para_que_el_xml_siga_siendo_valido() {
        val lines = parseSheet("C  G\nAmor & <fuego> 'sí'")
        val plan = buildSongPlan(listOf("C", "G"), capoFret = 0)
        val xml = buildMusicXml(
            title = "Rock & \"Roll\" <1>",
            artist = "AC/DC & Cía",
            lines = lines,
            instrument = Instrument.GUITAR,
            plan = plan,
        )

        assertTrue(xml.contains("<work-title>Rock &amp; &quot;Roll&quot; &lt;1&gt;</work-title>"))
        assertTrue(xml.contains("<creator type=\"artist\">AC/DC &amp; Cía</creator>"))
        assertTrue(xml.contains("<text>Amor</text>"))
        assertTrue(xml.contains("<text>&amp; &lt;fuego&gt; &apos;sí&apos;</text>"))
        assertFalse(xml.contains("<fuego>"))
        assertFalse(xml.contains("<words>Amor"))
    }

    @Test
    fun sin_acordes_usa_los_del_plan_o_un_compas_de_silencio() {
        val fallback = buildMusicXml(
            title = "Solo letra",
            artist = "Nadie",
            lines = parseSheet("Solo letra sin acordes"),
            instrument = Instrument.GUITAR,
            plan = buildSongPlan(listOf("C", "G", "Am", "F"), capoFret = 0),
        )
        assertTrue(fallback.contains("<text>Solo</text>"))
        assertTrue(fallback.contains("<text>acordes</text>"))
        assertTrue(fallback.contains("<measure number=\"4\">"))
        assertEquals(4, fallback.occurrences("<harmony>"))

        val empty = buildMusicXml(
            title = "Vacía",
            artist = "",
            lines = emptyList(),
            instrument = Instrument.GUITAR,
            plan = buildSongPlan(emptyList()),
        )
        assertTrue(empty.contains("<measure number=\"1\">"))
        assertTrue(empty.contains("<rest measure=\"yes\"/><duration>8</duration>"))
        assertFalse(empty.contains("<harmony>"))
        assertFalse(empty.contains("<key>"))
        assertTrue(empty.trimEnd().endsWith("</score-partwise>"))
    }

    @Test
    fun repite_bloques_y_marca_barras_de_repeticion() {
        val lines = parseSheet(
            """
            [Intro]
            C  G
            (4x)
            %
            Am  F
            """.trimIndent(),
        )
        val plan = buildSongPlan(listOf("C", "G", "Am", "F"), capoFret = 0)
        val xml = buildMusicXml("Repite", "Banda", lines, Instrument.GUITAR, plan, meter = MusicXmlMeter.THREE_FOUR)

        // C G (4x) = 2 compases; % duplica el bloque anterior (C G) = 2 más; Am F = 2.
        assertEquals(6, xml.occurrences("<measure number="))
        assertTrue(xml.contains("<time><beats>3</beats><beat-type>4</beat-type></time>"))
        assertEquals(6, xml.occurrences("<harmony>"))
        assertTrue(xml.contains("<repeat direction=\"forward\"/>"))
        assertTrue(xml.contains("<repeat direction=\"backward\" times=\"4\"/>"))
        // Tres compases por bloque: 6 corcheas por compás en 3/4.
        assertEquals(6 * 6, xml.occurrences("<duration>1</duration>"))
    }

    @Test
    fun entiende_las_variantes_de_repeticion() {
        val variants = listOf("(x3)", "x3", "(3x)", "3x")
        for (variant in variants) {
            val lines = parseSheet("C  G\n$variant")
            val xml = buildMusicXml(
                title = "Repite",
                artist = "",
                lines = lines,
                instrument = Instrument.GUITAR,
                plan = buildSongPlan(listOf("C", "G"), capoFret = 0),
            )
            assertEquals(2, xml.occurrences("<measure number="), "Falló $variant")
            assertTrue(xml.contains("<repeat direction=\"backward\" times=\"3\"/>"), "Falló $variant")
            assertTrue(xml.contains("<repeat direction=\"forward\"/>"), "Falló $variant")
        }
    }

    @Test
    fun cambia_barras_y_compas_en_seis_ocho() {
        val xml = buildMusicXml(
            title = "Seis",
            artist = "",
            lines = parseSheet("C  G  Am"),
            instrument = Instrument.GUITAR,
            plan = buildSongPlan(listOf("C", "G", "Am"), capoFret = 0),
            meter = MusicXmlMeter.SIX_EIGHT,
        )
        assertTrue(xml.contains("<time><beats>6</beats><beat-type>8</beat-type></time>"))
        assertEquals(3 * 6, xml.occurrences("<duration>1</duration>"))
        assertEquals(3, xml.occurrences("<measure number="))
    }

    @Test
    fun escribe_cejilla_y_transposicion_para_la_tonalidad_que_suena() {
        val lines = parseSheet("G  D  Em  C")
        // Cejilla manual en el traste 2: las formas bajan un tono (F  C  Dm  Bb)
        // y la partitura añade <capo> y <transpose> para sonar en Sol.
        val plan = buildSongPlan(listOf("G", "D", "Em", "C"), capoFret = 2)
        assertEquals(2, plan.capo.fret)
        val xml = buildMusicXml("Cejilla", "Artista", lines, Instrument.GUITAR, plan)

        assertTrue(xml.contains("<capo>2</capo>"))
        assertTrue(xml.contains("<transpose><chromatic>2</chromatic></transpose>"))
        // La armadura escrita es la de las formas (Sol - 2 = Fa).
        assertTrue(xml.contains("<key><fifths>-1</fifths><mode>major</mode></key>"))
        val harmonies = Regex("<harmony>.*?</harmony>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
            .map { it.value }.toList()
        assertEquals(4, harmonies.size)
        assertTrue(harmonies[0].contains("<root-step>F</root-step>"))
        assertTrue(harmonies[1].contains("<root-step>C</root-step>"))
        assertTrue(harmonies[2].contains("<root-step>D</root-step>"))
        assertTrue(harmonies[2].contains("<kind text=\"m\">minor</kind>"))
        assertTrue(harmonies[3].contains("<root-step>B</root-step>"))
        assertTrue(harmonies[3].contains("<root-alter>-1</root-alter>"))
        assertFalse(xml.contains("<root-step>G</root-step>"))
    }

    @Test
    fun escribe_afinaciones_drop_d_y_medio_tono() {
        val dropD = buildSongPlan(listOf("D", "A", "G"), capoFret = 0)
        assertEquals("Drop D", dropD.tuning.name)
        val dropXml = buildMusicXml(
            title = "Drop",
            artist = "",
            lines = parseSheet("D  A  G"),
            instrument = Instrument.GUITAR,
            plan = dropD,
        )
        assertTrue(dropXml.contains("<tuning-step>D</tuning-step>"))
        assertTrue(dropXml.contains("<tuning-octave>2</tuning-octave>"))
        assertEquals(6, dropXml.occurrences("<staff-tuning line="))

        val standard = buildSongPlan(listOf("C", "G"), capoFret = 0)
        val eb = standard.copy(
            tuning = TuningAdvice(
                name = "Estándar (o Eb)",
                strings = listOf("Eb", "Ab", "Db", "Gb", "Bb", "Eb"),
                note = "Medio tono abajo.",
            ),
        )
        val ebXml = buildMusicXml(
            title = "Eb",
            artist = "",
            lines = parseSheet("C  G"),
            instrument = Instrument.GUITAR,
            plan = eb,
        )
        // Primera cuerda (la más grave): Eb2.
        val line1 = ebXml.substringAfter("<staff-tuning line=\"1\">").substringBefore("</staff-tuning>")
        assertTrue(line1.contains("<tuning-step>E</tuning-step>"))
        assertTrue(line1.contains("<tuning-alter>-1</tuning-alter>"))
        assertTrue(line1.contains("<tuning-octave>2</tuning-octave>"))
        assertEquals(6, ebXml.occurrences("<tuning-alter>-1</tuning-alter>"))
    }

    @Test
    fun incluye_tempo_creditos_y_cejilla_de_barras() {
        val xml = buildMusicXml(
            title = "Créditos",
            artist = "Artista",
            lines = parseSheet("F  Bb  Bm"),
            instrument = Instrument.GUITAR,
            plan = buildSongPlan(listOf("F", "Bb", "Bm"), capoFret = 0),
            tempoBpm = 120,
            sourceName = "free-chords.com",
            sourceUrl = "https://www.free-chords.com/tab/1",
        )
        assertTrue(xml.contains("<metronome>"))
        assertTrue(xml.contains("<per-minute>120</per-minute>"))
        assertTrue(xml.contains("<sound tempo=\"120\"/>"))
        assertTrue(xml.contains("<credit-type>title</credit-type>"))
        assertTrue(xml.contains("<credit-words>Créditos</credit-words>"))
        assertTrue(xml.contains("<credit-type>subtitle</credit-type>"))
        assertTrue(xml.contains("<credit-words>Artista</credit-words>"))
        assertTrue(xml.contains("<rights>Acordes de free-chords.com (https://www.free-chords.com/tab/1). Uso personal.</rights>"))
        // F en primera posición: cejilla en el traste 1. Bm: cejilla en el 2.
        assertTrue(xml.contains("<barre type=\"start\"/>"))
        assertTrue(xml.contains("<barre type=\"stop\"/>"))
        assertTrue(xml.contains("<first-fret>2</first-fret>"))
        assertEquals(1, xml.occurrences("<first-fret>2</first-fret>"))
        assertFalse(xml.contains("<first-fret>1</first-fret>"))

        val sinUrl = buildMusicXml(
            title = "Sin URL",
            artist = "",
            lines = parseSheet("C"),
            instrument = Instrument.GUITAR,
            plan = buildSongPlan(listOf("C"), capoFret = 0),
            sourceName = "Hoja manual",
            sourceUrl = "manual:manual-1",
        )
        assertTrue(sinUrl.contains("<rights>Acordes de Hoja manual. Uso personal.</rights>"))
        assertFalse(sinUrl.contains("manual:"))
    }

    @Test
    fun alinea_la_letra_bajo_cada_acorde() {
        val lines = parseSheet(
            """
            C        G
            Cuando la noche cae
            Am       F
            y vuelve a empezar
            """.trimIndent(),
        )
        val xml = buildMusicXml(
            title = "Alineada",
            artist = "",
            lines = lines,
            instrument = Instrument.GUITAR,
            plan = buildSongPlan(listOf("C", "G", "Am", "F"), capoFret = 0),
        )
        val lyrics = Regex("<lyric number=\"1\"><syllabic>single</syllabic><text>(.*?)</text></lyric>")
            .findAll(xml).map { it.groupValues[1] }.toList()
        assertEquals(
            listOf("Cuando la", "noche cae", "y vuelve", "a empezar"),
            lyrics,
        )
    }

    @Test
    fun propone_nombres_de_archivo_seguros() {
        assertEquals("cancion.musicxml", musicXmlFileName("", ""))
        assertEquals("cancion.musicxml", musicXmlFileName("...", "  "))
        assertEquals("cancion - CON.musicxml", musicXmlFileName("CON", ""))

        val name = musicXmlFileName("Rock: \"Roll\" / 2?", "AC/DC")
        assertTrue(name.endsWith(".musicxml"))
        assertTrue(name.contains("Rock"))
        assertTrue(name.contains("AC_DC"))
        assertFalse(name.any { it in "\\/:*?\"<>|" })
    }
}
