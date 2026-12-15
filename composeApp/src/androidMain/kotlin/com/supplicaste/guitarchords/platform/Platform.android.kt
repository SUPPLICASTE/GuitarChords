package com.supplicaste.guitarchords.platform

import android.content.Intent
import android.net.Uri
import android.os.Build
import java.util.TimeZone

actual fun openInBrowser(url: String) {
    val context = AndroidContext.application ?: return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

actual fun storageDir(): String =
    (AndroidContext.application?.filesDir ?: return "").absolutePath

actual fun utcOffsetMinutes(): Int =
    TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun platformLabel(): String = "Android ${Build.VERSION.RELEASE}"
