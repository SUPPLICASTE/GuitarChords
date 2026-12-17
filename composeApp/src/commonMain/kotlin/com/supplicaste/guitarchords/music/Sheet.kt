package com.supplicaste.guitarchords.music

enum class SheetLineKind { SECTION, CHORDS, LYRICS, EMPTY }

data class SheetLine(val text: String, val kind: SheetLineKind)

private val SECTION_REGEX = Regex("^\\[(.+)]$")
private val REPEAT_TOKENS: Set<String> = buildSet {
    add("|")
    add("||")
    add("%")
    for (times in 2..9) {
        add("x$times")
        add("X$times")
        add("(${times}x)")
        add("(${times}X)")
        add("(x$times)")
        add("(X$times)")
    }
}

internal fun isChordOrRepeatToken(token: String): Boolean =
    isChordToken(token) || token in REPEAT_TOKENS

/**
 * Notación latina que usan muchas hojas en español: DO, REm, SOL#.
 * Se convierte a la notación inglesa que entiende el resto de la app.
 */
private val LATIN_ROOTS = listOf(
    "SOL" to "G",
    "DO" to "C",
    "RE" to "D",
    "MI" to "E",
    "FA" to "F",
    "LA" to "A",
    "SI" to "B",
)

/** Letras que pueden aparecer en la parte de cualidad de un acorde (m, maj, sus, add…). */
private val SUFFIX_CHARS = "mindaugsjalt°ºø+-#b()/".toSet()

private val TOKEN_REGEX = Regex("[^\\s]+")

private fun isBareLatinNote(token: String): Boolean =
    LATIN_ROOTS.any { it.first == token }

private fun convertLatinPart(part: String, allowSuffix: Boolean): String? {
    val root = LATIN_ROOTS.firstOrNull { part.startsWith(it.first) } ?: return null
    var rest = part.substring(root.first.length)
    var accidental = ""
    if (rest.startsWith("#") || rest.startsWith("b")) {
        accidental = rest.substring(0, 1)
        rest = rest.substring(1)
    }
    if (rest.isNotEmpty()) {
        if (!allowSuffix) return null
        if (!CHORD_SUFFIX_START.containsMatchIn(rest.lowercase())) return null
        if (!rest.all { ch -> ch.isDigit() || ch.lowercaseChar() in SUFFIX_CHARS }) return null
    }
    return root.second + accidental + rest
}

/**
 * Convierte un acorde latino (DO, REm, SOL#7, DO/MI) a notación inglesa.
 * Devuelve null si el acorde ya está en notación inglesa o no es un acorde.
 */
fun latinChordToEnglish(token: String): String? {
    val core = token.trimEnd(',', ';', '.', ':', '|')
    val tail = token.substring(core.length)
    if (core.isEmpty()) return null
    // Un acorde inglés correcto no se toca: «Fadd9» no debe volverse «Fdd9».
    if (isChordToken(core)) return null
    val slash = core.indexOf('/')
    val base = if (slash >= 0) core.substring(0, slash) else core
    val bass = if (slash >= 0) core.substring(slash + 1) else null
    if (bass != null && bass.isEmpty()) return null
    val englishBase = convertLatinPart(base, allowSuffix = true) ?: return null
    val englishBass = if (bass == null) {
        null
    } else {
        convertLatinPart(bass, allowSuffix = false) ?: return null
    }
    return (if (englishBass == null) englishBase else "$englishBase/$englishBass") + tail
}

/**
 * Devuelve la línea con los acordes latinos pasados a notación inglesa, o null si
 * la línea no es una línea de acordes (por ejemplo, si es letra).
 */
private fun convertLatinChordLine(line: String): String? {
    val tokens = line.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (tokens.isEmpty()) return null
    val resolved = tokens.map { latinChordToEnglish(it) ?: it }
    if (resolved == tokens) return null
    // «LA LA LA» es letra, no acordes: una nota suelta y repetida no basta.
    if (tokens.all { isBareLatinNote(it) } && (tokens.size < 2 || tokens.distinct().size < 2)) {
        return null
    }
    if (!resolved.all { isChordToken(it) || it in REPEAT_TOKENS }) return null
    if (!resolved.any { isChordToken(it) }) return null
    // Se rellena con espacios para que los acordes sigan alineados con la letra.
    return TOKEN_REGEX.replace(line) { match ->
        val original = match.value
        latinChordToEnglish(original)?.padEnd(original.length) ?: original
    }.trimEnd()
}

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
                val latinLine = convertLatinChordLine(trimmed)
                val checked = latinLine ?: trimmed
                val tokens = checked.split(Regex("\\s+")).filter { it.isNotBlank() }
                val chordTokens = tokens.filter { isChordToken(it) || it in REPEAT_TOKENS }
                val isChordLine = tokens.isNotEmpty() && chordTokens.size == tokens.size &&
                    tokens.any { isChordToken(it) }
                result += SheetLine(
                    text = if (isChordLine) checked else trimmed,
                    kind = if (isChordLine) SheetLineKind.CHORDS else SheetLineKind.LYRICS,
                )
            }
        }
    }
    return result
}

