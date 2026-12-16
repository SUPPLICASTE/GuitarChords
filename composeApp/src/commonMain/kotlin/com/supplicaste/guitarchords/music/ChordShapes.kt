package com.supplicaste.guitarchords.music

/**
 * Forma de un acorde.
 *
 * [frets] son los trastes absolutos de la cuerda más grave a la más aguda:
 * -1 = no se toca, 0 = al aire. [baseFret] es el primer traste que dibuja el
 * diagrama y [instrument] indica cuántas cuerdas tiene y cómo se llaman.
 */
data class ChordShape(
    val name: String,
    val frets: List<Int>,
    val baseFret: Int,
    val instrument: Instrument = Instrument.GUITAR,
) {
    val isBarre: Boolean
        get() {
            val pressed = frets.filter { it > 0 }
            if (pressed.isEmpty()) return false
            val lowest = pressed.min()
            val sameFret = frets.count { it == lowest }
            if (sameFret < 2) return false
            // La cejilla pisa el traste más grave de la forma o el primero del mástil.
            return lowest == 1 || baseFret == lowest
        }

    fun fretOn(string: Int): Int = frets.getOrElse(string) { -1 }
}

private const val MUTE = -1

/** Formas abiertas y habituales de guitarra, de la 6.ª a la 1.ª cuerda. */
private val GUITAR_OPEN_SHAPES: Map<String, List<Int>> = mapOf(
    "C" to listOf(-1, 3, 2, 0, 1, 0),
    "Cmaj7" to listOf(-1, 3, 2, 0, 0, 0),
    "C7" to listOf(-1, 3, 2, 3, 1, 0),
    "Cm" to listOf(-1, 3, 5, 5, 4, 3),
    "D" to listOf(-1, -1, 0, 2, 3, 2),
    "Dm" to listOf(-1, -1, 0, 2, 3, 1),
    "D7" to listOf(-1, -1, 0, 2, 1, 2),
    "Dm7" to listOf(-1, -1, 0, 2, 1, 1),
    "Dsus4" to listOf(-1, -1, 0, 2, 3, 3),
    "Dsus2" to listOf(-1, -1, 0, 2, 3, 0),
    "E" to listOf(0, 2, 2, 1, 0, 0),
    "Em" to listOf(0, 2, 2, 0, 0, 0),
    "E7" to listOf(0, 2, 0, 1, 0, 0),
    "Em7" to listOf(0, 2, 2, 0, 3, 0),
    "Emaj7" to listOf(0, 2, 1, 1, 0, 0),
    "Esus4" to listOf(0, 2, 2, 2, 0, 0),
    "F" to listOf(1, 3, 3, 2, 1, 1),
    "Fm" to listOf(1, 3, 3, 1, 1, 1),
    "F7" to listOf(1, 3, 1, 2, 1, 1),
    "Fmaj7" to listOf(-1, -1, 3, 2, 1, 0),
    "G" to listOf(3, 2, 0, 0, 0, 3),
    "G7" to listOf(3, 2, 0, 0, 0, 1),
    "Gm" to listOf(3, 5, 5, 3, 3, 3),
    "A" to listOf(-1, 0, 2, 2, 2, 0),
    "Am" to listOf(-1, 0, 2, 2, 1, 0),
    "A7" to listOf(-1, 0, 2, 0, 2, 0),
    "Am7" to listOf(-1, 0, 2, 0, 1, 0),
    "Amaj7" to listOf(-1, 0, 2, 1, 2, 0),
    "Asus4" to listOf(-1, 0, 2, 2, 3, 0),
    "Asus2" to listOf(-1, 0, 2, 2, 0, 0),
    "B" to listOf(-1, 2, 4, 4, 4, 2),
    "Bm" to listOf(-1, 2, 4, 4, 3, 2),
    "B7" to listOf(-1, 2, 1, 2, 0, 2),
    "Bm7" to listOf(-1, 2, 4, 2, 3, 2),
    "Bb" to listOf(-1, 1, 3, 3, 3, 1),
    "Bbm" to listOf(-1, 1, 3, 3, 2, 1),
    "Eb" to listOf(-1, 6, 5, 3, 4, 3),
    "Ebm" to listOf(-1, 6, 8, 8, 7, 6),
    "Ab" to listOf(4, 6, 6, 5, 4, 4),
    "Abm" to listOf(4, 6, 6, 4, 4, 4),
    "Db" to listOf(-1, 4, 6, 6, 6, 4),
    "C#" to listOf(-1, 4, 6, 6, 6, 4),
    "C#m" to listOf(-1, 4, 6, 6, 5, 4),
    "F#m" to listOf(2, 4, 4, 2, 2, 2),
    "F#" to listOf(2, 4, 4, 3, 2, 2),
    "G#m" to listOf(4, 6, 6, 4, 4, 4),
    "G#" to listOf(4, 6, 6, 5, 4, 4),
    "Adim" to listOf(-1, 0, 1, 2, 1, -1),
    "Cadd9" to listOf(-1, 3, 2, 0, 3, 0),
    "Gadd9" to listOf(3, 2, 0, 2, 0, 3),
    "Aadd9" to listOf(-1, 0, 2, 4, 2, 0),
    "Eadd9" to listOf(0, 2, 2, 1, 0, 2),
    "A7sus4" to listOf(-1, 0, 2, 0, 3, 0),
    "D7sus4" to listOf(-1, -1, 0, 2, 1, 3),
    "E7sus4" to listOf(0, 2, 0, 2, 0, 0),
    "G7sus4" to listOf(3, 3, 0, 0, 1, 1),
    "C7sus4" to listOf(-1, 3, 3, 3, 1, 1),
    "C6" to listOf(-1, 3, 2, 2, 1, 0),
    "Cm6" to listOf(-1, 3, 1, 2, 1, 3),
    "D6" to listOf(-1, -1, 0, 2, 0, 2),
    "Dm6" to listOf(-1, -1, 0, 2, 0, 1),
    "E6" to listOf(0, 2, 2, 1, 2, 0),
    "Em6" to listOf(0, 2, 2, 0, 2, 0),
    "A6" to listOf(-1, 0, 2, 2, 2, 2),
    "Am6" to listOf(-1, 0, 2, 2, 1, 2),
    "G6" to listOf(3, 2, 0, 0, 0, 0),
    "A#6" to listOf(-1, 1, 3, 0, 3, -1),
    "C9" to listOf(-1, 3, 2, 3, 3, -1),
    "E9" to listOf(0, 2, 0, 1, 0, 2),
    "G9" to listOf(3, -1, 3, 2, 3, -1),
    "A9" to listOf(-1, 0, 2, 4, 2, 3),
    "Am9" to listOf(-1, 0, 2, 4, 1, 3),
    "Em9" to listOf(0, 2, 2, 0, 3, 2),
    "Bm7b5" to listOf(-1, 2, 3, 2, 3, -1),
    "F#m7b5" to listOf(2, -1, 2, 2, 1, -1),
    "Em7b5" to listOf(0, 1, 2, 0, 3, 0),
    "Am7b5" to listOf(-1, 0, 1, 2, 1, 3),
    "Dm7b5" to listOf(-1, -1, 0, 1, 1, 1),
    "Gm7b5" to listOf(3, -1, 3, 3, 2, -1),
    "Bdim7" to listOf(-1, 2, 3, 1, 3, -1),
    "A#dim7" to listOf(-1, 1, 2, 0, 2, -1),
    "Cdim7" to listOf(-1, 3, 4, 2, 4, -1),
    "Ddim7" to listOf(-1, -1, 0, 1, 0, 1),
    "Edim7" to listOf(0, 1, 2, 0, 2, 0),
    "Gdim7" to listOf(3, 4, 5, 3, 5, 3),
    "Caug" to listOf(-1, 3, 2, 1, 1, 0),
    "Daug" to listOf(-1, -1, 0, 3, 3, 2),
    "Eaug" to listOf(0, 3, 2, 1, 1, 0),
    "Aaug" to listOf(-1, 0, 3, 2, 2, 1),
    "D/F#" to listOf(2, -1, 0, 2, 3, 2),
    "G/B" to listOf(-1, 2, 0, 0, 0, 3),
)

