package com.supplicaste.guitarchords.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import com.supplicaste.guitarchords.platform.openInBrowser
import com.supplicaste.guitarchords.platform.platformLabel
import com.supplicaste.guitarchords.ui.AppState
import com.supplicaste.guitarchords.ui.AppTab
import com.supplicaste.guitarchords.ui.components.InstrumentSelector
import com.supplicaste.guitarchords.ui.components.SectionCard
import com.supplicaste.guitarchords.util.plural

@Composable
fun SettingsScreen(state: AppState) {
    var confirmDelete by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text(
                text = "Ajustes",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Preferencias y datos de la app.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            SectionCard(title = "Instrumento") {
                Text(
                    text = "Los acordes, la cejilla, la afinación y el punteo se adaptan al instrumento elegido.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                InstrumentSelector(
                    selected = state.instrument,
                    onSelect = state::setInstrument,
                )
            }
        }

        item {
            SectionCard(title = "Apariencia") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tema oscuro", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "Cambia los colores para tocar de noche.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.darkTheme, onCheckedChange = state::setDarkTheme)
                }
            }
        }

        item {
            SectionCard(title = "Historial") {
                Text(
                    text = plural(state.historyCount(), "canción distinta", "canciones distintas") +
                        " desde que instalaste la app.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "Si abres la misma canción varias veces, cuenta una sola vez. " +
                        "El historial alimenta el resumen mensual y tus guardadas no se tocan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { state.selectTab(AppTab.HISTORY) }) {
                    Text("Ver historial")
                }
                TextButton(onClick = { confirmDelete = true }) {
                    Text("Borrar historial", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        item {
            SectionCard(title = "Fuentes de los acordes") {
                Text(
                    text = "Se busca primero en free-chords.com. Si no tiene la canción, " +
                        "la app prueba con LaCuerda.net, AcordesWeb, GuitareTab y ChordU. " +
                        "También entiende acordes en notación española (DO, REm, SOL). " +
                        "Si ninguna fuente la tiene, puedes crear una hoja manual con la " +
                        "letra y los acordes que pegues. Las canciones que guardas incluyen " +
                        "una copia del texto para abrirlas sin conexión. " +
                        "La letra y los acordes pertenecen a sus autores y comunidades; " +
                        "la app solo los muestra para uso personal y enlaza a la página original.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Column {
                    TextButton(onClick = { openInBrowser("https://www.free-chords.com") }) {
                        Text("Abrir free-chords.com")
                    }
                    TextButton(onClick = { openInBrowser("https://acordes.lacuerda.net") }) {
                        Text("Abrir LaCuerda.net")
                    }
                    TextButton(onClick = { openInBrowser("https://acordesweb.com") }) {
                        Text("Abrir AcordesWeb")
                    }
                    TextButton(onClick = { openInBrowser("https://www.guitaretab.com") }) {
                        Text("Abrir GuitareTab")
                    }
                    TextButton(onClick = { openInBrowser("https://chordu.com") }) {
                        Text("Abrir ChordU")
                    }
                }
            }
        }

        item {
            SectionCard(title = "Acerca de") {
                Text("GuitarChords 1.7.0", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = platformLabel(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Sin cuentas, sin anuncios y sin subir tus datos a ningún sitio. " +
                        "Todo lo que guardas se queda en este dispositivo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { Spacer(Modifier.size(24.dp)) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Borrar historial") },
            text = { Text("Se borrarán las canciones registradas para el resumen mensual. No se pueden recuperar.") },
            confirmButton = {
                TextButton(onClick = {
                    state.deleteHistory()
                    confirmDelete = false
                }) { Text("Borrar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") }
            },
        )
    }
}
