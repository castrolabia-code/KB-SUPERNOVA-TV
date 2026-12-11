package com.castrolabs.kbsupernova.ui.home

import androidx.compose.ui.unit.sp
import com.castrolabs.kbsupernova.ui.theme.touchClick
import com.castrolabs.kbsupernova.ui.theme.LocalKbLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.NowNext
import com.castrolabs.kbsupernova.ui.components.BrandWordmark
import com.castrolabs.kbsupernova.ui.components.CardShape
import com.castrolabs.kbsupernova.ui.components.ChannelLogo
import com.castrolabs.kbsupernova.ui.components.KbButton
import com.castrolabs.kbsupernova.ui.components.KbIcon
import com.castrolabs.kbsupernova.ui.components.KbIcons
import com.castrolabs.kbsupernova.ui.components.LogoTileBrush
import com.castrolabs.kbsupernova.ui.components.SourceBadge
import com.castrolabs.kbsupernova.ui.components.LiveBadge
import com.castrolabs.kbsupernova.ui.components.ProgressLine
import com.castrolabs.kbsupernova.ui.components.SectionRow
import com.castrolabs.kbsupernova.ui.components.StatusChip
import com.castrolabs.kbsupernova.ui.theme.KbColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    onPlay: (String) -> Unit,
    onOpenGrid: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenLists: () -> Unit = {},
    vm: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val sections by vm.sections.collectAsStateWithLifecycle()
    val favoriteKeys by vm.favoriteKeys.collectAsStateWithLifecycle()
    val total by vm.totalChannels.collectAsStateWithLifecycle()
    val focused by vm.focusedChannel.collectAsStateWithLifecycle()
    val nowNext by vm.focusedNowNext.collectAsStateWithLifecycle()
    var toast by remember { mutableStateOf<String?>(null) }
    val firstCard = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var initialFocusDone by remember { mutableStateOf(false) }
    val layout = LocalKbLayout.current

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2_500)
            toast = null
        }
    }

    Box(Modifier.fillMaxSize().background(KbColors.BackdropGradient)) {
        Column(Modifier.fillMaxSize()) {
            TopBar(onOpenGrid = { onOpenGrid("all") }, onOpenFavorites = onOpenFavorites, onOpenSettings = onOpenSettings,
                onOpenLists = onOpenLists)
            if (layout.compact) CompactIntro(total) else Hero(focused, nowNext, total, layout.touch)

            if (total == 0) {
                EmptyCatalog(Modifier.weight(1f))
            } else if (sections.isEmpty()) {
                // Las secciones todavía se están leyendo de la base local: no se dibuja la lista
                // para que no quede anclada a un elemento posterior cuando lleguen.
                Box(Modifier.weight(1f).fillMaxWidth())
            } else {
                val visible = sections.filter { it.channels.isNotEmpty() || it.id == "favorites" }
                LaunchedEffect(visible.firstOrNull()?.channels?.firstOrNull()?.key) {
                    if (!initialFocusDone && visible.any { it.channels.isNotEmpty() }) {
                        listState.scrollToItem(0)
                        // Con control remoto el foco arranca en el primer canal; en pantallas táctiles no hay foco.
                        if (!layout.touch) {
                            delay(100)
                            runCatching { firstCard.requestFocus() }
                        }
                        initialFocusDone = true
                    }
                }
                val firstRowId = visible.firstOrNull { it.channels.isNotEmpty() }?.id
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("home-rows"),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(if (layout.compact) 10.dp else 18.dp),
                ) {
                    itemsIndexed(visible, key = { _, it -> it.id }) { rowIndex, section ->
                        if (section.id == "favorites" && section.channels.isEmpty()) {
                            FavoritesHint(layout.touch)
                        } else {
                            SectionRow(
                                title = section.title,
                                subtitle = section.subtitle,
                                channels = section.channels,
                                favoriteKeys = favoriteKeys,
                                onChannelClick = { ch, list ->
                                    vm.prepareQueue(list)
                                    onPlay(ch.key)
                                },
                                onChannelLongClick = { ch ->
                                    vm.toggleFavorite(ch) { added ->
                                        toast = if (added) "${ch.name} agregado a Mis favoritos" else "${ch.name} quitado de Mis favoritos"
                                    }
                                },
                                onFocusChannel = { ch ->
                                    vm.onFocus(ch)
                                    if (!layout.touch && listState.firstVisibleItemIndex != rowIndex || listState.firstVisibleItemScrollOffset != 0) {
                                        scope.launch { listState.animateScrollToItem(rowIndex) }
                                    }
                                },
                                firstItemModifier = if (section.id == firstRowId) Modifier.focusRequester(firstCard) else Modifier,
                                featured = section.featured,
                                trailing = section.gridSection?.let { grid ->
                                    {
                                        SeeAllCard(
                                            label = if (section.id == "all" && total > 0) "Ver los $total canales" else "Ver todo",
                                            onClick = {
                                                when {
                                                    grid == "favorites" -> onOpenFavorites()
                                                    else -> onOpenGrid(grid)
                                                }
                                            },
                                        )
                                    }
                                },
                            )
                        }
                    }
                    item(key = "premium") {
                        PremiumRow(
                            onFocused = { if (!layout.touch) scope.launch { listState.animateScrollToItem(visible.size) } },
                            onInfo = { toast = it },
                        )
                    }
                }
            }
            if (layout.compact) {
                BottomNav(
                    onHome = { scope.launch { listState.animateScrollToItem(0) } },
                    onGuide = { onOpenGrid("all") },
                    onFavorites = onOpenFavorites,
                    onLists = onOpenLists,
                    onSettings = onOpenSettings,
                )
            }
        }

        AnimatedVisibility(toast != null, Modifier.align(Alignment.BottomCenter).padding(bottom = if (layout.compact) 96.dp else 36.dp),
            enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(KbColors.SurfaceHigh).padding(horizontal = 24.dp, vertical = 14.dp),
            ) { Text(toast.orEmpty(), color = KbColors.TextPrimary, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** Barra inferior para celulares: destinos principales a un toque del pulgar. */
@Composable
private fun BottomNav(onHome: () -> Unit, onGuide: () -> Unit, onFavorites: () -> Unit, onLists: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(KbColors.BackgroundElevated)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("bottom-nav"),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        NavItem("Inicio", KbIcons.Home, selected = true, onHome)
        NavItem("Guía", KbIcons.Grid, selected = false, onGuide, Modifier.testTag("btn-grid"))
        NavItem("Favoritos", KbIcons.Star, selected = false, onFavorites)
        NavItem("Mis listas", KbIcons.PlaylistAdd, selected = false, onLists, Modifier.testTag("btn-lists"))
        NavItem("Ajustes", KbIcons.Settings, selected = false, onSettings, Modifier.testTag("btn-settings"))
    }
}

@Composable
private fun NavItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, onClick: () -> Unit,
                    modifier: Modifier = Modifier) {
    val color = if (selected) KbColors.Accent else KbColors.TextSecondary
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).touchClick(onClick).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(if (selected) KbColors.Accent.copy(alpha = 0.16f) else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 3.dp),
        ) { KbIcon(icon, color, size = 22.dp) }
        Text(label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}

