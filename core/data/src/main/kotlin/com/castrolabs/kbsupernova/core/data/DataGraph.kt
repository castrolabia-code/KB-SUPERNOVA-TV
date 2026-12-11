package com.castrolabs.kbsupernova.core.data

import android.content.Context
import com.castrolabs.kbsupernova.core.data.db.KbDatabase
import com.castrolabs.kbsupernova.core.data.diag.DiagnosticsRunner
import com.castrolabs.kbsupernova.core.data.epg.EpgRefreshResult
import com.castrolabs.kbsupernova.core.data.epg.EpgRepository
import com.castrolabs.kbsupernova.core.data.repo.CatalogRepository
import com.castrolabs.kbsupernova.core.data.repo.FavoritesRepository
import com.castrolabs.kbsupernova.core.data.repo.HistoryRepository
import com.castrolabs.kbsupernova.core.data.repo.SettingsRepository
import com.castrolabs.kbsupernova.core.data.repo.UserListsRepository
import com.castrolabs.kbsupernova.core.data.sync.CatalogSyncer
import com.castrolabs.kbsupernova.core.data.sync.SyncScheduler
import com.castrolabs.kbsupernova.core.iptv.CatalogImporter
import com.castrolabs.kbsupernova.core.iptv.CodecSupport
import com.castrolabs.kbsupernova.core.iptv.PlaylistSource
import com.castrolabs.kbsupernova.core.iptv.SafeHttp
import com.castrolabs.kbsupernova.core.iptv.StreamProbe
import com.castrolabs.kbsupernova.core.model.SyncResult
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File

/** Implementado por la Application para que los Workers obtengan dependencias. */
interface DataGraphOwner {
    val dataGraph: DataGraph
}

/** Catálogo incluido en la APK: permite navegar sin red en el primer arranque. */
fun interface BundledCatalog {
    /** Contenido M3U de la fuente, o null si no está incluida. */
    fun read(source: PlaylistSource): String?
}

/** Contenedor manual de dependencias (sin frameworks de inyección para mantenerlo liviano). */
class DataGraph(
    context: Context,
    private val bundledCatalog: BundledCatalog? = null,
    codecSupport: CodecSupport = CodecSupport.COMMON,
) {
    private val appContext = context.applicationContext

    val httpClient: OkHttpClient = SafeHttp.defaultClient().newBuilder()
        .cache(Cache(File(appContext.cacheDir, "http"), 20L * 1024 * 1024))
        .build()

    val database: KbDatabase = KbDatabase.create(appContext)
    val catalog = CatalogRepository(database)
    val favorites = FavoritesRepository(database)
    val history = HistoryRepository(database)
    val settings = SettingsRepository(appContext)
    val userLists = UserListsRepository(database, httpClient)
    val epg = EpgRepository(database, httpClient)
    val scheduler = SyncScheduler(appContext)
    val probe = StreamProbe(httpClient, codecSupport)
    val diagnostics = DiagnosticsRunner(database, probe)
    private val syncer = CatalogSyncer(database)

    /** Verificación en vivo de los canales de aire al abrir el inicio (se desactiva en pruebas). */
    var liveChecksEnabled = true

    suspend fun syncCatalog(trigger: String): SyncResult =
        syncer.sync(CatalogImporter(httpClient), trigger) { urls -> settings.setEpgUrls(urls.toSet()) }

    /** Primer arranque: carga la instantánea incluida en la APK si la base está vacía. */
    suspend fun seedFromBundleIfEmpty(): SyncResult? {
        val bundle = bundledCatalog ?: return null
        if (!catalog.isEmpty()) return null
        val importer = CatalogImporter(fetcher = { source ->
            bundle.read(source) ?: throw IllegalStateException("${source.displayName} no incluida")
        })
        return syncer.sync(importer, "inicial (incluido en la app)") { urls -> settings.setEpgUrls(urls.toSet()) }
    }

    suspend fun refreshEpg(): EpgRefreshResult {
        val s = settings.current()
        if (!s.epgEnabled) return EpgRefreshResult(0, emptyList())
        return epg.refresh(s.epgUrls.toList())
    }
}
