package com.castrolabs.kbsupernova.ui.player

import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat
import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.FlowRow
import com.castrolabs.kbsupernova.ui.theme.touchClick
import com.castrolabs.kbsupernova.ui.theme.LocalKbLayout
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
import com.castrolabs.kbsupernova.core.model.YouTubeSource
import com.castrolabs.kbsupernova.ui.components.CardShape
import com.castrolabs.kbsupernova.ui.components.ChannelCard
import com.castrolabs.kbsupernova.ui.components.ChannelLogo
import com.castrolabs.kbsupernova.ui.components.KbButton
import com.castrolabs.kbsupernova.ui.components.LiveBadge
import com.castrolabs.kbsupernova.ui.components.StatusChip
import com.castrolabs.kbsupernova.ui.components.SourceBadge
import com.castrolabs.kbsupernova.ui.grid.GuideRow
import com.castrolabs.kbsupernova.ui.home.NowNextLine
import com.castrolabs.kbsupernova.ui.theme.KbColors
import com.castrolabs.kbsupernova.ui.components.KbIcon
import com.castrolabs.kbsupernova.ui.components.KbIcons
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

    val layout = LocalKbLayout.current
    val activity = LocalActivity.current
    var forcedLandscape by remember { mutableStateOf(false) }
    // Al salir del reproductor el celular vuelve a girar libremente.
    DisposableEffect(Unit) {
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    // En un celular horizontal el video ocupa toda la pantalla: se ocultan las barras del sistema.
    val immersive = layout.touch && !layout.portrait
    DisposableEffect(immersive, activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (immersive && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    fun setFullscreen(on: Boolean) {
        forcedLandscape = on
        activity?.requestedOrientation =
            if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
    }

    BackHandler {
        when {
            overlay != Overlay.NONE && overlay != Overlay.INFO -> overlay = Overlay.NONE
            forcedLandscape -> setFullscreen(false)
            else -> onExit()
        }
    }

    fun openNavigator() {
        overlay = if (settings.navigationMode == NavigationMode.GRID) Overlay.GRID else Overlay.BAR
    }
    val onFavorite = { vm.toggleFavorite { added -> toast = if (added) "Agregado a Mis favoritos" else "Quitado de Mis favoritos" } }

    if (layout.touch && layout.portrait) {
        PortraitPlayer(
            vm = vm,
            channel = channel,
            state = state,
            nowNext = nowNext,
            videoInfo = videoInfo,
            queueChannels = queueChannels,
            favorites = favorites,
            onFavorite = onFavorite,
            onQuality = { overlay = Overlay.QUALITY },
            onFullscreen = { setFullscreen(true) },
            onExit = onExit,
        )
        if (overlay == Overlay.QUALITY) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).touchClick({ overlay = Overlay.NONE })) {
                QualityPanel(
                    options = qualities,
                    auto = vm.isAutoQuality(),
                    onSelect = { vm.selectQuality(it); overlay = Overlay.NONE },
                    modifier = Modifier.align(Alignment.CenterEnd),
                    youtube = vm.youtube.value != null,
                )
            }
        }
        toast?.let { Toast(it) }
        return
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("player-root")
            // Táctil: tocar el video muestra u oculta la barra/grilla de canales.
            .then(
                if (layout.touch) Modifier.touchClick({
                    if (overlay == Overlay.NONE || overlay == Overlay.INFO) openNavigator() else overlay = Overlay.NONE
                }) else Modifier,
            )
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
        PlayerSurface(vm, Modifier.fillMaxSize())

        val ch = channel
        when (val s = state) {
            is PlayerUiState.Loading -> if (overlay != Overlay.GRID && !(overlay == Overlay.BAR && layout.compact)) {
                LoadingPanel(ch, s, Modifier.align(Alignment.Center))
            }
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
                        onFavorite = onFavorite,
                        onQuality = { overlay = Overlay.QUALITY },
                        onGuide = { overlay = Overlay.GRID },
                        onExitFullscreen = if (forcedLandscape) ({ setFullscreen(false) }) else null,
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
                        onFavorite = onFavorite,
                        onQuality = { overlay = Overlay.QUALITY },
                        onGuide = null,
                        onExitFullscreen = if (forcedLandscape) ({ setFullscreen(false) }) else null,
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
                youtube = vm.youtube.value != null,
            )
        }

        if (digits.isNotEmpty()) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 24.dp, vertical = 12.dp),
            ) { Text(digits, style = MaterialTheme.typography.displaySmall, color = KbColors.TextPrimary) }
        }
        toast?.let { Toast(it) }
    }
}

