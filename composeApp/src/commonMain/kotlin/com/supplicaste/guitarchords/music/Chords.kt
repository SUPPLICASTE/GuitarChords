package com.supplicaste.guitarchords.music

enum class ChordQuality { MAJOR, MINOR, DOM7, MIN7, MAJ7, SUS4, SUS2, DIM, AUG, OTHER }

data class ParsedChord(
    val original: String,
    val root: Int,
    val quality: ChordQuality,
    val suffix: String,
    val bass: Int? = null,
)

val SHARP_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
val FLAT_NAMES = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

fun pitchClassName(pc: Int, preferFlat: Boolean = false): String {
    val i = ((pc % 12) + 12) % 12
    return if (preferFlat) FLAT_NAMES[i] else SHARP_NAMES[i]
}

fun parseNoteOnly(text: String): Int? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val letter = t[0].uppercaseChar()
    val base = when (letter) {
        'C' -> 0
        'D' -> 2
        'E' -> 4
        'F' -> 5
        'G' -> 7
        'A' -> 9
        'B' -> 11
        else -> return null
    }
    var value = base
    var i = 1
    while (i < t.length && (t[i] == '#' || t[i] == 'b')) {
        value += if (t[i] == '#') 1 else -1
        i++
    }
    return ((value % 12) + 12) % 12
}

fun parseChordName(raw: String): ParsedChord? {
    val text = raw.trim().removeSuffix("*").trim()
    if (text.isEmpty()) return null
    val slash = text.indexOf('/')
    val bassText = if (slash >= 0) text.substring(slash + 1) else null
    val bass = bassText?.let(::parseNoteOnly)
    // «C6/9» es una tensión, no un acorde con bajo: solo hay bajo si tras la
    // barra viene una nota (C/E, Am7/G).
    val isSlashChord = slash > 0 && bass != null
    val basePart = if (isSlashChord) text.substring(0, slash) else text
    if (basePart.isEmpty()) return null

    val letter = basePart[0].uppercaseChar()
    if (letter !in 'A'..'G') return null
    var value = when (letter) {
        'C' -> 0
        'D' -> 2
        'E' -> 4
        'F' -> 5
        'G' -> 7
        'A' -> 9
        else -> 11
    }
    var i = 1
    while (i < basePart.length && (basePart[i] == '#' || basePart[i] == 'b')) {
        value += if (basePart[i] == '#') 1 else -1
        i++
    }
    value = ((value % 12) + 12) % 12
    val suffix = basePart.substring(i)
    return ParsedChord(
        original = text,
        root = value,
        quality = qualityOf(suffix),
        suffix = suffix,
        bass = if (isSlashChord) bass else null,
    )
}

fun qualityOf(suffix: String): ChordQuality {
    val s = suffix.trim()
    if (s.isEmpty()) return ChordQuality.MAJOR
    // Notación con M mayúscula: CM7, CM9 (maj7), no confundir con Maj7.
    if (s.startsWith("M") && !s.startsWith("Maj")) return ChordQuality.MAJ7
    val lower = s.lowercase()
    return when {
        lower == "m" || lower == "min" || lower == "mi" || lower == "-" -> ChordQuality.MINOR
        lower.startsWith("maj7") || lower.startsWith("maj9") || lower.startsWith("ma7") ||
            lower.startsWith("m7+") || lower.startsWith("δ") -> ChordQuality.MAJ7
        lower.startsWith("m7") || lower.startsWith("min7") || lower.startsWith("mi7") ||
            lower.startsWith("m9") || lower.startsWith("m11") -> ChordQuality.MIN7
        lower.startsWith("m") || lower.startsWith("min") -> ChordQuality.MINOR
        lower.startsWith("sus4") || lower == "sus" -> ChordQuality.SUS4
        lower.startsWith("sus2") -> ChordQuality.SUS2
        lower.startsWith("dim") || lower.startsWith("°") -> ChordQuality.DIM
        lower.startsWith("aug") || lower == "+" -> ChordQuality.AUG
        lower.startsWith("7") && !lower.startsWith("7sus") -> ChordQuality.DOM7
        else -> ChordQuality.OTHER
    }
}

/** Inicio válido de la cualidad de un acorde: m, maj, sus, add, 7… */
internal val CHORD_SUFFIX_START =
    Regex("^(m|maj|min|mi|dim|aug|sus|add|alt|°|º|ø|\\+|\\-|[0-9]|\\(|#|b|/)")

fun isChordToken(token: String): Boolean {
    val t = token.trim().trimEnd(',', '.', '|', ':', ';', '(', ')')
    if (t.isEmpty()) return false
    if (t.equals("N.C.", ignoreCase = true)) return false
    // Los acordes escriben la nota en mayúscula: «Cuidado» o «de» no son acordes.
    if (t[0] !in 'A'..'G') return false
    val parsed = parseChordName(t) ?: return false
    val suffix = parsed.suffix
    if (suffix.isEmpty()) return true
    return CHORD_SUFFIX_START.containsMatchIn(suffix.lowercase())
}

