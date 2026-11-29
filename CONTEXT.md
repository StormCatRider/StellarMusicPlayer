# CONTEXT.md — Stellar Music Player

> Pega o adjunta este archivo al inicio de un chat nuevo para continuar el proyecto.
> Última actualización: 28 nov 2026 · Versión 1.1 (compila ✅ en GitHub Actions)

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

### Añadido en v1.1 (pedido por el usuario)
| Tema | Decisión |
|---|---|
| Inicio (Home) | **Centro de la cruz** (reemplaza al reproductor como centro). Tiene un botón grande de Aleatorio, accesos rápidos, Daily Mix, escuchado recientemente, agregados recientemente, minutos de la semana y acceso al Wrapped |
| Cruz | En Inicio: ↓ estando arriba abre Sonido, ↑ al llegar al final abre Biblioteca, ← abre Cola, → abre Favoritos. **Se regresa con el gesto contrario**: en Biblioteca, bajar el dedo estando hasta arriba (si hay detalle abierto, regresa un nivel); en Sonido, subir estando hasta abajo; en Cola deslizar →; en Favoritos deslizar ←. Usa `rememberEdgeSwipe` (overscroll con NestedScrollConnection) y `horizontalSwipe` |
| Reproductor | Es una capa que se abre desde el mini reproductor. **Gestos (v1.4):** ← Cola, → Favoritos, ↑ Biblioteca, ↓ Inicio; el botón de la barra abre Sonido. Al abrir una pantalla desde la canción, el gesto contrario (o atrás) **regresa a la canción** (`returnToPlayer` en StellarRoot). Las canciones se cambian **solo con los botones** |
| Daily Mix | Hasta 6 mixes diarios: "Tu mezcla del día", 3 por género, "Mix de <artista top>" y "Redescubre". Se generan con semilla del día y cambian a medianoche. Peso según reproducciones, saltos, favoritos y gatos |
| Gatos 😺/😾 | 😺 = sale más seguido (×2.5). 😾 = sale menos (×0.25). 😾 dos veces = nunca. Un tercer toque lo regresa a normal. Se guarda en `TasteStore` |
| Carpetas | En Ajustes se pueden incluir o excluir carpetas en árbol; excluir una carpeta excluye sus subcarpetas |
| Hi-Fi | Ruta pura: sin ecualizador, graves, fundido ni ReplayGain. Salida float. **Bit-perfect por DAC USB** (Android 14+, `AudioMixerAttributes`). Muestra un indicador de la salida real (kHz, bits y dispositivo) |
| Letras | Editor para escribir/pegar, importar .lrc y **sincronizar tocando** "Marcar línea" mientras suena. Se guarda como `.lrc` junto a la canción |
| Fondo animado (v1.2) | Estilos **combinables**: Respiración (por defecto, volumen promedio lento), Pulso suave en golpes (máx. 3/s, apagado lento) y Ola de color (brillo casi fijo, color fluye). Control de **suavidad** de muy suave a reactivo. **Anti-parpadeo** siempre activo (cambio de brillo limitado, guía WCAG). Respeta "Quitar animaciones" de Android. Ajustes: `glowStyles`, `glowSmoothness`; lógica en `rememberAudioPulse` (`AudioPulse.intensity`) |
| Color de portada (v1.5) | Opción `coverColorMode`: **Más vivo** (Vibrant), **Más presente** (Dominant) y **Más suave** (Muted). `CoverColor.pick()` limita el brillo: ≤40 % en temas oscuros y ≥72 % en claros. Lo usan el fondo, el glow, el vinilo, el mini reproductor y el widget |
| Icono según el tema (v1.3) | 13 logos hechos por el usuario con ChatGPT, uno por tema: `drawable-nodpi/ic_fg_<tema>.png` (foreground adaptable), `logo_<tema>.png` (dentro de la app) y `mipmap-anydpi-v26/ic_launcher_<tema>.xml`. Un `activity-alias` por tema más `LauncherDefault` (logo original, para temas propios o con la opción apagada). `ThemeIcons.apply()` cambia el icono en `onStop`. Opción `themedIcon` en Ajustes → Tema. `themedLogo()` para Inicio, Acerca de y Wrapped |
| Temas en Ajustes (v1.2) | Pantalla aparte (`ThemePickerDialog`); en Ajustes solo se ve el tema actual y el botón "Cambiar" |
| Fondo animado | Opcional. Pulsa con el beat y el volumen en Inicio, el reproductor, el mini reproductor y el vinilo. Color seleccionable: **tonos** (graves cálido / medios portada / agudos frío), **portada** o **tema**. Zonas: todo el fondo y/o bordes, con intensidad ajustable. El audio se analiza con `TeeAudioProcessor` + `LevelTap`, sin permiso de micrófono |
| Vinilo | Estilo de portada opcional: disco que gira con la portada como etiqueta y brillo del color de la portada. En pausa aparece el **gatito dormido** (`stellar_sleeping_cat.png`, recortado del logo del vinilo) |
| Estadísticas | Por semana, mes, año o siempre: minutos, reproducciones, días, racha, gráfica por hora, top canciones/artistas/álbumes, géneros y descubrimientos. Historial en SQLite (`StatsDb`) |
| Wrapped | Historias animadas (7 páginas) con "personalidad de gato" según la hora favorita. La tarjeta final se puede **compartir como imagen** (GraphicsLayer + FileProvider) |
| Normalización | ReplayGain por canción o álbum. Una ganancia negativa baja el volumen; una positiva usa `LoudnessEnhancer` |
| Etiquetas | Edita título, artista, álbum, artista del álbum, género, año, pista y **portada dentro del archivo** con jaudiotagger 3.0.1 (`setAndroid(true)`). Requiere "Acceso a todos los archivos" |
| Modo coche | Se activa al conectar el Bluetooth del coche (se elige en Ajustes por nombre). Botones gigantes, pantalla siempre encendida y deslizar para cambiar canción. Si la app está en segundo plano, manda una notificación |
| Widgets (v1.6) | **Grande** (WALKMAN Home) y **compacto** (`StellarWidgetSmallProvider`, `widget_stellar_small.xml`): portada pequeña a la izquierda, título, artista, controles y línea de tiempo, que se actualiza cada 2 s mientras suena. Los botones mandan **botones multimedia estándar** (`KeyEvent` → `androidx.media3.session.MediaButtonReceiver`); se eliminó `WidgetActionReceiver`, que a veces no respondía. Los `activity-alias` llevan `android:label` para que los launchers de texto muestren "Stellar" y no el nombre del paquete |
| Widget | Fondo del color de la portada, oscurecido. No pulsa porque Android limita las actualizaciones de widgets |
| Pantalla de bloqueo | Opción `showOnLockScreen` (`setShowWhenLocked`): si Stellar estaba abierto, se ve sobre el bloqueo. La notificación y el reproductor del bloqueo los dibuja Android y **no se pueden animar** |
| Texto en temas oscuros | Arreglado con un `Surface` raíz en MainActivity que fija `LocalContentColor` |

