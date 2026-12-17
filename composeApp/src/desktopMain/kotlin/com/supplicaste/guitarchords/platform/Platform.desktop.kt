package com.supplicaste.guitarchords.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import java.util.TimeZone
import javax.swing.JFileChooser

actual fun openInBrowser(url: String) {
    runCatching { Desktop.getDesktop().browse(URI(url)) }
}

actual suspend fun saveMusicXml(fileName: String, content: String): String? {
    val target = runCatching {
        onEdt {
            val dialog = FileDialog(null as Frame?, "Guardar partitura MusicXML", FileDialog.SAVE)
            dialog.file = fileName
            dialog.isVisible = true
            val directory = dialog.directory
            val chosen = dialog.file
            dialog.dispose()
            if (directory == null || chosen.isNullOrBlank()) null else File(directory, chosen)
        }
    }.getOrNull() ?: return null
    return withContext(Dispatchers.IO) {
        runCatching {
            val withExtension = if (target.name.contains('.')) {
                target
            } else {
                File(target.parentFile, target.name + ".musicxml")
            }
            withExtension.writeText(content, Charsets.UTF_8)
            withExtension.name
        }.fold(
            onSuccess = { name -> "Partitura exportada: $name" },
            onFailure = { "No se pudo guardar la partitura" },
        )
    }
}

actual suspend fun shareMusicXml(fileName: String, content: String): String? = null

private var lastExportDirectory: File? = null

actual suspend fun exportMusicXmlFiles(files: List<ExportFile>): String? {
    if (files.isEmpty()) return "No hay canciones guardadas para exportar"
    val directory = runCatching {
        onEdt {
            val chooser = JFileChooser(lastExportDirectory).apply {
                dialogTitle = "Elige una carpeta para las partituras MusicXML"
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                isAcceptAllFileFilterUsed = false
            }
            val result = chooser.showDialog(null, "Exportar aquí")
            if (result == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
        }
    }.getOrNull() ?: return null
    lastExportDirectory = directory
    return withContext(Dispatchers.IO) {
        runCatching {
            if (!directory.exists() && !directory.mkdirs()) error("Sin carpeta")
            val used = directory.list()?.map { it.lowercase() }?.toMutableSet() ?: mutableSetOf()
            var saved = 0
            for (file in files) {
                val name = uniqueFileName(file.fileName, used)
                used += name.lowercase()
                File(directory, name).writeText(file.content, Charsets.UTF_8)
                saved++
            }
            if (saved == 1) "Se exportó 1 partitura en ${directory.absolutePath}" else
                "Se exportaron $saved partituras en ${directory.absolutePath}"
        }.getOrElse { "No se pudo exportar ninguna partitura" }
    }
}

actual fun canShareMusicXml(): Boolean = false

private fun <T> onEdt(block: () -> T): T {
    if (EventQueue.isDispatchThread()) return block()
    var result: Result<T>? = null
    EventQueue.invokeAndWait { result = runCatching(block) }
    return result!!.getOrThrow()
}

actual fun storageDir(): String {
    val base = File(System.getProperty("user.home"), "GuitarChords")
    if (!base.exists()) base.mkdirs()
    return base.absolutePath
}

actual fun utcOffsetMinutes(): Int =
    TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun platformLabel(): String =
    "Windows ${System.getProperty("os.version")}"
