package com.supplicaste.guitarchords.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supplicaste.guitarchords.data.RecapSong
import com.supplicaste.guitarchords.data.currentMonthKey
import com.supplicaste.guitarchords.ui.AppState
import com.supplicaste.guitarchords.ui.components.SectionCard
import com.supplicaste.guitarchords.ui.components.StatBlock
import com.supplicaste.guitarchords.util.monthLabel
import com.supplicaste.guitarchords.util.plural
import com.supplicaste.guitarchords.util.shiftMonth

@Composable
fun RecapScreen(state: AppState) {
    val recap = state.recapFor(state.recapMonth)
    val topSong = recap.topSong
    val topArtist = recap.topArtist
    val currentMonth = currentMonthKey()
    val isCurrent = state.recapMonth == currentMonth

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = "Resumen mensual",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Lo que has pedido a GuitarChords cada mes. Cada canción cuenta una sola vez.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { state.recapMonth = shiftMonth(state.recapMonth, -1) }) {
                    Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Mes anterior")
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = monthLabel(state.recapMonth),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (isCurrent) {
                        Text(
                            text = "mes en curso",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                IconButton(
                    onClick = { state.recapMonth = shiftMonth(state.recapMonth, 1) },
                    enabled = !isCurrent,
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowRight,
                        contentDescription = "Mes siguiente",
                        tint = if (isCurrent) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        item {
            SectionCard(title = "El mes en números") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    StatBlock(value = recap.totalRequests.toString(), label = "canciones")
                    StatBlock(value = recap.distinctArtists.toString(), label = "artistas")
                    StatBlock(value = recap.activeDays.toString(), label = "días")
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    text = if (recap.totalRequests == 0) {
                        "Todavía no hay búsquedas este mes."
                    } else {
                        plural(recap.distinctSongs, "canción distinta", "canciones distintas") + ", " +
                            plural(recap.newSaved, "guardada nueva", "guardadas nuevas") + "."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (topSong != null) {
            item {
                SectionCard(title = "La más pedida") {
                    Text(
                        text = topSong.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${topSong.artist} · ${topSong.times} ${if (topSong.times == 1) "vez" else "veces"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    topArtist?.let { artist ->
                        Text(
                            text = "Artista favorito del mes: $artist",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        if (recap.songs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.outline,
                        )
                        Text("Sin actividad en este mes", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Busca una canción y aparecerá en el resumen.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            item {
                Text(
                    text = "Canciones del mes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(recap.songs) { song -> RecapRow(song) }
        }
    }
}

@Composable
private fun RecapRow(song: RecapSong) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = "x${song.times}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