### Logos (los dio el usuario)
- **Gato negro con audífonos neón y ecualizador:** es el icono de la app. Está en `mipmap-*/ic_launcher*.png` y `drawable-nodpi/ic_launcher_logo.png` (foreground adaptable), con fondo `#090E3C`. Una copia está en `drawable-nodpi/stellar_logo.png` (pantalla "Acerca de").
- **Gato blanco dormido sobre un vinilo con estrellas:** está en `drawable-nodpi/stellar_vinyl_cat.png`. Se usa en la bienvenida, en el reproductor vacío y como portada por defecto del widget.
- **Icono de notificación:** `drawable/ic_stat_stellar.xml`, un vector con la silueta del gato con audífonos.
- **Gato dormido (pausa del vinilo):** `drawable-nodpi/stellar_sleeping_cat.png`, recortado del logo del vinilo.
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

**Archivos nuevos en v1.1:** `data/StatsDb.kt`, `StatsCalculator.kt`, `TasteStore.kt`, `DailyMixEngine.kt` · `playback/AudioLevels.kt` (LevelTap), `OutputInfo.kt` (también CarMode), `ReplayGain.kt` · `ui/components/Gestures.kt`, `Glow.kt` (AudioPulse, musicBackground, rememberCoverTint) · `ui/home/HomeScreen.kt`, `MixScreen.kt` · `ui/player/Vinyl.kt` · `ui/lyrics/LyricsEditor.kt` · `ui/tags/TagEditor.kt` · `ui/stats/StatsScreen.kt`, `WrappedScreen.kt` · `ui/car/CarModeScreen.kt` · `ui/settings/MoreSettings.kt` (carpetas, Hi-Fi, volumen, apariencia, coche).