/** Formas abiertas y habituales de ukelele, de la 4.ª (G) a la 1.ª (A) cuerda. */
private val UKULELE_OPEN_SHAPES: Map<String, List<Int>> = mapOf(
    "C" to listOf(0, 0, 0, 3),
    "Cm" to listOf(0, 3, 3, 3),
    "C7" to listOf(0, 0, 0, 1),
    "Cmaj7" to listOf(0, 0, 0, 2),
    "Csus4" to listOf(0, 0, 1, 3),
    "Csus2" to listOf(0, 2, 3, 3),
    "D" to listOf(2, 2, 2, 0),
    "Dm" to listOf(2, 2, 1, 0),
    "D7" to listOf(2, 2, 2, 3),
    "Dm7" to listOf(2, 2, 1, 3),
    "Dsus4" to listOf(0, 2, 3, 0),
    "Dsus2" to listOf(2, 2, 0, 0),
    "E" to listOf(1, 4, 0, 2),
    "Em" to listOf(0, 4, 3, 2),
    "E7" to listOf(1, 2, 0, 2),
    "Em7" to listOf(0, 2, 0, 2),
    "Emaj7" to listOf(1, 3, 0, 2),
    "F" to listOf(2, 0, 1, 0),
    "Fm" to listOf(1, 0, 1, 3),
    "F7" to listOf(2, 3, 1, 3),
    "Fmaj7" to listOf(2, 4, 1, 3),
    "G" to listOf(0, 2, 3, 2),
    "Gm" to listOf(0, 2, 3, 1),
    "G7" to listOf(0, 2, 1, 2),
    "Gmaj7" to listOf(0, 2, 2, 2),
    "A" to listOf(2, 1, 0, 0),
    "Am" to listOf(2, 0, 0, 0),
    "A7" to listOf(0, 1, 0, 0),
    "Am7" to listOf(0, 0, 0, 0),
    "Amaj7" to listOf(1, 1, 0, 0),
    "Asus4" to listOf(2, 2, 0, 0),
    "B" to listOf(4, 3, 2, 2),
    "Bm" to listOf(4, 2, 2, 2),
    "B7" to listOf(2, 3, 2, 2),
    "Bm7" to listOf(2, 2, 2, 2),
    "A#" to listOf(3, 2, 1, 1),
    "A#m" to listOf(3, 1, 1, 1),
    "D#" to listOf(0, 3, 3, 1),
    "D#m" to listOf(3, 3, 2, 1),
    "C#" to listOf(1, 1, 1, 4),
    "F#" to listOf(3, 1, 2, 1),
    "F#m" to listOf(2, 1, 2, 0),
    "G#" to listOf(5, 3, 4, 3),
    "G#m" to listOf(1, 3, 4, 2),
)

