package com.supplicaste.guitarchords

import com.supplicaste.guitarchords.data.ChordsApi
import com.supplicaste.guitarchords.data.ResolvedSearch
import com.supplicaste.guitarchords.music.SheetLineKind
import com.supplicaste.guitarchords.music.parseSheet
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Comprobación de red de las cinco fuentes de acordes.
 *
 * Solo se ejecuta con `-Psmoke=true` (o el workflow semanal «Fuentes de
 * acordes»), porque necesita internet y depende de webs de terceros. Sirve
 * para avisar si alguna cambia su HTML y deja de devolver acordes.
 */
class SourceSmokeTest {

    private val enabled: Boolean = System.getProperty("guitarchords.smoke") == "true"

    private fun sheetHasChords(content: String): Boolean =
        parseSheet(content).any { it.kind == SheetLineKind.CHORDS }

    @Test
    fun free_chords_responde_y_devuelve_acordes() = runBlocking {
        if (!enabled) return@runBlocking
        val api = ChordsApi()
        val results = api.search("Wonderwall Oasis")
        assertTrue(results.isNotEmpty(), "free-chords.com no devolvió resultados")

        val sheet = api.loadSheet(results.first())
        assertTrue(sheet.content.isNotBlank(), "La hoja de free-chords.com llegó vacía")
        assertTrue(sheetHasChords(sheet.content), "free-chords.com ya no devuelve líneas de acordes")
    }

    @Test
    fun la_cuerda_responde_y_devuelve_acordes() = runBlocking {
        if (!enabled) return@runBlocking
        val api = ChordsApi()
        val results = api.searchLaCuerda("Ojitos Rojos")
        assertTrue(results.isNotEmpty(), "LaCuerda.net no devolvió resultados")

        val sheet = api.loadSheet(results.first())
        assertTrue(sheet.content.isNotBlank(), "La hoja de LaCuerda.net llegó vacía")
        assertTrue(sheetHasChords(sheet.content), "LaCuerda.net ya no devuelve líneas de acordes")
    }

    @Test
    fun acordesweb_responde_y_devuelve_acordes() = runBlocking {
        if (!enabled) return@runBlocking
        val api = ChordsApi()
        val results = api.searchAcordesWeb("Tristeza")
        assertTrue(results.isNotEmpty(), "AcordesWeb no devolvió resultados")

        val sheet = api.loadSheet(results.first())
        assertTrue(sheet.content.isNotBlank(), "La hoja de AcordesWeb llegó vacía")
        assertTrue(sheetHasChords(sheet.content), "AcordesWeb ya no devuelve líneas de acordes")
    }

    @Test
    fun guitaretab_responde_y_devuelve_acordes() = runBlocking {
        if (!enabled) return@runBlocking
        val api = ChordsApi()
        val results = api.searchGuitareTab("wonderwall")
        assertTrue(results.isNotEmpty(), "GuitareTab no devolvió resultados")

        val sheet = api.loadSheet(results.first())
        assertTrue(sheet.content.isNotBlank(), "La hoja de GuitareTab llegó vacía")
        assertTrue(sheetHasChords(sheet.content), "GuitareTab ya no devuelve líneas de acordes")
    }

    @Test
    fun chordu_genera_acordes_desde_un_video_de_youtube() = runBlocking {
        if (!enabled) return@runBlocking
        val api = ChordsApi()
        val results = api.chordUYouTube("LTE9ktAcSQg", ResolvedSearch(phrases = emptyList()))
        assertTrue(results.isNotEmpty(), "ChordU no generó acordes para el vídeo de prueba")

        val sheet = api.loadSheet(results.first())
        assertTrue(sheet.content.isNotBlank(), "La hoja de ChordU llegó vacía")
        assertTrue(sheetHasChords(sheet.content), "ChordU ya no devuelve líneas de acordes")
    }
}
