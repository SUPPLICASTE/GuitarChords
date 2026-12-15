package com.supplicaste.guitarchords.platform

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
