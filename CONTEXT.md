# CONTEXT.md — Stellar Music Player

> **Para chats nuevos:** adjunta este archivo al inicio para continuar el proyecto sin repetir todo.
> Última actualización: 28 dic 2026 · v1.1.21 (rama `version-google-play`). Hasta el PR #27 (v1.1.19) ya está en `main`.

---

## 1. Qué es

**Stellar Music Player** es el reproductor de música **personal y 100 % offline** del usuario para Android. Se maneja con navegación en cruz.

- Por ahora se instala directo en su teléfono; **podría salir en Play Store**. Antes hay que revisar `MANAGE_EXTERNAL_STORAGE` (reglas de Google).
- **Dos versiones del mismo código** (variantes de Gradle, no ramas de Git): `github` (con Ko-fi, `src/github`) y `play` (sin Ko-fi, `src/play`). Lo único distinto es `ui/Support.kt`; todo lo demás va en `src/main`. Actions falla si "ko-fi" aparece en la APK de Play.
- **Sin alusiones a otras marcas, apps o productos** en textos, código, recursos ni documentos. Excepción decidida por el usuario: "Daily Mix" se queda.
- Repositorio: **https://github.com/StormCatRider/StellarMusicPlayer** (público).
- **Nombre decidido:** se queda "Stellar Music Player", aunque existe otra app parecida (ver PENDIENTES.md). No volver a proponer cambiarlo.
- Mascota y marca: **gatos**. El usuario usa gatos en todas sus apps (Moon Cat Launcher, Gym Cat…).
- Idioma de la UI: **español e inglés** (por defecto, el del teléfono).

## 2. Stack y compilación

| Cosa | Versión |
|---|---|
| Kotlin | 2.1.0 (+ plugin `org.jetbrains.kotlin.plugin.compose`) |
| AGP / Gradle | 8.7.3 / 8.11.1 |
| Compose BOM | 2024.12.01 (Material 3) |
| Media3 | 1.5.1 (ExoPlayer + MediaLibraryService) |
| Otras | Palette 1.0.0, coroutines 1.9.0 (+ guava), Guava 33.3.1, **jaudiotagger 3.0.1** |
| SDK | minSdk **29** (Android 10), compile/target **35** |
| Paquete | `com.stellar.musicplayer` |

- **Sin base de datos de terceros:** los ajustes van en SharedPreferences, las playlists son `.m3u` reales y las estadísticas usan SQLite nativo (`StatsDb`).
- **GitHub Actions** (`.github/workflows/build-apk.yml`):
  - Corre `assembleDebug` con JDK 17 en **cada push a cualquier rama**.
  - **Versión:** está fija en `app/build.gradle.kts` (`appVersion`), Claude la sube en cada cambio y avisa cuál es; `versionCode` sale de ella (1.1.10 → 10110). Acerca de lee la versión real del APK.
  - **Ya no publica Releases automáticamente.** Solo guarda el APK de prueba (debug) como artefacto. Las versiones las publica el autor a mano desde su PC, firmadas con su llave. 
  - **Así se verifica que compila** (en el entorno de Claude no hay Android SDK).
- **Problemas del usuario en Android Studio (ya resueltos):**
  1. Android Studio 2026 trae **Java 25** → error "Unsupported class file major version 69". **Solución:** *Settings → Build Tools → Gradle → Gradle JDK* = 17 o 21.
  2. Una carpeta `.idea` creada cuando `main` solo tenía el README hacía que el proyecto no se reconociera como Android. **Solución:** borrar `.idea` y `.gradle` y volver a abrir.
  - Mejora pendiente: subir a Gradle 9 / AGP 9.x para que funcione con Java 25 sin configurar nada.
- **Firma:** el APK de CI usa la llave debug del runner, que cambia en cada build. Para actualizar a veces hay que desinstalar. **Nunca subir una llave al repo** (es público). Si se quiere una llave fija, usar GitHub Secrets.

## 3. Flujo de trabajo con Claude

- Claude clona el repo y hace los cambios en una **rama nueva**.
- Hace push y espera a que compile en Actions: revisa que el `head_sha` coincida y que el paso "Compilar" salga en success.
- Abre un **PR** con la API REST: `gh api repos/StormCatRider/StellarMusicPlayer/pulls ...`. GraphQL / `gh pr create` no funcionan.
- El usuario hace merge y luego **Git → Pull** en `main` en Android Studio.
- Los commits llevan la atribución de Claude.
- **Releases:** tag `vX.Y.Z` y título `Stellar Music Player vX.Y.Z`. Claude escribe la nota cuando el usuario la pide: en español, para quien usa la app (novedades y correcciones, sin detalles técnicos).
- **Rama `archivo`:** independiente de `main` (sin el código; **no se le hace merge**). Guarda recursos que ya no se usan, con su README. Al reemplazar un logo, el anterior va ahí. Por ahora: `iconos/notificacion/ic_stat_stellar_v1.1.15.xml` (gato con audífonos).
- **Cómo prefiere trabajar el usuario:**
  - Respuestas en español.
  - Le gustan las **preguntas de opción múltiple** antes de construir algo grande.
  - Quiere el CONTEXT.md actualizado.
  - Reporta errores con **capturas del teléfono**.

## 4. Navegación (la "cruz")

```
                        SONIDO
              (↓ estando hasta arriba en Inicio)
  FAVORITOS (→)          INICIO          COLA (←)
                       BIBLIOTECA
              (↑ al llegar al final de Inicio)
```

