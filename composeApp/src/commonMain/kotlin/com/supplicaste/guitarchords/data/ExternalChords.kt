package com.supplicaste.guitarchords.data

import com.supplicaste.guitarchords.music.extractChords
import com.supplicaste.guitarchords.music.isChordOrRepeatToken
import com.supplicaste.guitarchords.music.isChordToken
import com.supplicaste.guitarchords.music.parseSheet
import com.supplicaste.guitarchords.music.prefersFlatNotation

/**
 * Fuentes de acordes adicionales. free-chords.com sigue siendo la primera
 * opción; si no tiene la canción se prueba con LaCuerda.net, AcordesWeb y,
 * para enlaces de YouTube, con ChordU (que trabaja a partir del vídeo).
 */

const val SOURCE_FREE_CHORDS = "free-chords"
const val SOURCE_LACUERDA = "lacuerda.net"
const val SOURCE_ACORDESWEB = "acordesweb.com"
const val SOURCE_CHORDU = "chordu.com"
const val SOURCE_GUITARETAB = "guitaretab.com"
const val SOURCE_MANUAL = "manual"

internal const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/120 Safari/537.36"

internal const val LACUERDA_BASE = "https://acordes.lacuerda.net"
internal const val ACORDESWEB_BASE = "https://acordesweb.com"
internal const val CHORDU_BASE = "https://chordu.com"
internal const val GUITARETAB_BASE = "https://www.guitaretab.com"

fun sourceDisplayName(source: String): String = when {
    source == SOURCE_MANUAL || source.equals("manual", ignoreCase = true) -> "Hoja manual"
    source.contains("guitaretab", ignoreCase = true) -> "GuitareTab"
    source.contains("lacuerda", ignoreCase = true) -> "LaCuerda.net"
    source.contains("acordesweb", ignoreCase = true) -> "AcordesWeb"
    source.contains("chordu", ignoreCase = true) -> "ChordU"
    else -> "free-chords.com"
}

/** Clave estable de una canción, aunque cambie la fuente. */
fun songResultKey(source: String, tabId: Long, url: String): String {
    val cleanSource = source.ifBlank { SOURCE_FREE_CHORDS }
    return when {
        cleanSource == SOURCE_FREE_CHORDS || cleanSource == "free-chords.com" ->
            "$SOURCE_FREE_CHORDS:$tabId"
        url.isNotBlank() -> "$cleanSource:${url.trim()}"
        else -> "$cleanSource:$tabId"
    }
}

fun songResultKey(result: SongSearchResult): String =
    songResultKey(result.source, result.tabId, result.url)

internal fun canonicalChordUUrl(videoId: String): String =
    "$CHORDU_BASE/chords-tabs-x--id_$videoId"

private val NAMED_ENTITIES = mapOf(
    "nbsp" to " ",
    "amp" to "&",
    "quot" to "\"",
    "apos" to "'",
    "lt" to "<",
    "gt" to ">",
    "aacute" to "á",
    "eacute" to "é",
    "iacute" to "í",
    "oacute" to "ó",
    "uacute" to "ú",
    "ntilde" to "ñ",
    "uuml" to "ü",
    "auml" to "ä",
    "euml" to "ë",
    "iuml" to "ï",
    "ouml" to "ö",
    "iexcl" to "¡",
    "iquest" to "¿",
    "ordf" to "ª",
    "ordm" to "º",
    "laquo" to "«",
    "raquo" to "»",
    "hellip" to "…",
    "ndash" to "–",
    "mdash" to "—",
    "middot" to "·",
    "copy" to "©",
    "ldquo" to "“",
    "rdquo" to "”",
    "lsquo" to "‘",
    "rsquo" to "’",
)

private val ENTITY_REGEX = Regex("&(?:#x([0-9A-Fa-f]+)|#([0-9]+)|([A-Za-z][A-Za-z0-9]+));")

internal fun decodeHtmlEntities(text: String): String {
    if ('&' !in text) return text
    return ENTITY_REGEX.replace(text) { match ->
        val hex = match.groupValues[1]
        val decimal = match.groupValues[2]
        val name = match.groupValues[3]
        when {
            hex.isNotEmpty() -> hex.toIntOrNull(16)?.toChar()?.toString() ?: match.value
            decimal.isNotEmpty() -> decimal.toIntOrNull()?.toChar()?.toString() ?: match.value
            else -> NAMED_ENTITIES[name.lowercase()] ?: match.value
        }
    }
}

