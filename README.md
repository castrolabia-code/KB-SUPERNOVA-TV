# KB SUPERNOVA TV

App nativa de TV en vivo para **Android TV / Google TV** y **celulares/tablets Android**
(vertical y horizontal), desarrollada por **Castro Labs**.
Reúne canales de acceso abierto publicados por el proyecto comunitario
[iptv-org](https://github.com/iptv-org/iptv), priorizando Argentina, con diagnóstico
honesto del estado de cada señal.

> KB SUPERNOVA TV **no aloja ni redistribuye contenido**. Sólo enlaza señales que sus
> titulares publican abiertamente. No incluye enlaces piratas, credenciales compartidas,
> mecanismos para eludir DRM ni transmisiones de pago sin autorización. Los canales
> comerciales (HBO, ESPN, TNT…) aparecen sólo en un catálogo **informativo**, sin reproducción.

| Inicio | Guía (Modo B) | Configuración |
|---|---|---|
| ![](docs/capturas/home_focus.png) | ![](docs/capturas/guide.png) | ![](docs/capturas/settings.png) |

| Reproductor + barra (Modo A) | Reproductor + grilla (Modo B) |
|---|---|
| ![](docs/capturas/player_bar.png) | ![](docs/capturas/player_grid.png) |

**En el celular (vertical y horizontal):**

| Inicio | Reproductor | Guía |
|---|---|---|
| <img src="docs/capturas/phone_home.png" width="240"> | <img src="docs/capturas/phone_player.png" width="240"> | <img src="docs/capturas/phone_guide.png" width="240"> |

![](docs/capturas/phone_landscape_bar.png)

*Capturas generadas con Robolectric (render nativo de Compose) en el entorno de CI, no en un
televisor. Los logos aparecen como iniciales porque ese entorno no tiene acceso a sus servidores.*

## Funciones

- **Inicio premium**: fondo oscuro, acentos azul eléctrico/violeta, hero del canal enfocado con
  "ahora / a continuación", carruseles con foco siempre visible. Siempre abre en el inicio,
  nunca en el último canal.
- **Secciones**: Continuar viendo, Mis favoritos, Argentina, Noticias, Deportes, Música,
  Entretenimiento, Infantiles, Documentales, Internacionales, Todos, y un catálogo
  informativo de canales premium. Las categorías salen de los metadatos reales de iptv-org
  (`group-title`), no de adivinar por el nombre.
- **Fuentes**: `countries/ar.m3u`, `regions/latam.m3u`, `index.country.m3u` e `index.m3u`
  (sólo para leer categorías). Deduplicación por `tvg-id` (o nombre + país), una URL nunca se
  asigna a dos canales, hasta 4 URLs alternativas por canal ordenadas por calidad/estabilidad.
  Los canales para adultos se excluyen.
- **Diagnóstico con 6 estados**: Disponible y reproducible · Pendiente de prueba ·
  Restricción geográfica · Requiere autenticación · Temporalmente inaccesible · No compatible.
  - Un HTTP 200 **no** alcanza: para HLS se baja la lista maestra, se elige la variante más
    liviana con códecs que el equipo decodifica, se lee la lista de medios y se piden los
    primeros 4 KB del último segmento. Sólo así (o con una reproducción real) se marca
    "Disponible".
  - Detecta DRM (claves distintas de AES-128) → "No compatible".
  - Sin solicitudes excesivas: 3 en paralelo, 1,5 s entre pedidos al mismo servidor,
    re-chequeo cada 7 días como mínimo, lotes limitados.
  - Cuando un canal se reproduce de verdad, queda registrado como verificado por reproducción.
- **Actualización mensual** con WorkManager (requiere red, batería y almacenamiento OK) y
  botón **Actualizar ahora** en Configuración. Si todas las fuentes fallan se conserva el
  catálogo; los canales ausentes sólo se desactivan si todas las fuentes respondieron y el
  resultado no cae a menos del 50 %. Favoritos e historial se preservan. Cada corrida queda
  registrada (fecha, resultado, nuevos/actualizados/retirados).
- **Reproductor** Media3 ExoPlayer: HLS, indicador EN VIVO, Referer/User-Agent por canal,
  3 reintentos con espera creciente (2/4/8 s) y luego URLs alternativas, mensajes de error
  comprensibles, selección de calidad, imagen en modo FIT (proporción conservada).
- **Navegación elegible** (recordada): **Modo A** barra inferior de canales, **Modo B** grilla
  con secciones y guía.
- **Favoritos** con Room: agregar/quitar (mantener OK), reordenar (Subir/Bajar).
- **EPG** desde XMLTV declarado por las fuentes (`x-tvg-url`); parser en streaming, límite de
  80 MB, nunca inventa programación.
- **Control remoto**: flechas, OK, Atrás, Play/Pausa, Canal ±, Info/Menú, Guía y teclas
  numéricas (sintonía directa por número). No requiere pantalla táctil.
- **Celulares y tablets**: la misma APK detecta si corre en un televisor o en un dispositivo
  táctil.
  - En celular, el diseño pasa a una columna con márgenes chicos, botones de sólo ícono y
    secciones de la guía en una fila deslizable.
  - Tocar abre un canal; mantener presionado lo agrega o quita de favoritos.
  - Reproductor en **vertical**: video 16:9 arriba; debajo, datos del canal, acciones y la
    lista de canales para cambiar con un toque. El botón ⛶ pasa a pantalla completa.
  - Reproductor en **horizontal**: video a pantalla completa sin barras del sistema; un toque
    muestra la barra (Modo A) o la grilla (Modo B).

## Arquitectura

```
app/          UI Compose for TV, ViewModels, reproductor Media3, navegación
core/model    Modelos puros (Channel, ChannelStatus, ChannelCategory, Programme…)
core/iptv     M3U parser, validación de URL, normalización, deduplicación, sonda de streams,
              descargas con límite de tamaño y timeouts (OkHttp)
core/data     Room (canales, favoritos, historial, EPG, registro de sincronización),
              DataStore (preferencias), WorkManager (sync mensual + diagnóstico), XMLTV
```

Kotlin 2.5 · AGP 9.5 · Compose for TV (tv-material 1.1) · Media3 1.11 · Room 2.8 ·
WorkManager 2.12 · Coroutines/Flow · OkHttp 5 · Coil 3. Listas perezosas (`LazyColumn`/`LazyRow`),
logos con caché en memoria y disco, guía cargada sólo para filas visibles.

La app trae una **copia del catálogo** (`app/src/main/assets/catalog`, fecha en
`SNAPSHOT_DATE`) para mostrar canales desde el primer arranque sin conexión; luego se actualiza
desde iptv-org. Para regenerarla: `scripts/update_bundled_catalog.sh`.

## Compilar

Requisitos: JDK 21, Android SDK con plataforma **android-37.2** y build-tools 36.

```bash
./gradlew test
```

```bash
./gradlew :app:assembleDebug
```

La APK queda en `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions
(`.github/workflows/android.yml`) corre las pruebas, compila la APK debug y la publica como
artefacto **kb-supernova-tv-debug-apk** en cada push.

## Instalar en un celular Android

Descargar la APK en el celular, abrirla y permitir *instalar apps desconocidas* para el
navegador o el gestor de archivos cuando Android lo pida.

## Instalar en Android TV / Google TV

1. En el televisor: *Configuración → Sistema → Acerca de* → pulsar 7 veces *Compilación* para
   activar opciones de desarrollador; luego activar **Depuración por red/USB**.
2. Desde la computadora (misma red):

```bash
adb connect IP_DEL_TV:5555
```

```bash
adb install -r app-debug.apk
```

Alternativa sin computadora: subir la APK a la nube, abrirla con una app de archivos en el TV
(p. ej. "Downloader" o "File Commander") y permitir *instalar apps desconocidas* para esa app.
La app aparece en la fila de aplicaciones con su banner.

## Pruebas (48, todas pasan)

- `core:iptv` (22): importación M3U (atributos, comas, BOM, límites, EXTVLCOPT, x-tvg-url),
  normalización, duplicados y exclusión de adultos, importador con fuentes caídas, sonda HLS
  con MockWebServer (200 sin segmentos ≠ disponible, DRM, 401/403/451/404, timeouts).
- `core:data` (12): favoritos (agregar/quitar/reordenar), sincronización (conserva catálogo
  ante fallas, preserva favoritos y diagnósticos, no duplica, umbral de retiro), XMLTV.
- `app` (9): mapeo de errores del reproductor y política de reintentos, navegación con control
  remoto (foco inicial, ◀▶▲▼, pivote de filas), integración con el catálogo real incluido,
  reproductor en Modo A y Modo B (apertura con OK, foco en el canal actual, Atrás).
- `app`, celular (5): toque y toque prolongado en botones y tarjetas, inicio/guía/configuración/
  favoritos en 411×891 dp, reproductor vertical (lista de canales, pantalla completa) y
  horizontal (un toque abre la barra, tocar un canal lo sintoniza).

Las pruebas de UI corren en la JVM con Robolectric; **no** reemplazan una prueba en un
televisor físico.

## Limitaciones conocidas

- **No se probó en un televisor ni en un celular físico, ni en emulador** (el entorno de desarrollo no tiene
  aceleración por hardware). La UI se verificó con pruebas Robolectric y capturas.
- **0 canales verificados durante el desarrollo**: el entorno de compilación no tiene acceso a
  los servidores de streaming. El estado real se obtiene en el dispositivo (diagnóstico
  automático tras cada actualización, botón *Diagnosticar* y reproducción real). Hasta
  entonces, los canales figuran como *Pendiente de prueba*.
- **EPG**: las listas actuales de iptv-org no declaran `x-tvg-url`, por lo que la guía puede
  quedar vacía ("Sin guía disponible"). La app no inventa programación.
- Se permite HTTP sin cifrar (`cleartext`) porque muchas señales locales sólo publican por HTTP.
- DASH se diagnostica sólo a nivel de manifiesto (queda como pendiente hasta reproducirse).
- Las URLs alternativas no heredan encabezados Referer/User-Agent de otra entrada.
- Las listas de iptv-org cambian a diario; muchos enlaces caen o se geobloquean. La app lo
  refleja con los estados de diagnóstico.
- La APK release se compila sin firmar (hay que firmarla con una clave propia para publicar).