- **Inicio** es el centro de la cruz. Se **regresa con el gesto contrario**:
  - Biblioteca: bajar estando hasta arriba de la lista (si hay un detalle abierto, regresa un nivel).
  - Sonido: subir estando hasta abajo.
  - Cola: deslizar →.
  - Favoritos: deslizar ←.
  - Implementado con `rememberEdgeSwipe` (overscroll vía `NestedScrollConnection`) y `Modifier.horizontalSwipe`.
- **Pantalla de canción:** es una capa (overlay) que se abre desde el **mini reproductor**.
  - Gestos: ← Cola · → Favoritos · ↑ Biblioteca · ↓ Inicio.
  - El botón de ecualizador en la barra abre Sonido.
  - Si una pantalla se abrió desde la canción, el gesto contrario o el botón atrás **regresa a la canción** (`returnToPlayer` en `StellarRoot`).
  - **Las canciones se cambian solo con los botones** ⏮ ⏭.
- **Búsqueda y mix** solo se ven sobre Inicio: si desde la canción se va a otra pantalla de la cruz, se esconden y al regresar siguen como estaban (`atHome` y `rememberSaveableStateHolder` en `StellarRoot`).
- **Otras capas:** MixScreen, Estadísticas, Ajustes, Resumen del año y Modo coche. El botón atrás cierra primero la capa que está encima (las pantallas con su propio `BackHandler` reciben `isTop`, porque se registran después que los de `StellarRoot` y les ganarían).

## 5. Funciones

### Reproducción y audio

- **Repetir:** no → toda la cola → esta canción. El modo se guarda (`SettingsStore.saveRepeatMode`, prefs `stellar_snapshot`) y el servicio lo restaura al crearse. En la pantalla de canción: aviso breve al tocar y puntito bajo el ícono cuando está activo ("no" y "toda la cola" usan el mismo ícono).
- **Media3 `MediaLibraryService`:** notificación, pantalla de bloqueo, botones Bluetooth, **Android Auto** (`BrowseTree`) y `onPlaybackResumption`.
- **Cola (orden real):** muestra el orden en que REALMENTE van a sonar (con aleatorio usa el orden del timeline, `QueueOrder.playOrder`), no el de la lista.
  - Se reordena **arrastrando** el asa ≡; con aleatorio se reemplaza el orden aleatorio por uno propio (`ShuffleOrder.DefaultShuffleOrder`) sin cortar la canción.
  - "Reproducir siguiente" y "Añadir al final de la cola" respetan el aleatorio.
  - Quitar muestra **Deshacer**. Se guarda/restaura (snapshot) y se guarda como playlist `.m3u`.
  - `QueueOrder` trabaja directo sobre el ExoPlayer del servicio (mismo proceso, hilo principal); el orden aleatorio se conserva al reconstruir el reproductor en Hi-Fi.
- **Transiciones:** gapless por defecto, o **fundido** de 1–12 s. No es un crossfade real: ExoPlayer no mezcla dos pistas.
- **Ecualizador gráfico:** barras verticales; 8 curvas Stellar, presets del fabricante (★) y presets propios (♪); refuerzo de graves.
  - **Anti-golpe (v2):** el EQ, los graves y el LoudnessEnhancer **ya no se desconectan** al apagarlos: los niveles bajan a 0 dB (plano) en pasos de ≤0.5 dB (~15 ms c/u, máx. ~0.35 s) y siguen conectados. Desconectar (`enabled = false`) sonaba a "micrófono desconectado".
  - Solo el modo **Hi-Fi** los conecta/desconecta de verdad, con la bajada de volumen `AudioEffects.duck` + `volumeHook`.
- **Normalización ReplayGain** (por canción o álbum):
  - Ganancia negativa → baja el volumen.
  - Ganancia positiva → `LoudnessEnhancer`.
- **Modo Hi-Fi:**
  - Ruta pura: sin EQ, fundido ni ReplayGain.
  - Salida en float; el reproductor se reconstruye sin perder la cola.
  - **Bit-perfect por DAC USB** (Android 14+, `AudioMixerAttributes`).
  - Indicador de la **salida real** (kHz, bits y dispositivo) vía `onAudioTrackInitialized`.
- **Temporizador para dormir:** 15–120 min, con bajada suave del volumen.
- **Reanudar al conectar audífonos** y pausa al desconectarlos.
- **Info técnica:** códec, kHz, bits y kbps, con sello dorado **Hi-Res** (sin pérdida y más de 48 kHz o más de 16 bits).

- **Barra de progreso elegible** (`seekBarStyle`, Ajustes → Aspecto, `ui/components/SongSeekBar.kt`): Clásica (por defecto), Fina, Onda, Forma del sonido y Gatito. Solo en la pantalla de canción; el mini reproductor, el widget y el modo coche siguen igual.
  - **Onda** se mueve mientras suena y se aplana en pausa. **Gatito** camina y **se sienta en pausa** (`drawCat`, dibujado en Canvas con un valor `sit` de 0 a 1). El reloj de la animación solo corre mientras suena y respeta "Quitar animaciones".
  - **Forma del sonido** (`data/Waveform.kt`, `WaveformStore`): decodifica la canción una vez con `MediaExtractor` + `MediaCodec` (aparte de la reproducción), guarda el RMS de 200 tramos en `cacheDir/waveforms` (200 bytes). Más de 12 min → por muestras. Mientras analiza, o si no se puede decodificar, salen puntitos y la barra funciona igual.
  - `SeekBarPreview` en Aspecto: barra de prueba con su propio ▶/⏸, no toca la música.
