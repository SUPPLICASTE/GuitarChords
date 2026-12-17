package com.supplicaste.guitarchords.music

import kotlin.math.abs

/**
 * Exportador de la canción a MusicXML 4.0 (partwise).
 *
 * Genera una parte de tablatura para el instrumento elegido: cada acorde de las
 * líneas de acordes se convierte en un compás con el patrón de punteo, el
 * símbolo del acorde con su diagrama (si se conoce la forma) y la letra
 * alineada bajo los acordes. Las secciones van como indicaciones y las
 * repeticiones como barras de repetición.
 *
 * Las líneas de la hoja ya vienen transpuestas por la app (tono que suena). Si
 * el plan lleva cejilla, la partitura se escribe en la tonalidad de las formas
 * (tono que se toca) y se indica con `<capo>` y `<transpose>`.
 */

/** Compás de la partitura: negras por compás y pasos de corchea. */
enum class MusicXmlMeter(val beats: Int, val beatType: Int, val steps: Int) {
    FOUR_FOUR(4, 4, 8),
    THREE_FOUR(3, 4, 6),
    SIX_EIGHT(6, 8, 6),
}

private data class TuningString(
    val step: String,
    val alter: Int,
    val octave: Int,
    val midi: Int,
)

private val GUITAR_TUNING = listOf(
    TuningString("E", 0, 2, 40),
    TuningString("A", 0, 2, 45),
    TuningString("D", 0, 3, 50),
    TuningString("G", 0, 3, 55),
    TuningString("B", 0, 3, 59),
    TuningString("E", 0, 4, 64),
)

private val UKULELE_TUNING = listOf(
    TuningString("G", 0, 4, 67),
    TuningString("C", 0, 4, 60),
    TuningString("E", 0, 4, 64),
    TuningString("A", 0, 4, 69),
)

private fun standardTuning(instrument: Instrument): List<TuningString> = when (instrument) {
    Instrument.GUITAR -> GUITAR_TUNING
    Instrument.UKULELE -> UKULELE_TUNING
}

private fun mod12(value: Int): Int = ((value % 12) + 12) % 12

/**
 * Convierte una etiqueta de afinación («D», «Eb», «F#», «e») en la cuerda más
 * cercana a la afinación estándar del instrumento. En Drop D, «D» cae en Re2
 * (la sexta cuerda), no en Re3.
 */
private fun parseTuningLabel(label: String, standard: TuningString): TuningString {
    val trimmed = label.trim()
    if (trimmed.isEmpty()) return standard
    val first = trimmed[0].uppercaseChar()
    val stepSemitone = when (first) {
        'C' -> 0
        'D' -> 2
        'E' -> 4
        'F' -> 5
        'G' -> 7
        'A' -> 9
        'B' -> 11
        else -> return standard
    }
    var alter = 0
    for (i in 1 until trimmed.length) {
        when (trimmed[i]) {
            '#' -> alter++
            'b' -> alter--
            else -> Unit
        }
    }
    val pc = mod12(stepSemitone + alter)
    val standardPc = mod12(standard.midi)
    val base = standard.midi - standardPc + pc
    val midi = listOf(base - 12, base, base + 12).minByOrNull { abs(it - standard.midi) } ?: base
    val octave = (midi - alter - stepSemitone) / 12 - 1
    return TuningString(first.toString(), alter, octave, midi)
}

/** Afinación de la partitura a partir de las etiquetas aconsejadas por el plan. */
private fun tuningFor(instrument: Instrument, labels: List<String>): List<TuningString> {
    val standard = standardTuning(instrument)
    if (labels.size != standard.size) return standard
    return labels.mapIndexed { index, label -> parseTuningLabel(label, standard[index]) }
}

/** ¿La armadura resultante se escribe con bemoles? */
private fun preferFlatKey(tonicPc: Int, minor: Boolean, fallback: Boolean): Boolean {
    val pc = mod12(tonicPc)
    return if (!minor) {
        val flatMajors = setOf(5, 10, 3, 8)
        val ambiguousMajors = setOf(1, 6, 11)
        pc in flatMajors || (pc in ambiguousMajors && fallback)
    } else {
        val flatMinors = setOf(0, 2, 7, 5)
        val ambiguousMinors = setOf(3, 8, 10)
        pc in flatMinors || (pc in ambiguousMinors && fallback)
    }
}

