package com.supplicaste.guitarchords

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.supplicaste.guitarchords.platform.AndroidContext

class MainActivity : ComponentActivity() {
    private val createDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/xml")) { uri ->
            val callback = AndroidContext.createDocumentCallback
            AndroidContext.createDocumentCallback = null
            callback?.invoke(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidContext.application = applicationContext
        AndroidContext.launchCreateDocument = { fileName ->
            createDocumentLauncher.launch(fileName)
        }
        enableEdgeToEdge()
        setContent { App() }
    }
}
