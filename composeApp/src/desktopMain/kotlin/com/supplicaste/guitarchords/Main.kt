package com.supplicaste.guitarchords

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "GuitarChords",
        state = rememberWindowState(size = DpSize(1120.dp, 820.dp)),
    ) {
        App()
    }
}
