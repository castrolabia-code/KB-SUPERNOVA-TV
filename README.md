# KB SUPERNOVA TV

App nativa de TV en vivo para **Android TV / Google TV** y **celulares/tablets Android**
(vertical y horizontal), desarrollada por **Castro Labs**.
Reúne los **canales de aire y de noticias de Argentina desde sus señales oficiales**
(América, TV Pública, El Nueve, Telefe Noticias, El Trece, C5N, TN, A24, Canal 26), miles de
canales de acceso abierto publicados por el proyecto comunitario
[iptv-org](https://github.com/iptv-org/iptv) y **tus propias listas IPTV**, con diagnóstico
honesto del estado de cada señal.

> KB SUPERNOVA TV **no aloja ni redistribuye contenido**. Sólo enlaza señales que sus
> titulares publican abiertamente (sitio/CDN propio o su canal oficial de YouTube, mostrado con
> el reproductor insertado oficial de YouTube). No incluye enlaces piratas, credenciales compartidas,
> mecanismos para eludir DRM ni transmisiones de pago sin autorización. Los canales
> comerciales (HBO, ESPN, TNT…) aparecen sólo en un catálogo **informativo**, sin reproducción.

![](docs/capturas/home.png)

| Inicio (canal enfocado) | Guía (Modo B) | Configuración |
|---|---|---|
| ![](docs/capturas/home_focus.png) | ![](docs/capturas/guide.png) | ![](docs/capturas/settings.png) |

| Reproductor + barra (Modo A) | Reproductor + grilla (Modo B) |
|---|---|
| ![](docs/capturas/player_bar.png) | ![](docs/capturas/player_grid.png) |

**En el celular (vertical y horizontal):**

| Inicio | Reproductor | Guía | Mis listas IPTV |
|---|---|---|---|
| <img src="docs/capturas/phone_home.png" width="200"> | <img src="docs/capturas/phone_player.png" width="200"> | <img src="docs/capturas/phone_guide.png" width="200"> | <img src="docs/capturas/phone_lists.png" width="200"> |

![](docs/capturas/phone_landscape_bar.png)

*Capturas generadas con Robolectric (render nativo de Compose), no en un televisor. Los logos
de los canales de aire vienen incluidos en la app; los del resto del catálogo se descargan y en
estas capturas aparecen como monogramas porque ese entorno no accede a sus servidores. El video
no se renderiza en las capturas.*

## Canales de aire y noticias (señales oficiales)

Primera fila del inicio y primeros números del dial. Cada canal usa **sólo fuentes del propio
canal**, en orden; si una falla, el reproductor pasa a la siguiente.

| # | Canal | Señal principal | Respaldo | Verificación (11/12/2026, 10:21 UTC) |
|---|---|---|---|---|
| 1 | América TV | HLS del CDN de América | YouTube @americaenvivo | HLS: lista + segmento real OK · YouTube: en vivo e insertable |
| 2 | TV Pública | YouTube @CanalSieteOk | — | En vivo e insertable |
| 3 | El Nueve | YouTube @elnueve | — | En vivo e insertable |
| 4 | Telefe Noticias | YouTube Telefe Noticias (24 h) | — | En vivo e insertable |
| 5 | El Trece | YouTube @eltrece | HLS del CDN de Artear | YouTube: en vivo e insertable · HLS: **sin verificar** (el entorno no alcanza ese servidor) |
| 6 | C5N | YouTube (canal oficial C5N) | — | En vivo e insertable |
| 7 | TN | YouTube (canal oficial Todo Noticias) | — | En vivo e insertable |
| 8 | A24 | YouTube @A24com | — | En vivo e insertable |
| 9 | Canal 26 | HLS de Telecentro | — | Lista + segmento real OK |

- **YouTube**: se reproduce con el **reproductor insertado oficial** (IFrame API en un WebView),
  igual que en la web del canal: no se extrae ni descarga el video, y YouTube mantiene su
  publicidad y controles. Si el canal no está en vivo o no permite la inserción, la app lo
  informa y ofrece **Abrir en YouTube**.
- Telefe no publica su señal principal en forma abierta (las copias que circulan en listas
  públicas salen de IPs sueltas, sin autorización): se incluye **Telefe Noticias**, su señal
  oficial 24 h. TV Pública se toma de su canal oficial **Canal Siete**.
- Al abrir el inicio, la app vuelve a verificar estos 9 canales (como máximo una vez cada
  20 minutos) y muestra "En vivo ✓" o el motivo si no lo están.
- Los logos oficiales vienen incluidos en la app (versión clara para fondo oscuro).

## Mis listas IPTV

Desde **Mis listas** (inicio) o **Configuración → Mis listas IPTV**:

- Importar por **URL** (`http(s)://…/lista.m3u`) o desde un **archivo** `.m3u/.m3u8` del
  dispositivo. Límite de 20 MB y 5.000 canales por lista.
- Cada lista aparece como fila propia en el inicio y como sección en la guía; sus canales usan
  el mismo reproductor, favoritos, historial y diagnóstico.
- **Actualizar** (listas por URL) conserva el diagnóstico de los enlaces que no cambiaron;
  **Eliminar** borra la lista, sus canales y sus favoritos.
- Se omiten URLs repetidas y contenido para adultos. Las listas propias nunca se tocan en la
  sincronización mensual del catálogo.
- Importá sólo listas que tengas derecho a usar: la app no provee ni verifica su contenido.

## Funciones

- **Diseño "Supernova"**: grafito profundo con un único acento cálido (ámbar → naranja nova),
  foco blanco muy visible a distancia, íconos vectoriales, placas de logo iluminadas,
  monogramas de color para canales sin logo, nuevo isotipo, ícono y banner de TV.
- **Inicio**: fila destacada de canales de aire con el origen de cada señal, hero del canal
  enfocado con "ahora / a continuación", carruseles con foco siempre visible. En celulares,
  barra inferior (Inicio · Guía · Favoritos · Mis listas · Ajustes). Siempre abre en el inicio,
  nunca en el último canal.
- **Secciones**: Canales de aire y noticias, Continuar viendo, Mis favoritos, Argentina, Noticias, Deportes, Música,
  Entretenimiento, Infantiles, Documentales, Internacionales, Todos, y un catálogo
  informativo de canales premium. Las categorías salen de los metadatos reales de iptv-org
  (`group-title`), no de adivinar por el nombre.
- **Fuentes**: `countries/ar.m3u`, `regions/latam.m3u`, `index.country.m3u` e `index.m3u`
  (sólo para leer categorías). Deduplicación por `tvg-id` (o nombre + país), una URL nunca se
  asigna a dos canales, hasta 4 URLs alternativas por canal ordenadas por calidad/estabilidad.
  Se excluyen: canales para adultos, **señales de TV paga** (Disney, ESPN, HBO, TNT, Discovery,
  AXN, TyC Sports…) y **enlaces servidos desde una IP suelta** (`http://IP:puerto/…`), típicos de
  retransmisiones sin autorización. Con la copia incluida: 9.665 canales (166 de Argentina).
- **Diagnóstico con 6 estados**: Disponible y reproducible · Pendiente de prueba ·
  Restricción geográfica · Requiere autenticación · Temporalmente inaccesible · No compatible.
  - Un HTTP 200 **no** alcanza: para HLS se baja la lista maestra, se elige la variante más
    liviana con códecs que el equipo decodifica, se lee la lista de medios y se piden los
    primeros 4 KB del último segmento. Sólo así (o con una reproducción real) se marca
    "Disponible".
  - Detecta DRM (claves distintas de AES-128) → "No compatible".
  - Vivos de YouTube: se consulta la página pública `/channel/ID/live` (sin video) y oEmbed;
    "Disponible" sólo si está en vivo **y** el canal permite insertarlo.
  - Sin solicitudes excesivas: 3 en paralelo, 1,5 s entre pedidos al mismo servidor,
    re-chequeo cada 7 días como mínimo, lotes limitados.
  - Cuando un canal se reproduce de verdad, queda registrado como verificado por reproducción.
- **Actualización mensual** con WorkManager (requiere red, batería y almacenamiento OK) y
  botón **Actualizar ahora** en Configuración. Si todas las fuentes fallan se conserva el
  catálogo; los canales ausentes sólo se desactivan si todas las fuentes respondieron y el
  resultado no cae a menos del 50 %. Favoritos e historial se preservan. Cada corrida queda
  registrada (fecha, resultado, nuevos/actualizados/retirados).
- **Reproductor** Media3 ExoPlayer: HLS, indicador EN VIVO, Referer/User-Agent por canal,
  3 reintentos con espera creciente (2/4/8 s) y luego URLs alternativas (incluido el vivo
  oficial de YouTube con su reproductor insertado), mensajes de error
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
core/data     Room (canales, listas propias, favoritos, historial, EPG, registro de sincronización;
              migración automática 1 → 2 probada),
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

## Pruebas (64, todas pasan)

- `core:iptv` (30): importación M3U (atributos, comas, BOM, límites, EXTVLCOPT, x-tvg-url),
  normalización, duplicados y exclusión de adultos, importador con fuentes caídas, sonda HLS
  con MockWebServer (200 sin segmentos ≠ disponible, DRM, 401/403/451/404, timeouts),
  canales oficiales primero y en orden con su logo, filtro de TV paga y de IPs sueltas,
  sonda de vivos de YouTube (en vivo + insertable / no en vivo / inserción deshabilitada),
  listas propias (orden, repetidos, adultos).
- `core:data` (18): favoritos, sincronización (conserva catálogo ante fallas, preserva favoritos
  y diagnósticos, no duplica, umbral de retiro, no toca listas propias), XMLTV, listas propias
  (importar texto/URL, rechazar basura, actualizar conservando diagnóstico, eliminar con sus
  favoritos), **migración de la base 1 → 2** sin pérdida de datos.
- `app` (16): mapeo de errores del reproductor y reintentos, navegación con control remoto
  (foco inicial en el primer canal de aire, pivote de filas), integración con el catálogo real
  incluido, reproductor en Modo A y B, celular vertical/horizontal, toques, pantalla
  "Mis listas IPTV" y guía de una lista propia.

Las pruebas de UI corren en la JVM con Robolectric; **no** reemplazan una prueba en un
televisor físico.

## Limitaciones conocidas

- **No se probó en un televisor ni en un celular físico, ni en emulador** (el entorno de desarrollo no tiene
  aceleración por hardware). La UI se verificó con pruebas Robolectric y capturas.
- **Verificado durante el desarrollo**: los 9 canales de aire y noticias (ver tabla), desde un
  servidor fuera de Argentina. El resto del catálogo de iptv-org no se verificó desde aquí: su
  estado real se obtiene en el dispositivo (diagnóstico automático, botón *Diagnosticar* y
  reproducción real); hasta entonces figuran como *Pendiente de prueba*.
- **Vivos de YouTube**: dependen de que el canal esté transmitiendo (a veces cortan la señal o
  cambian de video) y de que el equipo tenga un **WebView** actualizado (Android System
  WebView / Chrome). La reproducción con el reproductor insertado **no se probó en un equipo
  real**; si falla, el botón *Abrir en YouTube* abre el vivo en la app de YouTube.
- La señal HLS de El Trece no se pudo verificar (queda como alternativa a su vivo de YouTube).
- **EPG**: las listas actuales de iptv-org no declaran `x-tvg-url`, por lo que la guía puede
  quedar vacía ("Sin guía disponible"). La app no inventa programación.
- Se permite HTTP sin cifrar (`cleartext`) porque muchas señales locales sólo publican por HTTP.
- DASH se diagnostica sólo a nivel de manifiesto (queda como pendiente hasta reproducirse).
- Las URLs alternativas no heredan encabezados Referer/User-Agent de otra entrada.
- Las listas de iptv-org cambian a diario; muchos enlaces caen o se geobloquean. La app lo
  refleja con los estados de diagnóstico.
- La APK release se compila sin firmar (hay que firmarla con una clave propia para publicar).
