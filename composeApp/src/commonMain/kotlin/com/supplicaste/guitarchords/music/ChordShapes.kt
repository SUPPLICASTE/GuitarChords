package com.supplicaste.guitarchords.music

/**
 * Forma de un acorde en la guitarra.
 *
 * [frets] son los trastes absolutos de la 6.ª a la 1.ª cuerda: -1 = no se toca,
 * 0 = al aire. [baseFret] es el primer traste que dibuja el diagrama.
 */
data class ChordShape(
    val name: String,
    val frets: List<Int>,
    val baseFret: Int,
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

/** Formas abiertas y habituales, de la 6.ª a la 1.ª cuerda. */
private val OPEN_SHAPES: Map<String, List<Int>> = mapOf(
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
    "A7sus4" to listOf(-1, 0, 2, 0, 3, 0),
    "D/F#" to listOf(2, -1, 0, 2, 3, 2),
    "G/B" to listOf(-1, 2, 0, 0, 0, 3),
)

private data class MovableShape(
    val offsets: List<Int>,
    val rootString: Int, // 5 = cuerda de La, 6 = cuerda de Mi grave
)

private fun movablePatterns(quality: ChordQuality): List<MovableShape> = when (quality) {
    ChordQuality.MINOR -> listOf(
        MovableShape(listOf(0, 2, 2, 0, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 2, 1, 0), 5),
    )
    ChordQuality.DOM7 -> listOf(
        MovableShape(listOf(0, 2, 0, 1, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 0, 2, 0), 5),
    )
    ChordQuality.MIN7 -> listOf(
        MovableShape(listOf(0, 2, 2, 0, 3, 0), 6),
        MovableShape(listOf(-1, 0, 2, 0, 1, 0), 5),
    )
    ChordQuality.MAJ7 -> listOf(
        MovableShape(listOf(0, 2, 1, 1, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 1, 2, 0), 5),
    )
    ChordQuality.SUS4 -> listOf(
        MovableShape(listOf(0, 2, 2, 2, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 2, 3, 0), 5),
    )
    ChordQuality.SUS2 -> listOf(
        MovableShape(listOf(0, 2, 4, 4, 0, 0), 6),
    )
    ChordQuality.DIM, ChordQuality.AUG -> emptyList()
    ChordQuality.OTHER, ChordQuality.MAJOR -> listOf(
        MovableShape(listOf(0, 2, 2, 1, 0, 0), 6),
        MovableShape(listOf(-1, 0, 2, 2, 2, 0), 5),
    )
}

private fun closedFretFor(rootPc: Int, rootString: Int): Int {
    val openPc = if (rootString == 6) 4 else 9
    return ((rootPc - openPc) % 12 + 12) % 12
}

private fun baseFretFor(frets: List<Int>): Int {
    val pressed = frets.filter { it > 0 }
    if (pressed.isEmpty()) return 1
    // Si hay cuerdas al aire, el diagrama debe mostrar la cejuela.
    if (frets.any { it == 0 }) return 1
    val lowest = pressed.min()
    return if (lowest <= 1) 1 else lowest
}

fun shapeFor(name: String): ChordShape? {
    val parsed = parseChordName(name) ?: return null
    val canonical = canonicalChordName(name) ?: return null

    OPEN_SHAPES[canonical]?.let { frets ->
        return ChordShape(canonical, frets, baseFretFor(frets))
    }

    val candidates = movablePatterns(parsed.quality).mapNotNull { pattern ->
        val fret = closedFretFor(parsed.root, pattern.rootString)
        if (fret == 0) return@mapNotNull null
        if (fret > 11) return@mapNotNull null
        val frets = pattern.offsets.map { offset -> if (offset == MUTE) MUTE else offset + fret }
        ChordShape(canonical, frets, baseFretFor(frets))
    }

    return candidates.minByOrNull { shape ->
        shape.frets.filter { it > 0 }.minOrNull() ?: 99
    }
}

/** Acordes que se tocan sin cejilla y son cómodos para principiantes. */
val EASY_OPEN_CHORDS: Set<String> = setOf(
    "C", "D", "E", "G", "A", "Am", "Dm", "Em", "C7", "D7", "E7", "G7", "A7",
    "Am7", "Dm7", "Em7", "Cmaj7", "Dsus4", "Asus4", "Esus4", "Dsus2", "Asus2",
    "Cadd9", "Gadd9",
)