@Composable
private fun TopBar(onOpenGrid: () -> Unit, onOpenFavorites: () -> Unit, onOpenSettings: () -> Unit, onOpenLists: () -> Unit) {
    val layout = LocalKbLayout.current
    val small = layout.compact
    Row(
        Modifier.fillMaxWidth().padding(start = layout.hPad, end = layout.hPad, top = if (small) 12.dp else 28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (small) BrandWordmark(markSize = 32.dp, titleSize = 18.sp) else BrandWordmark(markSize = 46.dp)
        Spacer(Modifier.weight(1f))
        // En celulares los destinos están en la barra inferior.
        if (!small) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KbButton("Guía", onOpenGrid, vector = KbIcons.Grid, modifier = Modifier.testTag("btn-grid"))
            KbButton("Favoritos", onOpenFavorites, vector = KbIcons.Star)
            KbButton("Mis listas", onOpenLists, vector = KbIcons.PlaylistAdd, modifier = Modifier.testTag("btn-lists"))
            KbButton("Configuración", onOpenSettings, vector = KbIcons.Settings, iconOnly = true, modifier = Modifier.testTag("btn-settings"))
        }
    }
}

/** Encabezado corto para celulares (el "hero" del canal enfocado es propio del control remoto). */
@Composable
private fun CompactIntro(total: Int) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Televisión en vivo de Argentina y el mundo", style = MaterialTheme.typography.titleLarge, color = KbColors.TextPrimary)
        Text(
            if (total > 0) "$total canales · Mantené presionado un canal para agregarlo a favoritos" else "Preparando catálogo…",
            style = MaterialTheme.typography.bodySmall, color = KbColors.TextSecondary,
        )
    }
}