/** Tonalidad escrita en la partitura: la de la hoja traspuesta por la cejilla. */
private fun writtenKey(key: KeyGuess?, capoFret: Int): KeyGuess? {
    if (key == null) return null
    val tonic = mod12(key.tonic - capoFret)
    return key.copy(
        tonic = tonic,
        preferFlat = preferFlatKey(tonic, key.minor, key.preferFlat),
    )
}

private data class SheetDirection(val section: Boolean, val text: String)

private data class WordToken(val text: String, val start: Int, val end: Int)

private val WORD_REGEX = Regex("\\S+")

private fun wordTokens(line: String): List<WordToken> =
    WORD_REGEX.findAll(line).map { WordToken(it.value, it.range.first, it.range.last + 1) }.toList()

private val CHORD_TRAILING_PUNCTUATION = charArrayOf(',', '.', ':', ';', '|', ')')

private fun cleanChordToken(token: String): String? {
    val clean = token.trim().trimEnd(*CHORD_TRAILING_PUNCTUATION)
    if (clean.isEmpty() || !isChordToken(clean)) return null
    if (parseChordName(clean) == null) return null
    return clean
}

private data class ChordBlock(
    val tokens: List<WordToken>,
    val chords: List<String>,
    var lyricRaw: String? = null,
    var repeatTimes: Int? = null,
    var directions: List<SheetDirection> = emptyList(),
)

private data class Measure(
    val chord: String?,
    val directions: List<SheetDirection> = emptyList(),
    val lyric: String = "",
    val repeatForward: Boolean = false,
    val repeatBackwardTimes: Int? = null,
)

private enum class LastLineKind { NONE, CHORDS, LYRICS, OTHER }

private val REPEAT_TIMES_REGEX = Regex("""^\(?(?:[xX]([2-9])|([2-9])[xX])\)?$""")

private fun repeatTimesOf(token: String): Int? {
    val match = REPEAT_TIMES_REGEX.find(token.trim()) ?: return null
    return match.groupValues[1].ifEmpty { match.groupValues[2] }.toIntOrNull()
}

private fun repeatDirectiveTimes(tokens: List<String>): Int? {
    val explicit = tokens.mapNotNull(::repeatTimesOf).lastOrNull()
    val hasBarRepeat = tokens.any { it == "||" }
    return when {
        explicit != null -> explicit
        hasBarRepeat -> 2
        else -> null
    }
}

private fun isRepeatDirectiveLine(tokens: List<String>): Boolean =
    tokens.isNotEmpty() && tokens.all {
        it == "|" || it == "||" || it == "%" || repeatTimesOf(it) != null
    }

/** Reparte las palabras de [text] en [count] grupos contiguos lo más parejos posible. */
private fun splitWords(text: String, count: Int): List<String> {
    if (count <= 0) return emptyList()
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val result = MutableList(count) { "" }
    if (words.isEmpty()) return result
    if (words.size <= count) {
        words.forEachIndexed { index, word -> result[index] = word }
        return result
    }
    val buckets = MutableList(count) { mutableListOf<String>() }
    for ((index, word) in words.withIndex()) {
        val bucket = (index.toLong() * count / words.size).toInt().coerceIn(0, count - 1)
        buckets[bucket] += word
    }
    for (i in 0 until count) result[i] = buckets[i].joinToString(" ")
    return result
}

/**
 * Trocea la letra según las columnas de los acordes: cada trozo empieza en la
 * primera palabra que cae en la columna del acorde o después. Si la letra no
 * queda alineada (un solo trozo con varias palabras), se reparte por palabras.
 */
