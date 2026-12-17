package com.supplicaste.guitarchords.data

/**
 * Utilidades para reconocer enlaces de YouTube y Spotify aunque el usuario pegue
 * el texto completo que comparte la app (título, enlace y palabras sueltas).
 */

private val MEDIA_LINK_REGEX = Regex(
    """(?i)(?:https?://)?(?:[a-z0-9-]+\.)*(?:youtube\.com|youtu\.be|spotify\.com)/[^\s<>"']+""",
)

private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,}$")

private val SPOTIFY_PATH_REGEX = Regex(
    """(?i)spotify\.com/(track|album|playlist|episode)/([A-Za-z0-9]+)""",
)

/** Primer enlace de YouTube o Spotify que aparezca dentro del texto. */
fun findMediaLink(text: String): String? =
    MEDIA_LINK_REGEX.find(text)?.value?.trimEnd('.', ',', ';', ':', ')', ']', '}')

fun isYouTubeLink(link: String): Boolean =
    link.contains("youtube.com", ignoreCase = true) ||
        link.contains("youtu.be", ignoreCase = true)

fun isSpotifyLink(link: String): Boolean = link.contains("spotify.com", ignoreCase = true)

/** Identificador de vídeo de YouTube en cualquiera de sus formatos. */
fun extractYouTubeId(link: String): String? {
    val clean = link.trim()
    if (!isYouTubeLink(clean)) return null

    val fromShort = Regex("(?i)youtu\\.be/([A-Za-z0-9_-]+)").find(clean)?.groupValues?.get(1)
    val fromQuery = Regex("[?&]v=([A-Za-z0-9_-]+)").find(clean)?.groupValues?.get(1)
    val fromPath = Regex(
        "(?i)(?:youtube\\.com|youtube-nocookie\\.com)/(?:shorts|live|embed|v|e)/([A-Za-z0-9_-]+)",
    ).find(clean)?.groupValues?.get(1)

    val id = fromShort ?: fromQuery ?: fromPath ?: return null
    return id.takeIf { YOUTUBE_ID_REGEX.matches(it) }
}

/**
 * Enlace canónico de YouTube. Sirve para que oEmbed acepte enlaces cortos,
 * `shorts`, `live`, `music.youtube.com` o enlaces sin `https://`.
 */
fun canonicalYouTubeUrl(link: String): String? {
    val id = extractYouTubeId(link) ?: return null
    return "https://www.youtube.com/watch?v=$id"
}

/** Enlace canónico de Spotify (sin parámetros de seguimiento). */
fun canonicalSpotifyUrl(link: String): String? {
    if (!isSpotifyLink(link)) return null
    val match = SPOTIFY_PATH_REGEX.find(link) ?: return null
    val kind = match.groupValues[1].lowercase()
    val id = match.groupValues[2]
    return "https://open.spotify.com/$kind/$id"
}

fun canonicalMediaUrl(link: String): String? = when {
    isYouTubeLink(link) -> canonicalYouTubeUrl(link)
    isSpotifyLink(link) -> canonicalSpotifyUrl(link)
    else -> null
}

private val NOISE_WORDS = listOf(
    "official", "oficial", "video", "vídeo", "videoclip", "video clip", "video oficial",
    "official video", "official music video", "official audio", "music video", "video musical",
    "lyric", "lyrics", "letra", "audio", "audio oficial", "remaster", "remastered",
    "hd", "4k", "8k", "mv", "m/v", "visualizer", "visualiser", "en vivo", "live",
    "directo", "performance", "topic", "subtitulado", "subtitulada", "traducido",
    "traducida", "karaoke", "instrumental", "full album", "premiere", "estreno",
    "cover", "version", "versión", "acoustic", "acústico", "acústica", "acustico", "acustica",
    "lyric video", "video lyric", "feat", "featuring", "ft", "remix", "remezcla", "mixed",
    "sped up", "speed up", "slowed", "reverb", "nightcore", "bass boosted", "8d",
    "shorts", "tiktok", "reels", "mashup", "radio edit", "extended", "edit", "session",
    "sessions", "en directo", "ao vivo", "tribute", "tributo", "fan video", "fan made",
    "single version", "album version", "original mix", "demo", "loop",
)

private val HASHTAG_REGEX = Regex("(?<![\\p{L}\\p{N}_])#[\\p{L}\\p{N}_]+")

