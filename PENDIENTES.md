# Pendientes y advertencias — Stellar Music Player

Actualizado: 28 dic 2026 · versión 1.1.21

**Prioridad:** 🔴 impide publicar o puede romper algo · 🟡 conviene antes de publicar · 🟢 puede esperar

**Quién:** *Tú* = necesita tu cuenta, tu teléfono o una decisión tuya · *Claude* = cambio en el código

---

## ⚠️ Advertencias

1. **El nombre se queda: "Stellar Music Player"** (decidido el 28 dic 2026), aunque se parece a otro. Existe otra app llamada "Stellar 3D Music Player" (paquete `com.hireal.musicplayer`), y su descripción la llama "Stellar Music Player". Riesgo aceptado: que se confundan en las búsquedas o que su dueño reclame. Para distinguirla, usa siempre el gato en el ícono y las capturas.
2. **El paquete no se puede cambiar después de publicar.** `com.stellar.musicplayer` queda fijo para siempre en Play.
3. **La llave de firma.** Si la pierdes, nadie podrá actualizar la versión de GitHub. Guarda el archivo y su contraseña en dos lugares seguros, **nunca en este repo**, que es público.
4. **Las dos versiones pueden chocar.** GitHub y Play usan el mismo paquete. Si Google crea una llave distinta, no se podrá pasar de una versión a la otra sin desinstalar, y al desinstalar se pierden ajustes, playlists y estadísticas. Para evitarlo, al dar de alta la app elige usar **tu propia llave**, antes de publicarla en prueba abierta o en producción.
5. **Google mostrará tu dirección completa** si ganas dinero en Play, incluidas las propinas.
6. **Instalar fuera de Play va a cambiar.** Google empieza a extender la verificación de desarrolladores a todo el mundo en 2027 (varios medios dicen que desde enero). También afecta a los APK de GitHub. Opciones:
   - Cuenta completa: verificas tu identidad y distribuyes sin límite.
   - Cuenta limitada: sin verificar identidad, hasta 50 dispositivos.
   - Sin registrarte: quien instale tendrá que seguir un proceso con más pasos.
7. **El editor de etiquetas modifica los archivos originales.** Pruébalo con copias de tus canciones.
8. **Nada de otras marcas** en textos, imágenes ni en la ficha de la tienda. "Daily Mix" se queda dentro de la app, pero no debe ir en el título ni en la descripción.

---

## 1. Ahora

- [ ] 🔴 *Tú* — Actualizar de la 1.1.19 a la 1.1.21 **sin desinstalar** y confirmar que queda **un solo ícono** y que se conserva el tema.
- [ ] 🔴 *Tú* — Respaldar la llave de firma y su contraseña.
- [x] *Tú* — Decidir el nombre definitivo: se queda "Stellar Music Player".
- [ ] 🟡 *Tú* — Buscar "Stellar Music Player" en Google Play para ver si la otra app también está ahí.
- [ ] 🟡 *Tú* — Al publicar en GitHub, elegir la variante `githubRelease`, no `playRelease`.
- [ ] 🟢 *Tú* — Borrar las ramas viejas `arreglo-wrapped` y `feature/aspecto-fondo-govee`. Ya están en `main`.

## 2. Código, antes de Google Play

- [ ] 🔴 *Claude* — Subir `targetSdk` de 35 a **36** (Android 16). Google lo exige a las apps nuevas desde el 31 de agosto de 2026. Hay que volver a probar toda la app.
- [ ] 🔴 *Claude* — Quitar el permiso **"Acceso a todos los archivos"** (`MANAGE_EXTERNAL_STORAGE`) en la versión `play`. Lo usan las letras `.lrc` y el editor de etiquetas. La idea es pedir acceso solo a la carpeta de música.
- [ ] 🔴 *Claude y tú* — Política de privacidad en una página pública y enlazada en la app. Google la pide aunque no se recojan datos.
- [ ] 🟡 *Claude* — Cambiar el sello dorado "Hi-Res" (otro color o "24-bit"), porque se parece a un logo oficial.
- [ ] 🟡 *Claude* — Pantalla de licencias de terceros en Acerca de. El editor de etiquetas usa `jaudiotagger`, con licencia LGPL, que tiene condiciones propias al distribuir la app.
- [ ] 🟡 *Tú* — Elegir la licencia del repo. Es público, pero no tiene ninguna; sin ella, otros no tienen permiso claro de usar el código.

