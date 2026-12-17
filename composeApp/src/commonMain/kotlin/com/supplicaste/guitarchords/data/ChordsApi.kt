package com.supplicaste.guitarchords.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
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
    val source: String = SOURCE_FREE_CHORDS,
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

/** Lo que la app necesita de una fuente de acordes. Permite simularla en los tests. */
interface ChordsSource {
    suspend fun resolveSearch(input: String): ResolvedSearch
    suspend fun search(query: String, limit: Int = 20): List<SongSearchResult>
    suspend fun searchLaCuerda(query: String, limit: Int = 20): List<SongSearchResult>
    suspend fun searchAcordesWeb(query: String, limit: Int = 20): List<SongSearchResult>
    suspend fun searchGuitareTab(query: String, limit: Int = 20): List<SongSearchResult>
    suspend fun searchChordU(query: String, limit: Int = 20): List<SongSearchResult>
    suspend fun chordUYouTube(videoId: String, resolved: ResolvedSearch): List<SongSearchResult>
    suspend fun loadSheet(result: SongSearchResult): ChordSheet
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
) : ChordsSource {

    override suspend fun search(query: String, limit: Int): List<SongSearchResult> {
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

    override suspend fun searchLaCuerda(query: String, limit: Int): List<SongSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val url = URLBuilder("$LACUERDA_BASE/busca.php").apply {
            parameters.append("lang", "ES")
            parameters.append("exp", trimmed)
        }.buildString()
        val body = fetchHtml(url) ?: return emptyList()
        return parseLaCuerdaSearch(body).take(limit)
    }

    override suspend fun searchAcordesWeb(query: String, limit: Int): List<SongSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val url = URLBuilder("$ACORDESWEB_BASE/buscar.php").apply {
            parameters.append("buscar", trimmed)
        }.buildString()
        val body = fetchHtml(url) ?: return emptyList()
        return parseAcordesWebSearch(body).take(limit)
    }

    override suspend fun searchGuitareTab(query: String, limit: Int): List<SongSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val url = URLBuilder("$GUITARETAB_BASE/fetch/").apply {
            parameters.append("type", "tab")
            parameters.append("query", trimmed)
        }.buildString()
        val body = fetchHtml(url) ?: return emptyList()
        return parseGuitareTabSearch(body).take(limit)
    }

    override suspend fun searchChordU(query: String, limit: Int): List<SongSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val url = URLBuilder("$CHORDU_BASE/search").apply {
            parameters.append("q", trimmed)
        }.buildString()
        val body = fetchHtml(url) ?: return emptyList()
        return parseChordUSearch(body).take(limit)
    }

    /**
     * ChordU genera una hoja para cada vídeo de YouTube. Se usa como último
     * recurso cuando las fuentes con tablaturas escritas no tienen la canción.
     */
    override suspend fun chordUYouTube(
        videoId: String,
        resolved: ResolvedSearch,
    ): List<SongSearchResult> {
        if (videoId.isBlank()) return emptyList()
        val url = canonicalChordUUrl(videoId)
        val html = fetchHtml(url) ?: return emptyList()
        val sheet = parseChordUSheet(
            html = html,
            url = url,
            fallbackSong = resolved.songTitle.orEmpty(),
            fallbackArtist = resolved.artist.orEmpty(),
        )
        if (sheet.content.isBlank() || sheet.chords.isEmpty()) return emptyList()
        return listOf(
            SongSearchResult(
                tabId = 0,
                song = sheet.song.ifBlank { resolved.songTitle.orEmpty() },
                artist = sheet.artist.ifBlank { resolved.artist.orEmpty() },
                contentType = "chord",
                tabType = "Chords",
                url = url,
                source = SOURCE_CHORDU,
            ),
        )
    }

    /** Carga la hoja según la fuente del resultado. */
    override suspend fun loadSheet(result: SongSearchResult): ChordSheet = when (result.source) {
        SOURCE_LACUERDA -> {
            val html = fetchHtml(result.url) ?: error("No se pudo cargar LaCuerda.net")
            parseLaCuerdaSheet(html, result.url, result.song, result.artist)
        }
        SOURCE_ACORDESWEB -> {
            val html = fetchHtml(result.url) ?: error("No se pudo cargar AcordesWeb")
            parseAcordesWebSheet(html, result.url, result.song, result.artist)
        }
        SOURCE_CHORDU -> {
            val html = fetchHtml(result.url) ?: error("No se pudo cargar ChordU")
            parseChordUSheet(html, result.url, result.song, result.artist)
        }
        SOURCE_GUITARETAB -> {
            val html = fetchHtml(result.url) ?: error("No se pudo cargar GuitareTab")
            parseGuitareTabSheet(html, result.url, result.song, result.artist)
        }
        else -> sheet(result.tabId)
    }

    private suspend fun fetchHtml(url: String): String? = try {
        val response = client.get(url) {
            header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
            header(HttpHeaders.AcceptLanguage, "es-ES,es;q=0.9,en;q=0.8")
        }
        if (response.status.isSuccess()) response.bodyAsText() else null
    } catch (throwable: Throwable) {
        null
    }

    suspend fun sheet(tabId: Long): ChordSheet {
        val response = client.get("$BASE_URL/songs/$tabId/") {
            parameter("type", "chord")
        }
        return parseSheetResponse(response.bodyAsText())
    }

    /**
     * Devuelve las consultas de búsqueda que se probarán, de la más concreta a
     * la más general, junto con la canción y el artista detectados.
     * Acepta enlaces de YouTube/Spotify dentro de cualquier texto.
     */
    override suspend fun resolveSearch(input: String): ResolvedSearch {
        val text = input.trim()
        if (text.isEmpty()) return ResolvedSearch(emptyList())

        val link = findMediaLink(text)
        val videoId = link?.let(::extractYouTubeId)
        if (link == null) return ResolvedSearch(phrases = listOf(text))

        val metadata = fetchMediaMetadata(link)
        if (metadata != null) {
            val (title, author) = metadata
            val identity = linkIdentity(title, author)
            val primary = if (!identity.artist.isNullOrBlank()) {
                "${identity.songTitle} ${identity.artist}"
            } else {
                identity.songTitle
            }
            val phrases = buildList {
                add(primary)
                add(identity.songTitle)
                addAll(searchPhrases(title, author))
            }
                .map { it.replace(Regex("\\s+"), " ").trim() }
                .filter { it.isNotBlank() }
                .distinctBy { normalizeSearchText(it) }
            if (phrases.isNotEmpty()) {
                return ResolvedSearch(
                    phrases = phrases,
                    songTitle = identity.songTitle,
                    artist = identity.artist,
                    artistTokens = identity.artistTokens,
                    videoId = videoId,
                )
            }
        }

        // Sin oEmbed (vídeo privado, sin red o enlace roto): aprovecha el texto
        // que suele acompañar al enlace compartido.
        val leftover = text.replace(link, " ").replace(Regex("\\s+"), " ").trim()
        return ResolvedSearch(
            phrases = searchPhrases(leftover.ifBlank { text }, null)
                .ifEmpty { listOf(text) },
            videoId = videoId,
        )
    }

    suspend fun resolveSearchQueries(input: String): List<String> =
        resolveSearch(input).phrases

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
        if (isYouTube) {
            val videoId = extractYouTubeId(link)
            val watchUrl = videoId?.let { "https://www.youtube.com/watch?v=$it" } ?: canonical
            val html = runCatching {
                client.get(watchUrl) {
                    header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                    header(HttpHeaders.AcceptLanguage, "es-ES,es;q=0.9,en;q=0.8")
                }.bodyAsText()
            }.getOrNull()
            if (html != null) return parseYouTubePageMetadata(html)
        }
        return null
    }

    private fun jsonField(body: String, key: String): String? = runCatching {
        Json.parseToJsonElement(body).jsonObject[key]?.jsonPrimitive?.contentOrNull
    }.getOrNull()
}

