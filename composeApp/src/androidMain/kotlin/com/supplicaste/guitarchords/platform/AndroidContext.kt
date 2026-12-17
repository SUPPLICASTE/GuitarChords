package com.supplicaste.guitarchords.platform

import android.content.Context
import android.net.Uri

/**
 * Guarda el contexto de la aplicación para abrir enlaces, localizar la carpeta
 * de datos y lanzar los selectores de archivo al exportar o compartir.
 */
object AndroidContext {
    var application: Context? = null
    var launchCreateDocument: ((String) -> Unit)? = null
    var createDocumentCallback: ((Uri?) -> Unit)? = null
    var launchOpenDocumentTree: (((Uri?) -> Unit) -> Unit)? = null
    var openTreeCallback: ((Uri?) -> Unit)? = null
}