private fun lyricsChunks(tokens: List<WordToken>, rawLyrics: String?): List<String> {
    if (tokens.isEmpty()) return emptyList()
    val lyrics = rawLyrics?.trim().orEmpty()
    if (lyrics.isEmpty()) return List(tokens.size) { "" }
    if (tokens.size == 1) return listOf(lyrics)
    val words = wordTokens(lyrics)
    val boundaries = IntArray(tokens.size)
    boundaries[0] = 0
    for (i in 1 until tokens.size) {
        val column = tokens[i].start
        boundaries[i] = words.firstOrNull { it.start >= column }?.start ?: lyrics.length
    }
    val chunks = tokens.indices.map { i ->
        val start = boundaries[i]
        val end = if (i + 1 < tokens.size) boundaries[i + 1] else lyrics.length
        if (end <= start) "" else lyrics.substring(start, end).trim()
    }
    val nonEmpty = chunks.filter { it.isNotEmpty() }
    if (nonEmpty.isEmpty()) return List(tokens.size) { "" }
    if (nonEmpty.size == 1 && nonEmpty[0].split(Regex("\\s+")).size > 1) {
        return splitWords(lyrics, tokens.size)
    }
    return chunks
}
private val INVALID_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

private val RESERVED_FILE_NAMES = setOf(
    "CON", "PRN", "AUX", "NUL",
    "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
    "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
)

/** Nombre de archivo seguro para guardar la partitura de una canción. */
fun musicXmlFileName(title: String, artist: String): String {
    val raw = listOf(title.trim(), artist.trim())
        .filter { it.isNotEmpty() }
        .joinToString(" - ")
    var base = INVALID_FILE_CHARS.replace(raw, "_")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trimEnd('.', ' ')
        .take(90)
        .trim()
        .trimEnd('.', ' ')
    if (base.isBlank()) base = "cancion"
    if (base.uppercase() in RESERVED_FILE_NAMES) base = "cancion - $base"
    return "$base.musicxml"
}

private fun escapeXml(value: String): String {
    val clean = buildString {
        for (ch in value) {
            val code = ch.code
            if (code == 9 || code == 10 || code == 13 || code >= 32) append(ch)
        }
    }
    return buildString {
        for (ch in clean) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }
}

private fun accidentalAt(text: String, start: Int): Pair<String, Int>? {
    if (start >= text.length) return null
    val letter = text[start].uppercaseChar()
    if (letter !in 'A'..'G') return null
    var alter = 0
    var i = start + 1
    while (i < text.length && (text[i] == '#' || text[i] == 'b')) {
        alter += if (text[i] == '#') 1 else -1
        i++
    }
    return letter.toString() to alter
}

private fun rootSpelling(chord: String, pc: Int): Pair<String, Int> {
    val spelled = accidentalAt(chord.trim().removeSuffix("*"), 0)
    if (spelled != null) return spelled
    val preferFlat = chord.contains('b')
    val name = pitchClassName(pc, preferFlat)
    val alter = when {
        name.endsWith("#") -> 1
        name.endsWith("b") -> -1
        else -> 0
    }
    return name.substring(0, 1) to alter
}

private fun bassSpelling(chord: String, pc: Int): Pair<String, Int> {
    val slash = chord.indexOf('/')
    if (slash >= 0) {
        val spelled = accidentalAt(chord, slash + 1)
        if (spelled != null) return spelled
    }
    val name = pitchClassName(pc, chord.contains('b'))
    val alter = when {
        name.endsWith("#") -> 1
        name.endsWith("b") -> -1
        else -> 0
    }
    return name.substring(0, 1) to alter
}

private fun musicXmlKind(parsed: ParsedChord): String = when (chordFamily(parsed)) {
    ChordFamily.MAJOR -> "major"
    ChordFamily.MINOR -> "minor"
    ChordFamily.DOM7 -> "dominant"
    ChordFamily.MIN7 -> "minor-seventh"
    ChordFamily.MAJ7 -> "major-seventh"
    ChordFamily.SUS4 -> "suspended-fourth"
    ChordFamily.SUS2 -> "suspended-second"
    ChordFamily.DIM -> "diminished"
    ChordFamily.DIM7 -> "diminished-seventh"
    ChordFamily.HALF_DIM -> "half-diminished"
    ChordFamily.AUG -> "augmented"
    ChordFamily.SIX -> "major-sixth"
    ChordFamily.MIN6 -> "minor-sixth"
    ChordFamily.ADD9 -> "major"
    ChordFamily.NINTH -> "dominant-ninth"
    ChordFamily.MIN9 -> "minor-ninth"
    ChordFamily.SIX_NINE -> "major-sixth"
    ChordFamily.DOM7_SUS4 -> "suspended-fourth"
}

