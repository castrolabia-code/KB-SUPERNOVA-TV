package com.castrolabs.kbsupernova.ui.grid

import androidx.compose.foundation.lazy.LazyRow
import com.castrolabs.kbsupernova.ui.theme.LocalKbLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.KbApplication
import com.castrolabs.kbsupernova.PlaybackQueue
import com.castrolabs.kbsupernova.core.data.DataGraph
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.ChannelCategory
import com.castrolabs.kbsupernova.core.model.Programme
import com.castrolabs.kbsupernova.ui.components.KbButton
import com.castrolabs.kbsupernova.ui.components.KbIcon
import com.castrolabs.kbsupernova.ui.components.KbIcons
import com.castrolabs.kbsupernova.ui.theme.KbColors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class GridSection(val id: String, val label: String)

val GridSections = listOf(
    GridSection("all", "Todos"),
    GridSection("official", "Aire y noticias"),
    GridSection("favorites", "Favoritos"),
    GridSection("ar", "Argentina"),
    GridSection("cat:news", "Noticias"),
    GridSection("cat:sports", "Deportes"),
    GridSection("cat:music", "Música"),
    GridSection("cat:entertainment", "Entretenimiento"),
    GridSection("cat:kids", "Infantiles"),
    GridSection("cat:documentary", "Documentales"),
    GridSection("cat:culture", "Cultura"),
    GridSection("cat:education", "Educación"),
    GridSection("cat:religious", "Religiosos"),
    GridSection("intl", "Internacionales"),
)

