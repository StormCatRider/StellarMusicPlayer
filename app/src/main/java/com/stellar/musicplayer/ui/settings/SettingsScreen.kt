package com.stellar.musicplayer.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stellar.musicplayer.R
import com.stellar.musicplayer.ui.theme.themedLogo
import com.stellar.musicplayer.data.ArtworkLoader
import com.stellar.musicplayer.data.LyricsLoader
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.ui.theme.Palettes
import com.stellar.musicplayer.ui.theme.StellarPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val settings by SettingsStore.state.collectAsState()
    val scanning by MusicRepository.scanning.collectAsState()
    val lib by MusicRepository.library.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<StellarPalette?>(null) }
    var pickFolders by remember { mutableStateOf(false) }
    var themesOpen by remember { mutableStateOf(false) }
    var appearanceOpen by rememberSaveable { mutableStateOf(false) }
    var canReadFiles by remember { mutableStateOf(LyricsLoader.canReadFiles()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { canReadFiles = LyricsLoader.canReadFiles() }
    }

    if (appearanceOpen) {
        AppearanceScreen(onBack = { appearanceOpen = false })
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") }
            Text("Ajustes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
        ) {
            // ---------- Temas ----------
            Group("Tema") {
                val current = Palettes.resolve(settings.themeId, settings.customThemes)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { themesOpen = true }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                        listOf(current.background, current.surfaceVariant, current.primary, current.secondary).forEach { c ->
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            )
                        }
                    }
                    Column(
                        Modifier
                            .padding(start = 14.dp)
                            .weight(1f)
                    ) {
                        Text(current.name, fontWeight = FontWeight.Medium)
                        Text(
                            "${Palettes.all(settings.customThemes).size} temas disponibles",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = { themesOpen = true }) { Text("Cambiar") }
                }
                ToggleRow(
                    "Icono de la app según el tema",
                    "Cambia al salir de Stellar; el lanzador puede tardar unos segundos en mostrarlo",
                    settings.themedIcon,
                ) { v -> SettingsStore.update { it.copy(themedIcon = v) } }
            }

            // ---------- Reproductor ----------
            Group("Reproductor") {
                ToggleRow("Fondo con el color de la portada", "Como el Walkman: el fondo toma el color del álbum", settings.coverTint) { v ->
                    SettingsStore.update { it.copy(coverTint = v) }
                }
                ToggleRow("Mostrar información técnica", "Códec, kHz, bits, kbps y sello Hi-Res", settings.showTechInfo) { v ->
                    SettingsStore.update { it.copy(showTechInfo = v) }
                }
                ToggleRow(
                    "Reanudar al conectar audífonos",
                    "Cable, USB o Bluetooth (con la app abierta o en segundo plano)",
                    settings.resumeOnHeadphones,
                ) { v -> SettingsStore.update { it.copy(resumeOnHeadphones = v) } }
                ToggleRow(
                    "¿Por qué esta canción? (mixes)",
                    "En los Daily Mix, una línea debajo de cada canción explica por qué salió",
                    settings.showMixReasons,
                ) { v -> SettingsStore.update { it.copy(showMixReasons = v) } }
                ToggleRow(
                    "Mostrar Stellar sobre la pantalla de bloqueo",
                    "Si bloqueas con Stellar abierto, lo ves al prender la pantalla sin desbloquear",
                    settings.showOnLockScreen,
                ) { v -> SettingsStore.update { it.copy(showOnLockScreen = v) } }
            }

            Group("Aspecto") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { appearanceOpen = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Portada, color, fondo animado y luz", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Con vista previa en vivo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
                }
            }
            Group("Hi-Fi") { HifiSettings() }
            Group("Volumen") { VolumeSettings() }
            Group("Modo coche") { CarSettings() }

            // ---------- Biblioteca ----------
            Group("Biblioteca") {
                Text("${lib.songs.size} canciones · ${lib.albums.size} álbumes · ${lib.artists.size} artistas")
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { pickFolders = true }) {
                    Text(
                        if (settings.excludedFolders.isEmpty()) "Elegir carpetas (todas incluidas)"
                        else "Elegir carpetas (${settings.excludedFolders.size} excluidas)"
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Ignorar audios de menos de ${settings.minDurationSec} s", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.minDurationSec.toFloat(),
                    onValueChange = { v -> SettingsStore.update { it.copy(minDurationSec = (v / 5).roundToInt() * 5) } },
                    valueRange = 0f..120f,
                )
                Text(
                    "Sirve para ocultar notas de voz y tonos de notificación.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    enabled = !scanning,
                    onClick = {
                        scope.launch {
                            ArtworkLoader.clear()
                            val l = MusicRepository.scan()
                            Toast.makeText(context, "${l.songs.size} canciones encontradas", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Icon(Icons.Rounded.Refresh, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (scanning) "Escaneando…" else "Volver a escanear")
                }
            }

            // ---------- Letras ----------
            Group("Letras (.lrc)") {
                Text(
                    "Stellar busca un archivo .lrc con el mismo nombre que la canción, en la misma carpeta. " +
                        "Ejemplo: 01 Canción.flac → 01 Canción.lrc",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                if (canReadFiles) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text("Acceso a archivos concedido")
                    }
                } else if (Build.VERSION.SDK_INT >= 30) {
                    OutlinedButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                                .setData(Uri.parse("package:${context.packageName}"))
                        )
                    }) { Text("Permitir acceso a archivos") }
                }
            }

            // ---------- Acerca de ----------
            Group("Acerca de") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painterResource(themedLogo()), null,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("Stellar Music Player", fontWeight = FontWeight.Bold)
                        val version = remember {
                            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
                                .getOrNull() ?: "?"
                        }
                        Text("Versión $version · 100 % offline", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Diseño inspirado en el Walkman",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // Donaciones
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KOFI_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    modifier = Modifier.padding(top = 12.dp),
                ) { Text("☕ Apoyar en Ko-fi") }
                Text(
                    "Tanto amó Dios al mundo que le envió a su Hijo único, para que todo el que crea en Él " +
                        "no se pierda, sino tenga vida eterna.",
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Text(
                    "Jn 3,16",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (pickFolders) FolderPickerDialog { pickFolders = false }
    if (themesOpen) ThemePickerDialog(onEdit = { editing = it }, onDismiss = { themesOpen = false })

    editing?.let { p ->
        ThemeEditorDialog(
            initial = p,
            onDismiss = { editing = null },
            onSave = { saved ->
                SettingsStore.update { s ->
                    val others = s.customThemes.filterNot { it.id == saved.id }
                    s.copy(customThemes = others + saved, themeId = saved.id)
                }
                editing = null
            },
        )
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Miniatura de un tema: fondo, tarjeta, acento y texto. */
@Composable
private fun ThemeSwatch(
    palette: StellarPalette,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.1f)
                .background(Color(palette.background))
                .padding(8.dp)
        ) {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(palette.surfaceVariant))
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth(0.8f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(palette.onBackground))
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .fillMaxWidth(0.5f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(palette.onSurfaceVariant))
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(Color(palette.primary)))
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(palette.secondary)))
                }
            }
            if (selected) {
                Icon(
                    Icons.Rounded.Check, null,
                    tint = Color(palette.primary),
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                palette.name,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onEdit != null) {
                Icon(Icons.Rounded.Edit, "Editar", modifier = Modifier.size(16.dp).clickable(onClick = onEdit))
            }
            if (onDelete != null) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.Delete, "Borrar", modifier = Modifier.size(16.dp).clickable(onClick = onDelete))
            }
        }
    }
}