/** Quinta de la armadura (positiva = sostenidos, negativa = bemoles). */
private fun fifthsFor(key: KeyGuess?): Int? {
    if (key == null) return null
    val majorTonic = if (key.minor) (key.tonic + 3) % 12 else key.tonic
    val table = if (key.preferFlat) {
        intArrayOf(0, -5, 2, -3, 4, -1, -6, 1, -4, 3, -2, 5)
    } else {
        intArrayOf(0, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10, 5)
    }
    return table[((majorTonic % 12) + 12) % 12]
}

/** Texto de derechos: atribución de la fuente si es una URL web y uso personal. */
private fun rightsText(sourceName: String, sourceUrl: String): String {
    val name = sourceName.trim()
    val url = sourceUrl.trim()
    val hasUrl = url.startsWith("http://", ignoreCase = true) ||
        url.startsWith("https://", ignoreCase = true)
    return when {
        name.isNotEmpty() && hasUrl -> "Acordes de $name ($url). Uso personal."
        name.isNotEmpty() -> "Acordes de $name. Uso personal."
        hasUrl -> "Acordes de $url. Uso personal."
        else -> "Uso personal."
    }
}

/**
 * Construye un MusicXML 4.0 partwise de la canción.
 *
 * @param lines líneas de la hoja ya transpuestas (las que se muestran en pantalla).
 * @param plan plan de la canción abierta (tonalidad, cejilla y afinación).
 * @param pattern patrón de punteo; por defecto el primero del instrumento.
 * @param meter compás de la partitura (4/4, 3/4 o 6/8).
 * @param tempoBpm velocidad de la indicación de tempo.
 * @param sourceName nombre legible de la fuente de los acordes, para la atribución.
 * @param sourceUrl URL web de la fuente; solo se cita si empieza por http(s).
 */