**Patrón:** la app y el servicio comparten proceso.
- Los singletons (`MusicRepository`, `SettingsStore`, `AudioEffects`, `SleepTimer`) se comparten entre los dos.
- La UI controla la reproducción **solo** a través de `MediaController`.
- Los efectos y el temporizador se controlan cambiando ajustes o StateFlows.

## 4. Estado actual

- ✅ Código completo (~4,750 líneas de Kotlin) y recursos entregados en `StellarMusicPlayer.zip`.
- ✅ **Compila.** GitHub Actions (`.github/workflows/build-apk.yml`) corre `assembleDebug` en cada push a `main` o `initial-app`. En `main` además publica `StellarMusicPlayer.apk` en **Releases** (tag `v1.0.<n>`).
- ℹ️ Firma: el APK usa la llave de debug del runner, que cambia en cada build. Para actualizar puede ser necesario desinstalar primero. Mejora pendiente: llave propia guardada en GitHub Secrets (nunca en el repo).
- ⚠️ Falta probarlo en un dispositivo real: widget, Android Auto, ecualizador, reanudar con audífonos, fondo animado (sincronía de ~180 ms), bit-perfect con DAC, editor de etiquetas y modo coche.
- v1.1 está en la rama `v1.1-funciones` (PR hacia `main`).
- Problemas del usuario en Android Studio ya resueltos: (1) Java 25 contra Gradle 8.11 → poner el Gradle JDK en 17/21; (2) carpeta `.idea` creada cuando `main` solo tenía el README → borrar `.idea` y `.gradle` y volver a abrir.

## 5. Limitaciones conocidas

- El fundido no es un crossfade real porque ExoPlayer no mezcla dos pistas; haría falta un segundo player.
- La reproducción no es bit-perfect: Android remuestrea la salida.
- ALAC y DSD dependen de los decodificadores del teléfono.
- Reanudar al conectar audífonos solo funciona si el servicio sigue vivo.
- Si el servicio está pausado, Android 12+ puede bloquear pasarlo a primer plano desde segundo plano.
- Las letras incrustadas en el audio (USLT / LYRICS) **no** se leen; solo `.lrc` o `.txt`.
- Mover canciones en la cola es con botones ↑ y ↓, no arrastrando.
- El fondo animado no funciona en modo Hi-Fi: la salida float salta los procesadores de audio.
- El modo coche y reanudar con audífonos dependen de que el servicio siga vivo. Android no deja abrir la app sola desde segundo plano, por eso se manda una notificación.
- El bit-perfect solo funciona con DAC USB en Android 14+. Al cambiar de frecuencia, la salida se reabre (pequeño corte).
- El widget no pulsa con el beat; solo toma el color de la portada.
- La navegación interna de la Biblioteca se pierde al rotar la pantalla (usa `remember`, no `rememberSaveable`).

## 6. Ideas para siguientes versiones

- Probar en el Pixel y corregir lo que falle en el uso real.
- Posible actualización a Gradle 9 / AGP 9.x para que funcione con el Java 25 de Android Studio sin configurar nada.
- Firma con llave propia vía GitHub Secrets para actualizar sin desinstalar.
- Crossfade real con dos ExoPlayer.
- Leer letras incrustadas.
- Reordenar la cola arrastrando.
- Ordenar listas (por fecha, año o artista) y fast-scroll con índice A–Z.
- Pantalla de bloqueo propia o estilo "Walkman Home".
- Widget en tamaños 2×2 y 4×1.
- Tema dinámico Material You como opción adicional.

## 7. Cómo trabajar con el usuario

- Responder en **español**.
- Le gusta que le hagan **preguntas de opción múltiple** antes de construir.
- Prefiere recibir **el proyecto completo** (zip) cuando son cambios grandes y los archivos modificados cuando son cambios pequeños.
- Tiene otros proyectos Android en Kotlin (Moon Cat Launcher, Gym & Ñam, Gym Cat, Alpha Blocker) y le gustan los **gatos** como mascota de sus apps.
