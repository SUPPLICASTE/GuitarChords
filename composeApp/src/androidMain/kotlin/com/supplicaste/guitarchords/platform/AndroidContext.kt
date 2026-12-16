package com.supplicaste.guitarchords.platform

import android.content.Context
import android.net.Uri

/**
 * Guarda el contexto de la aplicación para abrir enlaces, localizar la carpeta
 * de datos y lanzar el selector de archivo al exportar una partitura.
 */
object AndroidContext {
    var application: Context? = null
    var launchCreateDocument: ((String) -> Unit)? = null
    var createDocumentCallback: ((Uri?) -> Unit)? = null
}