fun buildMusicXml(
    title: String,
    artist: String,
    lines: List<SheetLine>,
    instrument: Instrument,
    plan: SongPlan,
    pattern: PickingPattern? = null,
    meter: MusicXmlMeter = MusicXmlMeter.FOUR_FOUR,
    tempoBpm: Int = 90,
    sourceName: String = "",
    sourceUrl: String = "",
): String {
    val blocks = mutableListOf<ChordBlock>()
    val pendingSections = mutableListOf<SheetDirection>()
    var pendingLyric: String? = null
    var lastKind = LastLineKind.NONE

    for (line in lines) {
        when (line.kind) {
            SheetLineKind.EMPTY -> Unit
            SheetLineKind.SECTION -> if (line.text.isNotBlank()) {
                pendingSections += SheetDirection(section = true, text = line.text.trim())
                lastKind = LastLineKind.OTHER
            }
            SheetLineKind.CHORDS -> {
                val tokens = wordTokens(line.text)
                val chordTokens = tokens.filter { cleanChordToken(it.text) != null }
                if (chordTokens.isEmpty()) {
                    val directiveTimes = repeatDirectiveTimes(tokens.map { it.text })
                    if (directiveTimes != null && blocks.isNotEmpty()) {
                        blocks[blocks.lastIndex].repeatTimes = directiveTimes
                    }
                    continue
                }
                val chords = chordTokens.mapNotNull { cleanChordToken(it.text) }
                val block = ChordBlock(
                    tokens = chordTokens,
                    chords = chords,
                    lyricRaw = pendingLyric,
                    repeatTimes = repeatDirectiveTimes(tokens.map { it.text }),
                    directions = pendingSections.toList(),
                )
                pendingLyric = null
                pendingSections.clear()
                blocks += block
                lastKind = LastLineKind.CHORDS
            }
            SheetLineKind.LYRICS -> {
                val text = line.text.trim()
                if (text.isEmpty()) continue
                val tokens = wordTokens(text).map { it.text }
                if (isRepeatDirectiveLine(tokens)) {
                    if (blocks.isNotEmpty()) {
                        val times = repeatDirectiveTimes(tokens)
                        if (tokens.any { it == "%" }) {
                            val copies = times ?: 1
                            val source = blocks.last()
                            repeat(copies) {
                                blocks += source.copy(directions = emptyList(), repeatTimes = null)
                            }
                        } else if (times != null) {
                            blocks[blocks.lastIndex].repeatTimes = times
                        }
                    }
                } else if (lastKind == LastLineKind.CHORDS && blocks.isNotEmpty() && blocks.last().lyricRaw == null) {
                    blocks.last().lyricRaw = text
                    lastKind = LastLineKind.LYRICS
                } else if (lastKind == LastLineKind.LYRICS && blocks.isNotEmpty() && blocks.last().lyricRaw != null) {
                    blocks.last().lyricRaw = blocks.last().lyricRaw.orEmpty() + " " + text
                } else {
                    pendingLyric = listOfNotNull(pendingLyric, text).joinToString(" ")
                    lastKind = LastLineKind.OTHER
                }
            }
        }
    }
    if (pendingLyric != null && blocks.isNotEmpty()) {
        val last = blocks.last()
        last.lyricRaw = last.lyricRaw?.let { "$it $pendingLyric" } ?: pendingLyric
        pendingLyric = null
    }

    val capoFret = plan.capo.fret.coerceAtLeast(0)
    val key = writtenKey(plan.key, capoFret)
    val preferFlat = key?.preferFlat ?: false
    val tuning = tuningFor(instrument, plan.tuning.strings)
    val rawSteps = (pattern ?: pickingPatterns(instrument).first()).steps.take(meter.steps)
    val steps = if (rawSteps.size < meter.steps) {
        rawSteps + List(meter.steps - rawSteps.size) { -1 }
    } else {
        rawSteps
    }
    fun writeChord(raw: String): String =
        if (capoFret == 0) raw else transposeChord(raw, -capoFret, preferFlat)

    val measures = mutableListOf<Measure>()
    if (blocks.isNotEmpty()) {
        for (block in blocks) {
            val chunks = lyricsChunks(block.tokens, block.lyricRaw)
            block.chords.forEachIndexed { index, chord ->
                measures += Measure(
                    chord = writeChord(chord),
                    directions = if (index == 0) block.directions else emptyList(),
                    lyric = chunks.getOrElse(index) { "" },
                    repeatForward = index == 0 && block.repeatTimes != null,
                )
            }
            val times = block.repeatTimes
            if (times != null && block.chords.isNotEmpty()) {
                val last = measures.lastIndex
                measures[last] = measures[last].copy(repeatBackwardTimes = times)
            }
        }
        if (pendingSections.isNotEmpty()) {
            val last = measures.lastIndex
            measures[last] = measures[last].copy(
                directions = measures[last].directions + pendingSections.toList(),
            )
        }
    } else {
        val fallbackChords = plan.originalChords.filter { it.isNotBlank() }
        val allLyrics = pendingLyric.orEmpty().trim()
        if (fallbackChords.isNotEmpty()) {
            val chunks = splitWords(allLyrics, fallbackChords.size)
            fallbackChords.forEachIndexed { index, chord ->
                measures += Measure(
                    chord = writeChord(chord),
                    directions = if (index == 0) pendingSections.toList() else emptyList(),
                    lyric = chunks[index],
                )
            }
        } else {
            measures += Measure(
                chord = null,
                directions = pendingSections.toList(),
                lyric = allLyrics,
            )
        }
    }

    val displayTitle = title.ifBlank { "Canción" }
    val bpm = tempoBpm.coerceIn(20, 400)
    val rights = rightsText(sourceName, sourceUrl)

    val xml = StringBuilder()
    xml.appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
    xml.appendLine(
        "<!DOCTYPE score-partwise PUBLIC \"-//Recordare//DTD MusicXML 4.0 Partwise//EN\" " +
            "\"http://www.musicxml.org/dtds/partwise.dtd\">",
    )
    xml.appendLine("<score-partwise version=\"4.0\">")
    xml.appendLine("  <work>")
    xml.appendLine("    <work-title>${escapeXml(displayTitle)}</work-title>")
    xml.appendLine("  </work>")
    xml.appendLine("  <identification>")
    if (artist.isNotBlank()) {
        xml.appendLine("    <creator type=\"artist\">${escapeXml(artist)}</creator>")
    }
    xml.appendLine("    <rights>${escapeXml(rights)}</rights>")
    xml.appendLine("    <encoding><software>GuitarChords</software></encoding>")
    xml.appendLine("  </identification>")
    xml.appendLine("  <credit page=\"1\">")
    xml.appendLine("    <credit-type>title</credit-type>")
    xml.appendLine("    <credit-words>${escapeXml(displayTitle)}</credit-words>")
    xml.appendLine("  </credit>")
    if (artist.isNotBlank()) {
        xml.appendLine("  <credit page=\"1\">")
        xml.appendLine("    <credit-type>subtitle</credit-type>")
        xml.appendLine("    <credit-words>${escapeXml(artist)}</credit-words>")
        xml.appendLine("  </credit>")
    }
    xml.appendLine("  <credit page=\"1\">")
    xml.appendLine("    <credit-type>rights</credit-type>")
    xml.appendLine("    <credit-words>${escapeXml(rights)}</credit-words>")
    xml.appendLine("  </credit>")
    xml.appendLine("  <part-list>")
    xml.appendLine("    <score-part id=\"P1\">")
    xml.appendLine("      <part-name>${escapeXml(instrument.label)}</part-name>")
    xml.appendLine(
        "      <score-instrument id=\"P1-I1\"><instrument-name>${escapeXml(instrument.label)}" +
            "</instrument-name></score-instrument>",
    )
    xml.appendLine(
        "      <midi-instrument id=\"P1-I1\"><midi-channel>1</midi-channel>" +
            "<midi-program>25</midi-program></midi-instrument>",
    )
    xml.appendLine("    </score-part>")
    xml.appendLine("  </part-list>")
    xml.appendLine("  <part id=\"P1\">")

    measures.forEachIndexed { index, measure ->
        xml.appendLine("    <measure number=\"${index + 1}\">")
        if (index == 0) {
            appendAttributes(xml, tuning, key, meter, capoFret)
            appendTempo(xml, bpm)
        }
        if (measure.repeatForward) {
            xml.appendLine(
                "      <barline location=\"left\"><bar-style>heavy-light</bar-style>" +
                    "<repeat direction=\"forward\"/></barline>",
            )
        }
        measure.directions.forEach { appendDirection(xml, it) }
        if (measure.chord != null) {
            appendHarmony(xml, measure.chord, instrument)
            appendPicking(xml, measure.chord, instrument, tuning, steps, preferFlat, measure.lyric)
        } else {
            appendRestMeasure(xml, meter, measure.lyric)
        }
        val repeatBack = measure.repeatBackwardTimes
        when {
            repeatBack != null -> xml.appendLine(
                "      <barline location=\"right\"><bar-style>light-heavy</bar-style>" +
                    "<repeat direction=\"backward\" times=\"$repeatBack\"/></barline>",
            )
            index == measures.lastIndex ->
                xml.appendLine("      <barline location=\"right\"><bar-style>light-heavy</bar-style></barline>")
        }
        xml.appendLine("    </measure>")
    }

    xml.appendLine("  </part>")
    xml.appendLine("</score-partwise>")
    return xml.toString()
}
private const val DIVISIONS = 2