@Composable
private fun Toast(text: String) {
    Box(Modifier.fillMaxSize().padding(top = 36.dp, start = 16.dp, end = 16.dp), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier.clip(RoundedCornerShape(12.dp)).background(KbColors.SurfaceHigh).padding(horizontal = 22.dp, vertical = 12.dp),
        ) { Text(text, color = KbColors.TextPrimary) }
    }
}

/** Video de Media3 o, para los vivos oficiales publicados en YouTube, su reproductor insertado. */
@Composable
private fun PlayerSurface(vm: PlayerViewModel, modifier: Modifier) {
    val live by vm.youtube.collectAsStateWithLifecycle()
    val paused by vm.youtubePaused.collectAsStateWithLifecycle()
    val current = live
    if (current != null) {
        YouTubeSurface(current, paused, onPlaying = vm::onYouTubePlaying, onError = vm::onYouTubeError, modifier = modifier)
    } else {
        VideoSurface(vm, modifier)
    }
}

@Composable
private fun VideoSurface(vm: PlayerViewModel, modifier: Modifier) {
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
        modifier = modifier,
    )
}

/**
 * Celular en vertical: video 16:9 arriba; debajo, datos del canal, acciones y la lista de
 * canales para cambiar con un toque. "Pantalla completa" gira a horizontal.
 */
@Composable
private fun PortraitPlayer(
    vm: PlayerViewModel,
    channel: Channel?,
    state: PlayerUiState,
    nowNext: NowNext,
    videoInfo: String?,
    queueChannels: List<Channel>,
    favorites: Set<String>,
    onFavorite: () -> Unit,
    onQuality: () -> Unit,
    onFullscreen: () -> Unit,
    onExit: () -> Unit,
) {
    val index = queueChannels.indexOfFirst { it.key == channel?.key }
    val listState = rememberLazyListState()
    LaunchedEffect(index) { if (index > 2) listState.scrollToItem(index - 2) }
    Column(Modifier.fillMaxSize().background(KbColors.Background).testTag("player-root")) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black).testTag("portrait-video")) {
            PlayerSurface(vm, Modifier.fillMaxSize())
            if (state is PlayerUiState.Loading) {
                Text(
                    "Conectando con ${channel?.name ?: "el canal"}…" + if (state.attempt > 0) " (reintento ${state.attempt} de 3)" else "",
                    color = KbColors.TextPrimary, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            KbButton("Volver", onExit, icon = "←", iconOnly = true, modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
            KbButton("Pantalla completa", onFullscreen, icon = "⛶", iconOnly = true,
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).testTag("btn-fullscreen"))
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().testTag("portrait-list"),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state is PlayerUiState.Error) item(key = "error") {
                ErrorPanel(state.info, channel, onRetry = vm::retryNow, onNext = { vm.zap(1) }, onBack = onExit, modifier = Modifier.fillMaxWidth())
            }
            if (channel != null) item(key = "info") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiveBadge()
                        if (channel.number > 0) Text("${channel.number}", style = MaterialTheme.typography.titleMedium, color = KbColors.TextSecondary)
                        Text(channel.name, style = MaterialTheme.typography.headlineSmall, color = KbColors.TextPrimary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (channel.key in favorites) KbIcon(KbIcons.Star, KbColors.Accent2, size = 20.dp)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusChip(channel.status)
                        SourceBadge(channel)
                        (videoInfo ?: channel.quality)?.let { Text(it, color = KbColors.Info, style = MaterialTheme.typography.labelLarge) }
                        channel.countryCode?.let { Text(it.uppercase(), color = KbColors.TextMuted, style = MaterialTheme.typography.labelLarge) }
                    }
                    NowNextLine(nowNext)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 6.dp)) {
                        val fav = channel.key in favorites
                        KbButton(if (fav) "Quitar favorito" else "Favorito", onFavorite, icon = "★", selected = fav)
                        KbButton("Calidad", onQuality, icon = "◎")
                        KbButton("Siguiente", { vm.zap(1) }, icon = "▼")
                    }
                }
            }
            if (queueChannels.isNotEmpty()) item(key = "title") {
                Text("Canales", style = MaterialTheme.typography.titleLarge, color = KbColors.TextPrimary,
                    modifier = Modifier.padding(start = 4.dp, top = 10.dp))
            }
            itemsIndexed(queueChannels, key = { _, c -> c.key }) { _, c ->
                GuideRow(
                    channel = c,
                    programmes = null,
                    onClick = { vm.play(c) },
                    isFavorite = c.key in favorites,
                    isCurrent = c.key == channel?.key,
                    modifier = Modifier.testTag("card:${c.key}"),
                )
            }
        }
    }
}

