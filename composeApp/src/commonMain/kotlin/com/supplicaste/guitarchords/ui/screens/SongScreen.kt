package com.supplicaste.guitarchords.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.supplicaste.guitarchords.data.SOURCE_ACORDESWEB
import com.supplicaste.guitarchords.data.SOURCE_CHORDU
import com.supplicaste.guitarchords.data.SOURCE_GUITARETAB
import com.supplicaste.guitarchords.data.SOURCE_LACUERDA
import com.supplicaste.guitarchords.data.SOURCE_MANUAL
import com.supplicaste.guitarchords.data.sourceDisplayName
import com.supplicaste.guitarchords.music.MusicXmlMeter
import com.supplicaste.guitarchords.music.STRUM_PATTERNS
import com.supplicaste.guitarchords.music.SheetLine
import com.supplicaste.guitarchords.music.SheetLineKind
import com.supplicaste.guitarchords.music.SongPlan
import com.supplicaste.guitarchords.music.pickingPatterns
import com.supplicaste.guitarchords.music.renderPickingTab
import com.supplicaste.guitarchords.music.shapeFor
import com.supplicaste.guitarchords.platform.openInBrowser
import com.supplicaste.guitarchords.ui.AppState
import com.supplicaste.guitarchords.ui.OpenSong
import com.supplicaste.guitarchords.ui.components.ChordDiagramCard
import com.supplicaste.guitarchords.ui.components.InstrumentSelector
import com.supplicaste.guitarchords.ui.components.LabeledValue
import com.supplicaste.guitarchords.ui.components.SectionCard
import com.supplicaste.guitarchords.ui.theme.MonospaceSmall
import com.supplicaste.guitarchords.ui.theme.MonospaceStyle

@Composable
fun SongScreen(state: AppState, open: OpenSong) {
    val songKey = "${open.result.source}-${open.result.tabId}-${open.result.url}"
    var tabIndex by remember(songKey) { mutableStateOf(0) }
    var zoomChord by remember(songKey) { mutableStateOf<String?>(null) }
    val plan = open.plan

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = state::closeSong) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Volver")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = open.result.song.ifBlank { open.sheet?.song.orEmpty() }.ifBlank { "Canción" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = open.result.artist.ifBlank { open.sheet?.artist.orEmpty() },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(
                onClick = state::exportMusicXml,
                enabled = open.plan != null && !state.exporting,
            ) {
                Text("MusicXML")
            }
            IconButton(onClick = state::toggleSaveCurrent) {
                val saved = state.isCurrentSaved()
                Icon(
                    imageVector = if (saved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (saved) "Quitar de guardadas" else "Guardar",
                    tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Text(
                text = "Instrumento",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
            InstrumentSelector(
                selected = state.instrument,
                onSelect = state::setInstrument,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }

        if (plan != null) {
            ToneCapoControls(state = state, plan = plan)
        }

        if (plan == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Cargando acordes…")
                }
            }
        } else {
            TabRow(
                selectedTabIndex = tabIndex,
                containerColor = Color.Transparent,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("Acordes") },
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text("Punteo") },
                )
            }

            if (tabIndex == 0) {
                ChordsTab(
                    open = open,
                    plan = plan,
                    exporting = state.exporting,
                    canShare = state.canShareMusicXml,
                    patternIndex = state.pickingPatternIndex,
                    onPatternChange = state::selectPickingPattern,
                    meterOverride = state.musicXmlMeterOverride,
                    onMeterChange = state::setMusicXmlMeter,
                    onExport = state::exportMusicXml,
                    onShare = state::shareMusicXml,
                ) { zoomChord = it }
            } else {
                PickingTab(
                    open = open,
                    plan = plan,
                    patternIndex = state.pickingPatternIndex,
                    onPatternChange = state::selectPickingPattern,
                )
            }
        }
    }

    zoomChord?.let { name ->
        val shape = shapeFor(name, plan?.instrument ?: state.instrument)
        AlertDialog(
            onDismissRequest = { zoomChord = null },
            title = { Text(name) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ChordDiagramCard(name = name, shape = shape)
                    if (shape != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Trastes: " + shape.frets.joinToString(" ") {
                                if (it < 0) "x" else it.toString()
                            },
                            style = MonospaceSmall,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { zoomChord = null }) { Text("Cerrar") }
            },
        )
    }
}