- **Botón rápido de playlist** (pantalla de canción, junto a los gatos): un toque añade a la última playlist usada (`PlaylistStore.lastUsed`) con **Deshacer**; mantener presionado abre la lista. Palomita = ya está en esa playlist (no la duplica; ofrece "Elegir otra"). Sin playlist usada, o si se borró, el toque abre la lista. El aviso sale arriba para no tapar los controles.
- **Añadir a varias playlists a la vez** (`AddToPlaylistDialog`): se marcan con casillas y se confirma con "Añadir". Las que ya tienen la canción salen marcadas y bloqueadas ("Ya está"). Las nuevas se crean hasta confirmar. La última marcada queda como la del botón rápido; Deshacer la quita de todas.

### Biblioteca
- MediaStore: canciones, álbumes, artistas, géneros, **explorador de carpetas** jerárquico, playlists `.m3u` (importar y exportar) y búsqueda.
- **Elegir carpetas** en Ajustes: árbol con casillas; excluir una carpeta excluye sus subcarpetas (`excludedFolders`).
- Duración mínima configurable, para ocultar notas de voz.
- **La biblioteca se relee sola** cuando cambia la música del teléfono (`ContentObserver` en `MusicRepository.watchPhone`, espera 4 s sin cambios).
- **Filtro Hi-Fi** (`data/AudioQualityIndex.kt`, `ui/components/HifiFilterRow.kt`): **Sin pérdida** (FLAC, WAV, ALAC…, incluye Hi-Res) y **Hi-Res** (criterio del sello dorado). Está en la búsqueda de Inicio (sin escribir nada salen todas) y en la pestaña **Hi-Fi** de la Biblioteca.
  - MediaStore no da bits ni kHz: se abre cada archivo una vez, al usar el filtro por primera vez, y se guarda en `filesDir/audio_quality.txt` (calidad, tamaño, ruta). Los formatos con pérdida no se abren; M4A sí (puede ser ALAC).
- **Lista rápida** (`ui/library/QuickListScreen.kt`, lógica en `data/FolderSelection.kt`): árbol con casillas de tres estados; se marcan carpetas completas y se abren para quitar canciones. Acciones: Reproducir, Aleatorio, A la cola y Guardar en playlists.
  - Se abre desde Biblioteca → Carpetas (botón o mantener presionada una carpeta) y Playlists → "Desde carpetas".
  - **Playlists que siguen carpetas:** al guardar, lo nuevo de las carpetas marcadas se añade solo. Regla `FolderFollow` en `<nombre>.follow` junto al `.m3u`: `marks` (carpetas sí/no, manda la más cercana) y `seen` (las que ya estaban; por eso las quitadas no regresan). `PlaylistStore.keepFollowing` la aplica cuando cambia la biblioteca. "Dejar de seguir" está en el detalle de la playlist.

- **Texto largo en las filas de canciones** (`SongRow`): título y artista se desplazan (`rowMarquee`) si no caben, en todas las listas, mientras la fila esté a la vista.

### Inicio, mixes y gustos
- **Búsqueda (v1.7):** botón 🔍 en Inicio → `ui/search/SearchScreen.kt` (capa). Busca en canciones, álbumes y artistas, sin acentos ni mayúsculas, por todas las palabras.
  - Orden: álbumes, artistas, canciones. Tocar un álbum o artista **abre su página** ahí mismo (reusa `AlbumDetail`/`ArtistDetail` de la Biblioteca); solo las canciones reproducen. En la búsqueda de la Biblioteca, la pestaña Canciones también muestra los álbumes que coinciden.
  - **Contra toques accidentales** (`ui/components/Typing.kt`): `imePadding()`, el mini reproductor se oculta con el teclado abierto y `TypingGuard` ignora toques en los resultados hasta 0.5 s después de teclear.
- **Inicio:**
  - Botón grande de **Aleatorio** y accesos rápidos.
  - **Daily Mix**, Escuchado recientemente y Agregados recientemente.
  - Minutos de la semana y acceso al resumen del año.
- **Daily Mix** (hasta 6, cambian cada día por semilla de fecha):
  - Tu mezcla del día.
  - 3 mixes por género.
  - Mix de tu artista top.
  - Redescubre.
  - El peso depende de reproducciones, saltos, favoritos y los botones de gato.
- **Gatos acumulables en la pantalla de canción** (`TasteStore`, prefs `stellar_taste_v2`, migra la versión anterior):
  - Cada toque suma un nivel hasta ×5; el gato crece y muestra ×N.
  - 😺×k: peso ×(1 + 0.75·k) → ×1.75 … ×4.75.
  - 😾×k: peso ×0.6^k; 😾×5 = ya no sale en los mixes (∅).
  - Tocar el gato contrario primero regresa a normal; **pulsación larga** = normal.
- **¿Por qué esta canción?** (opcional, Ajustes → Reproductor): línea debajo de cada canción del mix (`Mix.reasons`): gatos, favorita, veces escuchada, días sin oírla, género/artista del mix.

### Letras y etiquetas
- **Letras `.lrc` sincronizadas:**
  - La línea actual se resalta; tocar una línea salta a ese momento.
  - **Editor:** escribir o pegar, importar `.lrc` y **sincronizar tocando** "Marcar línea" (compensa 150 ms). Desde v1.7 los controles de sincronizar están **arriba de la lista**, para que nunca queden ocultos.
  - Se guarda como `.lrc` junto al audio. Requiere "Acceso a todos los archivos".
