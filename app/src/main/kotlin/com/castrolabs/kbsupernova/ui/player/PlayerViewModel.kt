package com.castrolabs.kbsupernova.ui.player

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.castrolabs.kbsupernova.KbApplication
import com.castrolabs.kbsupernova.PlaybackQueue
import com.castrolabs.kbsupernova.core.data.DataGraph
import com.castrolabs.kbsupernova.core.data.repo.AppSettings
import com.castrolabs.kbsupernova.core.iptv.SafeHttp
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.NowNext
import com.castrolabs.kbsupernova.core.model.YouTubeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Vivo oficial de YouTube en pantalla; [session] cambia en cada intento para recargar. */
data class YouTubeLive(val channelId: String, val session: Int)

data class QualityOption(val label: String, val groupIndex: Int, val trackIndex: Int, val height: Int, val selected: Boolean)

sealed interface PlayerUiState {
    data object Idle : PlayerUiState
    data class Loading(val attempt: Int, val alternate: Int) : PlayerUiState
    data object Playing : PlayerUiState
    data class Error(val info: PlaybackErrorInfo) : PlayerUiState
}

class PlayerViewModel(
    context: Context,
    private val graph: DataGraph,
    private val queue: PlaybackQueue,
) : ViewModel() {

    private val appContext = context.applicationContext

    val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setLoadControl(
            DefaultLoadControl.Builder()
                // Búfer moderado: arranque rápido sin agotar la memoria de TVs modestos.
                .setBufferDurationsMs(15_000, 40_000, 1_500, 3_000)
                .build(),
        )
        .build()

    private val _channel = MutableStateFlow<Channel?>(null)
    val channel: StateFlow<Channel?> = _channel.asStateFlow()

    private val _state = MutableStateFlow<PlayerUiState>(PlayerUiState.Idle)
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _qualities = MutableStateFlow<List<QualityOption>>(emptyList())
    val qualities: StateFlow<List<QualityOption>> = _qualities.asStateFlow()

    /** Id del canal de YouTube cuyo vivo oficial se está mostrando (reproductor insertado), o null. */
    private val _youtube = MutableStateFlow<YouTubeLive?>(null)
    val youtube: StateFlow<YouTubeLive?> = _youtube.asStateFlow()
    private var youtubeSession = 0

    private val _youtubePaused = MutableStateFlow(false)
    val youtubePaused: StateFlow<Boolean> = _youtubePaused.asStateFlow()
    private var youtubeTimeout: Job? = null

    private val _videoInfo = MutableStateFlow<String?>(null)
    val videoInfo: StateFlow<String?> = _videoInfo.asStateFlow()

    val settings: StateFlow<AppSettings> = graph.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val favoriteKeys = graph.favorites.observeFavoriteKeys().stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    @OptIn(ExperimentalCoroutinesApi::class)
    val nowNext: StateFlow<NowNext> = _channel.flatMapLatest { ch ->
        if (ch == null) flowOf(NowNext(null, null)) else tickingNowNext(ch)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NowNext(null, null))

    /** Lista para la barra de canales (modo A) y la grilla superpuesta (modo B). */
    val queueChannels: StateFlow<List<Channel>> = flow {
        val keys = queue.keys
        emit(if (keys.isEmpty()) emptyList() else keys.mapNotNull { graph.catalog.channel(it) })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val retry = RetryPolicy()
    private var urlIndex = 0
    private var retryJob: Job? = null
    private var reportedOk = false

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                _state.value = PlayerUiState.Playing
                retry.reset()
                if (!reportedOk) {
                    reportedOk = true
                    _channel.value?.let { ch ->
                        viewModelScope.launch { graph.catalog.reportPlayback(ch.key, ChannelStatus.PLAYABLE, "Reproducción confirmada en el dispositivo") }
                    }
                }
            } else if (playbackState == Player.STATE_BUFFERING && _state.value !is PlayerUiState.Error) {
                _state.value = PlayerUiState.Loading(retry.attempts, urlIndex)
            }
        }

        override fun onPlayerError(error: PlaybackException) = handleError(error)

        override fun onTracksChanged(tracks: Tracks) = refreshQualities(tracks)

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            _videoInfo.value = if (videoSize.height > 0) "${videoSize.height}p" else null
        }
    }

    init {
        player.addListener(listener)
        player.playWhenReady = true
    }

    fun start(key: String) {
        if (_channel.value?.key == key) return
        viewModelScope.launch { graph.catalog.channel(key)?.let { play(it) } }
    }

    fun play(channel: Channel) {
        retryJob?.cancel()
        retry.reset()
        urlIndex = 0
        reportedOk = false
        _channel.value = channel
        _qualities.value = emptyList()
        _videoInfo.value = null
        viewModelScope.launch { graph.history.markWatched(channel.key) }
        load(channel)
    }

    private fun urlsOf(channel: Channel) = listOf(channel.streamUrl) + channel.alternateUrls

    private fun load(channel: Channel) {
        val url = urlsOf(channel).getOrNull(urlIndex) ?: return
        _state.value = PlayerUiState.Loading(retry.attempts, urlIndex)
        youtubeTimeout?.cancel()
        val ytId = YouTubeSource.channelId(url)
        if (ytId != null) {
            // Vivo oficial en YouTube: se muestra con el reproductor insertado de YouTube.
            player.stop()
            player.clearMediaItems()
            _youtubePaused.value = false
            _youtube.value = YouTubeLive(ytId, ++youtubeSession)
            _videoInfo.value = null
            youtubeTimeout = viewModelScope.launch {
                delay(YOUTUBE_TIMEOUT_MS)
                onYouTubeError(-1)
            }
            return
        }
        _youtube.value = null
        val headers = buildMap {
            channel.httpReferrer?.let { put("Referer", it) }
        }
        val httpFactory = OkHttpDataSource.Factory(graph.httpClient)
            .setUserAgent(channel.httpUserAgent ?: SafeHttp.USER_AGENT)
            .setDefaultRequestProperties(headers)
        val item = MediaItem.Builder()
            .setUri(url)
            .apply { if (url.substringBefore('?').endsWith(".m3u8", true) || url.contains("m3u8", true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(12_000).build())
            .build()
        val source = DefaultMediaSourceFactory(DefaultDataSource.Factory(appContext, httpFactory)).createMediaSource(item)
        player.setMediaSource(source)
        player.prepare()
        player.playWhenReady = true
    }

    private fun handleError(error: PlaybackException) {
        val channel = _channel.value ?: return
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition()
            player.prepare()
            return
        }
        val info = PlayerErrorMapper.map(error)
        val delayMs = if (info.retryable) retry.next() else null
        if (delayMs != null) {
            _state.value = PlayerUiState.Loading(retry.attempts, urlIndex)
            retryJob = viewModelScope.launch {
                delay(delayMs)
                load(channel)
            }
            return
        }
        // Agotados los reintentos (o error definitivo): probar la siguiente URL alternativa.
        if (urlIndex + 1 < urlsOf(channel).size) {
            urlIndex++
            retry.reset()
            load(channel)
            return
        }
        _state.value = PlayerUiState.Error(info)
        viewModelScope.launch { graph.catalog.reportPlayback(channel.key, info.status, info.message) }
    }

    /** El reproductor de YouTube informó que está reproduciendo. */
    fun onYouTubePlaying() {
        if (_youtube.value == null) return
        youtubeTimeout?.cancel()
        _state.value = PlayerUiState.Playing
        if (!reportedOk) {
            reportedOk = true
            _channel.value?.let { ch ->
                viewModelScope.launch {
                    graph.catalog.reportPlayback(ch.key, ChannelStatus.PLAYABLE, "Vivo oficial de YouTube reproducido en el dispositivo")
                }
            }
        }
    }

    /** Error del reproductor de YouTube (códigos de la IFrame API; -1 = sin respuesta). */
    fun onYouTubeError(code: Int) {
        val channel = _channel.value ?: return
        if (_youtube.value == null) return
        youtubeTimeout?.cancel()
        if (urlIndex + 1 < urlsOf(channel).size) {
            urlIndex++
            retry.reset()
            load(channel)
            return
        }
        _youtube.value = null
        val info = youTubeError(code)
        _state.value = PlayerUiState.Error(info)
        viewModelScope.launch { graph.catalog.reportPlayback(channel.key, info.status, info.message) }
    }

    fun retryNow() {
        _channel.value?.let { play(it) }
    }

    fun zap(delta: Int) {
        val current = _channel.value ?: return
        val nextKey = queue.neighbor(current.key, delta) ?: return
        viewModelScope.launch { graph.catalog.channel(nextKey)?.let { play(it) } }
    }

    fun tuneNumber(number: Int, onNotFound: () -> Unit) {
        viewModelScope.launch {
            val ch = graph.catalog.channelByNumber(number)
            if (ch != null) play(ch) else onNotFound()
        }
    }

    fun toggleFavorite(onResult: (Boolean) -> Unit) {
        val ch = _channel.value ?: return
        viewModelScope.launch { onResult(graph.favorites.toggle(ch.key)) }
    }

    fun togglePause() {
        if (_youtube.value != null) {
            _youtubePaused.value = !_youtubePaused.value
        } else {
            player.playWhenReady = !player.playWhenReady
        }
    }

    private fun refreshQualities(tracks: Tracks) {
        val options = ArrayList<QualityOption>()
        tracks.groups.forEachIndexed { g, group ->
            if (group.type != C.TRACK_TYPE_VIDEO) return@forEachIndexed
            for (t in 0 until group.length) {
                if (!group.isTrackSupported(t)) continue
                val f = group.getTrackFormat(t)
                val label = buildString {
                    append(if (f.height > 0) "${f.height}p" else "Variante ${t + 1}")
                    if (f.bitrate > 0) append(" · ${"%.1f".format(f.bitrate / 1_000_000f)} Mbps")
                }
                options += QualityOption(label, g, t, f.height, group.isTrackSelected(t))
            }
        }
        _qualities.value = options.distinctBy { it.height to it.label }.sortedByDescending { it.height }
    }

    fun selectQuality(option: QualityOption?) {
        val params = player.trackSelectionParameters.buildUpon()
        if (option == null) {
            params.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        } else {
            val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
            params.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        }
        player.trackSelectionParameters = params.build()
    }

    fun isAutoQuality(): Boolean =
        player.trackSelectionParameters.overrides.keys.none { it.type == C.TRACK_TYPE_VIDEO }

    suspend fun upcoming(channels: List<Channel>) = graph.epg.upcomingFor(channels)

    private fun tickingNowNext(ch: Channel): Flow<NowNext> = flow {
        while (true) {
            emit(graph.epg.nowNext(ch)) // se reevalúa cada minuto para avanzar de programa
            delay(60_000)
        }
    }

    override fun onCleared() {
        retryJob?.cancel()
        youtubeTimeout?.cancel()
        player.removeListener(listener)
        player.release()
    }

    companion object {
        private const val YOUTUBE_TIMEOUT_MS = 30_000L

        fun youTubeError(code: Int): PlaybackErrorInfo = when (code) {
            100 -> PlaybackErrorInfo(ChannelStatus.UNREACHABLE, "Sin transmisión en vivo",
                "El canal no está transmitiendo en vivo en YouTube en este momento.", retryable = false)
            101, 150 -> PlaybackErrorInfo(ChannelStatus.UNSUPPORTED, "Sólo disponible en YouTube",
                "El canal no permite ver su vivo fuera de YouTube. Podés abrirlo en la app de YouTube.", retryable = false)
            -1 -> PlaybackErrorInfo(ChannelStatus.UNREACHABLE, "YouTube no respondió",
                "No se pudo iniciar el vivo oficial de YouTube. Revisá tu conexión o abrilo en la app de YouTube.", retryable = false)
            else -> PlaybackErrorInfo(ChannelStatus.UNREACHABLE, "No se pudo reproducir",
                "El reproductor de YouTube informó un error ($code). Podés abrirlo en la app de YouTube.", retryable = false)
        }

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as KbApplication
                PlayerViewModel(app, app.dataGraph, app.playbackQueue)
            }
        }
    }
}