/** Atributos de una etiqueta `<meta>` del HTML de YouTube. */
private fun metaContent(html: String, vararg keys: String): String? {
    val metas = Regex("(?is)<meta\\s+[^>]*>").findAll(html)
    for (meta in metas) {
        val tag = meta.value
        val name = Regex("(?i)(?:property|name|itemprop)=['\"]([^'\"]+)['\"]")
            .find(tag)?.groupValues?.get(1)?.lowercase() ?: continue
        if (keys.none { name == it.lowercase() }) continue
        val content = Regex("(?i)content=([\"'])(.*?)\\1", RegexOption.DOT_MATCHES_ALL)
            .find(tag)?.groupValues?.get(2) ?: continue
        val clean = decodeHtmlEntities(content).trim()
        if (clean.isNotEmpty()) return clean
    }
    return null
}

/**
 * Lee título y canal de la página de un vídeo de YouTube cuando oEmbed falla
 * (vídeos con restricciones de inserción, por ejemplo). Devuelve null si no
 * encuentra un título.
 */
internal fun parseYouTubePageMetadata(html: String): Pair<String, String?>? {
    val title = metaContent(html, "og:title", "twitter:title", "title")
        ?: Regex("\"(?:title|videoDetailsTitle)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
            .find(html)?.groupValues?.get(1)?.let(::decodeJsonEscapes)?.trim()
        ?: return null
    val author = metaContent(html, "og:site_name", "author").takeIf { it != "YouTube" }
        ?: Regex("\"(?:ownerChannelName|author)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
            .find(html)?.groupValues?.get(1)?.let(::decodeJsonEscapes)?.trim()
        ?: Regex("(?is)<link[^>]*itemprop=['\"]name['\"][^>]*content=['\"]([^'\"]+)['\"]")
            .find(html)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotEmpty() && it != "YouTube" }
    return title to author
}

/** Búsqueda resuelta a partir del texto o enlace que escribe el usuario. */
data class ResolvedSearch(
    val phrases: List<String>,
    val songTitle: String? = null,
    val artist: String? = null,
    val artistTokens: Set<String> = emptySet(),
    val videoId: String? = null,
)

/** Decodifica la respuesta de búsqueda. Visible para los tests. */
internal fun parseSearchResponse(body: String): List<SongSearchResult> =
    json.decodeFromString<SearchResponse>(body).results

/** Decodifica la respuesta de una canción. Visible para los tests. */
internal fun parseSheetResponse(body: String): ChordSheet =
    json.decodeFromString<ChordSheet>(body)
