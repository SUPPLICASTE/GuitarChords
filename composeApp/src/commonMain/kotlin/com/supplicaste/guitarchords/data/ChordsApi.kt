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
        val attempts = buildList {
            add(trimmed)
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
     * Si el usuario pega un enlace de YouTube o Spotify, obtiene título y artista
     * y devuelve una consulta de búsqueda limpia.
     */
    suspend fun resolveQuery(input: String): String {
        val text = input.trim()
        if (!text.startsWith("http", ignoreCase = true)) return text
        val isYouTube = text.contains("youtube.com") || text.contains("youtu.be")
        val isSpotify = text.contains("spotify.com")
        if (!isYouTube && !isSpotify) return text

        val endpoint = if (isYouTube) "https://www.youtube.com/oembed" else "https://open.spotify.com/oembed"
        val oembedUrl = URLBuilder(endpoint).apply {
            parameters.append("format", "json")
            parameters.append("url", text)
        }.buildString()

        val body = runCatching { client.get(oembedUrl).bodyAsText() }.getOrNull() ?: return text
        val title = jsonField(body, "title") ?: return text
        val author = jsonField(body, "author_name")
        val clean = cleanSongTitle(title)
        return if (!author.isNullOrBlank() && !clean.contains(author, ignoreCase = true)) {
            "$clean $author"
        } else {
            clean
        }
    }

    private fun jsonField(body: String, key: String): String? = runCatching {
        Json.parseToJsonElement(body).jsonObject[key]?.jsonPrimitive?.contentOrNull
    }.getOrNull()
}

private val NOISE_WORDS = listOf(    "official", "video", "vídeo", "videoclip", "lyric", "lyrics", "letra",
    "audio", "remaster", "remastered", "hd", "4k", "mv", "visualizer", "en vivo", "live",
)

/** Quita del título los añadidos típicos de YouTube y Spotify. */
fun cleanSongTitle(rawTitle: String): String {
    var title = rawTitle.trim()
    for (noise in NOISE_WORDS) {
        title = title.replace(Regex("(?i)\\([^)]*${Regex.escape(noise)}[^)]*\\)"), " ")
        title = title.replace(Regex("(?i)\\[[^]]*${Regex.escape(noise)}[^]]*]"), " ")
        title = title.replace(Regex("(?i)\\s*[-–|]\\s*${Regex.escape(noise)}\\s*$"), " ")
    }
    title = title.replace(Regex("(?i)\\s*[-–|]\\s*(music\\s+)?video\\s*$"), " ")
    title = title.replace(Regex("(?i)\\s*-\\s*topic\\s*$"), "")
    title = title.replace(Regex("\\s{2,}"), " ").trim()
    return title.ifEmpty { rawTitle.trim() }
}

/** Decodifica la respuesta de búsqueda. Visible para los tests. */
internal fun parseSearchResponse(body: String): List<SongSearchResult> =
    json.decodeFromString<SearchResponse>(body).results

/** Decodifica la respuesta de una canción. Visible para los tests. */
internal fun parseSheetResponse(body: String): ChordSheet =
    json.decodeFromString<ChordSheet>(body)