- **Editor de etiquetas y portada** dentro del archivo (jaudiotagger con `setAndroid(true)`): título, artista, álbum, artista del álbum, género, año, pista y portada.
  - Edita una **copia en caché** y escribe el resultado encima del original (mismo archivo, mismo id de MediaStore). Espera a que Android lo vuelva a leer antes de refrescar la biblioteca, y actualiza la cola (`QueueOrder.refresh`).
  - **Si Android sigue con los datos viejos** (`TagWriter.refreshLibrary`): se cambia la fecha del archivo y se vuelve a pedir la lectura; si ni así, Stellar recuerda lo editado (`data/TagOverrides.kt`) y lo pone encima de MediaStore mientras el archivo no cambie. Otras apps pueden seguir viendo lo viejo.
  - El editor se llena con lo que dice el **archivo**, no MediaStore.
  - Si la canción está sonando, `QueueOrder.withSongReleased` la suelta un momento y sigue en el mismo segundo.
  - Formatos: MP3, FLAC, M4A, OGG y WAV. **OPUS no** (jaudiotagger no lo lee; sale un aviso).
  - Los editores de etiquetas y de letra guardan la canción con la que se abrieron (antes, si empezaba otra, se escribía en la otra).

### Estadísticas y resumen del año
- **Historial** en SQLite (`StatsDb`):
  - Cuenta como reproducción si se escucha ≥30 s o si la canción terminó.
  - Cuenta como salto si se escucha <30 s y menos del 30 %.
- **Estadísticas** por semana, mes, año o siempre: minutos, reproducciones, días, racha, gráfica por hora, tops (canciones, artistas, álbumes), géneros y descubrimientos.
- **Resumen del año** (`YearSummaryScreen`):
  - 7 historias animadas con "personalidad de gato".
  - La tarjeta final se **comparte como imagen** (GraphicsLayer + FileProvider).
  - El avance usa `settledPage` (arreglo: antes se quedaba a la mitad).

### Apariencia
- **13 temas:** Brasa (`ember`, por defecto), Normal oscuro, Normal claro, Clásico, Pastel, Cyberpunk, Media noche, Océano, Bosque, Atardecer, Sakura, Monocromo y Ámbar retro.
- **Editor de temas propios:** 7 colores, HSV o hex, con vista previa.
- Los temas están en **su propia pantalla** (`ThemePickerDialog`). En Ajustes solo se ve el tema actual y el botón "Cambiar".
- **Pantalla Aspecto** (Ajustes → Aspecto, `ui/settings/AppearanceScreen.kt`): portada y color, fondo animado y luz (`AppearanceSettings`), con **vista previa en vivo** arriba: mini teléfono con la canción actual (o la portada de ejemplo `stellar_vinyl_cat` si no suena nada). En pausa la vista previa "respira" sola (`rememberPreviewPulse`). `musicBackground` acepta `scale` y `cornersPx` para la miniatura.
- **Icono de la app según el tema:**
  - 13 logos hechos por el usuario.
  - Un `activity-alias` por tema, más `LauncherMain` con el logo original.
  - `ThemeIcons.apply()` cambia el icono en `onStop` y al actualizar la app (`AppUpdatedReceiver`).
  - **No renombrar ni quitar un alias a la ligera:** Android olvida cuál estaba activo y la app podría quedarse sin icono.
  - Todos los alias llevan `android:label`.
  - Opción `themedIcon` para apagarlo.
  - `themedLogo()` dentro de la app.
- **Color de la portada** (`CoverColor.pick`), con tres modos:
  - Más vivo (Vibrant).
  - Más presente (Dominant).
  - Más suave (Muted).
  - El brillo se limita: ≤40 % en temas oscuros y ≥72 % en claros.
- **Portadas oscuras y metálicas** (`CoverColor.classify`, ajuste `detectNeutralCovers`, encendido por defecto):
  - Antes salían de otro color: Palette ignora negro/blanco (≤5 % / ≥95 %), "Más vivo" elegía el detallito de color y el límite de brillo volvía el plateado gris oscuro.
  - Clasifica en 64×64: **COLOR** (camino de siempre, sin cambios), **DARK**, **NEUTRAL**, **METAL_SILVER**, **METAL_GOLD**.
  - Neutra = ≥75 % del área con croma < 10 % (el oro cuenta aparte: 28°–60°, croma moderado). Oscura = luminosidad media < 18 % y 70 % del área oscura. Metal = rango de luz 5–95 % ≥ 0.40, ≥4 % de brillos y transiciones suaves (rugosidad/desviación < 0.30, así una foto en blanco y negro no cuenta).
  - Fondo (`NeutralFill` + `drawNeutralFill` en `Glow.kt`): negra → su negro real en toda la pantalla (tema claro: gris legible); gris → degradado de su gris real; metal → metal cepillado (sombra/medio/brillo, luminancia ≤ ~0.22 en oscuro para que el texto se lea) con reflejo que se desliza y se aviva con los graves si el fondo animado está activo.
  - La luz (halo, bordes, vinilo, mini reproductor) usa el acento (título/logo, ≥1 % del área) o plata/oro/gris claro (`CoverColor.lightFor`). En Adaptativa con bordes "por zonas", las portadas neutras usan bordes de un color (el acento).
  - `rememberCoverInfo(song)` devuelve color + tipo; `musicBackground(tint, info = …)`. El widget usa el color real de estas portadas.