/** Convierte HTML sencillo (LaCuerda, AcordesWeb, ChordU) en texto plano. */
internal fun htmlToText(html: String): String {
    var text = html.replace(Regex("(?i)<br\\s*/?>"), "\n")
    text = text.replace(Regex("(?is)<div[^>]*>\\s*</div>"), "")
    text = text.replace(Regex("(?is)<[^>]+>"), "")
    text = decodeHtmlEntities(text).replace('\u00A0', ' ')
    return text.replace("\r\n", "\n").replace('\r', '\n')
}

private fun cleanText(html: String): String = htmlToText(html)
    .replace(Regex("\\s+"), " ")
    .trim()

private fun normalizeSheet(text: String): String = text
    .replace("\r\n", "\n")
    .replace('\r', '\n')
    .lines()
    .joinToString("\n") { it.trimEnd() }
    .replace(Regex("\n{3,}"), "\n\n")
    .trim('\n')

internal fun slugifyLaCuerda(text: String): String =
    normalizeSearchText(decodeHtmlEntities(text))
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')

private fun prettySlug(slug: String): String = slug
    .replace('_', ' ')
    .split(' ')
    .filter { it.isNotBlank() }
    .joinToString(" ") { it.replaceFirstChar { char -> char.uppercaseChar() } }