/** Pantalla de temas: todos los temas + crear el tuyo. */
@Composable
private fun ThemePickerDialog(onEdit: (StellarPalette) -> Unit, onDismiss: () -> Unit) {
    val settings by SettingsStore.state.collectAsState()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .systemBarsPadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") }
                Text("Temas", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
            ) {
                val all = Palettes.all(settings.customThemes)
                all.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                        row.forEach { p ->
                            ThemeSwatch(
                                palette = p,
                                selected = settings.themeId == p.id,
                                modifier = Modifier.weight(1f),
                                onClick = { SettingsStore.update { it.copy(themeId = p.id) } },
                                onEdit = if (p.isCustom) ({ onEdit(p) }) else null,
                                onDelete = if (p.isCustom) ({
                                    SettingsStore.update { s ->
                                        s.copy(
                                            customThemes = s.customThemes.filterNot { it.id == p.id },
                                            themeId = if (s.themeId == p.id) "walkman" else s.themeId,
                                        )
                                    }
                                }) else null,
                            )
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val base = Palettes.resolve(settings.themeId, settings.customThemes)
                        onEdit(base.copy(
                            id = "custom_${System.currentTimeMillis()}",
                            name = "Mi tema",
                            isCustom = true,
                        ))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Crear mi propio tema")
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Página de Ko-fi para apoyar el desarrollo. */
const val KOFI_URL = "https://ko-fi.com/stormcatrider"
