package com.supplicaste.guitarchords

import com.supplicaste.guitarchords.music.Instrument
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
        val plan = buildSongPlan(listOf("C", "G", "Am", "F"))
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
        assertEquals(4, xml.occurrences("<frame>"))
        assertTrue(xml.contains("<kind>major</kind>"))
        assertTrue(xml.contains("<kind text=\"m\">minor</kind>"))
        assertTrue(xml.contains("<frame-strings>6</frame-strings>"))
        assertTrue(xml.contains("<frame-note><string>6</string><fret>3</fret></frame-note>"))

        // Secciones y letras como indicaciones.
        assertTrue(xml.contains("<rehearsal>Intro</rehearsal>"))
        assertTrue(xml.contains("<rehearsal>Estribillo</rehearsal>"))
        assertTrue(xml.contains("<words>Cuando la noche cae</words>"))
        assertTrue(xml.contains("<words>Y vuelve a empezar</words>"))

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
        val plan = buildSongPlan(listOf("Bb", "Eb", "D/F#", "Am7b5", "C6/9"))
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
        val plan = buildSongPlan(listOf("C", "Am"), Instrument.UKULELE)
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
        val plan = buildSongPlan(listOf("C", "G"))
        val xml = buildMusicXml(
            title = "Rock & \"Roll\" <1>",
            artist = "AC/DC & Cía",
            lines = lines,
            instrument = Instrument.GUITAR,
            plan = plan,
        )

        assertTrue(xml.contains("<work-title>Rock &amp; &quot;Roll&quot; &lt;1&gt;</work-title>"))
        assertTrue(xml.contains("<creator type=\"artist\">AC/DC &amp; Cía</creator>"))
        assertTrue(xml.contains("<words>Amor &amp; &lt;fuego&gt; &apos;sí&apos;</words>"))
        assertFalse(xml.contains("<fuego>"))
    }

    @Test
    fun sin_acordes_usa_los_del_plan_o_un_compas_de_silencio() {
        val fallback = buildMusicXml(
            title = "Solo letra",
            artist = "Nadie",
            lines = parseSheet("Solo letra sin acordes"),
            instrument = Instrument.GUITAR,
            plan = buildSongPlan(listOf("C", "G", "Am", "F")),
        )
        assertTrue(fallback.contains("<words>Solo letra sin acordes</words>"))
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