/** Quita emojis, pictogramas, selectores de variación y hashtags del texto. */
private fun stripDecorations(raw: String): String {
    val out = StringBuilder(raw.length)
    var index = 0
    while (index < raw.length) {
        val char = raw[index]
        if (char.isHighSurrogate() && index + 1 < raw.length && raw[index + 1].isLowSurrogate()) {
            val codePoint = 0x10000 + ((char.code - 0xD800) shl 10) +
                (raw[index + 1].code - 0xDC00)
            if (codePoint in 0x1F000..0x1FAFF) {
                index += 2
                continue
            }
            out.append(char).append(raw[index + 1])
            index += 2
            continue
        }
        val code = char.code
        val drop = code == 0x200D || code == 0x20E3 ||
            code in 0xFE00..0xFE0F ||
            code in 0x2600..0x27BF ||
            code in 0x2B00..0x2BFF ||
            code in 0x2300..0x23FF ||
            code == 0x3030 || code == 0x303D || code == 0x3297 || code == 0x3299
        if (!drop) out.append(char)
        index++
    }
    return HASHTAG_REGEX.replace(out.toString(), " ")
}

private fun removeNoiseSegments(raw: String): String {
    var title = raw
    for (noise in NOISE_WORDS) {
        title = title.replace(
            Regex("(?i)\\([^)]*\\b${Regex.escape(noise)}\\b[^)]*\\)"),
            " ",
        )
        title = title.replace(
            Regex("(?i)\\[[^]]*\\b${Regex.escape(noise)}\\b[^]]*]"),
            " ",
        )
        title = title.replace(
            Regex("(?i)\\s*[-–|]\\s*${Regex.escape(noise)}\\s*$"),
            " ",
        )
    }
    return title
}

private fun decodeBasicEntities(text: String): String = text
    .replace("&amp;", "&")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&apos;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")

/** Quita del título los añadidos típicos de YouTube y Spotify. */
fun cleanSongTitle(rawTitle: String): String {
    var title = stripDecorations(decodeBasicEntities(rawTitle)).trim()
    title = removeNoiseSegments(title)
    title = title.replace(Regex("(?i)\\s*[-–|]\\s*(music\\s+)?video\\s*$"), " ")
    title = title.replace(Regex("(?i)\\s+[-–—]\\s*topic\\s*$"), "")
    title = title.replace(Regex("(?i)\\s+(feat\\.?|ft\\.?|featuring)\\s+.*$"), "")
    title = title.replace(Regex("(?i)\\s*[-–—|]\\s*(live|en vivo|directo|acoustic|acústico)\\b.*$"), " ")
    title = title.replace(Regex("\\s+"), " ").trim().trim('-', '–', '—', '|', ',', '.', '·')
    return title.ifEmpty { stripDecorations(decodeBasicEntities(rawTitle)).trim() }
}

/** Limpia el nombre del canal para usarlo como artista. */
fun cleanArtistName(rawArtist: String): String = stripDecorations(decodeBasicEntities(rawArtist))
    .trim()
    .replace(Regex("(?i)\\s*-\\s*topic\\s*$"), "")
    .replace(Regex("(?i)\\s+vevo\\s*$"), "")
    .replace(Regex("(?i)\\s+official(\\s+artist\\s+channel)?\\s*$"), "")
    .replace(Regex("\\s+"), " ")
    .trim()

/**
 * Consultas ordenadas de más a menos concreta para buscar los acordes.
 * Los títulos de YouTube suelen venir como «Artista - Canción» o al revés.
 */
fun searchPhrases(rawTitle: String, rawArtist: String?): List<String> {
    val title = cleanSongTitle(rawTitle)
    val artist = rawArtist?.let(::cleanArtistName)?.takeIf { it.isNotBlank() }
    val phrases = linkedSetOf<String>()

    fun add(phrase: String) {
        val clean = phrase.replace(Regex("\\s+"), " ").trim().trim('-', '–', '—', '|', ',', '.')
        if (clean.length >= 2) phrases += clean
    }

    val parts = title.split(Regex("\\s+[-–—]\\s+"))
    if (parts.size >= 2) {
        val left = parts.first().trim()
        val right = parts.drop(1).joinToString(" - ").trim()
        when {
            artist != null && right.contains(artist, ignoreCase = true) -> add("$left $artist")
            artist != null && left.contains(artist, ignoreCase = true) -> add("$right $artist")
            artist != null -> {
                add("$left $artist")
                add("$right $artist")
                add("$left $right")
            }
            else -> {
                add("$left $right")
                add(right)
                add(left)
            }
        }
        if (artist != null) {
            add(right)
            add(left)
        }
    }

    if (artist != null) {
        add("$title $artist")
        add("$artist $title")
    }
    add(title)

    val withoutFeat = title.replace(Regex("(?i)\\s+(feat\\.?|ft\\.?|featuring)\\s+.*$"), "").trim()
    if (withoutFeat.isNotBlank() && withoutFeat != title) add(withoutFeat)

    return phrases.toList()
}

