package com.supplicaste.guitarchords.platform

import java.awt.Desktop
import java.io.File
import java.net.URI
import java.util.TimeZone

actual fun openInBrowser(url: String) {
    runCatching { Desktop.getDesktop().browse(URI(url)) }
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