private data class MovableShape(
    val offsets: List<Int>,
    val rootString: Int, // 5 = cuerda de La, 6 = cuerda de Mi grave
) {
    val openPc: Int get() = if (rootString == 6) 4 else 9
}

/** Forma móvil de ukelele: [rootString] es el índice de la cuerda que lleva la raíz. */
private data class UkeMovableShape(
    val offsets: List<Int>,
    val rootString: Int,
    val openPc: Int,
)

private fun movablePatterns(family: ChordFamily): List<MovableShape> = when (family) {
    ChordFamily.MINOR -> listOf(
        MovableShape(listOf(0, 2, 2, 0, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 2, 1, 0), 5),
    )
    ChordFamily.DOM7 -> listOf(
        MovableShape(listOf(0, 2, 0, 1, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 0, 2, 0), 5),
    )
    ChordFamily.MIN7 -> listOf(
        MovableShape(listOf(0, 2, 2, 0, 3, 0), 6),
        MovableShape(listOf(-1, 0, 2, 0, 1, 0), 5),
    )
    ChordFamily.MAJ7 -> listOf(
        MovableShape(listOf(0, 2, 1, 1, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 1, 2, 0), 5),
    )
    ChordFamily.SUS4 -> listOf(
        MovableShape(listOf(0, 2, 2, 2, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 2, 3, 0), 5),
    )
    ChordFamily.SUS2 -> listOf(
        MovableShape(listOf(0, 2, 4, 4, 0, 0), 6),
    )
    // Semidisminuido: la forma de Bm7b5, con la raíz en la 5.ª cuerda.
    ChordFamily.HALF_DIM -> listOf(
        MovableShape(listOf(-1, 0, 1, 0, 1, -1), 5),
        MovableShape(listOf(0, -1, 0, 0, -1, -1), 6),
    )
    ChordFamily.DIM -> listOf(
        MovableShape(listOf(-1, 0, 1, 2, 1, -1), 5),
    )
    ChordFamily.DIM7 -> listOf(
        MovableShape(listOf(0, 1, 2, 0, 2, 0), 6),
        MovableShape(listOf(-1, 0, 1, -1, 1, -1), 5),
    )
    ChordFamily.AUG -> listOf(
        MovableShape(listOf(0, 3, 2, 1, 1, 0), 6),
    )
    ChordFamily.SIX -> listOf(
        MovableShape(listOf(-1, 0, 2, 2, 2, 2), 5),
    )
    ChordFamily.MIN6 -> listOf(
        MovableShape(listOf(-1, 0, 2, 2, 1, 2), 5),
    )
    ChordFamily.ADD9 -> listOf(
        MovableShape(listOf(0, 2, 2, 1, 0, 2), 6),
    )
    ChordFamily.NINTH -> listOf(
        MovableShape(listOf(0, 2, 0, 1, 0, 2), 6),
    )
    ChordFamily.MIN9 -> listOf(
        MovableShape(listOf(-1, 0, 2, 4, 1, 3), 5),
    )
    ChordFamily.SIX_NINE -> listOf(
        MovableShape(listOf(0, 2, 1, 1, 2, 2), 6),
    )
    ChordFamily.DOM7_SUS4 -> listOf(
        MovableShape(listOf(0, 2, 0, 2, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 0, 3, 0), 5),
    )
    ChordFamily.MAJOR -> listOf(
        MovableShape(listOf(0, 2, 2, 1, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 2, 2, 0), 5),
    )
}