@Composable
private fun InfoPanel(channel: Channel, nowNext: NowNext, videoInfo: String?, isFavorite: Boolean) {
    val compact = LocalKbLayout.current.compact
    Box(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)))
            .padding(start = if (compact) 24.dp else 48.dp, end = if (compact) 24.dp else 48.dp, top = if (compact) 16.dp else 32.dp, bottom = 64.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Box(Modifier.width(if (compact) 112.dp else 160.dp).height(if (compact) 63.dp else 90.dp).clip(CardShape).background(KbColors.Surface.copy(alpha = 0.8f))) {
                ChannelLogo(channel, Modifier.fillMaxSize().padding(12.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveBadge()
                    if (channel.number > 0) Text("${channel.number}", style = MaterialTheme.typography.titleLarge, color = KbColors.TextSecondary)
                    Text(channel.name, style = MaterialTheme.typography.headlineMedium, color = KbColors.TextPrimary)
                    if (isFavorite) KbIcon(KbIcons.Star, KbColors.Accent2, size = 24.dp)
                    (videoInfo ?: channel.quality)?.let { Text(it, color = KbColors.Info, style = MaterialTheme.typography.labelLarge) }
                    StatusChip(channel.status)
                    SourceBadge(channel)
                }
                NowNextLine(nowNext)
            }
        }
    }
}

@Composable
private fun PlayerActions(
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    onQuality: () -> Unit,
    onGuide: (() -> Unit)?,
    onExitFullscreen: (() -> Unit)? = null,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KbButton(if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos", onFavorite, icon = "★", selected = isFavorite)
        KbButton("Calidad", onQuality, icon = "◎")
        if (onGuide != null) KbButton("Grilla", onGuide, icon = "▦")
        if (onExitFullscreen != null) KbButton("Salir de pantalla completa", onExitFullscreen, icon = "⛶")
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
                    width = if (LocalKbLayout.current.compact) 136.dp else 168.dp,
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
private fun QualityPanel(options: List<QualityOption>, auto: Boolean, onSelect: (QualityOption?) -> Unit, modifier: Modifier, youtube: Boolean = false) {
    val focus = remember { FocusRequester() }
    val touch = LocalKbLayout.current.touch
    LaunchedEffect(Unit) { if (!touch) { delay(50); runCatching { focus.requestFocus() } } }
    Column(
        modifier.fillMaxHeight().widthIn(max = 360.dp).fillMaxWidth().background(Color.Black.copy(alpha = 0.9f)).padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Calidad de imagen", style = MaterialTheme.typography.headlineSmall, color = KbColors.TextPrimary)
        KbButton("Automática", { onSelect(null) }, selected = auto, modifier = Modifier.focusRequester(focus))
        if (youtube) {
            Text("En los vivos de YouTube la calidad la ajusta YouTube según tu conexión.", color = KbColors.TextSecondary)
        } else if (options.isEmpty()) {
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
    val layout = LocalKbLayout.current
    LaunchedEffect(info) { if (!layout.touch) { delay(50); runCatching { focus.requestFocus() } } }
    Column(
        modifier.padding(if (layout.compact) 12.dp else 0.dp).widthIn(max = 620.dp).clip(RoundedCornerShape(20.dp))
            .background(KbColors.Surface.copy(alpha = 0.96f)).padding(if (layout.compact) 18.dp else 36.dp)
            .testTag("player-error"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(info.title, style = if (layout.compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
            color = KbColors.TextPrimary)
        if (channel != null) Text(channel.name, color = KbColors.AccentLight, style = MaterialTheme.typography.titleMedium)
        Text(info.message, color = KbColors.TextSecondary, style = MaterialTheme.typography.bodyLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
        StatusChip(info.status)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(top = 8.dp)) {
            KbButton("Reintentar", onRetry, icon = "↻", modifier = Modifier.focusRequester(focus))
            val yt = channel?.youTubeChannelId()
            if (yt != null) {
                val context = androidx.compose.ui.platform.LocalContext.current
                KbButton("Abrir en YouTube", { openExternal(context, YouTubeSource.watchUrl(yt)) }, icon = "▶")
            }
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
