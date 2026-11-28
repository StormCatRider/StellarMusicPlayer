# CONTEXT.md — Stellar Music Player

> Pega o adjunta este archivo al inicio de un chat nuevo para continuar el proyecto.
> Última actualización: 28 nov 2026 · Versión 1.0 (compila ✅ en GitHub Actions)

## 1. Qué es

**Stellar Music Player** es un reproductor de música **personal y 100 % offline** para Android. Su diseño está inspirado en las apps **W.Music / Music player** de los Walkman de Sony.
No es para Play Store: se instala directo en el teléfono del dueño (por eso se permite `MANAGE_EXTERNAL_STORAGE`).

- **Stack:** Kotlin 2.1.0 · Jetpack Compose (BOM 2024.12.01, Material 3) · Media3 1.5.1 (ExoPlayer + MediaLibraryService) · Palette · Coroutines.
- **Gradle:** AGP 8.7.3 · Gradle 8.11.1 · JDK 17 · minSdk **29** (Android 10) · target/compile **35**.
- **Paquete:** `com.stellar.musicplayer`.
- **Repositorio:** https://github.com/StormCatRider/StellarMusicPlayer (rama `main`; la v1.0 entró por el PR #1 desde `initial-app`).
- **Sin base de datos:** los ajustes viven en SharedPreferences y las playlists son archivos `.m3u` reales.
- **Sin librerías de imágenes:** las portadas se cargan con `loadThumbnail` o con `MediaMetadataRetriever`.
- **Idioma de la UI:** español.

## 2. Decisiones de diseño (pedidas por el usuario)

| Tema | Decisión |
|---|---|
| Navegación | **En cruz tipo Walkman** desde la pantalla de reproducción: deslizar ↑ abre Biblioteca, ↓ abre Sonido, ← abre Cola y → abre Favoritos. Cada pantalla entra desde su lado. También hay botones en la barra superior |
| Fondo | Toma el color de la portada (Palette, con animación); se puede apagar |
| Info técnica | Códec · kHz · bits · kbps y sello dorado **Hi-Res** (sin pérdida y más de 48 kHz o más de 16 bits) |
| Biblioteca | Escaneo de MediaStore + **explorador de carpetas jerárquico**. Pestañas: Canciones, Álbumes, Artistas, Géneros, Carpetas y Playlists, con búsqueda |
| Formatos | Hi-Res (FLAC/WAV/ALAC según el dispositivo) |
| Letras | `.lrc` sincronizadas, con el mismo nombre y en la misma carpeta que el audio. Necesitan "Acceso a todos los archivos" en Android 11+ |
| Sonido | Ecualizador gráfico con barras verticales: 8 curvas Stellar, presets del fabricante (★) y del usuario (♪). Refuerzo de graves |
| Transiciones | Gapless por defecto. Fundido opcional de 1–12 s: **no es un crossfade real**, solo baja y sube el volumen |
| Temporizador | 15/30/45/60/90/120 min, con bajada suave del volumen |
| Playlists | `.m3u` en `filesDir/playlists`, con importar y exportar por SAF |
| Temas | 13 incluidos: Walkman (por defecto), Normal oscuro, Normal claro, Clásico, Pastel, Cyberpunk, Media noche, Océano, Bosque, Atardecer, Sakura, Monocromo y Ámbar retro. Más un **editor de temas** propio (7 colores, HSV + hex, vista previa) |
| Controles | Notificación, pantalla de bloqueo, botones Bluetooth, **Android Auto** y reanudar al conectar audífonos |
| Widget | Estilo WALKMAN Home: portada grande, título y artista, anterior / play-pausa / siguiente |
| Entrega | "Todo de una vez" (no por etapas) |

### Logos (los dio el usuario)
- **Gato negro con audífonos neón y ecualizador:** es el icono de la app. Está en `mipmap-*/ic_launcher*.png` y `drawable-nodpi/ic_launcher_logo.png` (foreground adaptable), con fondo `#090E3C`. Una copia está en `drawable-nodpi/stellar_logo.png` (pantalla "Acerca de").
- **Gato blanco dormido sobre un vinilo con estrellas:** está en `drawable-nodpi/stellar_vinyl_cat.png`. Se usa en la bienvenida, en el reproductor vacío y como portada por defecto del widget.
- **Icono de notificación:** `drawable/ic_stat_stellar.xml`, un vector con la silueta del gato con audífonos.
- **Paleta de la marca:** azul marino `#090E3C`, cian `#2CA7FE`, violeta `#7D7AFC` y rosa neón.

## 3. Arquitectura