private fun ukuleleMovablePatterns(family: ChordFamily): List<UkeMovableShape> = when (family) {
    ChordFamily.MINOR, ChordFamily.MIN6, ChordFamily.MIN9 -> listOf(
        UkeMovableShape(listOf(0, -2, -2, -2), 0, 7), // forma de Am: 2-0-0-0
        UkeMovableShape(listOf(0, 3, 3, 3), 1, 0), // forma de Cm: 0-3-3-3
    )
    ChordFamily.DOM7, ChordFamily.DOM7_SUS4 -> listOf(
        UkeMovableShape(listOf(0, 0, 0, 1), 1, 0), // forma de C7: 0-0-0-1
        UkeMovableShape(listOf(0, 1, 0, 0), 3, 9), // forma de A7: 0-1-0-0
    )
    ChordFamily.MIN7, ChordFamily.HALF_DIM -> listOf(
        UkeMovableShape(listOf(0, 0, 0, 0), 3, 9), // Am7 transportable
    )
    ChordFamily.MAJ7 -> listOf(
        UkeMovableShape(listOf(0, 0, 0, 2), 1, 0), // forma de Cmaj7
    )
    ChordFamily.SUS4 -> listOf(
        UkeMovableShape(listOf(0, 0, 1, 3), 1, 0), // forma de Csus4
    )
    ChordFamily.SUS2 -> listOf(
        UkeMovableShape(listOf(0, 2, 3, 3), 1, 0), // forma de Csus2
    )
    // Disminuido: la forma de Cdim7 (1-3-2-3) sirve para las cuatro inversiones.
    ChordFamily.DIM, ChordFamily.DIM7 -> listOf(
        UkeMovableShape(listOf(1, 3, 2, 3), 1, 0),
    )
    ChordFamily.AUG -> listOf(
        UkeMovableShape(listOf(1, 0, 0, 3), 1, 0), // forma de Caug
    )
    ChordFamily.SIX, ChordFamily.SIX_NINE, ChordFamily.ADD9, ChordFamily.NINTH,
    ChordFamily.MAJOR -> listOf(
        UkeMovableShape(listOf(0, 0, 0, 3), 1, 0), // forma de C
        UkeMovableShape(listOf(0, 2, 3, 2), 0, 7), // forma de G
    )
}

