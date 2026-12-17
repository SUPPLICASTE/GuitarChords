package com.supplicaste.guitarchords

import com.supplicaste.guitarchords.music.Instrument
import com.supplicaste.guitarchords.music.MusicXmlMeter
import com.supplicaste.guitarchords.music.buildMusicXml
import com.supplicaste.guitarchords.music.buildSongPlan
import com.supplicaste.guitarchords.music.parseSheet
import org.w3c.dom.Element
import org.w3c.dom.ls.DOMImplementationLS
import org.w3c.dom.ls.LSInput
import org.w3c.dom.ls.LSResourceResolver
import java.io.ByteArrayInputStream
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.stream.StreamSource
import javax.xml.validation.SchemaFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Valida las partituras generadas contra el esquema oficial de MusicXML 4.0
 * guardado en `src/desktopTest/resources/musicxml` (sin descargar nada).
 */
class MusicXmlWellFormedTest {

    private class LocalSchemaResolver : LSResourceResolver {
        override fun resolveResource(
            type: String?,
            namespaceURI: String?,
            publicId: String?,
            systemId: String?,
            baseURI: String?,
        ): LSInput? {
            val name = systemId?.substringAfterLast('/') ?: return null
            val stream = javaClass.getResourceAsStream("/musicxml/$name") ?: return null
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument()
            val input = (document.implementation as DOMImplementationLS).createLSInput()
            input.byteStream = stream
            input.systemId = systemId
            return input
        }
    }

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

    private fun validateAgainstMusicXmlSchema(xml: String) {
        val factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
        factory.resourceResolver = LocalSchemaResolver()
        val schemaUrl = checkNotNull(javaClass.getResource("/musicxml/musicxml.xsd")) {
            "Falta el esquema MusicXML en los recursos de test"
        }
        val schema = factory.newSchema(schemaUrl)
        val validator = schema.newValidator()
        // El DOCTYPE apunta a la web oficial; el esquema ya está en local.
        val withoutDoctype = xml.replace(Regex("(?s)<!DOCTYPE.*?>"), "")
        validator.validate(StreamSource(StringReader(withoutDoctype)))
    }

    @Test
    fun el_musicxml_generado_es_xml_bien_formado_y_valido() {
        val lines = parseSheet(
            """
            [Intro]
            C  G  Am  F
            Cuando la noche & cae <fuerte>
            [Estribillo]
            Dm  G7  Cmaj7  F#m7b5
            """.trimIndent(),
        )
        val plan = buildSongPlan(
            listOf("C", "G", "Am", "F", "Dm", "G7", "Cmaj7", "F#m7b5"),
            capoFret = 0,
        )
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

        validateAgainstMusicXmlSchema(xml)
    }

    @Test
    fun el_musicxml_con_cejilla_repeticiones_y_tempo_es_valido() {
        val lines = parseSheet(
            """
            [Intro]
            G  D  Em  C
            x2
            %
            Am  B7
            """.trimIndent(),
        )
        val plan = buildSongPlan(listOf("G", "D", "Em", "C", "Am", "B7"), capoFret = 2)
        val xml = buildMusicXml(
            title = "Cejilla",
            artist = "Grupo",
            lines = lines,
            instrument = Instrument.GUITAR,
            plan = plan,
            meter = MusicXmlMeter.THREE_FOUR,
            tempoBpm = 120,
            sourceName = "GuitareTab",
            sourceUrl = "https://www.guitaretabs.example/cancion",
        )

        val root = parse(xml)
        assertEquals("score-partwise", root.tagName)
        assertTrue(root.getElementsByTagName("measure").length >= 6)
        validateAgainstMusicXmlSchema(xml)
    }

    @Test
    fun el_musicxml_de_ukelele_es_valido() {
        val xml = buildMusicXml(
            title = "Isla",
            artist = "Grupo",
            lines = parseSheet("C  Am  F  G"),
            instrument = Instrument.UKULELE,
            plan = buildSongPlan(listOf("C", "Am", "F", "G"), Instrument.UKULELE, capoFret = 0),
        )
        val root = parse(xml)
        assertEquals("score-partwise", root.tagName)
        assertEquals(4, root.getElementsByTagName("measure").length)
        validateAgainstMusicXmlSchema(xml)
    }

    @Test
    fun el_musicxml_sin_acordes_tambien_es_valido() {
        val xml = buildMusicXml(
            title = "Vacía",
            artist = "",
            lines = emptyList(),
            instrument = Instrument.GUITAR,
            plan = buildSongPlan(emptyList()),
        )
        val root = parse(xml)
        assertEquals(1, root.getElementsByTagName("measure").length)
        validateAgainstMusicXmlSchema(xml)
    }
}