private fun appendAttributes(
    xml: StringBuilder,
    tuning: List<TuningString>,
    key: KeyGuess?,
    meter: MusicXmlMeter,
    capoFret: Int,
) {
    xml.appendLine("      <attributes>")
    xml.appendLine("        <divisions>$DIVISIONS</divisions>")
    val fifths = fifthsFor(key)
    if (fifths != null && key != null) {
        val mode = if (key.minor) "minor" else "major"
        xml.appendLine("        <key><fifths>$fifths</fifths><mode>$mode</mode></key>")
    }
    xml.appendLine(
        "        <time><beats>${meter.beats}</beats><beat-type>${meter.beatType}</beat-type></time>",
    )
    xml.appendLine("        <clef><sign>TAB</sign><line>5</line></clef>")
    xml.appendLine("        <staff-details>")
    xml.appendLine("          <staff-lines>${tuning.size}</staff-lines>")
    tuning.forEachIndexed { index, string ->
        xml.appendLine("          <staff-tuning line=\"${index + 1}\">")
        xml.appendLine("            <tuning-step>${string.step}</tuning-step>")
        if (string.alter != 0) {
            xml.appendLine("            <tuning-alter>${string.alter}</tuning-alter>")
        }
        xml.appendLine("            <tuning-octave>${string.octave}</tuning-octave>")
        xml.appendLine("          </staff-tuning>")
    }
    if (capoFret > 0) {
        xml.appendLine("          <capo>$capoFret</capo>")
    }
    xml.appendLine("        </staff-details>")
    if (capoFret > 0) {
        xml.appendLine("        <transpose><chromatic>$capoFret</chromatic></transpose>")
    }
    xml.appendLine("      </attributes>")
}

