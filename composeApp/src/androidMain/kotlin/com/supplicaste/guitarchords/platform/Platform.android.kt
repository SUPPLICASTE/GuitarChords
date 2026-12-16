package com.supplicaste.guitarchords.platform

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.TimeZone
import kotlin.coroutines.resume

actual fun openInBrowser(url: String) {
    val context = AndroidContext.application ?: return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

actual suspend fun saveMusicXml(fileName: String, content: String): String? {
    val context = AndroidContext.application ?: return "No se pudo guardar la partitura"
    val uri = suspendCancellableCoroutine<Uri?> { continuation ->
        val launch = AndroidContext.launchCreateDocument
        if (launch == null) {
            continuation.resume(null)
            return@suspendCancellableCoroutine
        }
        AndroidContext.createDocumentCallback = { result ->
            if (continuation.isActive) continuation.resume(result)
        }
        continuation.invokeOnCancellation {
            AndroidContext.createDocumentCallback = null
        }
        Handler(Looper.getMainLooper()).post { launch(fileName) }
    } ?: return null
    return withContext(Dispatchers.IO) {
        runCatching {
            val output = context.contentResolver.openOutputStream(uri)
                ?: error("No se pudo abrir el archivo")
            output.use { stream -> stream.write(content.toByteArray(Charsets.UTF_8)) }
        }.fold(
            onSuccess = { "Partitura exportada" },
            onFailure = { "No se pudo guardar la partitura" },
        )
    }
}

actual fun storageDir(): String =
    (AndroidContext.application?.filesDir ?: return "").absolutePath

actual fun utcOffsetMinutes(): Int =
    TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun platformLabel(): String = "Android ${Build.VERSION.RELEASE}"
