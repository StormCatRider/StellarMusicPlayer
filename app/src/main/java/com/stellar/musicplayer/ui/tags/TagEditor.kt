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
import androidx.compose.runtime.LaunchedEffect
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
import com.stellar.musicplayer.data.AdaptiveColors
import com.stellar.musicplayer.data.ArtworkLoader
import com.stellar.musicplayer.data.LyricsLoader
import com.stellar.musicplayer.data.MusicRepository
import com.stellar.musicplayer.data.Song
import com.stellar.musicplayer.data.TagOverrides
import com.stellar.musicplayer.playback.QueueOrder
import com.stellar.musicplayer.ui.components.Artwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.audio.exceptions.CannotReadException
import org.jaudiotagger.audio.wav.WavOptions
import org.jaudiotagger.audio.wav.WavSaveOptions
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.AndroidArtwork
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.resume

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

/**
 * Escribe las etiquetas dentro del archivo (FLAC, MP3, M4A, OGG...).
 *
 * Se edita una copia en la caché y el resultado se escribe encima del archivo original. Así el
 * archivo sigue siendo el mismo para Android: si se reemplaza por otro (lo que hace jaudiotagger
 * cuando las etiquetas no caben), MediaStore puede darle un id nuevo y la cola pierde la canción.
 */
object TagWriter {
    suspend fun write(context: Context, song: Song, edit: TagEdit): Result<Unit> = withContext(Dispatchers.IO) {
        val ext = "." + song.path.substringAfterLast('.', "")
        var work: File? = null
        var backup: File? = null
        val result = runCatching {
            val original = File(song.path)
            val copy = File.createTempFile("tags", ext, context.cacheDir).also { work = it }
            original.copyTo(copy, overwrite = true)
            applyEdit(copy, edit)
            // Comprobar que de verdad quedó escrito antes de tocar el original
            val written = AudioFileIO.read(copy).tag?.getFirst(FieldKey.TITLE).orEmpty().trim()
            if (edit.title.isNotBlank() && written != edit.title.trim()) {
                throw IOException(t("the file didn't accept the changes", "el archivo no aceptó los cambios"))
            }
            if (original.usableSpace < copy.length() - original.length() + 1_000_000) {
                throw IOException(t("not enough storage", "no hay espacio suficiente"))
            }
            val safe = File.createTempFile("tags_backup", ext, context.cacheDir).also { backup = it }
            original.copyTo(safe, overwrite = true)

            // Si la canción está sonando, se suelta un momento para no mover el audio mientras se lee
            QueueOrder.withSongReleased(song.id) {
                withContext(Dispatchers.IO) {
                    try {
                        overwrite(copy, original)
                    } catch (e: Exception) {
                        runCatching { overwrite(safe, original) } // dejarla como estaba
                        throw e
                    }
                }
            }
        }
        work?.delete()
        backup?.delete()
        result
    }

    /** Lo que de verdad dice el archivo (Android puede tener datos viejos). null si no se puede leer. */
    suspend fun read(song: Song): TagOverrides.Tags? = withContext(Dispatchers.IO) {
        runCatching {
            TagOptionSingleton.getInstance().setAndroid(true)
            val tag = AudioFileIO.read(File(song.path)).tag ?: return@runCatching null
            fun get(key: FieldKey) = runCatching { tag.getFirst(key) }.getOrNull().orEmpty().trim()
            TagOverrides.Tags(
                get(FieldKey.TITLE), get(FieldKey.ARTIST), get(FieldKey.ALBUM), get(FieldKey.ALBUM_ARTIST), get(FieldKey.GENRE),
                year = get(FieldKey.YEAR).take(4).toIntOrNull() ?: 0,
                track = get(FieldKey.TRACK).substringBefore('/').toIntOrNull() ?: 0,
            )
        }.getOrNull()
    }

    /**
     * Hace que la biblioteca muestre lo recién escrito y devuelve la canción ya actualizada.
     * 1. Pide a Android que vuelva a leer el archivo.
     * 2. Si sigue con lo anterior, le cambia la fecha (Android se salta los que cree iguales) y lo pide otra vez.
     * 3. Si aun así no cambia, Stellar recuerda los datos por su cuenta ([TagOverrides]).
     */
    suspend fun refreshLibrary(context: Context, song: Song, edit: TagEdit): Song? {
        val tags = TagOverrides.Tags(
            edit.title.trim(), edit.artist.trim(), edit.album.trim(), edit.albumArtist.trim(), edit.genre.trim(),
            edit.year.toIntOrNull() ?: 0, edit.track.toIntOrNull() ?: 0,
        )
        fun upToDate(s: Song?) = s != null && TagOverrides.edited(s, tags) == s

        TagOverrides.remove(song.path)
        rescan(context, song.path)
        MusicRepository.scan()
        if (upToDate(MusicRepository.songByPath(song.path))) return MusicRepository.songByPath(song.path)

        delay(1_100) // Android compara la fecha en segundos
        withContext(Dispatchers.IO) { runCatching { File(song.path).setLastModified(System.currentTimeMillis()) } }
        rescan(context, song.path)
        MusicRepository.scan()
        if (upToDate(MusicRepository.songByPath(song.path))) return MusicRepository.songByPath(song.path)

        withContext(Dispatchers.IO) { TagOverrides.put(song.path, tags) }
        MusicRepository.scan()
        return MusicRepository.songByPath(song.path)
    }