private fun appendTempo(xml: StringBuilder, bpm: Int) {
    xml.appendLine("      <direction placement=\"above\">")
    xml.appendLine("        <direction-type>")
    xml.appendLine("          <metronome>")
    xml.appendLine("            <beat-unit>quarter</beat-unit>")
    xml.appendLine("            <per-minute>$bpm</per-minute>")
    xml.appendLine("          </metronome>")
    xml.appendLine("        </direction-type>")
    xml.appendLine("        <sound tempo=\"$bpm\"/>")
    xml.appendLine("      </direction>")
}

private fun appendDirection(xml: StringBuilder, direction: SheetDirection) {
    xml.appendLine("      <direction placement=\"above\">")
    xml.appendLine("        <direction-type>")
    if (direction.section) {
        xml.appendLine("          <rehearsal>${escapeXml(direction.text)}</rehearsal>")
    } else {
        xml.appendLine("          <words>${escapeXml(direction.text)}</words>")
    }
    xml.appendLine("        </direction-type>")
    xml.appendLine("      </direction>")
}

private fun lyricXml(lyric: String): String {
    val text = lyric.trim()
    if (text.isEmpty()) return ""
    return "<lyric number=\"1\"><syllabic>single</syllabic>" +
        "<text>${escapeXml(text)}</text></lyric>"
}

private fun appendRestMeasure(xml: StringBuilder, meter: MusicXmlMeter, lyric: String) {
    xml.appendLine(
        "      <note><rest measure=\"yes\"/><duration>${meter.steps}</duration><voice>1</voice>" +
            "<type>whole</type>${lyricXml(lyric)}</note>",
    )
}

private fun appendHarmony(xml: StringBuilder, chord: String, instrument: Instrument) {
    val parsed = parseChordName(chord) ?: return
    val (rootStep, rootAlter) = rootSpelling(chord, parsed.root)
    val rootAlterXml = if (rootAlter != 0) "<root-alter>$rootAlter</root-alter>" else ""
    val suffix = parsed.suffix
    val kindText = if (suffix.isNotBlank()) " text=\"${escapeXml(suffix)}\"" else ""
    xml.appendLine("      <harmony>")
    xml.appendLine("        <root><root-step>$rootStep</root-step>$rootAlterXml</root>")
    xml.appendLine("        <kind$kindText>${musicXmlKind(parsed)}</kind>")
    parsed.bass?.let { bassPc ->
        val (bassStep, bassAlter) = bassSpelling(chord, bassPc)
        val bassAlterXml = if (bassAlter != 0) "<bass-alter>$bassAlter</bass-alter>" else ""
        xml.appendLine("        <bass><bass-step>$bassStep</bass-step>$bassAlterXml</bass>")
    }
    shapeFor(chord, instrument)?.let { shape -> appendFrame(xml, shape) }
    xml.appendLine("      </harmony>")
}