@Composable
private fun ChordsTab(
    open: OpenSong,
    plan: SongPlan,
    exporting: Boolean,
    canShare: Boolean,
    patternIndex: Int,
    onPatternChange: (Int) -> Unit,
    meterOverride: MusicXmlMeter?,
    onMeterChange: (MusicXmlMeter?) -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onZoom: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { PlanSummary(plan) }

        item {
            SectionCard(title = "Acordes que vas a tocar") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    plan.playChords.forEach { chord ->
                        Card(
                            modifier = Modifier.clickable { onZoom(chord) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            ),
                        ) {
                            ChordDiagramCard(name = chord, shape = shapeFor(chord, plan.instrument))
                        }
                    }
                }
                Text(
                    text = "Toca un acorde para verlo más grande.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SectionCard(title = "Ritmo sugerido") {
                STRUM_PATTERNS.forEach { pattern ->
                    Text(text = pattern, style = MonospaceStyle, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    text = "↓ = hacia abajo · ↑ = hacia arriba · · = pausa",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SectionCard(title = "Exportar partitura") {
                Text(
                    text = "Guarda la canción en formato MusicXML (tablatura con acordes, " +
                        "diagramas y letra alineada) para abrirla en MuseScore, Guitar Pro, " +
                        "TuxGuitar u otros programas de partituras.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val patterns = pickingPatterns(plan.instrument)
                Text(
                    text = "Patrón de punteo",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    patterns.forEachIndexed { index, item ->
                        FilterChip(
                            selected = index == patternIndex.coerceIn(0, patterns.lastIndex),
                            onClick = { onPatternChange(index) },
                            label = { Text(item.name) },
                        )
                    }
                }
                Text(
                    text = "Compás",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val meters = listOf(
                        null to "Auto",
                        MusicXmlMeter.FOUR_FOUR to "4/4",
                        MusicXmlMeter.THREE_FOUR to "3/4",
                        MusicXmlMeter.SIX_EIGHT to "6/8",
                    )
                    meters.forEach { (meter, label) ->
                        FilterChip(
                            selected = meterOverride == meter,
                            onClick = { onMeterChange(meter) },
                            label = { Text(label) },
                        )
                    }
                }
                if (meterOverride == null) {
                    Text(
                        text = "Automático: 3/4 con el patrón Vals y 4/4 en el resto.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onExport,
                        enabled = !exporting,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (exporting) "Exportando…" else "Exportar MusicXML")
                    }
                    if (canShare) {
                        OutlinedButton(
                            onClick = onShare,
                            enabled = !exporting,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Compartir")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Hoja de acordes",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (open.lines.isEmpty()) {
            item { Text("La fuente no incluye la hoja completa de esta versión.") }
        } else {
            items(open.lines) { line -> SheetLineView(line) }
        }

        item { Attribution(open) }
    }
}

@Composable
private fun PlanSummary(plan: SongPlan) {
    SectionCard(title = "Cómo tocarla con ${plan.instrument.label.lowercase()}") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LabeledValue(label = "Tonalidad", value = plan.key?.label ?: "sin determinar")
            LabeledValue(
                label = "Cejilla",
                value = if (plan.capo.fret == 0) "sin cejilla" else "traste ${plan.capo.fret}",
            )
            LabeledValue(label = "Afinación", value = plan.tuning.name)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = plan.capo.explanation,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "Afinación: ${plan.tuning.strings.joinToString(" ")} — ${plan.tuning.note}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PickingTab(
    open: OpenSong,
    plan: SongPlan,
    patternIndex: Int,
    onPatternChange: (Int) -> Unit,
) {
    val patterns = pickingPatterns(plan.instrument)
    val pattern = patterns[patternIndex.coerceIn(0, patterns.lastIndex)]
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionCard(title = "Punteo con arpegios") {
                Text(
                    text = "Estos patrones se tocan sobre los acordes de la canción. " +
                        "No son la tablatura exacta del riff, pero sirven para acompañarla " +
                        "con los dedos en lugar de rasguear.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = pattern.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                patterns.forEachIndexed { index, item ->
                    FilterChip(
                        selected = index == patternIndex,
                        onClick = { onPatternChange(index) },
                        label = { Text(item.name) },
                    )
                }
            }
        }

        items(plan.playChords) { chord ->
            val shape = shapeFor(chord, plan.instrument)
            SectionCard(title = chord) {
                if (shape == null) {
                    Text(
                        text = "No hay diagrama para este acorde.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text(
                        text = if (shape.baseFret > 1) {
                            "Cejilla en el traste ${shape.baseFret}"
                        } else {
                            "Acorde abierto"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    renderPickingTab(shape, pattern).forEach { line ->
                        Text(
                            text = line,
                            style = MonospaceSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        val sheetUrl = open.sheet?.url.orEmpty().ifBlank { open.result.url }
        val tabUrl = sheetUrl.trim().takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
        if (tabUrl != null) {
            item {
                SectionCard(title = "Tablatura completa") {
                    Text(
                        text = "La fuente de los acordes puede tener la tablatura y el riff exacto de esta versión.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = { openInBrowser(tabUrl) },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Abrir tablatura")
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetLineView(line: SheetLine) {
    when (line.kind) {
        SheetLineKind.SECTION -> Text(
            text = "· ${line.text.uppercase()}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 8.dp),
        )
        SheetLineKind.CHORDS -> Text(
            text = line.text,
            style = MonospaceStyle,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        SheetLineKind.LYRICS -> Text(text = line.text, style = MonospaceStyle)
        SheetLineKind.EMPTY -> Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun Attribution(open: OpenSong) {
    val rawUrl = open.sheet?.url.orEmpty().ifBlank { open.result.url }.trim()
    val url = rawUrl.takeIf {
        it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
    }.orEmpty()
    val source = open.result.source.ifBlank { open.sheet?.source.orEmpty() }
    val note = when (source) {
        SOURCE_LACUERDA ->
            "Contenido publicado por la comunidad de LaCuerda.net. Úsalo para uso personal."
        SOURCE_ACORDESWEB ->
            "Contenido publicado por la comunidad de AcordesWeb. Úsalo para uso personal."
        SOURCE_GUITARETAB ->
            "Contenido publicado por la comunidad de GuitareTab. Úsalo para uso personal."
        SOURCE_MANUAL ->
            "Hoja manual guardada solo en este dispositivo. Puedes exportarla a MusicXML o " +
                "compartirla cuando quieras."
        SOURCE_CHORDU ->
            "Acordes detectados automáticamente por ChordU a partir del vídeo de YouTube. " +
                "Pueden variar respecto a la versión original."
        else ->
            "Contenido publicado por la comunidad de free-chords.com. Úsalo para uso personal."
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Acordes y letra: ${sourceDisplayName(source)}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (url.isNotBlank()) {
                AssistChip(
                    onClick = { openInBrowser(url) },
                    label = { Text("Ver canción original") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                )
            }
        }
    }
}

/** Sube o baja el tono y fija la cejilla sin salir de la canción. */
@Composable
private fun ToneCapoControls(state: AppState, plan: SongPlan) {
    val steps = state.transposeSteps
    val capo = state.capoForControls()
    val custom = steps != 0 || state.capoOverride != null
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Tono",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(56.dp),
            )
            StepButton("−") { state.transposeBy(-1) }
            Text(
                text = when {
                    steps == 0 -> "Original"
                    steps > 0 -> "+$steps"
                    else -> "$steps"
                },
                modifier = Modifier.width(62.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            StepButton("+") { state.transposeBy(1) }
            Spacer(Modifier.weight(1f))
            Text(
                text = plan.key?.label?.replaceFirstChar { it.uppercase() } ?: "—",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Cejilla",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(56.dp),
            )
            StepButton("−") { state.setCapo(capo - 1) }
            Text(
                text = if (capo == 0) "sin" else "$capo",
                modifier = Modifier.width(62.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            StepButton("+") { state.setCapo(capo + 1) }
            if (state.capoOverride != null) {
                TextButton(onClick = { state.setCapo(null) }) { Text("Auto") }
            }
            Spacer(Modifier.weight(1f))
            if (custom) {
                TextButton(onClick = state::resetToneAndCapo) { Text("Restablecer") }
            }
        }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        modifier = Modifier.defaultMinSize(minWidth = 40.dp, minHeight = 36.dp),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium)
    }
}