private fun closedFretFor(rootPc: Int, openPc: Int): Int =
    ((rootPc - openPc) % 12 + 12) % 12

private fun baseFretFor(frets: List<Int>): Int {
    val pressed = frets.filter { it > 0 }
    if (pressed.isEmpty()) return 1
    // Si hay cuerdas al aire, el diagrama debe mostrar la cejuela.
    if (frets.any { it == 0 }) return 1
    val lowest = pressed.min()
    return if (lowest <= 1) 1 else lowest
}

fun shapeFor(name: String, instrument: Instrument = Instrument.GUITAR): ChordShape? {
    val parsed = parseChordName(name) ?: return null
    val canonical = canonicalChordName(name) ?: return null

    val openShapes = when (instrument) {
        Instrument.GUITAR -> GUITAR_OPEN_SHAPES
        Instrument.UKULELE -> UKULELE_OPEN_SHAPES
    }
    // Los acordes con bajo (D/F#, G/B) tienen forma propia con ese bajo.
    openShapes[parsed.original]?.let { shapeFrets ->
        return ChordShape(canonical, shapeFrets, baseFretFor(shapeFrets), instrument)
    }
    openShapes[canonical]?.let { shapeFrets ->
        return ChordShape(canonical, shapeFrets, baseFretFor(shapeFrets), instrument)
    }

    val family = chordFamily(parsed)
    val candidates = when (instrument) {
        Instrument.GUITAR -> movablePatterns(family).mapNotNull { pattern ->
            candidateShape(parsed.root, pattern.offsets, pattern.openPc, canonical, instrument)
        }
        Instrument.UKULELE -> ukuleleMovablePatterns(family).mapNotNull { pattern ->
            candidateShape(parsed.root, pattern.offsets, pattern.openPc, canonical, instrument)
        }
    }

    return candidates.minByOrNull { shape ->
        shape.frets.filter { it > 0 }.minOrNull() ?: 99
    }
}

/** Coloca una forma móvil sobre la raíz del acorde, sin bajar de la cejuela. */
private fun candidateShape(
    rootPc: Int,
    offsets: List<Int>,
    openPc: Int,
    canonical: String,
    instrument: Instrument,
): ChordShape? {
    val fret = closedFretFor(rootPc, openPc)
    if (fret > 11) return null
    val frets = offsets.map { offset -> if (offset == MUTE) MUTE else offset + fret }
    if (frets.any { it < MUTE }) return null
    if (frets.none { it >= 0 }) return null
    return ChordShape(canonical, frets, baseFretFor(frets), instrument)
}

/** Acordes que se tocan sin cejilla y son cómodos para principiantes. */
val EASY_OPEN_CHORDS: Set<String> = setOf(
    "C", "D", "E", "G", "A", "Am", "Dm", "Em", "C7", "D7", "E7", "G7", "A7",
    "Am7", "Dm7", "Em7", "Cmaj7", "Dsus4", "Asus4", "Esus4", "Dsus2", "Asus2",
    "Cadd9", "Gadd9",
)

/** Acordes de ukelele que se tocan al aire y resultan cómodos. */
val EASY_UKULELE_CHORDS: Set<String> = setOf(
    "C", "D", "E", "F", "G", "A", "Am", "Dm", "Em", "Cm", "Gm",
    "C7", "D7", "E7", "G7", "A7", "B7", "Am7", "Dm7", "Em7", "Gm7",
    "Cmaj7", "Gmaj7", "Amaj7", "Dsus4", "Asus4", "Csus4", "Dsus2",
)

fun easyOpenChords(instrument: Instrument): Set<String> = when (instrument) {
    Instrument.GUITAR -> EASY_OPEN_CHORDS
    Instrument.UKULELE -> EASY_UKULELE_CHORDS
}