private val ACCENT_MAP = mapOf(
    'á' to 'a', 'à' to 'a', 'ä' to 'a', 'â' to 'a',
    'é' to 'e', 'è' to 'e', 'ë' to 'e', 'ê' to 'e',
    'í' to 'i', 'ì' to 'i', 'ï' to 'i', 'î' to 'i',
    'ó' to 'o', 'ò' to 'o', 'ö' to 'o', 'ô' to 'o',
    'ú' to 'u', 'ù' to 'u', 'ü' to 'u', 'û' to 'u',
    'ñ' to 'n', 'ç' to 'c',
)

private val SEARCH_STOP_WORDS = setOf(
    "de", "del", "la", "el", "los", "las", "y", "a", "en", "un", "una",
    "al", "que", "x", "feat", "ft", "featuring", "con", "and", "the", "of",
)

/** Texto en minúsculas y sin tildes para comparar títulos y artistas. */
fun normalizeSearchText(text: String): String = buildString(text.length) {
    for (char in text.lowercase()) {
        append(ACCENT_MAP[char] ?: char)
    }
}

/** Palabras útiles para comparar una canción o un artista. */
fun searchTokens(text: String): List<String> {
    val raw = normalizeSearchText(text)
        .split(Regex("[^a-z0-9]+"))
        .filter { it.isNotBlank() }
    val meaningful = raw.filterNot { it in SEARCH_STOP_WORDS }
    return meaningful.ifEmpty { raw }
}

/** Canción y artista deducidos del título y el canal de YouTube o Spotify. */
data class LinkIdentity(
    val songTitle: String,
    val artist: String?,
    val artistTokens: Set<String>,
)

/**
 * Separa una canción y su artista a partir del título del vídeo. En títulos
 * como «Grupo Frontera x Ke Personajes - OJITOS ROJOS» la canción es lo que
 * está a la derecha y los artistas lo que está a la izquierda.
 */
fun linkIdentity(rawTitle: String, rawArtist: String?): LinkIdentity {
    val title = cleanSongTitle(rawTitle)
    val author = rawArtist?.let(::cleanArtistName)?.takeIf { it.isNotBlank() }
    val parts = title.split(Regex("\\s+[-–—]\\s+"))

    var songTitle = title
    var artistSide: String? = null
    if (parts.size >= 2) {
        val left = parts.first().trim()
        val right = parts.drop(1).joinToString(" - ").trim()
        val authorNorm = author?.let(::normalizeSearchText).orEmpty()
        val leftNorm = normalizeSearchText(left)
        val rightNorm = normalizeSearchText(right)
        when {
            authorNorm.isNotEmpty() && rightNorm.contains(authorNorm) -> {
                songTitle = left
                artistSide = right
            }
            authorNorm.isNotEmpty() && leftNorm.contains(authorNorm) -> {
                songTitle = right
                artistSide = left
            }
            else -> {
                songTitle = right
                artistSide = left
            }
        }
    }

    val tokens = linkedSetOf<String>()
    if (artistSide != null) tokens += searchTokens(artistSide)
    if (author != null) tokens += searchTokens(author)

    return LinkIdentity(
        songTitle = songTitle.ifBlank { title },
        artist = artistSide?.takeIf { it.isNotBlank() } ?: author,
        artistTokens = tokens,
    )
}

/**
 * Deja solo las versiones que corresponden a la canción y al artista pedidos.
 * Evita enseñar otra canción distinta que solo comparte el título (por ejemplo,
 * «Ojitos Rojos» de Estopa cuando el enlace es de Grupo Frontera).
 */
fun filterResultsForIdentity(
    results: List<SongSearchResult>,
    songTitle: String?,
    artistTokens: Set<String>,
): List<SongSearchResult> {
    if (results.isEmpty()) return results
    val expectedSong = songTitle?.let(::searchTokens).orEmpty()
    if (expectedSong.isEmpty() && artistTokens.isEmpty()) return results

    return results.filter { result ->
        val songOk = expectedSong.isEmpty() || run {
            val actual = searchTokens(result.song)
            actual.isNotEmpty() && expectedSong.all { it in actual }
        }
        val artistOk = artistTokens.isEmpty() ||
            searchTokens(result.artist).any { it in artistTokens }
        songOk && artistOk
    }
}
