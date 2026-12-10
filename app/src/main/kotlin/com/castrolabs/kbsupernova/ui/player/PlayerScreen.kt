package com.castrolabs.kbsupernova.ui.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.core.data.repo.NavigationMode
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.NowNext
import com.castrolabs.kbsupernova.core.model.Programme
import com.castrolabs.kbsupernova.ui.components.CardShape
import com.castrolabs.kbsupernova.ui.components.ChannelCard
import com.castrolabs.kbsupernova.ui.components.ChannelLogo
import com.castrolabs.kbsupernova.ui.components.KbButton
import com.castrolabs.kbsupernova.ui.components.LiveBadge
import com.castrolabs.kbsupernova.ui.components.StatusChip
import com.castrolabs.kbsupernova.ui.grid.GuideRow
import com.castrolabs.kbsupernova.ui.home.NowNextLine
import com.castrolabs.kbsupernova.ui.theme.KbColors
import kotlinx.coroutines.delay

enum class Overlay { NONE, INFO, BAR, GRID, QUALITY }

@Composable
fun PlayerScreen(initialKey: String, onExit: () -> Unit, vm: PlayerViewModel = viewModel(factory = PlayerViewModel.Factory)) {
    LaunchedEffect(initialKey) { vm.start(initialKey) }

    val channel by vm.channel.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val nowNext by vm.nowNext.collectAsStateWithLifecycle()
    val queueChannels by vm.queueChannels.collectAsStateWithLifecycle()
    val favorites by vm.favoriteKeys.collectAsStateWithLifecycle()
    val qualities by vm.qualities.collectAsStateWithLifecycle()
    val videoInfo by vm.videoInfo.collectAsStateWithLifecycle()

    var overlay by remember { mutableStateOf(Overlay.INFO) }
    var digits by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf<String?>(null) }
    val rootFocus = remember { FocusRequester() }

    // La información del canal se oculta sola; los paneles interactivos no.
    LaunchedEffect(overlay, channel?.key) {
        if (overlay == Overlay.INFO) {
            delay(5_000)
            overlay = Overlay.NONE
        }
    }
    // Con los paneles interactivos cerrados, el reproductor recibe las teclas del control remoto.
    LaunchedEffect(overlay, state is PlayerUiState.Error) {
        if ((overlay == Overlay.NONE || overlay == Overlay.INFO) && state !is PlayerUiState.Error) {
            runCatching { rootFocus.requestFocus() }
        }
    }
    LaunchedEffect(digits) {
        if (digits.isNotEmpty()) {
            delay(1_600)
            val n = digits.toIntOrNull()
            digits = ""
            if (n != null) vm.tuneNumber(n) { toast = "No existe el canal $n" }
        }
    }
    LaunchedEffect(toast) { if (toast != null) { delay(2_500); toast = null } }

    BackHandler {
        if (overlay != Overlay.NONE && overlay != Overlay.INFO) overlay = Overlay.NONE else onExit()
    }

    fun openNavigator() {
        overlay = if (settings.navigationMode == NavigationMode.GRID) Overlay.GRID else Overlay.BAR
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("player-root")
            .focusRequester(rootFocus)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = event.key.nativeKeyCode
                // Teclas numéricas: siempre disponibles.
                if (code in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9) {
                    digits = (digits + (code - AndroidKeyEvent.KEYCODE_0)).takeLast(4)
                    return@onPreviewKeyEvent true
                }
                when (code) {
                    AndroidKeyEvent.KEYCODE_CHANNEL_UP -> { vm.zap(-1); overlay = Overlay.INFO; return@onPreviewKeyEvent true }
                    AndroidKeyEvent.KEYCODE_CHANNEL_DOWN -> { vm.zap(1); overlay = Overlay.INFO; return@onPreviewKeyEvent true }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, AndroidKeyEvent.KEYCODE_MEDIA_PLAY,
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> { vm.togglePause(); return@onPreviewKeyEvent true }
                    AndroidKeyEvent.KEYCODE_INFO, AndroidKeyEvent.KEYCODE_MENU -> { overlay = Overlay.INFO; return@onPreviewKeyEvent true }
                    AndroidKeyEvent.KEYCODE_GUIDE -> { overlay = Overlay.GRID; return@onPreviewKeyEvent true }
                }
                // Con los paneles cerrados, las flechas cambian de canal y OK abre la navegación.
                if (overlay == Overlay.NONE || overlay == Overlay.INFO) {
                    when (code) {
                        AndroidKeyEvent.KEYCODE_DPAD_UP -> { vm.zap(-1); overlay = Overlay.INFO; true }
                        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> { vm.zap(1); overlay = Overlay.INFO; true }
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT, AndroidKeyEvent.KEYCODE_DPAD_RIGHT,
                        -> { if (state !is PlayerUiState.Error) { openNavigator(); true } else false }
                        else -> false
                    }
                } else false
            }
            .focusable(),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT // conserva la proporción original
                    keepScreenOn = true
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    player = vm.player
                }
            },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )

        val ch = channel
        when (val s = state) {
            is PlayerUiState.Loading -> if (overlay != Overlay.GRID) LoadingPanel(ch, s, Modifier.align(Alignment.Center))
            is PlayerUiState.Error -> ErrorPanel(
                s.info, ch,
                onRetry = vm::retryNow,
                onNext = { vm.zap(1); overlay = Overlay.INFO },
                onBack = onExit,
                modifier = Modifier.align(Alignment.Center),
            )
            else -> Unit
        }

        AnimatedVisibility(
            visible = ch != null && overlay != Overlay.NONE && overlay != Overlay.GRID,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            if (ch != null) InfoPanel(ch, nowNext, videoInfo, ch.key in favorites)
        }

        AnimatedVisibility(
            visible = overlay == Overlay.BAR,
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ChannelBar(
                channels = queueChannels,
                current = ch,
                favorites = favorites,
                onSelect = { vm.play(it); overlay = Overlay.INFO },
                actions = {
                    PlayerActions(
                        isFavorite = ch?.key in favorites,
                        onFavorite = { vm.toggleFavorite { added -> toast = if (added) "Agregado a Mis favoritos" else "Quitado de Mis favoritos" } },
                        onQuality = { overlay = Overlay.QUALITY },
                        onGuide = { overlay = Overlay.GRID },
                    )
                },
            )
        }

        if (overlay == Overlay.GRID) {
            GridOverlay(
                channels = queueChannels,
                current = ch,
                favorites = favorites,
                loadProgrammes = vm::upcoming,
                onSelect = { vm.play(it); overlay = Overlay.INFO },
                actions = {
                    PlayerActions(
                        isFavorite = ch?.key in favorites,
                        onFavorite = { vm.toggleFavorite { added -> toast = if (added) "Agregado a Mis favoritos" else "Quitado de Mis favoritos" } },
                        onQuality = { overlay = Overlay.QUALITY },
                        onGuide = null,
                    )
                },
            )
        }

        if (overlay == Overlay.QUALITY) {
            QualityPanel(
                options = qualities,
                auto = vm.isAutoQuality(),
                onSelect = { vm.selectQuality(it); overlay = Overlay.INFO },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }

        if (digits.isNotEmpty()) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 24.dp, vertical = 12.dp),
            ) { Text(digits, style = MaterialTheme.typography.displaySmall, color = KbColors.TextPrimary) }
        }
        toast?.let {
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 36.dp).clip(RoundedCornerShape(12.dp))
                    .background(KbColors.SurfaceHigh).padding(horizontal = 22.dp, vertical = 12.dp),
            ) { Text(it, color = KbColors.TextPrimary) }
        }
    }
}

