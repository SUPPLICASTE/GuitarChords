package com.supplicaste.guitarchords.music

data class KeyGuess(
    val tonic: Int,
    val minor: Boolean,
    val score: Double,
    val preferFlat: Boolean,
) {
    val tonicName: String get() = pitchClassName(tonic, preferFlat)
    val label: String get() = tonicName + if (minor) " menor" else " mayor"
}

private val MAJOR_STEPS = listOf(0, 2, 4, 5, 7, 9, 11)
private val MINOR_STEPS = listOf(0, 2, 3, 5, 7, 8, 10)

/**
 * Estima la tonalidad a partir de los acordes de la canción.
 *
 * Prueba las 24 tonalidades y puntúa cuántos acordes encajan en la escala,
 * dando peso extra a que el acorde de tónica esté presente y sea del tipo correcto.
 */
fun detectKey(chordNames: List<String>): KeyGuess? {
    val parsed = chordNames.mapNotNull { parseChordName(it) }
    if (parsed.isEmpty()) return null
    val preferFlat = chordNames.count { it.contains('b') } > chordNames.count { it.contains('#') }

    var best: KeyGuess? = null
    var bestScore = Double.NEGATIVE_INFINITY

    for (minor in listOf(false, true)) {
        val steps = if (minor) MINOR_STEPS else MAJOR_STEPS
        for (tonic in 0 until 12) {
            val scale = steps.map { ((tonic + it) % 12) }
            var score = 0.0
            for (chord in parsed) {
                if (chord.root in scale) score += 1.0 else score -= 0.9
                if (chord.root == tonic) score += 2.2
                val degree = ((chord.root - tonic) % 12 + 12) % 12
                val isMajorish = chord.quality == ChordQuality.MAJOR ||
                    chord.quality == ChordQuality.DOM7 ||
                    chord.quality == ChordQuality.OTHER
                if (!minor) {
                    if (degree in listOf(0, 5, 7) && isMajorish) score += 0.5
                    if (degree == 9 && chord.quality == ChordQuality.MINOR) score += 0.4
                } else {
                    if (degree == 0 && chord.quality == ChordQuality.MINOR) score += 0.8
                    if (degree == 0 && chord.quality == ChordQuality.MAJOR) score -= 0.8
                    if (degree == 3 && isMajorish) score += 0.5
                }
            }
            if (score > bestScore) {
                bestScore = score
                best = KeyGuess(tonic, minor, score, preferFlat)
            }
        }
    }
    return best
}

data class CapoSuggestion(
    val fret: Int,
    val playKey: String,
    val chords: List<String>,
    val barreCount: Int,
    val explanation: String,
)

private val EASY_KEYS = setOf("C", "G", "D", "A", "E", "Am", "Em", "Dm")

/**
 * Puntuación de una cejilla concreta: menos cejillas y acordes abiertos suman.
 * Devuelve también cuántas cejillas quedan.
 */
internal fun capoScore(
    unique: List<String>,
    key: KeyGuess?,
    fret: Int,
    instrument: Instrument = Instrument.GUITAR,
): Pair<Double, Int> {
    var score = 0.0
    var barres = 0
    val seen = mutableSetOf<String>()
    val transposed = unique.map { transposeChord(it, -fret, preferFlat = false) }
    val easyChords = easyOpenChords(instrument)

    for (name in transposed) {
        val canonical = canonicalChordName(name) ?: return Double.NEGATIVE_INFINITY to 0
        if (!seen.add(canonical)) continue
        val shape = shapeFor(name, instrument)
        if (shape == null) {
            score -= 1.0
            continue
        }
        if (shape.isBarre) {
            barres++
            score -= 2.5
        }
        if (canonical in easyChords) score += 1.4
        if (shape.baseFret == 1) score += 0.3
    }

    if (key != null) {
        val pc = ((key.tonic - fret) % 12 + 12) % 12
        if (pitchClassName(pc, false) in EASY_KEYS) score += 2.0
    }

    // Subir la cejilla tiene coste: solo compensa si quita cejillas de verdad.
    score -= fret * 1.0
    return score to barres
}

/**
 * Busca el traste de cejilla que permite tocar la canción con acordes más cómodos.
 */
fun suggestCapo(
    chordNames: List<String>,
    key: KeyGuess?,
    instrument: Instrument = Instrument.GUITAR,
): CapoSuggestion {
    val unique = chordNames.distinct()
    var bestFret = 0
    var bestScore = Double.NEGATIVE_INFINITY
    var bestBarres = 0

    for (fret in 0..7) {
        val (score, barres) = capoScore(unique, key, fret, instrument)
        if (score > bestScore) {
            bestScore = score
            bestFret = fret
            bestBarres = barres
        }
    }

    val bestChords = unique.map { transposeChord(it, -bestFret, preferFlat = false) }

    val playKey = key?.let {
        val pc = ((it.tonic - bestFret) % 12 + 12) % 12
        pitchClassName(pc, false) + if (it.minor) " menor" else " mayor"
    } ?: "sin determinar"

    val explanation = when {
        bestFret == 0 -> "Sin cejilla: los acordes ya se pueden tocar al aire."
        else -> "Cejilla en el traste $bestFret y toca como en $playKey. " +
            if (bestBarres == 0) "Así evitas cejillas." else "Reduce las cejillas a $bestBarres."
    }

    return CapoSuggestion(bestFret, playKey, bestChords, bestBarres, explanation)
}

data class TuningAdvice(
    val name: String,
    val strings: List<String>,
    val note: String,
)

/** Afinación recomendada para la canción. */
fun tuningAdvice(
    key: KeyGuess?,
    capo: CapoSuggestion,
    instrument: Instrument = Instrument.GUITAR,
): TuningAdvice {
    val standard = TuningAdvice(
        name = instrument.tuningName,
        strings = instrument.stringLabels,
        note = instrument.tuningNote,
    )
    if (instrument == Instrument.UKULELE) {
        return if (capo.fret >= 5) {
            TuningAdvice(
                name = instrument.tuningName,
                strings = instrument.stringLabels,
                note = "La cejilla está alta. Si te cuesta, toca sin cejilla o prueba otra versión de la canción.",
            )
        } else {
            standard
        }
    }
    if (key == null) return standard

    val tonic = key.tonicName
    return when {
        key.minor && tonic == "D" -> TuningAdvice(
            name = "Drop D",
            strings = listOf("D", "A", "D", "G", "B", "E"),
            note = "Baja la 6.ª cuerda de Mi a Re para tener el bajo en la tónica.",
        )
        !key.minor && tonic == "D" -> TuningAdvice(
            name = "Drop D",
            strings = listOf("D", "A", "D", "G", "B", "E"),
            note = "Opcional: con Drop D el bajo en Re suena más grave y cómodo.",
        )
        capo.fret >= 5 -> TuningAdvice(
            name = "Estándar (o Eb)",
            strings = listOf("E", "A", "D", "G", "B", "E"),
            note = "La cejilla está alta. Si te cuesta llegar a los agudos, afina todo un semitono abajo (Eb) y sube la cejilla un traste.",
        )
        else -> standard
    }
}

data class SongPlan(
    val key: KeyGuess?,
    val capo: CapoSuggestion,
    val tuning: TuningAdvice,
    val originalChords: List<String>,
    val playChords: List<String>,
    val instrument: Instrument = Instrument.GUITAR,
)