- **Adaptativa + tonos más notorios:** `AudioPulse` guarda un promedio lento (~5 s) por banda (`lowAvg/midAvg/highAvg`). `toneWeights(pulse, contrast)` mezcla el peso de siempre con uno relativo (banda ÷ su promedio, normalizado y elevado a 1+4·contraste). `ToneFx` usa la "Fuerza de los tonos" como contraste: en matiz el giro llega hasta ~2×, en mezcla el color de tonos pesa más, y en zonas por frecuencia se enciende la banda que destaca. Con "Pulso suave en golpes" los tonos reaccionan más rápido (τ 0.5–0.18 s). El modo "tones" sin Adaptativa no cambia (contraste 0).
  - Deslizadores (solo en "matiz" y "mezcla"): **Qué tanto sigue a la música** (`adaptiveTonesMix`, el contraste), **Qué tan vivo** (`adaptiveTonesVivid`: 0 casi gris, 0.5 normal, 1 muy vivo; saturación con luminancia limitada; en la portada difuminada con matriz de saturación) y **Cuánto gira** / **Cuánto se mezcla** (`adaptiveTonesSpan`: matiz de 15° a 120°, o mezcla de 10 % a 95 %).
- **Acerca de:** versión real, botón "Apoyar en Ko-fi" (`SupportButton`, solo versión `github`; https://ko-fi.com/stormcatrider) y Jn 3,16.
- **Aviso de Ko-fi** (`DonationPrompt` en `src/github/.../ui/Support.kt`, solo versión `github`): a los 1,000 min escuchados (`StatsDb.totalMinutes`), con el gatito tocadiscos. "Ahora no" → una última vez a los 3,000 (y ≥2,000 min después del primero). "Apoyar" o el segundo aviso → ya no sale (`donationStage` 0/1/2).
- **Idiomas (inglés/español)** (`data/I18n.kt`): cada texto visible es `t("English", "Español")` donde se usa (igual que Alpha Blocker). Ajustes → Idioma: "El del teléfono" (por defecto: español si el teléfono está en español, si no inglés), Español o English. El idioma es estado de Compose: al cambiarlo todo se redibuja sin perder la pantalla; además se vuelve a leer la biblioteca (nombres como "Artista desconocido"). Listas con nombres traducibles (`Palettes.builtIn`, `StatsPeriod.label`) son `get()` para no quedarse en un idioma. El widget usa `values/strings.xml` (inglés) y `values-es` (español) y sigue el idioma del teléfono. **Al agregar textos nuevos, siempre con `t(...)`.**
- **Sin portada:** `Artwork` muestra el gato en el vinilo (`stellar_vinyl_cat`); mientras carga, un cuadro liso (sin parpadeo). El fondo sigue usando los colores del tema.
  - Notificación / pantalla de bloqueo: `StellarBitmapLoader` (en `MediaLibrarySession`). Si el archivo no trae portada, busca como la app (`ArtworkLoader`, por el id en `extras` de los metadatos, `stellar.songId`) y si no hay, el gato.
- **Intensidad del color** (`colorVividness`): **Sobrio** (como antes), **Vivo** (por defecto) y **Neón**.
  - Hay dos colores: uno para el fondo con texto (`CoverColor.background`, luminancia limitada para que se lea) y otro solo para la luz (`CoverColor.glow`, más saturado y brillante).
  - Los grises de la portada no se avivan (no inventan color).
  - En Vivo/Neón: luz de bordes con mezcla Screen en temas oscuros, curva de brillo más alta en valores medios, halo de color detrás de la portada cuadrada (sombra con `spotColor`) y vinilo más brillante.
  - Modo "según tonos" en Vivo/Neón: graves y agudos son el tono de la portada girado hacia cálido/frío (40°/55°) y se mezclan por matiz, no en RGB (antes rojo + cian daba gris).
  - El mini reproductor se queda siempre en Sobrio.
- **Fondo:** degradado del color de la portada.
- **Fondo animado** (opcional):
  - Estilos combinables: **Respiración** (por defecto), **Pulso suave en golpes** y **Ola de color**.
  - Control de **suavidad**.
  - **Anti-parpadeo** siempre activo: máx. 3 golpes por segundo y cambio de brillo limitado (guía WCAG).
  - Respeta "Quitar animaciones" de Android.
  - Colores: **tonos** (graves cálido / medios portada / agudos frío), **portada** o **tema**.
  - Zonas: todo el fondo y/o bordes, con intensidad ajustable.
  - **Bordes redondeados reales:** la luz se dibuja como anillos que siguen las esquinas de la pantalla (`WindowInsets.getRoundedCorner` en Android 12+; en 10 y 11, los dimens internos `rounded_corner_radius…` del fabricante; sin dato = **cuadrada**, radio 0) en vez de 4 rectángulos. La zona entre la curva y la esquina también se ilumina, para que nunca quede un hueco. El mini reproductor usa su esquina de 14 dp.
  - Estilos extra: **Fijo** y **Carrera** (solo Adaptativa).
  - **Solo mientras carga** (ahorro de batería), opcional.
- **Iluminación Adaptativa ✨** (un modo de color más, junto a tonos/portada/tema):
  - N zonas por lado (3–16, por defecto 8), orden del reloj desde arriba-izq (`AdaptiveColors`).
  - **Muestreo v2** (la v1 solo leía la orilla y no representaba la portada):
    - **Por zonas** (`wedge`): cada zona mira una cuña desde el centro hacia su lado y toma el matiz con más presencia (12 matices + neutro), pesando colores vivos y luminosidad media; ignora marcos de 2 px.
    - **Paleta** (`palette`): lo mismo, ajustado al color más cercano de la paleta principal (≤6 colores).
  - Análisis **en caché** (SharedPreferences `stellar_adaptive_colors`, versión 2, ≈0.8 KB por portada): zonas + cuadrícula 8×8 + manchas.
  - **Fondo combinable**: Portada difuminada (cuadrícula 8×8 estirada con filtro bilineal), Manchas de color (colores de la paleta en su lugar de la portada; flotan y crecen con los graves) y Bordes proyectados. Brillo con los estilos de siempre; centro oscurecido para leer.
  - Sin barrido entre canciones (se quitó: se veía raro).
  - **Adaptativa + Tonos** (chips combinables; solo afecta el **fondo**, `ToneFx`): Zonas por frecuencia (arriba agudos, medio medios, abajo graves), Mezclar colores (con el color de tonos sobrio) o Tonos cambian el matiz (matriz hue-rotate en la portada difuminada). Deslizador de fuerza. Portada/Tema siguen siendo exclusivos.
  - **Color de los bordes** en Adaptativa (`adaptiveEdgeColor`): Por zonas, Color de portada, Color del tema o Según tonos (también el mini reproductor). El halo y el fondo siguen Adaptativos.
  - Se dibuja con un `sweepGradient` que mapea cada ángulo a su zona (`AdaptiveLight.kt`), así sigue esquinas redondeadas y el círculo del vinilo.
  - Dónde: halo alrededor de la portada, todo el fondo (centro oscuro para leer) y bordes; también halo del vinilo (fijo, no gira).
  - Estilo **Suave** o **LEDs neón** (segmentos visibles); tamaño y velocidad de carrera ajustables.
  - **En pausa se apaga**; al cambiar de canción cambia de inmediato.
  - Sin portada: colores del tema. El mini reproductor la usa en sus bordes.
  - Se ve en Inicio, la pantalla de canción, el mini reproductor y el vinilo.
  - El audio se analiza con `TeeAudioProcessor` + `LevelTap`, sin micrófono y con unos 180 ms de compensación de latencia.
  - **Se pausa en Hi-Fi**, porque la salida float salta los procesadores de audio.
- **Portada en vinilo** (opcional): el disco gira con la portada como etiqueta y brilla con el color de la portada. En pausa aparece el **gatito dormido**.
- **Texto en temas oscuros:** un `Surface` raíz fija el `LocalContentColor` (arreglo de v1.1).

### Widgets, coche y bloqueo
- **Dos widgets**, con el fondo del color de la portada:
  - **Grande**: portada grande arriba.
  - **Compacto**: portada a la izquierda, título, controles y **línea de tiempo** que se actualiza cada 2 s.
  - Los botones mandan **botones multimedia estándar** al `MediaButtonReceiver` de Media3.
  - No pulsan con el beat: Android limita las actualizaciones de widgets.
- **Modo coche:**
  - Se activa al conectar el **Bluetooth del coche** (se elige por nombre en Ajustes).
  - También se abre manualmente desde Inicio.
  - Botones gigantes, pantalla siempre encendida y deslizar para cambiar de canción.
  - Si la app está en segundo plano, manda una notificación (Android no deja abrir la app sola).
- **Mostrar Stellar sobre la pantalla de bloqueo** (`setShowWhenLocked`), si la app estaba abierta.
- La notificación y el reproductor del bloqueo los dibuja Android: **no se pueden animar**.

## 6. Arquitectura

```
app/src/main/java/com/stellar/musicplayer/
├── StellarApp.kt           Inicializa SettingsStore, PlaylistStore, MusicRepository, StatsDb y TasteStore
├── MainActivity.kt         Surface raíz, tema, PermissionGate → StellarRoot, modo coche por intent,
│                           showWhenLocked, ThemeIcons.apply() en onStop
├── data/
│   ├── Song.kt             Song, Album, Artist, Genre, Library (carpetas), formatDuration
│   ├── MusicRepository.kt  MediaStore → rawSongs → filtro de carpetas → StateFlow<Library>
│   ├── SettingsStore.kt    Settings (data class) en SharedPreferences + snapshot de la cola
│   ├── PlaylistStore.kt    Playlists .m3u
│   ├── StatsDb.kt          Historial en SQLite
│   ├── StatsCalculator.kt  Resúmenes por periodo + personalidad de gato
│   ├── TasteStore.kt       😺 / 😾 acumulables (±5) por canción
│   ├── AdaptiveColors.kt   Zonas de color del borde de la portada + caché en disco
│   ├── DailyMixEngine.kt   Mixes diarios (muestreo ponderado Efraimidis–Spirakis)
│   ├── CoverColor.kt       Color de portada (3 modos + límite de brillo)
│   ├── ArtworkLoader.kt    Portadas incrustadas con LruCache
│   ├── TrackInfoReader.kt  Info técnica / Hi-Res
│   ├── Waveform.kt         Forma del sonido (volumen real por tramos) + caché
│   └── Lyrics.kt           LrcParser, LyricsLoader, LyricsWriter
├── playback/
│   ├── PlaybackService.kt  ExoPlayer + sesión, historial, fundido + ReplayGain + duck, temporizador,
│   │                       audífonos/coche/DAC, bit-perfect, widgets, callbacks de Auto
│   ├── AudioEffects.kt     EQ, graves y LoudnessEnhancer; anti-chasquido
│   ├── AudioLevels.kt      LevelTap (graves/medios/agudos/beat) + búfer circular
│   ├── OutputInfo.kt       Salida real + CarMode
│   ├── ReplayGain.kt       Lee etiquetas (Vorbis/ID3/MP4)
│   ├── BrowseTree.kt       Árbol para Android Auto
│   ├── MediaItems.kt       Song.toMediaItem(), songId()
│   ├── QueueOrder.kt       Orden real de la cola (aleatorio), mover/siguiente/al final/deshacer
│   └── SleepTimer.kt
├── widget/                 WidgetUpdater (ambos widgets), StellarWidgetProvider, StellarWidgetSmallProvider
└── ui/
    ├── StellarRoot.kt      enum Pane (HOME, LIBRARY, SOUND, QUEUE, FAVORITES), capas, BackHandlers,
    │                       LocalAudioPulse, PermissionGate, Welcome
    ├── PlayerViewModel.kt  MediaController → PlayerUiState + acciones
    ├── components/         Common (Artwork, MiniPlayer, SongRow…), Gestures, Glow (AudioPulse,
    │                       musicBackground, rememberCoverTint, glowRings, ScreenCorners),
    │                       AdaptiveLight (Adaptativa: LocalAdaptiveLight, halo, fondo, bordes),
    │                       SongSeekBar (estilos de la barra de progreso)
    ├── home/               HomeScreen, MixScreen
    ├── player/             PlayerScreen, Vinyl
    ├── library/ queue/ favorites/ sound/
    ├── lyrics/LyricsEditor.kt   tags/TagEditor.kt
    ├── stats/              StatsScreen, YearSummaryScreen
    ├── car/CarModeScreen.kt
    ├── settings/           SettingsScreen (+ ThemePickerDialog), MoreSettings (carpetas, Hi-Fi,
    │                       volumen, apariencia, coche), ThemeEditor
    └── theme/              Palettes (13), Theme, ThemeIcons
```

**Patrón:**
- La app y el servicio comparten proceso; los singletons (`SettingsStore`, `MusicRepository`, `AudioEffects`…) se comparten entre los dos.
- La UI controla la reproducción **solo** vía `MediaController`.
- Los efectos, el temporizador y el fondo se controlan cambiando ajustes o StateFlows.
- **Diálogos a pantalla completa:** siempre `DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)` + `systemBarsPadding()`. Sin esto, los botones de abajo quedan cortados (pasó con "Marcar línea").

## 7. Recursos gráficos (logos del usuario)

- `mipmap-*/ic_launcher*.png` + `drawable-nodpi/ic_launcher_logo.png`: logo original (gato negro, audífonos neón y ecualizador); fondo `#090E3C`.
- `drawable-nodpi/ic_fg_<tema>.png`, `logo_<tema>.png` y `mipmap-anydpi-v26/ic_launcher_<tema>.xml`: los 13 logos por tema.
- `drawable-nodpi/stellar_vinyl_cat.png`: gato blanco dormido sobre un vinilo. Se usa en la bienvenida, el widget y el resumen del año.
- `drawable-nodpi/stellar_sleeping_cat.png`: gatito recortado, para el vinilo en pausa.
- `drawable/ic_stat_stellar.xml`: orejas de gato sobre barras de ecualizador (notificación). Android lo pinta de un solo color: cualquier detalle va como hueco. El anterior (gato con audífonos) está en la rama `archivo`.

## 8. Limitaciones conocidas

- El fundido no es un crossfade real.
- La reproducción no es bit-perfect sin DAC USB y Android 14+. Al cambiar de frecuencia en bit-perfect hay un pequeño corte.
- ALAC/DSD dependen de los decodificadores del teléfono.
- El modo coche y reanudar con audífonos funcionan solo mientras el servicio sigue vivo.
- **Widgets:**
  - Con la app cerrada, ⏮ ⏭ no hacen nada hasta que haya algo sonando; ▶ sí retoma.
  - La línea de tiempo avanza cada 2 s.
- **Cambio de icono:** algunos launchers tardan o pierden el acceso fijado. El **launcher de texto del usuario (posiblemente Moon Cat)** podría necesitar escuchar `PACKAGE_CHANGED` para refrescar.
- Letras incrustadas en el audio (USLT/LYRICS): **no** se leen.
- La cola no se desplaza sola al arrastrar cerca del borde de la pantalla.
- La pila de navegación de la Biblioteca se pierde al rotar la pantalla.
- **Falta probar en el teléfono:** Android Auto, bit-perfect con DAC, editor de etiquetas en distintos formatos y modo coche real.
- **De 1.1.19 falta probar en teléfono:** filtro Hi-Fi con muchas canciones, playlists que siguen carpetas y etiquetas cuando Android no relee.
- **De 1.1.16 y 1.1.17 también falta probar en teléfono:** gestos que empiezan sobre las barras nuevas, forma del sonido con FLAC Hi-Res y canciones largas, luz de los bordes en pantallas cuadradas (Android 10/11 y 12+) y marcar varias playlists con el teclado abierto. Si un teléfono con Android 12+ reporta mal su esquina, la idea es un ajuste para forzar esquinas rectas.

## 9. Ideas pendientes

> La lista completa de pendientes y advertencias (Google Play incluido) está en **[PENDIENTES.md](PENDIENTES.md)**. Marcar ahí lo que se termine.

- **Propina con el cobro de Google en la versión `play`** (decidido): en `src/play/.../ui/Support.kt`, con Play Billing. Necesita la app dada de alta en Play Console, un perfil de pagos y el producto "propina" creado ahí.
- Gradle 9 / AGP 9.x (compatibilidad con Java 25).
- Firma fija vía GitHub Secrets.
- Crossfade real con dos ExoPlayer.
- Leer letras incrustadas.
- Ordenar listas; índice A–Z.
- Sincronía de la luz con las líneas de la letra .lrc; temporizador de sueño que apaga la luz; modo coche nocturno (ideas propuestas, sin confirmar).
- Widget 2×2 y 4×1.
- Tema dinámico Material You.
- En Moon Cat Launcher: refrescar la lista al cambiar los iconos de las apps.

## 10. Historial de versiones

> Los números 1.2 a 1.7 fueron internos: en GitHub esas versiones salieron como v1.1.1 (#5), v1.1.2 (#6), v1.1.3 (#10) y v1.1.4 (#12). Desde 1.1.5 el número de la tabla es el del release.

| Versión | PR | Qué entró |
|---|---|---|
| 1.0 | #1 | App base: navegación en cruz, biblioteca, EQ, temas, widget, Android Auto, letras .lrc |
| 1.1 | #2 | Inicio, Daily Mix y gatos, fondo animado, vinilo, Hi-Fi, editores de letras y etiquetas, estadísticas y resumen del año, ReplayGain, carpetas, modo coche, arreglo del texto en temas oscuros |
| 1.2 | #3 | Fondo animado suave (estilos, suavidad, anti-parpadeo) + temas en su propia pantalla |
| 1.3 | #4 | Icono de la app y logo según el tema |
| 1.4 | #5 | Gestos de la pantalla de canción (cola, favoritos, biblioteca, inicio) |
| 1.5 | #6 | Modos de color de la portada |
| 1.5.x | #7, #8, #9 | Arreglos: diálogos cortados ("Marcar línea"), resumen del año a la mitad, chasquido del EQ |
| 1.6 | #10 | Widget compacto, botones de widget confiables, nombre correcto en el launcher |
| 1.7 | #12 | Búsqueda en Inicio; controles de sincronizar letras arriba |
| 1.1.5 (antes "1.8") | #13 | Intensidad del color: Sobrio / Vivo / Neón para fondo y luz animada |
| 1.1.6 / 1.1.7 | #14 | Iluminación Adaptativa, bordes redondeados, gatos ×5, cola real con arrastre y deshacer, ¿por qué esta canción?, EQ sin golpe |
| 1.1.8 | #15 | Pantalla Aspecto con vista previa; fondo Adaptativo (difuminada/manchas/bordes); muestreo por cuñas o paleta; sin barrido |
| 1.1.9 | #16 | Adaptativa + Tonos combinables en el fondo; color de bordes elegible en Adaptativa |
| 1.1.10 (sin versión propia) | #17 | Portadas oscuras y metálicas (negro real, gris real, metal cepillado automático); gato en el vinilo como portada por defecto; sin Releases automáticos; textos sin alusiones a otros productos; tonos más notorios en Adaptativa |
| 1.1.10 | #18 | App en inglés y español; Acerca de con Ko-fi y Jn 3,16; aviso de apoyo |
| 1.1.11 | #19 | Búsqueda: títulos largos se desplazan (marquee) en vez de cortarse |
| 1.1.12 | #20 | Búsqueda: álbumes y artistas se abren; ya no se abre una canción sin querer al teclear; la búsqueda y los mixes ya no tapan Cola, Favoritos, etc.; atrás cierra la canción antes que el álbum abierto en la Biblioteca |
| 1.1.13 | #21 | Editor de etiquetas: guarda en la canción correcta aunque cambie la que suena, y los cambios se ven al terminar |
| 1.1.14 | #22 | Editor de etiquetas: los cambios en WAV se conservan; aviso claro en OPUS |
| 1.1.15 | #23 | Títulos y artistas largos se desplazan en todas las listas de canciones (Biblioteca, Cola, Favoritos, mixes y búsqueda) y sin detenerse; antes solo el título en la búsqueda de Inicio, 3 vueltas |
| 1.1.16 | #24 | Barras de progreso nuevas (Fina, Onda, Forma del sonido y Gatito que se sienta en pausa); botón rápido de playlist con Deshacer; icono de notificación nuevo (orejas y ecualizador); la luz de los bordes llega a la esquina en pantallas cuadradas |
| 1.1.17 | #25 | Añadir una canción a varias playlists a la vez, con casillas |
| 1.1.18 | #26 | Repetir: se guarda el modo y se ve claro cuál está activo |
| 1.1.19 | #27 | Filtro Hi-Fi (Sin pérdida / Hi-Res) en la búsqueda y la Biblioteca; lista rápida por carpetas; playlists que siguen carpetas; la biblioteca se relee sola; las etiquetas editadas se ven aunque Android no las actualice |
| 1.1.20 | #28 | Sin alusiones a otras marcas o apps: el tema por defecto se llama Brasa y el resumen anual, "Mi año"; el icono se reacomoda solo al actualizar |
| 1.1.21 | #29 | Dos versiones: GitHub (con Ko-fi) y Google Play (sin Ko-fi, lista para la propina de Google) |