@Composable
private fun InfoPanel(channel: Channel, nowNext: NowNext, videoInfo: String?, isFavorite: Boolean) {
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)))
            .padding(start = 48.dp, end = 48.dp, top = 32.dp, bottom = 64.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Box(Modifier.width(160.dp).height(90.dp).clip(CardShape).background(KbColors.Surface.copy(alpha = 0.8f))) {
                ChannelLogo(channel, Modifier.fillMaxSize().padding(12.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveBadge()
                    if (channel.number > 0) Text("${channel.number}", style = MaterialTheme.typography.titleLarge, color = KbColors.TextSecondary)
                    Text(channel.name, style = MaterialTheme.typography.headlineMedium, color = KbColors.TextPrimary)
                    if (isFavorite) Text("★", color = KbColors.Warning, style = MaterialTheme.typography.headlineSmall)
                    (videoInfo ?: channel.quality)?.let { Text(it, color = KbColors.ElectricBlueLight, style = MaterialTheme.typography.labelLarge) }
                    StatusChip(channel.status)
                }
                NowNextLine(nowNext)
            }
        }
    }
}

@Composable
private fun PlayerActions(isFavorite: Boolean, onFavorite: () -> Unit, onQuality: () -> Unit, onGuide: (() -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KbButton(if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos", onFavorite, icon = "★", selected = isFavorite)
        KbButton("Calidad", onQuality, icon = "◎")
        if (onGuide != null) KbButton("Grilla", onGuide, icon = "▦")
    }
}

@Composable
private fun ChannelBar(
    channels: List<Channel>,
    current: Channel?,
    favorites: Set<String>,
    onSelect: (Channel) -> Unit,
    actions: @Composable () -> Unit,
) {
    val index = channels.indexOfFirst { it.key == current?.key }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (index - 2).coerceAtLeast(0))
    val focus = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(channels.size) { focusWithRetry(focus) { hasFocus } }
    Column(
        Modifier.fillMaxWidth().onFocusChanged { hasFocus = it.hasFocus }
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))))
            .padding(top = 40.dp, bottom = 26.dp),
    ) {
        Box(Modifier.padding(start = 48.dp, bottom = 6.dp)) { actions() }
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 48.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.testTag("channel-bar"),
        ) {
            itemsIndexed(channels, key = { _, c -> c.key }) { i, c ->
                ChannelCard(
                    channel = c,
                    width = 168.dp,
                    isFavorite = c.key in favorites,
                    onClick = { onSelect(c) },
                    modifier = (if (i == index) Modifier.focusRequester(focus) else Modifier).testTag("card:${c.key}"),
                )
            }
        }
    }
}

