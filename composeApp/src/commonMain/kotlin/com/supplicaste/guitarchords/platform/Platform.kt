package com.supplicaste.guitarchords.platform

/**
 * Un archivo MusicXML listo para exportar o compartir.
 */
data class ExportFile(val fileName: String, val content: String)

/**
 * Abre un enlace en el navegador del sistema.
 */
expect fun openInBrowser(url: String)

/**
 * Carpeta propia de la app donde se guardan los datos.
 */
expect fun storageDir(): String

/**
 * Desfase de la zona horaria local respecto a UTC, en minutos.
 */
expect fun utcOffsetMinutes(): Int

/**
 * Milisegundos desde la época.
 */
expect fun nowMillis(): Long

/**
 * Descripción corta de la plataforma, para la pantalla de ajustes.
 */
expect fun platformLabel(): String

/**
 * Pide al usuario dónde guardar una partitura MusicXML y escribe [content].
 * Devuelve el mensaje para mostrar o null si el usuario cancela.
 */
expect suspend fun saveMusicXml(fileName: String, content: String): String?

/**
 * Abre el menú de compartir del sistema con una partitura MusicXML.
 * Devuelve el mensaje para mostrar o null si no hay con quién compartir.
 */
expect suspend fun shareMusicXml(fileName: String, content: String): String?

/**
 * Pide una carpeta al usuario y guarda en ella todas las partituras de [files].
 * No sobrescribe archivos existentes. Devuelve el mensaje o null si cancela.
 */
expect suspend fun exportMusicXmlFiles(files: List<ExportFile>): String?

/** Indica si la plataforma permite compartir archivos a otras apps. */
expect fun canShareMusicXml(): Boolean

/** Añade « (2)», « (3)»… antes de la extensión si el nombre ya está en [used]. */
internal fun uniqueFileName(fileName: String, used: Set<String>): String {
    val safe = fileName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "cancion.musicxml" }
    if (safe.lowercase() !in used) return safe
    val dot = safe.lastIndexOf('.')
    val base = if (dot > 0) safe.substring(0, dot) else safe
    val ext = if (dot > 0) safe.substring(dot) else ""
    var index = 2
    while (true) {
        val candidate = "$base ($index)$ext"
        if (candidate.lowercase() !in used) return candidate
        index++
    }
}
