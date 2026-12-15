package com.supplicaste.guitarchords.music

data class PickingPattern(
    val name: String,
    val steps: List<Int>,
    val hint: String,
)

/** Patrones de punteo con arpegio. Cada paso indica la cuerda: 0 = 6.ª, 5 = 1.ª. */
val PICKING_PATTERNS = listOf(
    PickingPattern(
        name = "Arpegio básico",
        steps = listOf(0, 3, 2, 1, 0, 3, 2, 1),
        hint = "Bajo, 3.ª, 2.ª y 1.ª cuerda. Va bien en 4/4 y baladas.",
    ),
    PickingPattern(
        name = "Arpegio descendente",
        steps = listOf(0, 1, 2, 3, 2, 1, 0, 1),
        hint = "Del grave al agudo y vuelta. Suena suave en canciones lentas.",
    ),
    PickingPattern(
        name = "Travis",
        steps = listOf(0, 3, 1, 3, 0, 2, 1, 2),
        hint = "Bajo alterno con la melodía en las cuerdas agudas.",
    ),
    PickingPattern(
        name = "Vals",
        steps = listOf(0, 2, 3, 2, 0, 1, 0, 1),
        hint = "Para canciones en 3/4 o 6/8.",
    ),
)

val STRUM_PATTERNS = listOf(
    "↓ · ↓ ↑ · ↑ ↓ ↑",
    "↓ ↓ ↑ ↑ ↓ ↑",
    "↓ · · ↑ · ↓ ↑",
    "↓ ↓ ↓ ↓",
)

private val STRING_LABELS = listOf("E", "A", "D", "G", "B", "e")

private fun fretCell(shape: ChordShape, stringIndex: Int): String {
    val fret = shape.fretOn(stringIndex)
    return when {
        fret < 0 -> " x"
        fret == 0 -> " 0"
        else -> fret.toString().padStart(2, ' ')
    }
}

/** Dibuja el patrón de punteo sobre la forma del acorde, en ASCII. */
fun renderPickingTab(shape: ChordShape, pattern: PickingPattern): List<String> {
    val lines = mutableListOf<String>()
    for (stringIndex in 5 downTo 0) {
        val cells = pattern.steps.map { step ->
            if (step == stringIndex) fretCell(shape, stringIndex) else " -"
        }
        lines += STRING_LABELS[stringIndex] + "|" + cells.joinToString("") + "|"
    }
    return lines
}

/** Dibuja los trastes de un acorde en ASCII, útil cuando no hay diagrama. */
fun renderChordTab(shape: ChordShape): List<String> {
    val lines = mutableListOf<String>()
    for (stringIndex in 5 downTo 0) {
        val fret = shape.fretOn(stringIndex)
        val cell = when {
            fret < 0 -> "x"
            fret == 0 -> "0"
            else -> fret.toString()
        }
        lines += STRING_LABELS[stringIndex] + "|" + cell.padEnd(2, ' ')
    }
    return lines
}
