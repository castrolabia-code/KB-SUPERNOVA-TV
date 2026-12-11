package com.castrolabs.kbsupernova.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.castrolabs.kbsupernova.core.data.db.KbDatabase
import com.castrolabs.kbsupernova.core.iptv.CatalogBuilder
import com.castrolabs.kbsupernova.core.iptv.CatalogImporter
import com.castrolabs.kbsupernova.core.iptv.OfficialChannel
import com.castrolabs.kbsupernova.core.iptv.PlaylistSource

fun inMemoryDb(): KbDatabase = Room.inMemoryDatabaseBuilder(
    ApplicationProvider.getApplicationContext(), KbDatabase::class.java,
).allowMainThreadQueries().build()

fun m3u(vararg channels: Triple<String, String, String>, group: String = "News"): String = buildString {
    appendLine("#EXTM3U")
    channels.forEach { (id, name, url) ->
        appendLine("#EXTINF:-1 tvg-id=\"$id\" tvg-logo=\"https://logo.example/$id.png\" group-title=\"$group\",$name")
        appendLine(url)
    }
}

/** Importador falso: cada fuente devuelve el texto indicado o falla si es null. */
fun fakeImporter(
    content: Map<PlaylistSource, String?>,
    official: List<OfficialChannel> = emptyList(),
) = CatalogImporter(
    fetcher = { source -> content[source] ?: throw java.io.IOException("fuente ${source.id} caída") },
    builder = CatalogBuilder(official = official),
)

fun allSources(ar: String?, others: String? = "#EXTM3U\n") = PlaylistSource.entries.associateWith {
    if (it == PlaylistSource.ARGENTINA) ar else others
}
