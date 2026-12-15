package com.supplicaste.guitarchords

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supplicaste.guitarchords.ui.AppState
import com.supplicaste.guitarchords.ui.AppTab
import com.supplicaste.guitarchords.ui.screens.HistoryScreen
import com.supplicaste.guitarchords.ui.screens.RecapScreen
import com.supplicaste.guitarchords.ui.screens.SavedScreen
import com.supplicaste.guitarchords.ui.screens.SearchScreen
import com.supplicaste.guitarchords.ui.screens.SettingsScreen
import com.supplicaste.guitarchords.ui.screens.SongScreen
import com.supplicaste.guitarchords.ui.theme.GuitarChordsTheme
import com.supplicaste.guitarchords.util.monthLabel
import com.supplicaste.guitarchords.util.plural

@Composable
fun App() {
    val scope = rememberCoroutineScope()
    val state = remember { AppState(scope) }

    GuitarChordsTheme(darkTheme = state.darkTheme) {
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(state.message) {
            val text = state.message ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(text)
            state.clearMessage()
        }

        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (state.selected == null) {
                        AppBottomBar(state)
                    }
                },
            ) { padding ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(modifier = Modifier.widthIn(max = 1000.dp).fillMaxSize()) {
                        val open = state.selected
                        if (open != null) {
                            SongScreen(state = state, open = open)
                        } else {
                            when (state.tab) {
                                AppTab.SEARCH -> SearchScreen(state)
                                AppTab.HISTORY -> HistoryScreen(state)
                                AppTab.SAVED -> SavedScreen(state)
                                AppTab.RECAP -> RecapScreen(state)
                                AppTab.SETTINGS -> SettingsScreen(state)
                            }
                        }
                    }
                }
            }
        }

        state.recapPrompt?.let { recap ->
            AlertDialog(
                onDismissRequest = state::dismissRecapPrompt,
                title = { Text("Tu resumen de ${monthLabel(recap.monthKey)}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = plural(recap.totalRequests, "canción pedida", "canciones pedidas"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            plural(recap.distinctSongs, "distinta", "distintas") + " · " +
                                plural(recap.distinctArtists, "artista", "artistas") + " · " +
                                plural(recap.newSaved, "guardada", "guardadas"),
                        )
                        recap.topSong?.let { song ->
                            Text(
                                text = "La más pedida: ${song.title} (${song.artist})",
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        state.dismissRecapPrompt()
                        state.selectTab(AppTab.RECAP)
                    }) { Text("Ver resumen") }
                },
                dismissButton = {
                    TextButton(onClick = state::dismissRecapPrompt) { Text("Ahora no") }
                },
                modifier = Modifier.fillMaxWidth(0.9f),
            )
        }
    }
}

@Composable
private fun AppBottomBar(state: AppState) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        NavigationBarItem(
            selected = state.tab == AppTab.SEARCH,
            onClick = { state.selectTab(AppTab.SEARCH) },
            icon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            label = { Text("Buscar") },
        )
        NavigationBarItem(
            selected = state.tab == AppTab.HISTORY,
            onClick = { state.selectTab(AppTab.HISTORY) },
            icon = { Icon(Icons.Rounded.List, contentDescription = null) },
            label = { Text("Historial") },
        )
        NavigationBarItem(
            selected = state.tab == AppTab.SAVED,
            onClick = { state.selectTab(AppTab.SAVED) },
            icon = { Icon(Icons.Rounded.Favorite, contentDescription = null) },
            label = { Text("Guardadas") },
        )
        NavigationBarItem(
            selected = state.tab == AppTab.RECAP,
            onClick = { state.selectTab(AppTab.RECAP) },
            icon = { Icon(Icons.Rounded.DateRange, contentDescription = null) },
            label = { Text("Resumen") },
        )
        NavigationBarItem(
            selected = state.tab == AppTab.SETTINGS,
            onClick = { state.selectTab(AppTab.SETTINGS) },
            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            label = { Text("Ajustes") },
        )
    }
}
