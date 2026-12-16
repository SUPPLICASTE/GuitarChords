package com.supplicaste.guitarchords.music

/**
 * Exportador de la canción a MusicXML 4.0 (partwise).
 *
 * Genera una parte de tablatura para el instrumento elegido: cada acorde de las
 * líneas de acordes se convierte en un compás de 4/4 con el patrón de punteo,
 * el símbolo del acorde con su diagrama (si se conoce la forma) y las secciones
 * y letras como indicaciones. Las líneas ya vienen transpuestas por la app; la
 * cejilla no se aplica a la partitura: se escribe en la tonalidad mostrada.
 */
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

private fun tuningFor(instrument: Instrument): List<TuningString> = when (instrument) {
    Instrument.GUITAR -> GUITAR_TUNING
    Instrument.UKULELE -> UKULELE_TUNING
}

private data class SheetDirection(val section: Boolean, val text: String)

private data class MeasureSpec(val chord: String?, val directions: List<SheetDirection>)

private const val DIVISIONS = 2
private const val STEPS_PER_MEASURE = 8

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

private fun chordTokens(line: String): List<String> =
    line.split(Regex("\\s+")).mapNotNull { token ->
        val clean = token.trim().trimEnd(',', '.', ':', ';', '|', ')')
        if (clean.isEmpty() || !isChordToken(clean)) return@mapNotNull null
        if (parseChordName(clean) == null) return@mapNotNull null
        clean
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

/**
 * Construye un MusicXML 4.0 partwise de la canción.
 *
 * @param lines líneas de la hoja ya transpuestas (las que se muestran en pantalla).
 * @param plan plan de la canción abierta (tonalidad y acordes de respaldo).
 * @param pattern patrón de punteo; por defecto el primero del instrumento.
 */
fun buildMusicXml(
    title: String,
    artist: String,
    lines: List<SheetLine>,
    instrument: Instrument,
    plan: SongPlan,
    pattern: PickingPattern? = null,
): String {
    val pending = mutableListOf<SheetDirection>()
    val measures = mutableListOf<MeasureSpec>()

    for (line in lines) {
        when (line.kind) {
            SheetLineKind.SECTION -> if (line.text.isNotBlank()) {
                pending += SheetDirection(section = true, text = line.text)
            }
            SheetLineKind.LYRICS -> if (line.text.isNotBlank()) {
                pending += SheetDirection(section = false, text = line.text)
            }
            SheetLineKind.EMPTY -> Unit
            SheetLineKind.CHORDS -> {
                val chords = chordTokens(line.text)
                if (chords.isNotEmpty()) {
                    for (chord in chords) {
                        measures += MeasureSpec(chord = chord, directions = pending.toList())
                        pending.clear()
                    }
                }
            }
        }
    }

    if (measures.isEmpty()) {
        for (chord in plan.playChords.filter { it.isNotBlank() }) {
            measures += MeasureSpec(chord = chord, directions = pending.toList())
            pending.clear()
        }
    }
    if (measures.isNotEmpty() && pending.isNotEmpty()) {
        val last = measures.removeAt(measures.lastIndex)
        measures += last.copy(directions = last.directions + pending)
        pending.clear()
    }
    if (measures.isEmpty()) {
        measures += MeasureSpec(chord = null, directions = pending.toList())
        pending.clear()
    }

    val tuning = tuningFor(instrument)
    val steps = (pattern ?: pickingPatterns(instrument).first()).steps
        .take(STEPS_PER_MEASURE)
        .let { if (it.size < STEPS_PER_MEASURE) it + List(STEPS_PER_MEASURE - it.size) { -1 } else it }
    val preferFlat = plan.key?.preferFlat ?: false

    val xml = StringBuilder()
    xml.appendLine("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
    xml.appendLine(
        "<!DOCTYPE score-partwise PUBLIC \"-//Recordare//DTD MusicXML 4.0 Partwise//EN\" " +
            "\"http://www.musicxml.org/dtds/partwise.dtd\">",
    )
    xml.appendLine("<score-partwise version=\"4.0\">")
    xml.appendLine("  <work>")
    xml.appendLine("    <work-title>${escapeXml(title.ifBlank { "Canción" })}</work-title>")
    xml.appendLine("  </work>")
    xml.appendLine("  <identification>")
    if (artist.isNotBlank()) {
        xml.appendLine("    <creator type=\"artist\">${escapeXml(artist)}</creator>")
    }
    xml.appendLine("    <encoding><software>GuitarChords</software></encoding>")
    xml.appendLine("  </identification>")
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
            appendAttributes(xml, tuning, plan.key)
        }
        measure.directions.forEach { appendDirection(xml, it) }
        if (measure.chord != null) {
            appendHarmony(xml, measure.chord, instrument)
            appendPicking(xml, measure.chord, instrument, tuning, steps, preferFlat)
        } else {
            xml.appendLine(
                "      <note><rest measure=\"yes\"/><duration>8</duration><voice>1</voice>" +
                    "<type>whole</type></note>",
            )
        }
        if (index == measures.lastIndex) {
            xml.appendLine("      <barline location=\"right\"><bar-style>light-heavy</bar-style></barline>")
        }
        xml.appendLine("    </measure>")
    }

    xml.appendLine("  </part>")
    xml.appendLine("</score-partwise>")
    return xml.toString()
}

private fun appendAttributes(xml: StringBuilder, tuning: List<TuningString>, key: KeyGuess?) {
    xml.appendLine("      <attributes>")
    xml.appendLine("        <divisions>$DIVISIONS</divisions>")
    val fifths = fifthsFor(key)
    if (fifths != null) {
        val mode = if (key?.minor == true) "minor" else "major"
        xml.appendLine("        <key><fifths>$fifths</fifths><mode>$mode</mode></key>")
    }
    xml.appendLine("        <time><beats>4</beats><beat-type>4</beat-type></time>")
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
    xml.appendLine("        </staff-details>")
    xml.appendLine("      </attributes>")
}

private fun appendDirection(xml: StringBuilder, direction: SheetDirection) {
    val placement = if (direction.section) "above" else "below"
    xml.appendLine("      <direction placement=\"$placement\">")
    xml.appendLine("        <direction-type>")
    if (direction.section) {
        xml.appendLine("          <rehearsal>${escapeXml(direction.text)}</rehearsal>")
    } else {
        xml.appendLine("          <words>${escapeXml(direction.text)}</words>")
    }
    xml.appendLine("        </direction-type>")
    xml.appendLine("      </direction>")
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

    xml.appendLine("        <frame>")
    xml.appendLine("          <frame-strings>$strings</frame-strings>")
    xml.appendLine("          <frame-frets>$frameFrets</frame-frets>")
    if (firstFret > 1) {
        xml.appendLine("          <first-fret>$firstFret</first-fret>")
    }
    // En MusicXML la cuerda 1 es la más aguda: se invierte el orden interno.
    for (index in shape.frets.lastIndex downTo 0) {
        val fret = shape.frets[index]
        if (fret < 0) continue
        val stringNumber = strings - index
        xml.appendLine("          <frame-note><string>$stringNumber</string><fret>$fret</fret></frame-note>")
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
) {
    val shape = shapeFor(chord, instrument)
    for (step in steps) {
        val fret = shape?.fretOn(step) ?: -1
        if (shape == null || step !in tuning.indices || fret < 0) {
            xml.appendLine(
                "      <note><rest/><duration>1</duration><voice>1</voice><type>eighth</type></note>",
            )
            continue
        }
        val midi = tuning[step].midi + fret
        val pc = ((midi % 12) + 12) % 12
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
        xml.appendLine("      </note>")
    }
}