private fun appendFrame(xml: StringBuilder, shape: ChordShape) {
    val strings = shape.frets.size
    val pressed = shape.frets.filter { it >= 0 }
    if (strings == 0 || pressed.isEmpty()) return
    val firstFret = shape.baseFret.coerceAtLeast(1)
    val frameFrets = maxOf(4, pressed.max() - firstFret + 1)
    val hasMuted = shape.frets.any { it < 0 }

    xml.appendLine(if (hasMuted) "        <frame unplayed=\"x\">" else "        <frame>")
    xml.appendLine("          <frame-strings>$strings</frame-strings>")
    xml.appendLine("          <frame-frets>$frameFrets</frame-frets>")
    if (firstFret > 1) {
        xml.appendLine("          <first-fret>$firstFret</first-fret>")
    }
    val minPressed = shape.frets.filter { it > 0 }.minOrNull()
    val barreIndices = if (shape.isBarre && minPressed != null) {
        shape.frets.indices.filter { shape.frets[it] == minPressed }
    } else {
        emptyList()
    }
    val useBarre = shape.isBarre && barreIndices.size >= 2
    val barreStart = if (useBarre) barreIndices.first() else -1
    val barreStop = if (useBarre) barreIndices.last() else -1
    // En MusicXML la cuerda 1 es la más aguda: se invierte el orden interno.
    for (index in shape.frets.lastIndex downTo 0) {
        val fret = shape.frets[index]
        if (fret < 0) continue
        val stringNumber = strings - index
        val barre = when (index) {
            barreStart -> "<barre type=\"start\"/>"
            barreStop -> "<barre type=\"stop\"/>"
            else -> ""
        }
        xml.appendLine(
            "          <frame-note><string>$stringNumber</string><fret>$fret</fret>$barre</frame-note>",
        )
    }
    xml.appendLine("        </frame>")
}

private fun appendPicking(
    xml: StringBuilder,
    chord: String,
    instrument: Instrument,
    tuning: List<TuningString>,
    steps: List<Int>,
    preferFlat: Boolean,
    lyric: String,
) {
    val shape = shapeFor(chord, instrument)
    val lyricIndex = steps.indices.firstOrNull { index ->
        val step = steps[index]
        shape != null && step in tuning.indices && shape.fretOn(step) >= 0
    } ?: 0
    steps.forEachIndexed { index, step ->
        val fret = shape?.fretOn(step) ?: -1
        val lyricPart = if (index == lyricIndex) lyricXml(lyric) else ""
        if (shape == null || step !in tuning.indices || fret < 0) {
            xml.appendLine(
                "      <note><rest/><duration>1</duration><voice>1</voice>" +
                    "<type>eighth</type>$lyricPart</note>",
            )
            return@forEachIndexed
        }
        val midi = tuning[step].midi + fret
        val pc = mod12(midi)
        val pitchName = pitchClassName(pc, preferFlat)
        val pitchStep = pitchName.substring(0, 1)
        val pitchAlter = when {
            pitchName.endsWith("#") -> 1
            pitchName.endsWith("b") -> -1
            else -> 0
        }
        val octave = midi / 12 - 1
        val stringNumber = tuning.size - step
        xml.appendLine("      <note>")
        xml.appendLine("        <pitch>")
        xml.appendLine("          <step>$pitchStep</step>")
        if (pitchAlter != 0) {
            xml.appendLine("          <alter>$pitchAlter</alter>")
        }
        xml.appendLine("          <octave>$octave</octave>")
        xml.appendLine("        </pitch>")
        xml.appendLine("        <duration>1</duration>")
        xml.appendLine("        <voice>1</voice>")
        xml.appendLine("        <type>eighth</type>")
        xml.appendLine("        <notations>")
        xml.appendLine("          <technical>")
        xml.appendLine("            <string>$stringNumber</string>")
        xml.appendLine("            <fret>$fret</fret>")
        xml.appendLine("          </technical>")
        xml.appendLine("        </notations>")
        if (lyricPart.isNotEmpty()) {
            xml.appendLine("        $lyricPart")
        }
        xml.appendLine("      </note>")
    }
}
