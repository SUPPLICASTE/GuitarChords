package com.supplicaste.guitarchords.music

enum class SheetLineKind { SECTION, CHORDS, LYRICS, EMPTY }

data class SheetLine(val text: String, val kind: SheetLineKind)

private val SECTION_REGEX = Regex("^\\[(.+)]$")
private val REPEAT_TOKENS = setOf("x2", "x3", "x4", "x5", "x6", "|", "||", "%", "(x2)", "(x3)", "(x4)")

private fun cleanTags(line: String): String = line
    .replace("[ch]", "")
    .replace("[/ch]", "")
    .replace("[tab]", "")
    .replace("[/tab]", "")
    .replace("\r", "")

/**
 * Convierte el texto de la API en líneas tipadas: secciones, acordes, letra y líneas vacías.
 */
fun parseSheet(raw: String): List<SheetLine> {
    if (raw.isBlank()) return emptyList()
    val result = mutableListOf<SheetLine>()

    for (rawLine in raw.split("\n")) {
        val line = cleanTags(rawLine)
        val trimmed = line.trim()
        when {
            trimmed.isEmpty() -> result += SheetLine("", SheetLineKind.EMPTY)
            SECTION_REGEX.matches(trimmed) -> {
                val section = SECTION_REGEX.find(trimmed)?.groupValues?.get(1)?.trim().orEmpty()
                result += SheetLine(section, SheetLineKind.SECTION)
            }
            else -> {
                val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
                val chordTokens = tokens.filter { isChordToken(it) || it in REPEAT_TOKENS }
                val isChordLine = tokens.isNotEmpty() && chordTokens.size == tokens.size &&
                    tokens.any { isChordToken(it) }
                result += SheetLine(
                    text = trimmed,
                    kind = if (isChordLine) SheetLineKind.CHORDS else SheetLineKind.LYRICS,
                )
            }
        }
    }
    return result
}

/** Acordes únicos en orden de aparición dentro de la hoja. */
fun extractChords(sheet: List<SheetLine>): List<String> {
    val seen = mutableSetOf<String>()
    val chords = mutableListOf<String>()
    for (line in sheet) {
        if (line.kind != SheetLineKind.CHORDS) continue
        for (token in line.text.split(Regex("\\s+"))) {
            val clean = token.trim().trimEnd(',', '.', ':', ';', '|')
            if (!isChordToken(clean)) continue
            val parsed = parseChordName(clean) ?: continue
            val canonical = canonicalChordName(clean) ?: continue
            if (seen.add(canonical)) chords += pitchClassName(parsed.root) + parsed.suffix
        }
    }
    return chords
}

/** Plan completo de la canción: tonalidad, cejilla, afinación y acordes resultantes. */
fun buildSongPlan(
    chordNames: List<String>,
    instrument: Instrument = Instrument.GUITAR,
): SongPlan {
    val unique = chordNames.distinct().take(24)
    val key = detectKey(unique)
    val capo = suggestCapo(unique, key, instrument)
    val tuning = tuningAdvice(key, capo, instrument)
    return SongPlan(
        key = key,
        capo = capo,
        tuning = tuning,
        originalChords = unique,
        playChords = capo.chords,
        instrument = instrument,
    )
}
