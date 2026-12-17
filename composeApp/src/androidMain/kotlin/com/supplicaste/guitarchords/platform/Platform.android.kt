package com.supplicaste.guitarchords.platform

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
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

actual suspend fun shareMusicXml(fileName: String, content: String): String? {
    val context = AndroidContext.application ?: return null
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "musicxml").apply { mkdirs() }
            val safeName = File(fileName).name.ifBlank { "cancion.musicxml" }
            val target = File(dir, safeName)
            target.writeText(content, Charsets.UTF_8)
            target
        }.getOrNull()
    } ?: return "No se pudo preparar la partitura"
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull() ?: return "No se pudo preparar la partitura"

    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/vnd.recordare.musicxml+xml"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, file.name)
        clipData = ClipData.newUri(context.contentResolver, file.name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, "Compartir partitura MusicXML").apply {
        if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return withContext(Dispatchers.Main) {
        runCatching {
            context.startActivity(chooser)
            "Partitura lista para compartir"
        }.getOrElse { "No hay apps para compartir archivos" }
    }
}

actual suspend fun exportMusicXmlFiles(files: List<ExportFile>): String? {
    if (files.isEmpty()) return "No hay canciones guardadas para exportar"
    val context = AndroidContext.application ?: return "No se pudo exportar"
    val treeUri = suspendCancellableCoroutine<Uri?> { continuation ->
        val launch = AndroidContext.launchOpenDocumentTree
        if (launch == null) {
            continuation.resume(null)
            return@suspendCancellableCoroutine
        }
        launch { result ->
            if (continuation.isActive) continuation.resume(result)
        }
        continuation.invokeOnCancellation {
            AndroidContext.openTreeCallback = null
        }
    } ?: return null

    return withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val existing = existingDocumentNames(context, treeUri)
            val used = existing.toMutableSet()
            var saved = 0
            for (file in files) {
                val name = uniqueFileName(file.fileName, used)
                used += name.lowercase()
                val docUri = DocumentsContract.createDocument(
                    resolver,
                    treeUri,
                    "application/vnd.recordare.musicxml+xml",
                    name,
                ) ?: continue
                val output = resolver.openOutputStream(docUri) ?: continue
                output.use { stream -> stream.write(file.content.toByteArray(Charsets.UTF_8)) }
                saved++
            }
            if (saved == 0) "No se pudo exportar ninguna partitura" else
                if (saved == 1) "Se exportó 1 partitura" else "Se exportaron $saved partituras"
        }.getOrElse { "No se pudo exportar ninguna partitura" }
    }
}

actual fun canShareMusicXml(): Boolean = true

/** Nombres de archivo que ya hay dentro de la carpeta elegida. */
private fun existingDocumentNames(context: Context, treeUri: Uri): Set<String> {
    val names = mutableSetOf<String>()
    val childrenUri = runCatching {
        DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri),
        )
    }.getOrNull() ?: return names
    val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
    runCatching {
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (column >= 0) {
                while (cursor.moveToNext()) {
                    cursor.getString(column)?.let { names += it.lowercase() }
                }
            }
        }
    }
    return names
}

actual fun storageDir(): String =
    (AndroidContext.application?.filesDir ?: return "").absolutePath

actual fun utcOffsetMinutes(): Int =
    TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun platformLabel(): String = "Android ${Build.VERSION.RELEASE}"