private fun extractJsArray(body: String, name: String): List<String> {
    val raw = Regex("(?is)var\\s+$name\\s*=\\s*\\[(.*?)]").find(body)
        ?.groupValues?.get(1) ?: return emptyList()
    return Regex("'([^']*)'|\"([^\"]*)\"").findAll(raw)
        .map { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        .toList()
}

private fun chooseLaCuerdaSongSlug(songName: String, fns: List<String>): String {
    val slug = slugifyLaCuerda(songName)
    if (slug.isBlank()) return ""
    return fns.firstOrNull { it == slug }
        ?: fns.firstOrNull { slugifyLaCuerda(it.replace('_', ' ')) == slug }
        ?: slug
}

private fun isLaCuerdaSongHref(href: String): Boolean {
    val value = href.trim()
    return value.isNotEmpty() &&
        !value.startsWith("http", ignoreCase = true) &&
        !value.startsWith("javascript", ignoreCase = true) &&
        !value.startsWith("#") &&
        !value.startsWith("/") &&
        !value.contains("?") &&
        !value.contains(":") &&
        value != "." && value != ".."
}

private fun laCuerdaResult(
    artist: String,
    artistSlug: String,
    song: String,
    songSlug: String,
): SongSearchResult {
    val url = "$LACUERDA_BASE/$artistSlug/$songSlug.shtml"
    return SongSearchResult(
        tabId = 0,
        song = song,
        artist = artist,
        contentType = "chord",
        tabType = "Acordes",
        url = url,
        source = SOURCE_LACUERDA,
    )
}

/**
 * Decodifica la búsqueda de LaCuerda. La página puede ser una lista de
 * resultados o la ficha de un artista cuando la búsqueda coincide exactamente.
 */
internal fun parseLaCuerdaSearch(body: String): List<SongSearchResult> {
    val results = linkedMapOf<String, SongSearchResult>()

    val artistPageName = Regex("(?i)\\bbName\\s*=\\s*'([^']*)'")
        .find(body)
        ?.groupValues?.get(1)
        ?.let(::cleanText)
        ?.takeIf { it.isNotBlank() }

    if (artistPageName != null && body.contains("b_main")) {
        val artistSlug = slugifyLaCuerda(artistPageName)
        val list = Regex("(?is)<ul[^>]*class=['\"]?b_main['\"]?[^>]*>(.*?)</ul>")
            .find(body)?.groupValues?.get(1) ?: body
        val linkRegex = Regex("(?is)<li[^>]*>\\s*<a\\s+href=['\"]([^'\"]+)['\"][^>]*>(.*?)</a>")
        for (match in linkRegex.findAll(list)) {
            val href = decodeHtmlEntities(match.groupValues[1]).trim()
            if (!isLaCuerdaSongHref(href)) continue
            val song = cleanText(match.groupValues[2].replace(Regex("(?is)<em[^>]*>.*?</em>"), " "))
            if (song.isBlank()) continue
            val songSlug = href.removeSuffix(".shtml").trim('/')
            if (songSlug.isBlank()) continue
            val result = laCuerdaResult(artistPageName, artistSlug, song, songSlug)
            results[result.url] = result
        }
        if (results.isNotEmpty()) return results.values.toList()
    }

    val table = Regex("(?is)<table[^>]*id=['\"]?s_main['\"]?[^>]*>(.*?)</table>")
        .find(body)?.groupValues?.get(1)
    val fns = extractJsArray(body, "fns")

    if (table != null) {
        val rows = Regex("(?is)<tr[^>]*>(.*?)</tr>").findAll(table)
        for (row in rows) {
            val rowHtml = row.groupValues[1]
            val artistMatch = Regex(
                "(?is)<td[^>]*>\\s*<a\\s+[^>]*href=['\"]/?([^/'\"]+)/?['\"][^>]*>(.*?)</a>",
            ).find(rowHtml) ?: continue
            val artistSlug = artistMatch.groupValues[1].trim()
            val artist = cleanText(artistMatch.groupValues[2])
            if (artistSlug.isBlank() || artist.isBlank()) continue

            val songMatches = Regex("(?is)<li[^>]*>\\s*<a\\s+[^>]*>(.*?)</a>")
                .findAll(rowHtml)
            for (songMatch in songMatches) {
                val song = cleanText(songMatch.groupValues[1])
                if (song.isBlank()) continue
                val songSlug = chooseLaCuerdaSongSlug(song, fns)
                if (songSlug.isBlank()) continue
                val result = laCuerdaResult(artist, artistSlug, song, songSlug)
                results[result.url] = result
            }
        }
    }

    if (results.isEmpty()) {
        val hds = extractJsArray(body, "hds")
        for ((index, artistSlug) in hds.withIndex()) {
            val songSlug = fns.getOrNull(index) ?: continue
            if (artistSlug.isBlank() || songSlug.isBlank()) continue
            val result = laCuerdaResult(
                artist = prettySlug(artistSlug),
                artistSlug = artistSlug,
                song = prettySlug(songSlug),
                songSlug = songSlug,
            )
            results[result.url] = result
        }
    }

    return results.values.toList()
}

/** Extrae la hoja de LaCuerda y convierte las etiquetas <A> en acordes. */
internal fun parseLaCuerdaSheet(
    html: String,
    url: String,
    fallbackSong: String = "",
    fallbackArtist: String = "",
): ChordSheet {
    val pre = Regex("(?is)<div[^>]*id=['\"]?t_body['\"]?[^>]*>\\s*<pre[^>]*>(.*?)</pre>")
        .find(html)?.groupValues?.get(1)
        ?: Regex("(?is)<pre[^>]*>(.*?)</pre>").find(html)?.groupValues?.get(1)
        ?: ""
    val content = normalizeSheet(htmlToText(pre))

    val title = Regex("(?is)<h1[^>]*>(.*?)</h1>").find(html)
        ?.groupValues?.get(1)?.let(::cleanText)
        ?.takeIf { it.isNotBlank() }
    val artist = Regex("(?is)<h2[^>]*>(.*?)</h2>").find(html)
        ?.groupValues?.get(1)?.let(::cleanText)
        ?.takeIf { it.isNotBlank() }

    val lines = parseSheet(content)
    val chords = extractChords(lines, prefersFlatNotation(lines))
    return ChordSheet(
        tabId = 0,
        song = title ?: fallbackSong,
        artist = artist ?: fallbackArtist,
        content = content,
        plainText = content,
        chords = chords,
        url = url,
        source = SOURCE_LACUERDA,
    )
}

internal fun parseAcordesWebSearch(body: String): List<SongSearchResult> {
    val results = linkedMapOf<String, SongSearchResult>()
    val anchorRegex = Regex("(?is)<a\\s+([^>]*)>(.*?)</a>")
    for (match in anchorRegex.findAll(body)) {
        val attrs = match.groupValues[1]
        val href = Regex("(?i)href=['\"]([^'\"]+)['\"]").find(attrs)
            ?.groupValues?.get(1)?.let(::decodeHtmlEntities)?.trim()
            ?: continue
        if (!href.contains("/cancion/")) continue
        val classes = Regex("(?i)class=['\"]([^'\"]*)['\"]").find(attrs)
            ?.groupValues?.get(1).orEmpty()
        if (!classes.contains("card")) continue

        val inner = match.groupValues[2]
        val divs = Regex("(?is)<div[^>]*>(.*?)</div>").findAll(inner)
            .map { cleanText(it.groupValues[1]) }
            .filter { it.isNotBlank() }
            .toList()
        if (divs.size < 2) continue
        val song = divs[0]
        val artist = divs[1]
        results[href] = SongSearchResult(
            tabId = 0,
            song = song,
            artist = artist,
            contentType = "chord",
            tabType = "Acordes",
            url = href,
            source = SOURCE_ACORDESWEB,
        )
    }
    return results.values.toList()
}

internal fun parseAcordesWebSheet(
    html: String,
    url: String,
    fallbackSong: String = "",
    fallbackArtist: String = "",
): ChordSheet {
    val pre = Regex("(?is)<pre[^>]*id=['\"]?chordsPre['\"]?[^>]*>(.*?)</pre>")
        .find(html)?.groupValues?.get(1)
        ?: Regex("(?is)<pre[^>]*>(.*?)</pre>").find(html)?.groupValues?.get(1)
        ?: ""
    val content = normalizeSheet(htmlToText(pre))

    val title = Regex("(?is)<title>(.*?)</title>").find(html)
        ?.groupValues?.get(1)?.let(::cleanText)
    val titleParts = title
        ?.substringBefore(" | AcordesWeb")
        ?.substringBefore(": Acordes")
        ?.split(" - ", limit = 2)
    val song = fallbackSong.ifBlank { titleParts?.getOrNull(0).orEmpty().trim() }
    val artist = fallbackArtist.ifBlank { titleParts?.getOrNull(1).orEmpty().trim() }

    val lines = parseSheet(content)
    val chords = extractChords(lines, prefersFlatNotation(lines))
    return ChordSheet(
        tabId = 0,
        song = song,
        artist = artist,
        content = content,
        plainText = content,
        chords = chords,
        url = url,
        source = SOURCE_ACORDESWEB,
    )
}

private fun cleanGuitareTabTitle(raw: String): String {
    var title = raw.replace(Regex("(?i)\\s*\\(ver\\s+\\d+\\)"), " ")
    val suffixes = listOf(
        "chords", "chord", "tabs", "tab", "acoustic", "guitar", "ukulele", "uke",
        "bass", "drums", "drum", "easy", "simple", "full", "version", "ver",
    )
    var changed = true
    while (changed) {
        changed = false
        title = title.trim().trimEnd('-', '–', '—', '|', ',', '.').trim()
        for (suffix in suffixes) {
            val regex = Regex("(?i)(?:\\s+|^)${Regex.escape(suffix)}$")
            if (regex.containsMatchIn(title)) {
                title = regex.replace(title, "").trim()
                changed = true
            }
        }
    }
    return title.replace(Regex("\\s+"), " ").trim()
}

private fun guitareTabResultType(rawTitle: String, href: String): Int {
    val value = "$rawTitle $href".lowercase()
    return when {
        "drum" in value -> 3
        "chord" in value -> 0
        "bass" in value -> 2
        else -> 1
    }
}

/**
 * Decodifica la búsqueda de GuitareTab. Las filas `gt-list__row` traen el
 * artista (enlace secundario) y la canción (enlace primario).
 */
internal fun parseGuitareTabSearch(body: String): List<SongSearchResult> {
    val results = linkedMapOf<String, SongSearchResult>()
    val rowMarker = Regex(
        "(?i)<div[^>]*class=['\"][^'\"]*\\bgt-list__row\\b[^'\"]*['\"][^>]*>",
    )
    val rowChunks = body.split(rowMarker).drop(1)
    for (chunk in rowChunks) {
        val primary = Regex(
            "(?is)<a\\s+[^>]*href=['\"]([^'\"]+)['\"][^>]*class=['\"][^'\"]*gt-link--primary[^'\"]*['\"][^>]*>(.*?)</a>",
        ).find(chunk) ?: Regex(
            "(?is)<a\\s+[^>]*class=['\"][^'\"]*gt-link--primary[^'\"]*['\"][^>]*href=['\"]([^'\"]+)['\"][^>]*>(.*?)</a>",
        ).find(chunk) ?: continue
        val href = decodeHtmlEntities(primary.groupValues[1]).trim()
        if (href.isBlank() || href.startsWith("javascript", ignoreCase = true)) continue
        val rawTitle = cleanText(primary.groupValues[2])
        if (rawTitle.isBlank()) continue
        val secondary = Regex(
            "(?is)<a\\s+[^>]*class=['\"][^'\"]*gt-link--secondary[^'\"]*['\"][^>]*>(.*?)</a>",
        ).find(chunk) ?: Regex(
            "(?is)<a\\s+[^>]*href=['\"][^'\"]*/[^'\"]*/?['\"][^>]*>(.*?)</a>",
        ).find(chunk)
        val artist = secondary?.groupValues?.get(1)?.let(::cleanText).orEmpty()
        val url = if (href.startsWith("http", ignoreCase = true)) href else "$GUITARETAB_BASE$href"
        val title = cleanGuitareTabTitle(rawTitle).ifBlank { rawTitle }
        val sortedType = guitareTabResultType(rawTitle, href)
        val cleanedArtist = cleanGuitareTabTitle(artist).ifBlank { artist }
        results[url] = SongSearchResult(
            tabId = 0,
            song = title,
            artist = cleanedArtist,
            contentType = "chord",
            tabType = "Acordes",
            url = url,
            source = SOURCE_GUITARETAB,
            rating = when (sortedType) {
                0 -> 3.0
                1 -> 2.0
                2 -> 1.0
                else -> 0.0
            },
        )
    }
    return results.values.sortedByDescending { it.rating }
}

/**
 * Convierte el HTML de la hoja de GuitareTab en texto plano. Cada fila
 * `js-tab-row` va en su propia línea: las filas de acordes quedan encima de
 * su letra y el resto (intro, notas) se conserva tal cual.
 */
internal fun guitareTabSheetText(preHtml: String): String {
    var text = preHtml
    text = text.replace(Regex("(?is)<div[^>]*class=['\"][^'\"]*js-text-tab[^'\"]*['\"][^>]*>"), "\n")
    text = text.replace(Regex("(?is)</div>"), "\n")
    text = text.replace(Regex("(?is)<span[^>]*class=['\"][^'\"]*js-tab-row[^'\"]*['\"][^>]*>"), "\n")
    text = text.replace(Regex("(?is)</span>"), "")
    text = htmlToText(text)
    return normalizeSheet(text)
}

private val GUITARETAB_SECTION_CHORD = Regex(
    "(?i)^((?:intro|verse|pre[ -]?chorus|chorus|bridge|solo|outro|interlude|" +
        "instrumental|hook|tag|riff|break)(?:\\s+\\d+)?)\\s*:\\s*(.+)$",
)

/**
 * En GuitareTab el inicio de estrofa suele venir como «Intro: Em7 G … (4x)».
 * Se separa en sección y línea de acordes para que la app los reconozca.
 */
private fun cleanGuitareTabSections(text: String): String {
    val result = mutableListOf<String>()
    for (raw in text.lines()) {
        val line = raw.trim()
        val section = GUITARETAB_SECTION_CHORD.matchEntire(line)
        if (section != null) {
            val label = section.groupValues[1]
            val rest = section.groupValues[2].trim()
            val tokens = rest.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val chordCount = tokens.count { token ->
                isChordOrRepeatToken(token.trimEnd(',', '.', ':', ';', '|'))
            }
            if (chordCount > 0 && chordCount == tokens.size) {
                result += "[$label]"
                result += rest
                continue
            }
        }
        val isSeparator = line.isNotEmpty() && line.all { it == '-' || it == '=' || it == '_' }
        if (!isSeparator) result += raw.trimEnd()
    }
    return normalizeSheet(result.joinToString("\n"))
}

internal fun parseGuitareTabSheet(
    html: String,
    url: String,
    fallbackSong: String = "",
    fallbackArtist: String = "",
): ChordSheet {
    val pre = Regex("(?is)<pre[^>]*class=['\"][^'\"]*js-tab-fit-to-screen[^'\"]*['\"][^>]*>(.*?)</pre>")
        .find(html)?.groupValues?.get(1)
        ?: Regex("(?is)<pre[^>]*>(.*?)</pre>").find(html)?.groupValues?.get(1)
        ?: ""
    val content = cleanGuitareTabSections(guitareTabSheetText(pre))

    val hero = Regex("(?is)<h1[^>]*class=['\"][^'\"]*gt-hero__title[^'\"]*['\"][^>]*>(.*?)</h1>")
        .find(html)?.groupValues?.get(1)
        ?.let(::cleanText)
    val heroParts = hero?.split(Regex("\\s*[–—]\\s*|\\s+[-]\\s+"), limit = 2)
    val fromHeroArtist = heroParts?.getOrNull(0)?.trim().orEmpty()
    val fromHeroSong = heroParts?.getOrNull(1)?.let(::cleanGuitareTabTitle).orEmpty()
    val pageTitle = Regex("(?is)<title>(.*?)</title>").find(html)
        ?.groupValues?.get(1)?.let(::cleanText)
        ?.substringBefore(" @ ")
        .orEmpty()
    val pageArtistMatch = Regex("(?i)\\s+by\\s+(.+?)\\s+for\\s").find(pageTitle)
    val fromPageArtist = pageArtistMatch?.groupValues?.get(1)?.trim().orEmpty()
    var pageSong = pageTitle
    Regex("(?i)\\s+(?:with\\s+lyrics\\s+by|by)\\s+").find(pageTitle)?.let { match ->
        pageSong = pageTitle.substring(0, match.range.first)
    }
    val fromPageSong = cleanGuitareTabTitle(pageSong)

    val song = fallbackSong.ifBlank { fromHeroSong }.ifBlank { fromPageSong }
    val artist = fallbackArtist.ifBlank { fromHeroArtist }.ifBlank { fromPageArtist }

    val lines = parseSheet(content)
    val chords = extractChords(lines, prefersFlatNotation(lines))
    return ChordSheet(
        tabId = 0,
        song = song,
        artist = artist,
        content = content,
        plainText = content,
        chords = chords,
        url = url,
        source = SOURCE_GUITARETAB,
    )
}

internal fun parseChordUSearch(body: String): List<SongSearchResult> {
    val results = linkedMapOf<String, SongSearchResult>()
    val tidRegex = Regex("(?is)data-tid=['\"]([A-Za-z0-9_-]{6,})['\"]")
    val matches = tidRegex.findAll(body).toList()
    for ((index, match) in matches.withIndex()) {
        val videoId = match.groupValues[1]
        val start = match.range.first
        val end = if (index + 1 < matches.size) {
            matches[index + 1].range.first
        } else {
            minOf(body.length, start + 5000)
        }
        val chunk = body.substring(start, end)
        val title = Regex(
            "(?is)<span[^>]*class=['\"][^'\"]*style_tname[^'\"]*['\"][^>]*>(.*?)</span>",
        ).find(chunk)?.groupValues?.get(1)?.let(::cleanText)
            ?: Regex("(?is)<img[^>]*alt=['\"]([^'\"]+)['\"]")
                .find(chunk)?.groupValues?.get(1)?.let(::cleanText)
            ?: continue
        if (title.isBlank()) continue
        val identity = linkIdentity(title, null)
        results[videoId] = SongSearchResult(
            tabId = 0,
            song = identity.songTitle.ifBlank { title },
            artist = identity.artist.orEmpty(),
            contentType = "chord",
            tabType = "Chords",
            url = canonicalChordUUrl(videoId),
            source = SOURCE_CHORDU,
        )
    }
    return results.values.toList()
}

internal fun decodeJsonEscapes(value: String): String {
    if ('\\' !in value) return value
    val out = StringBuilder(value.length)
    var index = 0
    while (index < value.length) {
        val char = value[index]
        if (char != '\\' || index + 1 >= value.length) {
            out.append(char)
            index++
            continue
        }
        when (val next = value[index + 1]) {
            'n' -> { out.append('\n'); index += 2 }
            'r' -> { out.append('\r'); index += 2 }
            't' -> { out.append('\t'); index += 2 }
            '"' -> { out.append('"'); index += 2 }
            '\\' -> { out.append('\\'); index += 2 }
            '/' -> { out.append('/'); index += 2 }
            'u' -> {
                if (index + 6 <= value.length) {
                    val code = value.substring(index + 2, index + 6).toIntOrNull(16)
                    if (code != null) {
                        out.append(code.toChar())
                        index += 6
                    } else {
                        out.append(char)
                        index++
                    }
                } else {
                    out.append(char)
                    index++
                }
            }
            else -> { out.append(char); index++ }
        }
    }
    return out.toString()
}

private fun chordUJsonField(html: String, name: String): String? =
    Regex("\"${Regex.escape(name)}\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        .find(html)
        ?.groupValues?.get(1)
        ?.let(::decodeJsonEscapes)
        ?.trim()
        ?.takeIf { it.isNotBlank() }

private fun chordUSheetHtml(html: String): String? {
    val sectionStart = html.indexOf("id=\"lyrics-chords-sheet\"")
        .takeIf { it >= 0 }
        ?: html.indexOf("id='lyrics-chords-sheet'").takeIf { it >= 0 }
    val allStart = if (sectionStart != null) {
        html.indexOf("id=\"allChords\"", sectionStart).takeIf { it >= 0 }
            ?: html.indexOf("id='allChords'", sectionStart).takeIf { it >= 0 }
    } else {
        html.indexOf("id=\"allChords\"").takeIf { it >= 0 }
            ?: html.indexOf("id='allChords'").takeIf { it >= 0 }
    } ?: return null

    val open = html.indexOf('>', allStart)
    if (open < 0) return null
    val close = html.indexOf("</section>", open).takeIf { it > open } ?: html.length
    return html.substring(open + 1, close)
}

/**
 * ChordU entrega los acordes dentro de la letra: «Si [G] de pronto...».
 * Se convierten a una línea de acordes seguida de la letra, que es el formato
 * que entiende el resto de la app.
 */
internal fun convertInlineChordSheet(text: String): String {
    val marker = Regex("\\[([^\\]\\n]+)]")
    val output = mutableListOf<String>()
    for (line in text.replace("\r\n", "\n").replace('\r', '\n').lines()) {
        val matches = marker.findAll(line).toList()
        if (matches.isEmpty()) {
            output += line.replace('_', ' ').trimEnd()
            continue
        }

        val lyric = StringBuilder()
        val chords = StringBuilder()
        var last = 0
        for (match in matches) {
            lyric.append(line.substring(last, match.range.first).replace('_', ' '))
            val chord = match.groupValues[1].trim()
            if (isChordToken(chord)) {
                if (chords.length < lyric.length) {
                    chords.append(" ".repeat(lyric.length - chords.length))
                }
                if (chords.isNotEmpty() && chords.last() != ' ') chords.append(' ')
                chords.append(chord)
            }
            last = match.range.last + 1
        }
        lyric.append(line.substring(last).replace('_', ' '))

        val chordText = chords.toString().trim()
        val lyricText = lyric.toString().replace(Regex("[ \\t]+"), " ").trim()
        if (chordText.isNotBlank()) output += chordText
        if (lyricText.isNotBlank()) output += lyricText
    }
    return normalizeSheet(output.joinToString("\n"))
}

internal fun parseChordUSheet(
    html: String,
    url: String,
    fallbackSong: String = "",
    fallbackArtist: String = "",
): ChordSheet {
    val sheetHtml = chordUSheetHtml(html).orEmpty()
    val content = convertInlineChordSheet(htmlToText(sheetHtml))
    val song = chordUJsonField(html, "mt") ?: fallbackSong
    val artist = chordUJsonField(html, "ma") ?: fallbackArtist
    val lines = parseSheet(content)
    val chords = extractChords(lines, prefersFlatNotation(lines))
    return ChordSheet(
        tabId = 0,
        song = song,
        artist = artist,
        content = content,
        plainText = content,
        chords = chords,
        url = url,
        source = SOURCE_CHORDU,
    )
}
