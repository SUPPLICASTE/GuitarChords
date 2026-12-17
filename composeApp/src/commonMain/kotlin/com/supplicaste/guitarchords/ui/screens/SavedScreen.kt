package com.supplicaste.guitarchords.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supplicaste.guitarchords.data.SavedSong
import com.supplicaste.guitarchords.ui.AppState
import com.supplicaste.guitarchords.util.civilFromMillis
import com.supplicaste.guitarchords.platform.utcOffsetMinutes
import com.supplicaste.guitarchords.util.plural
import com.supplicaste.guitarchords.util.two

@Composable
fun SavedScreen(state: AppState) {
    var pendingDelete by remember { mutableStateOf<SavedSong?>(null) }
    val filter = state.savedFilter
    val songs = state.savedSongs.filter {
        filter.isBlank() ||
            it.title.contains(filter, ignoreCase = true) ||
            it.artist.contains(filter, ignoreCase = true)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(
                text = "Tus canciones",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "${plural(state.savedCount, "guardada", "guardadas")} · toca para abrir",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.size(10.dp))
            Button(
                onClick = state::exportSavedSongs,
                enabled = state.savedCount > 0 && !state.exporting,
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(if (state.exporting) "Exportando…" else "Exportar todas (MusicXML)")
            }
            Spacer(Modifier.size(12.dp))
            OutlinedTextField(
                value = filter,
                onValueChange = { state.savedFilter = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Buscar en guardadas") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )
        }

        if (songs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        modifier = Modifier.size(42.dp),
                        tint = MaterialTheme.colorScheme.outline,
                    )
                    Text(
                        text = if (filter.isBlank()) "Todavía no has guardado canciones" else "Sin resultados",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Abre una canción y pulsa el marcador para tenerla aquí.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(songs, key = { it.id }) { song ->
                    SavedRow(
                        song = song,
                        onOpen = { state.openSaved(song) },
                        onDelete = { pendingDelete = song },
                    )
                }
            }
        }
    }

    pendingDelete?.let { song ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Eliminar canción") },
            text = { Text("¿Quitar «${song.title}» de tus canciones guardadas?") },
            confirmButton = {
                TextButton(onClick = {
                    state.deleteSaved(song.id)
                    pendingDelete = null
                }) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun SavedRow(song: SavedSong, onOpen: () -> Unit, onDelete: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title.ifBlank { "Sin título" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Text(
                    text = song.artist.ifBlank { "Artista desconocido" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                val extras = buildList {
                    if (song.keyLabel.isNotBlank()) add(song.keyLabel)
                    if (song.capoFret > 0) add("cejilla ${song.capoFret}")
                    add("x${song.openCount}")
                }
                Text(
                    text = extras.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
                val date = civilFromMillis(song.savedAt, utcOffsetMinutes())
                Text(
                    text = "guardada el ${two(date.day)}/${two(date.month)}/${date.year}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Eliminar",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
