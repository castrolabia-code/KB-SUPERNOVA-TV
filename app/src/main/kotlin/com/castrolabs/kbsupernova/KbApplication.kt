package com.castrolabs.kbsupernova

import android.app.Application
import android.content.Context
import android.media.MediaCodecList
import android.util.Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.castrolabs.kbsupernova.core.data.BundledCatalog
import com.castrolabs.kbsupernova.core.data.DataGraph
import com.castrolabs.kbsupernova.core.data.DataGraphOwner
import com.castrolabs.kbsupernova.core.iptv.CodecSupport
import com.castrolabs.kbsupernova.core.iptv.PlaylistSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath

class KbApplication : Application(), DataGraphOwner, SingletonImageLoader.Factory {

    override val dataGraph: DataGraph by lazy {
        DataGraph(this, AssetBundledCatalog(this), MediaCodecSupport())
    }

    val playbackQueue = PlaybackQueue()
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            try {
                val seeded = dataGraph.seedFromBundleIfEmpty()
                if (seeded != null) {
                    Log.i(TAG, "Catálogo inicial: ${seeded.message}")
                    // Primera actualización en línea en cuanto haya red.
                    dataGraph.scheduler.syncNow("primer arranque")
                }
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo cargar el catálogo incluido", e)
            }
            runCatching { dataGraph.scheduler.scheduleMonthly() }
                .onFailure { Log.e(TAG, "No se pudo programar la actualización mensual", it) }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(callFactory = {
                        // Algunos servidores de logos (p. ej. Wikimedia) rechazan clientes sin identificación.
                        dataGraph.httpClient.newBuilder()
                            .addInterceptor { chain ->
                                val req = chain.request()
                                chain.proceed(
                                    if (req.header("User-Agent") == null || req.header("User-Agent")!!.startsWith("okhttp")) {
                                        req.newBuilder().header("User-Agent", com.castrolabs.kbsupernova.core.iptv.SafeHttp.USER_AGENT).build()
                                    } else req,
                                )
                            }
                            .build()
                    }),
                )
            }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.12).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("logos").toOkioPath())
                    .maxSizeBytes(80L * 1024 * 1024)
                    .build()
            }
            .build()

    companion object {
        private const val TAG = "KbSupernova"
        fun from(context: Context) = context.applicationContext as KbApplication
    }
}

/** Instantánea del catálogo empaquetada en assets/catalog (ver scripts/update_bundled_catalog.sh). */
class AssetBundledCatalog(private val context: Context) : BundledCatalog {
    override fun read(source: PlaylistSource): String? = try {
        context.assets.open("catalog/${source.id}.m3u").bufferedReader().use { it.readText() }
    } catch (_: java.io.IOException) {
        null
    }
}

/** Consulta los decodificadores reales del dispositivo. */
class MediaCodecSupport : CodecSupport {
    private val mimes: Set<String> by lazy {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { !it.isEncoder }
            .flatMap { it.supportedTypes.asList() }
            .map { it.lowercase() }
            .toSet()
    }

    override fun isSupported(codec: String): Boolean {
        val c = codec.trim().lowercase()
        val mime = when {
            c.startsWith("avc1") || c.startsWith("avc3") -> "video/avc"
            c.startsWith("hvc1") || c.startsWith("hev1") -> "video/hevc"
            c.startsWith("vp09") || c == "vp9" -> "video/x-vnd.on2.vp9"
            c.startsWith("av01") -> "video/av01"
            c.startsWith("mp4a") -> return true // AAC: obligatorio en Android
            c.startsWith("ac-3") -> "audio/ac3"
            c.startsWith("ec-3") -> "audio/eac3"
            c.startsWith("mp3") || c == "mp4a.40.34" -> return true
            else -> return CodecSupport.COMMON.isSupported(codec)
        }
        return mime in mimes || (mime == "audio/ac3" || mime == "audio/eac3") // Media3 puede usar passthrough
    }
}

/** Lista de canales desde la que se inició la reproducción (para cambiar de canal con ▲▼). */
class PlaybackQueue {
    @Volatile var keys: List<String> = emptyList()
        private set

    fun set(keys: List<String>) {
        this.keys = keys
    }

    fun neighbor(currentKey: String, delta: Int): String? {
        val list = keys
        if (list.isEmpty()) return null
        val i = list.indexOf(currentKey)
        if (i < 0) return list.first()
        return list[(i + delta).mod(list.size)]
    }
}