class GridViewModel(private val graph: DataGraph, private val queue: PlaybackQueue) : ViewModel() {
    val section = MutableStateFlow("all")
    val query = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val channels: StateFlow<List<Channel>> = combine(section, query.debounce(300)) { s, q -> s to q.trim() }
        .flatMapLatest { (s, q) ->
            val c = graph.catalog
            when {
                q.length >= 2 -> c.search(q)
                s == "favorites" -> graph.favorites.observeFavorites()
                s == "official" -> c.observeOfficial()
                s.startsWith("list:") -> s.removePrefix("list:").toLongOrNull()
                    ?.let { graph.userLists.observeChannels(it) } ?: c.observeAll()
                s == "ar" -> c.observeArgentina(limit = 2_000)
                s == "intl" -> c.observeInternational(limit = 20_000)
                s.startsWith("cat:") -> ChannelCategory.fromId(s.removePrefix("cat:"))
                    ?.let { c.observeCategory(it, limit = 5_000) } ?: c.observeAll()
                else -> c.observeAll()
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Secciones fijas más las listas IPTV importadas por el usuario. */
    val sections: StateFlow<List<GridSection>> = graph.userLists.observeLists()
        .map { lists -> GridSections + lists.map { GridSection("list:${it.id}", it.name) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GridSections)

    val favorites = graph.favorites.observeFavoriteKeys().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val programmes = MutableStateFlow<Map<String, List<Programme>>>(emptyMap())

    /** Carga la guía sólo de las filas visibles (no de miles de canales a la vez). */
    fun loadProgrammes(visible: List<Channel>) {
        viewModelScope.launch {
            val more = graph.epg.upcomingFor(visible)
            if (more.isNotEmpty()) programmes.value = programmes.value + more
        }
    }

    fun prepareQueue(list: List<Channel>) = queue.set(list.map { it.key })

    fun toggleFavorite(channel: Channel) {
        viewModelScope.launch { graph.favorites.toggle(channel.key) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as KbApplication
                GridViewModel(app.dataGraph, app.playbackQueue)
            }
        }
    }
}

/** Modo B: grilla tradicional con logos, nombres y programación disponible. */
@Composable
fun GridScreen(
    initialSection: String,
    onPlay: (String) -> Unit,
    onBack: () -> Unit,
    vm: GridViewModel = viewModel(factory = GridViewModel.Factory),
) {
    LaunchedEffect(initialSection) { vm.section.value = initialSection }
    val section by vm.section.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val channels by vm.channels.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val sections by vm.sections.collectAsStateWithLifecycle()
    val programmes by vm.programmes.collectAsStateWithLifecycle()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    LaunchedEffect(channels) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.index } }.collect { idx ->
            val visible = idx.mapNotNull { channels.getOrNull(it) }
            if (visible.isNotEmpty()) vm.loadProgrammes(visible)
        }
    }

    val guideList: @Composable (Modifier) -> Unit = { mod ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = mod.testTag("guide-list"),
        ) {
            items(channels, key = { it.key }) { c ->
                GuideRow(
                    channel = c,
                    programmes = c.tvgId?.substringBefore('@')?.lowercase()?.let { programmes[it] },
                    isFavorite = c.key in favorites,
                    onClick = { vm.prepareQueue(channels); onPlay(c.key) },
                    onLongClick = { vm.toggleFavorite(c) },
                )
            }
            if (channels.isEmpty()) item {
                Text(
                    if (section == "favorites") "Todavía no hay favoritos." else "No hay canales en esta sección.",
                    color = KbColors.TextSecondary, modifier = Modifier.padding(24.dp),
                )
            }
        }
    }

    if (LocalKbLayout.current.compact) {
        // Celular: encabezado, búsqueda y secciones en una fila deslizable; la lista ocupa el resto.
        Column(Modifier.fillMaxSize().background(KbColors.BackdropGradient)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                KbButton("Volver", onBack, icon = "←", iconOnly = true)
                Text("Guía", style = MaterialTheme.typography.headlineSmall, color = KbColors.TextPrimary, modifier = Modifier.weight(1f))
                Text("${channels.size} canales", color = KbColors.TextMuted, style = MaterialTheme.typography.labelLarge)
            }
            SearchField(query, onChange = { vm.query.value = it }, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sections, key = { it.id }) { s ->
                    KbButton(
                        s.label,
                        onClick = { vm.query.value = ""; vm.section.value = s.id },
                        selected = s.id == section && query.isBlank(),
                        modifier = Modifier.testTag("section:${s.id}"),
                    )
                }
            }
            guideList(Modifier.fillMaxSize().padding(horizontal = 12.dp))
        }
        return
    }

    Row(Modifier.fillMaxSize().background(KbColors.BackdropGradient)) {
        Column(
            Modifier.fillMaxHeight().width(240.dp).background(KbColors.BackgroundElevated).padding(vertical = 28.dp, horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Guía", style = MaterialTheme.typography.headlineMedium, color = KbColors.TextPrimary, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(sections, key = { it.id }) { s ->
                    KbButton(
                        s.label,
                        onClick = { vm.query.value = ""; vm.section.value = s.id },
                        selected = s.id == section && query.isBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("section:${s.id}"),
                    )
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 40.dp, top = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SearchField(query, onChange = { vm.query.value = it }, modifier = Modifier.weight(1f))
                Text("${channels.size} canales", color = KbColors.TextMuted, style = MaterialTheme.typography.labelLarge)
                KbButton("Volver", onBack, icon = "←")
            }
            guideList(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (focused) KbColors.SurfaceHigh else KbColors.Surface)
            .then(if (focused) Modifier.background(KbColors.Accent.copy(alpha = 0.12f)) else Modifier)
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        val compact = LocalKbLayout.current.compact
        BasicTextField(
            value = value,
            onValueChange = { onChange(it.take(60)) },
            singleLine = true,
            textStyle = TextStyle(color = KbColors.TextPrimary, fontSize = if (compact) 16.sp else 18.sp),
            cursorBrush = SolidColor(KbColors.Accent),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.testTag("search"),
            decorationBox = { inner ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KbIcon(KbIcons.Search, if (focused) KbColors.Accent else KbColors.TextMuted, size = 20.dp)
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text("Buscar canal por nombre…", color = KbColors.TextMuted, fontSize = if (compact) 16.sp else 18.sp)
                        inner()
                    }
                }
            },
        )
    }
}
