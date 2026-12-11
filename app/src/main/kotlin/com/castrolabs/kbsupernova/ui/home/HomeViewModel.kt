package com.castrolabs.kbsupernova.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.castrolabs.kbsupernova.KbApplication
import com.castrolabs.kbsupernova.core.data.DataGraph
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.ChannelCategory
import com.castrolabs.kbsupernova.core.model.NowNext
import com.castrolabs.kbsupernova.core.model.SyncResult
import com.castrolabs.kbsupernova.PlaybackQueue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY

data class HomeSection(
    val id: String,
    val title: String,
    val channels: List<Channel>,
    val subtitle: String? = null,
    /** Sección que abre la grilla completa (null si no aplica). */
    val gridSection: String? = null,
    /** Fila destacada (tarjetas grandes con el origen de la señal). */
    val featured: Boolean = false,
)

class HomeViewModel(private val graph: DataGraph, private val queue: PlaybackQueue) : ViewModel() {

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val favoriteKeys = graph.favorites.observeFavoriteKeys().state(emptySet())
    val totalChannels = graph.catalog.observeActiveCount().state(-1)
    val latestSync: StateFlow<SyncResult?> = graph.catalog.observeLatestSync().state(null)

    private val categorySections = listOf(
        ChannelCategory.NEWS to "Noticias",
        ChannelCategory.SPORTS to "Deportes",
        ChannelCategory.MUSIC to "Música",
        ChannelCategory.ENTERTAINMENT to "Entretenimiento",
        ChannelCategory.KIDS to "Infantiles",
        ChannelCategory.DOCUMENTARY to "Documentales",
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val userListSections: Flow<List<HomeSection>> = graph.userLists.observeLists().flatMapLatest { lists ->
        if (lists.isEmpty()) flowOf(emptyList())
        else combine(lists.map { l ->
            graph.userLists.observeChannels(l.id).map { HomeSection("list:${l.id}", l.name, it, "Mi lista IPTV", gridSection = "list:${l.id}") }
        }) { it.toList() }
    }

    val sections: StateFlow<List<HomeSection>> = run {
        val c = graph.catalog
        val flows: List<Flow<HomeSection>> = listOf(
            c.observeOfficial().map {
                HomeSection("official", "Canales de aire y noticias", it, "Señales oficiales de cada canal", featured = true)
            },
            graph.history.observeRecent().map { HomeSection("continue", "Continuar viendo", it) },
            graph.favorites.observeFavorites().map { HomeSection("favorites", "Mis favoritos", it, gridSection = "favorites") },
            c.observeArgentina().map { HomeSection("ar", "Canales de Argentina", it, "Nacionales, provinciales y locales", "ar") },
        ) + categorySections.map { (cat, title) ->
            c.observeCategory(cat).map { HomeSection(cat.iptvId, title, it, gridSection = "cat:${cat.iptvId}") }
        } + listOf(
            c.observeInternational().map { HomeSection("intl", "Canales internacionales", it, gridSection = "intl") },
            c.observeAllPreview().map { HomeSection("all", "Todos los canales", it, gridSection = "all") },
        )
        combine(combine(flows) { it.toList() }, userListSections) { base, lists ->
            // Las listas propias van después de "Canales de Argentina".
            val i = base.indexOfFirst { it.id == "ar" } + 1
            base.take(i) + lists + base.drop(i)
        }.state(emptyList())
    }

    init {
        // Verifica ahora los canales de aire (son pocos) para mostrar su estado real en vivo.
        val now = System.currentTimeMillis()
        if (graph.liveChecksEnabled && now - lastOfficialCheck > 20 * 60_000L) {
            lastOfficialCheck = now
            viewModelScope.launch { runCatching { graph.diagnostics.checkOfficial() } }
        }
    }

    private val focused = MutableStateFlow<Channel?>(null)
    val focusedChannel: StateFlow<Channel?> = focused

    @OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
    val focusedNowNext: StateFlow<NowNext> = focused.debounce(250).flatMapLatest { ch ->
        if (ch == null) flowOf(NowNext(null, null)) else graph.epg.observeNowNext(ch)
    }.state(NowNext(null, null))

    fun onFocus(channel: Channel) {
        focused.value = channel
    }

    fun prepareQueue(list: List<Channel>) = queue.set(list.map { it.key })

    fun toggleFavorite(channel: Channel, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(graph.favorites.toggle(channel.key)) }
    }

    companion object {
        @Volatile private var lastOfficialCheck = 0L

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as KbApplication
                HomeViewModel(app.dataGraph, app.playbackQueue)
            }
        }
    }
}
