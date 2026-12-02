package com.stellar.musicplayer.ui.tags

import com.stellar.musicplayer.data.t
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stellar.musicplayer.data.ArtworkLoader
import com.stellar.musicplayer.data.LyricsLoader
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.ui.components.Artwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.AndroidArtwork
import java.io.ByteArrayOutputStream
import java.io.File

data class TagEdit(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val year: String,
    val track: String,
    /** null = sin cambios; vacío = quitar portada; bytes = nueva portada JPEG. */
    val artwork: ByteArray?,
    val removeArtwork: Boolean,
)

/** Escribe las etiquetas dentro del archivo (FLAC, MP3, M4A, OGG...). */
object TagWriter {
    suspend fun write(context: Context, song: Song, edit: TagEdit): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            TagOptionSingleton.getInstance().setAndroid(true)
            val file = File(song.path)
            val audio = AudioFileIO.read(file)
            val tag = audio.tagOrCreateAndSetDefault
            fun put(key: FieldKey, value: String) {
                if (value.isBlank()) runCatching { tag.deleteField(key) } else tag.setField(key, value.trim())
            }
            put(FieldKey.TITLE, edit.title)
            put(FieldKey.ARTIST, edit.artist)
            put(FieldKey.ALBUM, edit.album)
            put(FieldKey.ALBUM_ARTIST, edit.albumArtist)
            put(FieldKey.GENRE, edit.genre)
            put(FieldKey.YEAR, edit.year)
            put(FieldKey.TRACK, edit.track)
            if (edit.removeArtwork) {
                tag.deleteArtworkField()
            } else if (edit.artwork != null) {
                tag.deleteArtworkField()
                val art = AndroidArtwork()
                art.binaryData = edit.artwork
                art.mimeType = "image/jpeg"
                art.pictureType = 3 // portada frontal
                tag.setField(art)
            }
            audio.commit()
            MediaScannerConnection.scanFile(context, arrayOf(song.path), null, null)
            Unit
        }
    }

    /** Reduce la imagen elegida a JPEG de máximo 1000 px. */
    fun prepareImage(context: Context, uri: Uri): ByteArray? = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val scale = minOf(1f, 1000f / maxOf(src.width, src.height))
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
        ByteArrayOutputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
            out.toByteArray()
        }
    }.getOrNull()
}

@Composable
fun TagEditorDialog(song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(song.title) }
    var artist by remember { mutableStateOf(song.artist) }
    var album by remember { mutableStateOf(song.album) }
    var albumArtist by remember { mutableStateOf(song.albumArtist) }
    var genre by remember { mutableStateOf(if (song.genre == t("No genre", "Sin género")) "" else song.genre) }
    var year by remember { mutableStateOf(if (song.year > 0) song.year.toString() else "") }
    var track by remember { mutableStateOf(if (song.trackInDisc > 0) song.trackInDisc.toString() else "") }
    var newArt by remember { mutableStateOf<ByteArray?>(null) }
    var removeArt by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            newArt = withContext(Dispatchers.IO) { TagWriter.prepareImage(context, uri) }
            removeArt = false
        }
    }

    fun save() {
        if (!LyricsLoader.canReadFiles()) {
            Toast.makeText(context, t("Turn on \"All files access\" to edit tags", "Activa \"Acceso a todos los archivos\" para editar etiquetas"), Toast.LENGTH_LONG).show()
            if (Build.VERSION.SDK_INT >= 30) {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                        .setData(Uri.parse("package:${context.packageName}"))
                )
            }
            return
        }
        saving = true
        scope.launch {
            val result = TagWriter.write(
                context, song,
                TagEdit(title, artist, album, albumArtist, genre, year, track, newArt, removeArt),
            )
            if (result.isSuccess) {
                delay(1200) // dar tiempo a que Android vuelva a leer el archivo
                ArtworkLoader.clear()
                MusicRepository.scan()
                Toast.makeText(context, t("Tags saved", "Etiquetas guardadas"), Toast.LENGTH_SHORT).show()
                onDismiss()
            } else {
                saving = false
                Toast.makeText(
                    context,
                    t("Couldn't save: ", "No se pudo guardar: ") + (result.exceptionOrNull()?.message ?: t("unsupported format", "formato no compatible")),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .systemBarsPadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, t("Close", "Cerrar")) }
                Text(
                    t("Edit tags", "Editar etiquetas"), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
                if (saving) CircularProgressIndicator(Modifier.size(24.dp).padding(end = 8.dp))
                else TextButton(onClick = ::save) { Text(t("Save", "Guardar")) }
            }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val preview = remember(newArt) {
                        newArt?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                    }
                    when {
                        preview != null -> Image(
                            preview, null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(120.dp).clip(RoundedCornerShape(10.dp)),
                        )
                        removeArt -> Artwork(null, Modifier.size(120.dp), corner = 10.dp)
                        else -> Artwork(song, Modifier.size(120.dp), sizePx = 384, corner = 10.dp)
                    }
                    Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text(t("Change cover", "Cambiar portada")) }
                        TextButton(onClick = { removeArt = true; newArt = null }) { Text(t("Remove cover", "Quitar portada")) }
                    }
                }
                Field(t("Title", "Título"), title) { title = it }
                Field(t("Artist", "Artista"), artist) { artist = it }
                Field(t("Album", "Álbum"), album) { album = it }
                Field(t("Album artist", "Artista del álbum"), albumArtist) { albumArtist = it }
                Field(t("Genre", "Género"), genre) { genre = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(t("Year", "Año"), year, number = true, modifier = Modifier.weight(1f)) { year = it }
                    Field(t("Track", "Pista"), track, number = true, modifier = Modifier.weight(1f)) { track = it }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    t("Changes are written inside the file, so other players will see them too.", "Los cambios se escriben dentro del archivo, así que también se verán en otros reproductores."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    number: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(if (number) v.filter { it.isDigit() }.take(4) else v) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier,
    )
}