    private fun applyEdit(file: File, edit: TagEdit) {
        TagOptionSingleton.getInstance().apply {
            setAndroid(true)
            // WAV guarda las etiquetas en dos lugares (ID3 e INFO): sin sincronizarlos se pierden los cambios
            wavOptions = WavOptions.READ_ID3_UNLESS_ONLY_INFO_AND_SYNC
            wavSaveOptions = WavSaveOptions.SAVE_BOTH_AND_SYNC
        }
        val audio = try {
            AudioFileIO.read(file)
        } catch (e: CannotReadException) {
            // P. ej. OPUS: la librería no tiene lector para ese formato
            if (e.message?.startsWith("No Reader") != true) throw e
            val format = file.extension.uppercase()
            throw IOException(t("$format files can't be edited", "los archivos $format no se pueden editar"))
        }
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
    }

    /** Copia el contenido de [from] dentro de [to] sin crear un archivo nuevo. */
    private fun overwrite(from: File, to: File) {
        RandomAccessFile(to, "rw").use { out ->
            from.inputStream().use { input ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
            }
            out.setLength(from.length())
            out.fd.sync()
        }
    }

    /** Pide a Android que vuelva a leer el archivo y espera a que termine (máx. 15 s). */
    suspend fun rescan(context: Context, path: String) {
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Unit> { cont ->
                MediaScannerConnection.scanFile(context.applicationContext, arrayOf(path), null) { _, _ ->
                    if (cont.isActive) cont.resume(Unit)
                }
            }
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

    // Mostrar lo que dice el archivo, no lo que recuerda Android. Sin pisar lo que ya se haya escrito.
    LaunchedEffect(song.path) {
        val file = TagWriter.read(song) ?: return@LaunchedEffect
        if (title == song.title && file.title.isNotEmpty()) title = file.title
        if (artist == song.artist && file.artist.isNotEmpty()) artist = file.artist
        if (album == song.album && file.album.isNotEmpty()) album = file.album
        if (albumArtist == song.albumArtist && file.albumArtist.isNotEmpty()) albumArtist = file.albumArtist
        if (genre == song.genre && file.genre.isNotEmpty()) genre = file.genre
        if (year == song.year.toString() && file.year > 0) year = file.year.toString()
        if (track == song.trackInDisc.toString() && file.track > 0) track = file.track.toString()
    }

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
            // NonCancellable: aunque se cierre la pantalla, no se queda a medias
            withContext(NonCancellable) {
                val edit = TagEdit(title, artist, album, albumArtist, genre, year, track, newArt, removeArt)
                val error = TagWriter.write(context, song, edit).exceptionOrNull()
                val message = if (error == null) {
                    val updated = TagWriter.refreshLibrary(context, song, edit)
                    if (edit.artwork != null || edit.removeArtwork) AdaptiveColors.forget(song)
                    ArtworkLoader.clear()
                    if (updated != null) QueueOrder.refresh(updated)
                    fun same(wanted: String, now: String?) = wanted.isBlank() || wanted.trim() == now?.trim()
                    if (same(edit.title, updated?.title) && same(edit.artist, updated?.artist) && same(edit.album, updated?.album)) {
                        t("Tags saved", "Etiquetas guardadas")
                    } else {
                        t(
                            "Saved in the file, but Android still shows the old data",
                            "Se guardó en el archivo, pero Android sigue mostrando los datos anteriores",
                        )
                    }
                } else {
                    t("Couldn't save: ", "No se pudo guardar: ") + (error.message ?: t("unsupported format", "formato no compatible"))
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                saving = false
                if (error == null) onDismiss()
            }
        }
    }

    val dismiss = { if (!saving) onDismiss() }

    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .systemBarsPadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                IconButton(onClick = dismiss, enabled = !saving) { Icon(Icons.Rounded.Close, t("Close", "Cerrar")) }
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