```
app/src/main/java/com/stellar/musicplayer/
├── StellarApp.kt            Inicializa SettingsStore, PlaylistStore y MusicRepository
├── MainActivity.kt          Edge-to-edge, tema según ajustes, PermissionGate → StellarRoot
├── data/
│   ├── Song.kt              Song, Album, Artist, Genre, Library (carpetas: rootFolder, subfolders…), formatDuration
│   ├── MusicRepository.kt   Objeto singleton. Escanea MediaStore → StateFlow<Library>; songById / songByPath
│   ├── SettingsStore.kt     Objeto. Settings (data class) en SharedPreferences → StateFlow; favoritos (rutas); snapshot de reproducción
│   ├── PlaylistStore.kt     Playlists .m3u (crear, añadir, quitar, importar, exportar, resolver rutas)
│   ├── ArtworkLoader.kt     Portadas con LruCache
│   ├── TrackInfoReader.kt   MediaExtractor + MediaMetadataRetriever → TrackTechInfo (isHiRes, label)
│   └── Lyrics.kt            LrcParser (soporta [offset]) + LyricsLoader (canReadFiles)
├── playback/
│   ├── PlaybackService.kt   MediaLibraryService + ExoPlayer. Audio focus, pausa al desconectar,
│   │                        loop de fundido, temporizador, AudioDeviceCallback (reanudar),
│   │                        snapshot de la cola, widget, callbacks de Android Auto (BrowseTree),
│   │                        onPlaybackResumption
│   ├── BrowseTree.kt        Árbol para Auto. Ids "album:<id>", "artist:<n>", "folder:<ruta>", "playlist:<n>";
│   │                        las canciones hijas usan "<padre>|<songId>"; expand() carga la categoría completa
│   ├── MediaItems.kt        Song.toMediaItem() (mediaId = id de MediaStore), MediaItem.songId()
│   ├── AudioEffects.kt      Equalizer + BassBoost sobre el audioSessionId. Observa SettingsStore; EqInfo para la UI
│   └── SleepTimer.kt        StateFlow endAt / minutes
├── widget/                  WidgetUpdater (RemoteViews), StellarWidgetProvider, WidgetActionReceiver (MediaController)
└── ui/
    ├── PlayerViewModel.kt   MediaController → PlayerUiState (song, isPlaying, pos, queue: List<QueueEntry>…) + acciones
    ├── StellarRoot.kt       enum Pane, AnimatedContent con transiciones en cruz, overlay de Ajustes, PermissionGate, Welcome
    ├── components/Common.kt Artwork, rememberArtworkBitmap, ScreenHeader (arrastrar para volver), MiniPlayer,
    │                        SongRow (menú ⋮), PlayShuffleRow, AddToPlaylistDialog, HiResBadge, SelectableChip
    ├── player/PlayerScreen.kt   Gestos en cruz, fondo con color de portada, info técnica, portada ↔ letra, controles
    ├── library/LibraryScreen.kt Pestañas + pila de navegación interna (LibDest), detalle de álbum/artista/género/carpeta/playlist
    ├── queue/QueueScreen.kt     Subir, bajar, quitar, vaciar, guardar como playlist
    ├── favorites/FavoritesScreen.kt
    ├── sound/SoundScreen.kt     Ecualizador (VerticalSlider girado 270°), graves, fundido, temporizador
    ├── settings/SettingsScreen.kt + ThemeEditor.kt (ColorPickerDialog HSV)
    └── theme/Palettes.kt (StellarPalette con JSON, 13 paletas) + Theme.kt (StellarTheme, LocalStellarPalette)
```

**Patrón:** la app y el servicio comparten proceso.
- Los singletons (`MusicRepository`, `SettingsStore`, `AudioEffects`, `SleepTimer`) se comparten entre los dos.
- La UI controla la reproducción **solo** a través de `MediaController`.
- Los efectos y el temporizador se controlan cambiando ajustes o StateFlows.

## 4. Estado actual

- ✅ Código completo (~4,750 líneas de Kotlin) y recursos entregados en `StellarMusicPlayer.zip`.
- ✅ **Compila.** GitHub Actions (`.github/workflows/build-apk.yml`) corre `assembleDebug` en cada push a `main` o `initial-app`. En `main` además publica `StellarMusicPlayer.apk` en **Releases** (tag `v1.0.<n>`).
- ℹ️ Firma: el APK usa la llave de debug del runner, que cambia en cada build. Para actualizar puede ser necesario desinstalar primero. Mejora pendiente: llave propia guardada en GitHub Secrets (nunca en el repo).
- ⚠️ Falta probarlo en un dispositivo real: widget, Android Auto, ecualizador y reanudar con audífonos.

## 5. Limitaciones conocidas

- El fundido no es un crossfade real porque ExoPlayer no mezcla dos pistas; haría falta un segundo player.
- La reproducción no es bit-perfect: Android remuestrea la salida.
- ALAC y DSD dependen de los decodificadores del teléfono.
- Reanudar al conectar audífonos solo funciona si el servicio sigue vivo.
- Si el servicio está pausado, Android 12+ puede bloquear pasarlo a primer plano desde segundo plano.
- Las letras incrustadas en el audio (USLT / LYRICS) **no** se leen; solo `.lrc` o `.txt`.
- Mover canciones en la cola es con botones ↑ y ↓, no arrastrando.
- La navegación interna de la Biblioteca se pierde al rotar la pantalla (usa `remember`, no `rememberSaveable`).

## 6. Ideas para siguientes versiones

- Probar en el Pixel y corregir lo que falle en el uso real.
- Firma con llave propia vía GitHub Secrets para actualizar sin desinstalar.
- Crossfade real con dos ExoPlayer.
- Leer letras incrustadas.
- Reordenar la cola arrastrando.
- Ordenar listas (por fecha, año o artista) y fast-scroll con índice A–Z.
- Estadísticas de reproducción: más escuchadas y recientes.
- Editor de etiquetas.
- Pantalla de bloqueo propia o estilo "Walkman Home".
- Widget en tamaños 2×2 y 4×1.
- Animación del vinilo girando mientras suena.
- Tema dinámico Material You como opción adicional.

## 7. Cómo trabajar con el usuario

- Responder en **español**.
- Le gusta que le hagan **preguntas de opción múltiple** antes de construir.
- Prefiere recibir **el proyecto completo** (zip) cuando son cambios grandes y los archivos modificados cuando son cambios pequeños.
- Tiene otros proyectos Android en Kotlin (Moon Cat Launcher, Gym & Ñam, Gym Cat, Alpha Blocker) y le gustan los **gatos** como mascota de sus apps.
