package com.supplicaste.guitarchords.music

import kotlinx.serialization.Serializable

/**
 * Instrumento con el que se toca la canción. La app adapta acordes, diagramas,
 * cejilla, afinación y patrones de punteo a cada uno.
 */
@Serializable
enum class Instrument(
    val label: String,
    val plural: String,
    val stringLabels: List<String>,
    val tuningName: String,
    val tuningNote: String,
) {
    GUITAR(
        label = "Guitarra",
        plural = "guitarras",
        stringLabels = listOf("E", "A", "D", "G", "B", "e"),
        tuningName = "Estándar",
        tuningNote = "Afinación de fábrica, de la 6.ª a la 1.ª cuerda.",
    ),
    UKULELE(
        label = "Ukelele",
        plural = "ukeleles",
        stringLabels = listOf("G", "C", "E", "A"),
        tuningName = "Estándar (GCEA)",
        tuningNote = "Afinación de ukelele de la 4.ª a la 1.ª cuerda: Sol, Do, Mi, La.",
    ),
    ;

    val stringCount: Int get() = stringLabels.size

    /** Nombre de la cuerda contando desde la más grave (1 = la más grave). */
    fun stringName(index: Int): String =
        stringLabels.getOrElse(index) { "?" }
}
