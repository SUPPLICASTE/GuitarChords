package com.supplicaste.guitarchords

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.supplicaste.guitarchords.platform.AndroidContext

class MainActivity : ComponentActivity() {
    private val createDocumentLauncher =
        registerForActivityResult(
            ActivityResultContracts.CreateDocument(MUSICXML_MIME),
        ) { uri ->
            val callback = AndroidContext.createDocumentCallback
            AndroidContext.createDocumentCallback = null
            callback?.invoke(uri)
        }

    private val openTreeLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            val callback = AndroidContext.openTreeCallback
            AndroidContext.openTreeCallback = null
            callback?.invoke(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidContext.application = applicationContext
        AndroidContext.launchCreateDocument = { fileName ->
            createDocumentLauncher.launch(fileName)
        }
        AndroidContext.launchOpenDocumentTree = { deliver ->
            AndroidContext.openTreeCallback = deliver
            openTreeLauncher.launch(null)
        }
        enableEdgeToEdge()
        setContent { App() }
    }
}

internal const val MUSICXML_MIME = "application/vnd.recordare.musicxml+xml"
