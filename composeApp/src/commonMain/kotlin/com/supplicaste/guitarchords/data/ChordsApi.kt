package com.supplicaste.guitarchords.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

expect fun createHttpEngine(): HttpClientEngine

private const val BASE_URL = "https://www.free-chords.com/api/v1"

@Serializable
data class SongSearchResult(
    @SerialName("tab_id") val tabId: Long = 0,
    val song: String = "",
    val artist: String = "",
    @SerialName("content_type") val contentType: String = "",
    @SerialName("tab_type") val tabType: String = "",
    val rating: Double = 0.0,
    val url: String = "",
)

@Serializable
private data class SearchResponse(
    val count: Int = 0,
    val results: List<SongSearchResult> = emptyList(),
)

@Serializable
data class ChordSheet(
    @SerialName("tab_id") val tabId: Long = 0,
    val song: String = "",
    val artist: String = "",
    val content: String = "",
    @SerialName("plain_text") val plainText: String = "",
    val chords: List<String> = emptyList(),
    val url: String = "",
    val source: String = "",
    @SerialName("license_note") val licenseNote: String = "",
)

private val json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

/** Cliente de la API pública de free-chords.com (gratuita y sin clave). */
class ChordsApi(
    private val client: HttpClient = HttpClient(createHttpEngine()) {
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 20_000
        }
    },
) {

    suspend fun search(query: String, limit: Int = 20): List<SongSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val words = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
        val withoutFeat = trimmed
            .replace(Regex("(?i)\\s+(feat\\.?|ft\\.?|featuring)\\s+.*$"), "")
            .trim()
        val swapped = trimmed.split(Regex("\\s+[-–—]\\s+"), limit = 2)
            .takeIf { it.size == 2 }
            ?.reversed()
            ?.joinToString(" ")
            ?.trim()
        val attempts = buildList {
            add(trimmed)
            if (withoutFeat.isNotBlank() && withoutFeat != trimmed) add(withoutFeat)
            if (!swapped.isNullOrBlank() && swapped != trimmed) add(swapped)
            if (words.size >= 3) add(words.dropLast(1).joinToString(" "))
            if (words.size >= 2) add(words.take(2).joinToString(" "))
            if (words.size >= 2) add(words.first())
        }.distinct()

        for (attempt in attempts) {
            val results = rawSearch(attempt, limit)
            if (results.isNotEmpty()) {
                return results.sortedWith(
                    compareByDescending<SongSearchResult> { it.contentType == "chord" }
                        .thenByDescending { it.rating },
                )
            }
        }
        return emptyList()
    }

    private suspend fun rawSearch(query: String, limit: Int): List<SongSearchResult> = try {
        val response = client.get("$BASE_URL/search/") {
            parameter("q", query)
            parameter("limit", limit)
        }
        if (!response.status.isSuccess()) {
            emptyList()
        } else {
            parseSearchResponse(response.bodyAsText())
        }
    } catch (throwable: Throwable) {
        emptyList()
    }

    suspend fun sheet(tabId: Long): ChordSheet {
        val response = client.get("$BASE_URL/songs/$tabId/") {
            parameter("type", "chord")
        }
        return parseSheetResponse(response.bodyAsText())
    }

    /**
     * Devuelve las consultas de búsqueda que se probarán, de la más concreta a
     * la más general. Acepta enlaces de YouTube/Spotify dentro de cualquier texto.
     */
    suspend fun resolveSearchQueries(input: String): List<String> {
        val text = input.trim()
        if (text.isEmpty()) return emptyList()

        val link = findMediaLink(text)
        if (link == null) return listOf(text)

        val metadata = fetchMediaMetadata(link)
        if (metadata != null) {
            val (title, author) = metadata
            val phrases = searchPhrases(title, author)
            if (phrases.isNotEmpty()) return phrases
        }

        // Sin oEmbed (vídeo privado, sin red o enlace roto): aprovecha el texto
        // que suele acompañar al enlace compartido.
        val leftover = text.replace(link, " ").replace(Regex("\\s+"), " ").trim()
        return searchPhrases(leftover.ifBlank { text }, null)
            .ifEmpty { listOf(text) }
    }

    /** Compatibilidad: primera consulta resuelta. */
    suspend fun resolveQuery(input: String): String =
        resolveSearchQueries(input).firstOrNull() ?: input.trim()

    private suspend fun fetchMediaMetadata(link: String): Pair<String, String?>? {
        val isYouTube = isYouTubeLink(link)
        val canonical = canonicalMediaUrl(link) ?: link
        val endpoints = buildList {
            if (isYouTube) {
                add("https://www.youtube.com/oembed")
                add("https://noembed.com/embed")
            } else {
                add("https://open.spotify.com/oembed")
            }
        }

        for (endpoint in endpoints) {
            val oembedUrl = URLBuilder(endpoint).apply {
                parameters.append("format", "json")
                parameters.append("url", canonical)
            }.buildString()
            val body = runCatching { client.get(oembedUrl).bodyAsText() }.getOrNull() ?: continue
            if (!body.trimStart().startsWith("{")) continue
            val title = jsonField(body, "title")?.takeIf { it.isNotBlank() } ?: continue
            return title to jsonField(body, "author_name")
        }
        return null
    }

    private fun jsonField(body: String, key: String): String? = runCatching {
        Json.parseToJsonElement(body).jsonObject[key]?.jsonPrimitive?.contentOrNull
    }.getOrNull()
}

/** Decodifica la respuesta de búsqueda. Visible para los tests. */
internal fun parseSearchResponse(body: String): List<SongSearchResult> =
    json.decodeFromString<SearchResponse>(body).results

/** Decodifica la respuesta de una canción. Visible para los tests. */
internal fun parseSheetResponse(body: String): ChordSheet =
    json.decodeFromString<ChordSheet>(body)