fun transposeChord(name: String, semitones: Int, preferFlat: Boolean = false): String {
    val parsed = parseChordName(name) ?: return name
    val rootPc = ((parsed.root + semitones) % 12 + 12) % 12
    val base = pitchClassName(rootPc, preferFlat) + parsed.suffix
    val bassPc = parsed.bass?.let { ((it + semitones) % 12 + 12) % 12 }
    return if (bassPc != null) "$base/${pitchClassName(bassPc, preferFlat)}" else base
}

/**
 * Familia de un acorde según sus tensiones, para elegir un diagrama.
 *
 * Es más fina que [ChordQuality]: distingue sextas, novenas, semidisminuidos
 * y séptimas con cuarta, que necesitan formas distintas.
 */
enum class ChordFamily {
    MAJOR, MINOR, DOM7, MIN7, MAJ7, SUS4, SUS2,
    DIM, DIM7, HALF_DIM, AUG,
    SIX, MIN6, ADD9, NINTH, MIN9, SIX_NINE, DOM7_SUS4,
}

/** Familia del acorde, mirando el sufijo completo (m7b5, 6/9, 7sus4…). */
fun chordFamily(parsed: ParsedChord): ChordFamily {
    val s = parsed.suffix.lowercase().replace(" ", "").replace("(", "").replace(")", "")
    when {
        s.contains("m7b5") || s.contains("m7-5") || s.contains("min7b5") || s.contains("ø") ->
            return ChordFamily.HALF_DIM
        s.contains("6/9") || s.contains("6add9") || (s.startsWith("6") && s.contains("9")) ->
            return ChordFamily.SIX_NINE
        s.contains("7sus4") || s.contains("7sus") || s.startsWith("7,4") || s.startsWith("74") ->
            return ChordFamily.DOM7_SUS4
        (s.startsWith("dim") || s.startsWith("°") || s.startsWith("º")) && s.contains('7') ->
            return ChordFamily.DIM7
        s.startsWith("m6") || s.startsWith("min6") -> return ChordFamily.MIN6
        s.startsWith("m9") || s.startsWith("min9") || s.startsWith("m11") || s.startsWith("m13") ->
            return ChordFamily.MIN9
        s.startsWith("add9") || s.startsWith("add2") -> return ChordFamily.ADD9
        s.startsWith("6") -> return ChordFamily.SIX
        s.startsWith("9") || s.startsWith("11") || s.startsWith("13") -> return ChordFamily.NINTH
    }
    return when (parsed.quality) {
        ChordQuality.MAJOR -> ChordFamily.MAJOR
        ChordQuality.MINOR -> ChordFamily.MINOR
        ChordQuality.DOM7 -> ChordFamily.DOM7
        ChordQuality.MIN7 -> ChordFamily.MIN7
        ChordQuality.MAJ7 -> ChordFamily.MAJ7
        ChordQuality.SUS4 -> ChordFamily.SUS4
        ChordQuality.SUS2 -> ChordFamily.SUS2
        ChordQuality.DIM -> ChordFamily.DIM
        ChordQuality.AUG -> ChordFamily.AUG
        ChordQuality.OTHER -> when {
            s.contains("dim") -> ChordFamily.DIM
            s.contains("aug") || s.contains('+') -> ChordFamily.AUG
            s.contains("sus4") -> ChordFamily.SUS4
            s.contains("sus2") -> ChordFamily.SUS2
            s.contains("maj7") -> ChordFamily.MAJ7
            s.contains('m') -> ChordFamily.MINOR
            else -> ChordFamily.MAJOR
        }
    }
}

/** Nombre canónico para buscar formas: raíz + sufijo normalizado. */
fun canonicalChordName(name: String): String? {
    val parsed = parseChordName(name) ?: return null
    val suffix = when (chordFamily(parsed)) {
        ChordFamily.MAJOR -> ""
        ChordFamily.MINOR -> "m"
        ChordFamily.DOM7 -> "7"
        ChordFamily.MIN7 -> "m7"
        ChordFamily.MAJ7 -> "maj7"
        ChordFamily.SUS4 -> "sus4"
        ChordFamily.SUS2 -> "sus2"
        ChordFamily.DIM -> "dim"
        ChordFamily.DIM7 -> "dim7"
        ChordFamily.HALF_DIM -> "m7b5"
        ChordFamily.AUG -> "aug"
        ChordFamily.SIX -> "6"
        ChordFamily.MIN6 -> "m6"
        ChordFamily.ADD9 -> "add9"
        ChordFamily.NINTH -> "9"
        ChordFamily.MIN9 -> "m9"
        ChordFamily.SIX_NINE -> "6/9"
        ChordFamily.DOM7_SUS4 -> "7sus4"
    }
    return pitchClassName(parsed.root) + suffix
}