/** Acordes únicos en orden de aparición dentro de la hoja. */
fun extractChords(sheet: List<SheetLine>, preferFlat: Boolean = false): List<String> {
    val seen = mutableSetOf<String>()
    val chords = mutableListOf<String>()
    for (line in sheet) {
        if (line.kind != SheetLineKind.CHORDS) continue
        for (token in line.text.split(Regex("\\s+"))) {
            val clean = token.trim().trimEnd(',', '.', ':', ';', '|')
            if (!isChordToken(clean)) continue
            val parsed = parseChordName(clean) ?: continue
            val canonical = canonicalChordName(clean) ?: continue
            if (seen.add(canonical)) chords += pitchClassName(parsed.root, preferFlat) + parsed.suffix
        }
    }
    return chords
}

/** ¿La hoja escribe los acordes con bemoles? Así se mantiene la misma notación al transponer. */
fun prefersFlatNotation(lines: List<SheetLine>): Boolean {
    var flats = 0
    var sharps = 0
    for (line in lines) {
        if (line.kind != SheetLineKind.CHORDS) continue
        for (token in line.text.split(Regex("\\s+"))) {
            val clean = token.trim().trimEnd(',', '.', ':', ';', '|')
            if (!isChordToken(clean)) continue
            if (clean.contains('b')) flats++
            if (clean.contains('#')) sharps++
        }
    }
    return flats > sharps
}

/**
 * Transpone solo las líneas de acordes; la letra y las secciones quedan intactas.
 */
fun transposeSheetLines(
    lines: List<SheetLine>,
    semitones: Int,
    preferFlat: Boolean = false,
): List<SheetLine> {
    if (semitones == 0 || lines.isEmpty()) return lines
    return lines.map { line ->
        if (line.kind != SheetLineKind.CHORDS) {
            line
        } else {
            line.copy(text = transposeChordLine(line.text, semitones, preferFlat))
        }
    }
}

private fun transposeChordLine(line: String, semitones: Int, preferFlat: Boolean): String =
    Regex("[^\\s]+").replace(line) { match ->
        val token = match.value
        val core = token.trimEnd(',', ';', '.', ':', '|')
        val tail = token.substring(core.length)
        when {
            core.isEmpty() || !isChordToken(core) -> token
            else -> transposeChord(core, semitones, preferFlat) + tail
        }
    }

/** Plan completo de la canción: tonalidad, cejilla, afinación y acordes resultantes. */
fun buildSongPlan(
    chordNames: List<String>,
    instrument: Instrument = Instrument.GUITAR,
    capoFret: Int? = null,
): SongPlan {
    val unique = chordNames.distinct().take(24)
    val key = detectKey(unique)
    val capo = if (capoFret == null) {
        suggestCapo(unique, key, instrument)
    } else {
        manualCapo(unique, key, capoFret.coerceIn(0, 7), instrument)
    }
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

/**
 * Cejilla elegida a mano: los acordes que se tocan bajan tantos semitonos como
 * trastes tenga la cejilla, para que suenen en el tono de la hoja.
 */
fun manualCapo(
    chordNames: List<String>,
    key: KeyGuess?,
    fret: Int,
    instrument: Instrument = Instrument.GUITAR,
): CapoSuggestion {
    val unique = chordNames.distinct()
    val chords = unique.map { transposeChord(it, -fret, preferFlat = false) }
    val barres = capoScore(unique, key, fret, instrument).second
    val playKey = key?.let {
        val pc = ((it.tonic - fret) % 12 + 12) % 12
        pitchClassName(pc, false) + if (it.minor) " menor" else " mayor"
    } ?: "sin determinar"
    val explanation = when {
        fret == 0 -> "Sin cejilla: tocas los acordes tal como suenan."
        barres == 0 ->
            "Cejilla en el traste $fret y toca como en $playKey. Así evitas cejillas."
        else ->
            "Cejilla en el traste $fret y toca como en $playKey. Quedan $barres acordes con cejilla."
    }
    return CapoSuggestion(fret, playKey, chords, barres, explanation)
}
