package com.supplicaste.guitarchords

import com.supplicaste.guitarchords.music.Instrument
import com.supplicaste.guitarchords.music.buildMusicXml
import com.supplicaste.guitarchords.music.buildSongPlan
import com.supplicaste.guitarchords.music.parseSheet
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MusicXmlWellFormedTest {

    private fun parse(xml: String): Element {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isValidating = false
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        val document = factory.newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        return document.documentElement
    }

    @Test
    fun el_musicxml_generado_es_xml_bien_formado() {
        val lines = parseSheet(
            """
            [Intro]
            C  G  Am  F
            Cuando la noche & cae <fuerte>
            [Estribillo]
            Dm  G7  Cmaj7  F#m7b5
            """.trimIndent(),
        )
        val plan = buildSongPlan(listOf("C", "G", "Am", "F", "Dm", "G7", "Cmaj7", "F#m7b5"))
        val xml = buildMusicXml("Tristeza & \"Roll\"", "Los Rivera <live>", lines, Instrument.GUITAR, plan)

        val root = parse(xml)
        assertEquals("score-partwise", root.tagName)
        assertEquals("4.0", root.getAttribute("version"))

        val measures = root.getElementsByTagName("measure")
        assertEquals(8, measures.length)
        val harmonies = root.getElementsByTagName("harmony")
        assertEquals(8, harmonies.length)
        val frames = root.getElementsByTagName("frame")
        assertEquals(8, frames.length)
        val notes = root.getElementsByTagName("note")
        assertTrue(notes.length >= 8 * 8)
        assertEquals("P1", root.getElementsByTagName("part").item(0).let { (it as Element).getAttribute("id") })
    }

    @Test
    fun el_musicxml_de_ukelele_tambien_es_xml_bien_formado() {
        val xml = buildMusicXml(
            title = "Isla",
            artist = "Grupo",
            lines = parseSheet("C  Am  F  G"),
            instrument = Instrument.UKULELE,
            plan = buildSongPlan(listOf("C", "Am", "F", "G"), Instrument.UKULELE),
        )
        val root = parse(xml)
        assertEquals("score-partwise", root.tagName)
        assertEquals(4, root.getElementsByTagName("measure").length)
    }
}