## 3. Google Play

- [ ] 🔴 *Tú* — Crear la cuenta de Play Console (pago único) y verificar tu identidad.
- [ ] 🔴 *Tú* — Dar de alta la app y elegir la llave de firma (ver advertencia 4).
- [ ] 🔴 *Claude y tú* — Llenar los formularios:
  - Seguridad de los datos.
  - Reproducción en segundo plano, que pide un **video corto** de la app sonando con la pantalla en otra app.
- [ ] 🔴 *Claude y tú* — Ficha de la tienda en español e inglés: textos, ícono y capturas, sin portadas de discos reales.
- [ ] 🔴 *Tú* — Prueba cerrada: **12 personas inscritas durante 14 días seguidos** (cuentas personales nuevas).
- [ ] 🔴 *Tú* — Pedir acceso a producción al terminar la prueba.

## 4. Propina en la versión de Play

- [ ] *Tú* — Decidir si aceptas que tu dirección sea pública.
- [ ] *Tú* — Crear el perfil de pagos.
- [ ] *Claude* — Agregar el cobro de Google en `app/src/play/.../ui/Support.kt`.
- [ ] *Tú* — Subir esa versión a una prueba y crear el producto "propina" en Play Console.
- [ ] *Tú* — Hacer una compra de prueba.

En la versión de GitHub, revisa si Ko-fi tiene activado el modo "Standard": cobra 5 % por propina. El modo gratuito cobra 0 % en propinas únicas.

## 5. Falta probar en el teléfono

- [ ] Editor de etiquetas con MP3, FLAC, M4A, OGG y WAV
- [ ] Etiquetas cuando Android no relee el archivo
- [ ] Android Auto
- [ ] Modo coche con el Bluetooth real
- [ ] Salida bit-perfect con DAC USB
- [ ] Filtro Hi-Fi con muchas canciones
- [ ] Playlists que siguen carpetas
- [ ] Gestos que empiezan sobre las barras de progreso nuevas
- [ ] Forma del sonido con FLAC Hi-Res y canciones largas
- [ ] Luz de los bordes en pantallas cuadradas
- [ ] Marcar varias playlists con el teclado abierto

## 6. Mejoras para después 🟢

- [ ] Compatibilidad con Java 25 (Gradle 9)
- [ ] Llave fija para los APK de prueba
- [ ] Fundido real entre dos canciones
- [ ] Leer letras incrustadas en el audio
- [ ] Ordenar listas e índice A–Z
- [ ] Widgets 2×2 y 4×1
- [ ] Tema con los colores del sistema
- [ ] *Sin confirmar:* luz sincronizada con la letra, apagar la luz con el temporizador y modo coche nocturno

---

## Fuentes

Las reglas cambian: vuelve a revisarlas antes de publicar.

- [Versión de Android exigida](https://developer.android.com/google/play/requirements/target-sdk)
- [Acceso a todos los archivos](https://support.google.com/googleplay/android-developer/answer/10467955)
- [Seguridad de los datos y privacidad](https://support.google.com/googleplay/android-developer/answer/10787469)
- [Servicios en segundo plano](https://support.google.com/googleplay/android-developer/answer/13392821)
- [Prueba con 12 personas](https://support.google.com/googleplay/android-developer/answer/14151465)
- [Llave de firma en Play](https://support.google.com/googleplay/android-developer/answer/9842756)
- [Datos públicos del desarrollador](https://support.google.com/googleplay/android-developer/answer/13628312)
- [Pagos y propinas](https://support.google.com/googleplay/android-developer/answer/10281818)
- [Verificación de desarrolladores](https://developer.android.com/developer-verification/guides)
- [Comisiones de Ko-fi](https://help.ko-fi.com/hc/en-us/articles/360002506494)
- [La otra app "Stellar"](https://www.rustore.ru/catalog/app/com.hireal.musicplayer)