@Composable
private fun Hero(channel: Channel?, nowNext: NowNext, total: Int, touch: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(190.dp).padding(horizontal = 58.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        if (channel == null) {
            Column {
                Text("Televisión en vivo de Argentina y el mundo", style = MaterialTheme.typography.headlineMedium, color = KbColors.TextPrimary)
                Text(
                    if (total > 0) "$total canales en el catálogo · Mantené presionado ${if (touch) "un canal" else "OK sobre un canal"} para agregarlo a favoritos"
                    else "Preparando catálogo…",
                    style = MaterialTheme.typography.bodyLarge, color = KbColors.TextSecondary,
                )
            }
            return@Row
        }
        Box(
            Modifier.width(240.dp).height(135.dp).clip(CardShape).background(LogoTileBrush),
        ) { ChannelLogo(channel, Modifier.fillMaxSize().padding(18.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiveBadge()
                SourceBadge(channel)
                if (channel.number > 0) Text("Canal ${channel.number}", color = KbColors.TextMuted, style = MaterialTheme.typography.labelLarge)
                channel.countryCode?.let { Text(it.uppercase(), color = KbColors.TextMuted, style = MaterialTheme.typography.labelLarge) }
                channel.quality?.let { Text(it, color = KbColors.Info, style = MaterialTheme.typography.labelLarge) }
                StatusChip(channel.status)
            }
            Text(channel.name, style = MaterialTheme.typography.displaySmall, color = KbColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val cats = channel.categories.joinToString(" · ") { it.displayName }
            if (cats.isNotEmpty()) Text(cats, color = KbColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            NowNextLine(nowNext)
        }
    }
}

private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

@Composable
fun NowNextLine(nowNext: NowNext, modifier: Modifier = Modifier) {
    val now = System.currentTimeMillis()
    val current = nowNext.now
    if (current == null) {
        Text("Sin información de programación", color = KbColors.TextMuted, style = MaterialTheme.typography.bodyMedium, modifier = modifier)
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "Ahora: ${current.title}  ·  ${timeFormat.format(Date(current.startMillis))} – ${timeFormat.format(Date(current.endMillis))}",
            color = KbColors.TextPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (current.isAiring(now)) ProgressLine(current.progress(now), Modifier.width(320.dp))
        nowNext.next?.let {
            Text("A continuación: ${it.title} (${timeFormat.format(Date(it.startMillis))})", color = KbColors.TextSecondary,
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SeeAllCard(label: String, onClick: () -> Unit) {
    val w = LocalKbLayout.current.cardWidth
    Card(
        onClick = onClick,
        modifier = Modifier.touchClick(onClick).width(w).height(w * 9 / 16),
        shape = CardDefaults.shape(CardShape),
        colors = CardDefaults.colors(
            containerColor = KbColors.Surface.copy(alpha = 0.6f), focusedContainerColor = KbColors.Focus,
            contentColor = KbColors.TextPrimary, focusedContentColor = KbColors.Background,
        ),
        scale = CardDefaults.scale(focusedScale = 1.08f),
        border = CardDefaults.border(
            border = Border(BorderStroke(1.dp, KbColors.Outline), shape = CardShape),
            focusedBorder = Border(BorderStroke(3.dp, KbColors.Accent), shape = CardShape),
        ),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("$label  ›", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun FavoritesHint(touch: Boolean) {
    Column(Modifier.padding(horizontal = LocalKbLayout.current.hPad)) {
        Text("Mis favoritos", style = MaterialTheme.typography.headlineSmall, color = KbColors.TextPrimary)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.clip(RoundedCornerShape(14.dp)).background(KbColors.Surface.copy(alpha = 0.6f)).padding(20.dp),
        ) {
            Text(
                if (touch) "Todavía no agregaste favoritos. Mantené presionado cualquier canal (o tocá Favorito en el reproductor)."
                else "Todavía no agregaste favoritos. Mantené presionado OK sobre cualquier canal (o usá Favorito en el reproductor).",
                color = KbColors.TextSecondary, style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun PremiumRow(onFocused: () -> Unit, onInfo: (String) -> Unit) {
    val layout = LocalKbLayout.current
    Column {
        Row(Modifier.padding(start = layout.hPad, end = layout.hPad, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            Text("Señales premium", style = if (layout.compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                color = KbColors.TextPrimary, maxLines = 1)
            Text("Sólo informativo · no se reproducen en esta app", style = MaterialTheme.typography.bodySmall, color = KbColors.TextMuted,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = layout.hPad, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(layout.cardSpacing),
        ) {
            items(PremiumCatalog, key = { it.name }) { info ->
                val showInfo = { onInfo("${info.name}: ${info.access}") }
                Card(
                    onClick = showInfo,
                    modifier = Modifier.touchClick(showInfo).width(layout.cardWidth).height(layout.cardWidth * 9 / 16)
                        .onFocusChanged { if (it.isFocused) onFocused() },
                    shape = CardDefaults.shape(CardShape),
                    colors = CardDefaults.colors(containerColor = Color(0xFF16140F), focusedContainerColor = KbColors.SurfaceHigh),
                    scale = CardDefaults.scale(focusedScale = 1.06f),
                    border = CardDefaults.border(
                        border = Border(BorderStroke(1.dp, KbColors.Accent2.copy(alpha = 0.25f)), shape = CardShape),
                        focusedBorder = Border(BorderStroke(3.dp, KbColors.Accent2), shape = CardShape),
                    ),
                ) {
                    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Text(info.name, style = if (layout.compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                            color = KbColors.TextPrimary, maxLines = 2)
                        Text("Requiere suscripción", style = MaterialTheme.typography.labelMedium, color = KbColors.Accent2Light)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCatalog(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(12.dp))
            Text("Preparando el catálogo de canales…", style = MaterialTheme.typography.headlineSmall, color = KbColors.TextPrimary)
            Text("Si no hay conexión se usará el catálogo incluido en la aplicación.", color = KbColors.TextSecondary)
        }
    }
}
