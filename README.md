# Stellar Music Player

Reproductor de música personal, 100 % offline, para Android. Se maneja con gestos, en forma de cruz, y su mascota es un gato.
Está hecho en **Kotlin + Jetpack Compose + Media3 (ExoPlayer)**.

## Cómo compilar

1. Abre la carpeta `StellarMusicPlayer` en **Android Studio** (Ladybug o más nuevo).
2. Espera a que Gradle sincronice. La primera vez descarga las dependencias, así que necesitas internet solo para compilar.
3. En **Build → Select Build Variant** elige `githubDebug` (con Ko-fi) o `playDebug` (la de Google Play).
4. Conecta tu teléfono y presiona **Run ▶**. También puedes usar *Build → Build APK(s)*.

- Android mínimo: **10 (API 29)**. Target: API 35.
- JDK 17 (viene incluido en Android Studio).

## Novedades recientes

- **Filtro Hi-Fi** (1.1.19): encuentra tu música *Sin pérdida* o *Hi-Res* desde la búsqueda o la pestaña Hi-Fi de la Biblioteca.
- **Lista rápida** (1.1.19): marca carpetas completas, quita las canciones que no quieras y reprodúcelas, mándalas a la cola o guárdalas. La playlist añade sola lo nuevo de esas carpetas.
- **Etiquetas** (1.1.19): los cambios se ven en Stellar aunque Android tarde en actualizarlos.
- **Varias playlists a la vez** (1.1.17): marca todas las playlists que quieras al añadir una canción.
- **Barras de progreso** (1.1.16): Clásica, Fina, Onda, Forma del sonido y un Gatito que camina y se sienta en pausa. Se eligen en *Ajustes → Aspecto*.
- **Botón rápido de playlist** (1.1.16): un toque añade a la última playlist usada, con Deshacer; mantener presionado abre la lista.
- **Icono de notificación** nuevo y luz de bordes que llega a la esquina en pantallas cuadradas (1.1.16).

El historial completo está en [CONTEXT.md](CONTEXT.md). Lo que falta por hacer está en [PENDIENTES.md](PENDIENTES.md).

## Novedades v1.1

- **Inicio** al centro de la cruz, con botón grande de **Aleatorio** y **Daily Mix** que cambian cada día. Usa 😺 / 😾 en el reproductor para que una canción salga más o menos en los mixes.
- **Regresar con el gesto contrario.** En Biblioteca y Sonido funciona al llegar al tope de la lista.
- **Fondo animado** que pulsa con la música. Los colores pueden ir según los tonos, la portada o el tema.
- **Vinilo girando** con el gatito dormido cuando pausas.
- **Modo Hi-Fi** con bit-perfect por DAC USB (Android 14+) e indicador de la salida real.
- **Letras**: escribir, pegar, importar .lrc o sincronizar tocando.
- **Editor de etiquetas y portadas**, **estadísticas**, **resumen del año** compartible, **normalización ReplayGain**, **elegir carpetas** y **modo coche** por Bluetooth.

## Navegación en cruz

```
                 ↓ desliza abajo
                    SONIDO
   → FAVORITOS      INICIO     COLA ←
                  BIBLIOTECA
                 ↑ desliza arriba
```

Desde **Inicio**:
- Sigue subiendo al llegar al final para abrir la **Biblioteca**.
- Baja estando hasta arriba para abrir **Sonido** (ecualizador, transiciones y temporizador).
- Desliza **a la izquierda** para abrir la **Cola**.
- Desliza **a la derecha** para abrir **Favoritos**.

Para volver haz el movimiento contrario, o usa la flecha o el botón atrás. El **reproductor** se abre tocando el mini reproductor. Desde ahí: ↓ Inicio, ↑ Biblioteca, ← Cola y → Favoritos. Las canciones se cambian con los botones.

## Funciones

| Área | Qué hace |
|---|---|
| Biblioteca | Canciones, álbumes, artistas, géneros, **explorador de carpetas**, playlists y búsqueda |
| Reproducción | Gapless, aleatorio, repetir (todo/una), cola editable (arrastrar, quitar y deshacer) y guardar la cola como playlist |
| Info técnica | Códec · kHz · bits · kbps y sello **Hi-Res** (más de 48 kHz o más de 16 bits, sin pérdida) |
| Fondo | Toma el color de la portada |
| Letras | `.lrc` sincronizadas. La línea actual se resalta y puedes tocar una línea para saltar a ese momento |
| Sonido | Ecualizador gráfico con 8 presets Stellar, los presets del fabricante y los tuyos. También refuerzo de graves |
| Transiciones | Gapless (0 s) o fundido de 1 a 12 s |
| Temporizador | 15–120 min, con bajada suave del volumen |
| Playlists | Se guardan como archivos `.m3u` reales. Puedes importarlas, exportarlas y añadir una canción a varias a la vez |
| Barra de progreso | 5 estilos. *Forma del sonido* dibuja el volumen real de cada canción |
| Idiomas | Español e inglés |
| Temas | 13 temas incluidos y un editor de temas propios (7 colores, selector HSV o código hex) |
| Controles | Notificación, pantalla de bloqueo, botones de audífonos Bluetooth y **Android Auto** |
| Audífonos | Pausa al desconectarlos y reanuda al conectarlos (cable, USB, Bluetooth) |
| Widgets | Grande (portada grande) y compacto (con línea de tiempo), con anterior, play/pausa y siguiente |
| Reanudar | Recuerda la cola y la posición aunque cierres la app |

## Letras .lrc

Coloca el archivo `.lrc` en la misma carpeta y con el mismo nombre que la canción:

```
Música/Álbum/01 Canción.flac
Música/Álbum/01 Canción.lrc
```

En Android 11 o más nuevo, Android pide el permiso **"Acceso a todos los archivos"** para poder leer los `.lrc`. Stellar lo solicita desde la pantalla de letra o desde Ajustes.

## Notas honestas

- **Crossfade:** ExoPlayer no mezcla dos canciones al mismo tiempo. Stellar hace un *fundido* en su lugar: baja el volumen al final de una canción y lo sube al inicio de la siguiente.
- **Bit-perfect:** Android remuestrea el audio a la frecuencia del sistema. La info técnica que ves es la del archivo, no la de la salida.
- **ALAC / DSD:** dependen de los decodificadores de tu teléfono. FLAC, WAV, MP3, AAC, OGG y Opus funcionan en todos.
- **Reanudar al conectar audífonos:** funciona mientras el servicio de Stellar sigue vivo, es decir, con la app abierta o pausada recientemente. Si Android cerró la app, usa el botón play de tus audífonos.
- **Android Auto:** para usarlo con una app instalada fuera de Play Store, activa *Fuentes desconocidas* en los ajustes de desarrollador de Android Auto.

## Estructura

```
app/src/main/java/com/stellar/musicplayer/
├── data/        MusicRepository (MediaStore), SettingsStore, PlaylistStore (.m3u),
│                ArtworkLoader, TrackInfoReader (Hi-Res), Lyrics (.lrc), Waveform (forma del sonido)
├── playback/    PlaybackService (Media3 + Auto), AudioEffects (EQ), SleepTimer, BrowseTree
├── widget/      Widgets grande y compacto
└── ui/          StellarRoot (navegación en cruz), player/, library/, queue/,
                 favorites/, sound/, settings/ (temas + editor), theme/ (13 paletas)
```
