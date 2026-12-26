package com.stellar.musicplayer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stellar.musicplayer.data.AudioQualityIndex
import com.stellar.musicplayer.data.HifiFilter
import com.stellar.musicplayer.data.t

/**
 * Botones "Sin pérdida" y "Hi-Res". Con un filtro puesto muestra el avance mientras se revisan
 * los archivos (la primera vez puede tardar; las canciones van apareciendo).
 */
@Composable
fun HifiFilterRow(selected: HifiFilter?, onSelect: (HifiFilter) -> Unit, modifier: Modifier = Modifier) {
    val index by AudioQualityIndex.state.collectAsState()
    // Solo se empieza a revisar cuando de verdad se usa el filtro
    LaunchedEffect(selected != null) { if (selected != null) AudioQualityIndex.start() }

    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectableChip(t("Lossless", "Sin pérdida"), selected == HifiFilter.LOSSLESS) { onSelect(HifiFilter.LOSSLESS) }
            SelectableChip("Hi-Res", selected == HifiFilter.HIRES) { onSelect(HifiFilter.HIRES) }
        }
        if (selected != null && index.working) {
            Text(
                t("Checking your music: ${index.done} of ${index.total}", "Revisando tu música: ${index.done} de ${index.total}"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            )
            LinearProgressIndicator(progress = { index.done.toFloat() / index.total }, modifier = Modifier.fillMaxWidth())
        }
    }
}