@Composable
private fun GridOverlay(
    channels: List<Channel>,
    current: Channel?,
    favorites: Set<String>,
    loadProgrammes: suspend (List<Channel>) -> Map<String, List<Programme>>,
    onSelect: (Channel) -> Unit,
    actions: @Composable () -> Unit,
) {
    val programmes by produceState(emptyMap<String, List<Programme>>(), channels) { value = loadProgrammes(channels) }
    val index = channels.indexOfFirst { it.key == current?.key }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (index - 2).coerceAtLeast(0))
    val focus = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(channels.size) { focusWithRetry(focus) { hasFocus } }
    Row(Modifier.fillMaxSize().onFocusChanged { hasFocus = it.hasFocus }) {
        Column(
            Modifier.fillMaxHeight().fillMaxWidth(0.68f)
                .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.75f))))
                .padding(start = 40.dp, end = 24.dp, top = 28.dp),
        ) {
            Text("Grilla de canales", style = MaterialTheme.typography.headlineMedium, color = KbColors.TextPrimary)
            Box(Modifier.padding(vertical = 12.dp)) { actions() }
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 32.dp, top = 4.dp),
                modifier = Modifier.testTag("grid-overlay"),
            ) {
                itemsIndexed(channels, key = { _, c -> c.key }) { i, c ->
                    GuideRow(
                        channel = c,
                        programmes = c.tvgId?.substringBefore('@')?.lowercase()?.let { programmes[it] },
                        onClick = { onSelect(c) },
                        isFavorite = c.key in favorites,
                        isCurrent = c.key == current?.key,
                        modifier = if (i == index) Modifier.focusRequester(focus) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun QualityPanel(options: List<QualityOption>, auto: Boolean, onSelect: (QualityOption?) -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { focus.requestFocus() } }
    Column(
        modifier.fillMaxHeight().width(360.dp).background(Color.Black.copy(alpha = 0.9f)).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Calidad de imagen", style = MaterialTheme.typography.headlineSmall, color = KbColors.TextPrimary)
        KbButton("Automática", { onSelect(null) }, selected = auto, modifier = Modifier.focusRequester(focus))
        if (options.isEmpty()) {
            Text("La señal ofrece una sola calidad.", color = KbColors.TextSecondary)
        }
        options.forEach { o -> KbButton(o.label, { onSelect(o) }, selected = !auto && o.selected) }
    }
}

@Composable
private fun LoadingPanel(channel: Channel?, state: PlayerUiState.Loading, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Conectando con ${channel?.name ?: "el canal"}…", color = KbColors.TextPrimary, style = MaterialTheme.typography.titleLarge)
        val detail = buildList {
            if (state.attempt > 0) add("reintento ${state.attempt} de 3")
            if (state.alternate > 0) add("enlace alternativo ${state.alternate}")
        }
        if (detail.isNotEmpty()) Text(detail.joinToString(" · "), color = KbColors.TextSecondary)
    }
}

@Composable
private fun ErrorPanel(
    info: PlaybackErrorInfo,
    channel: Channel?,
    onRetry: () -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(info) { delay(50); runCatching { focus.requestFocus() } }
    Column(
        modifier.width(620.dp).clip(RoundedCornerShape(20.dp)).background(KbColors.Surface.copy(alpha = 0.96f)).padding(36.dp)
            .testTag("player-error"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(info.title, style = MaterialTheme.typography.headlineMedium, color = KbColors.TextPrimary)
        if (channel != null) Text(channel.name, color = KbColors.ElectricBlueLight, style = MaterialTheme.typography.titleMedium)
        Text(info.message, color = KbColors.TextSecondary, style = MaterialTheme.typography.bodyLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
        StatusChip(info.status)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
            KbButton("Reintentar", onRetry, icon = "↻", modifier = Modifier.focusRequester(focus))
            KbButton("Siguiente canal", onNext, icon = "▼")
            KbButton("Volver", onBack, icon = "←")
        }
    }
}

/** Pide foco hasta que el destino lo tenga (los elementos perezosos pueden tardar un cuadro en existir). */
private suspend fun focusWithRetry(requester: FocusRequester, isFocused: () -> Boolean) {
    repeat(20) {
        delay(50)
        if (isFocused()) return
        runCatching { requester.requestFocus() }
    }
}
