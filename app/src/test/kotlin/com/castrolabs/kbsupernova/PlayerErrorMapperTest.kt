package com.castrolabs.kbsupernova

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.ui.player.PlayerErrorMapper
import com.castrolabs.kbsupernova.ui.player.RetryPolicy
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlayerErrorMapperTest {

    private fun httpError(code: Int): PlaybackException {
        val cause = HttpDataSource.InvalidResponseCodeException(
            code, "msg", null, emptyMap(), DataSpec.Builder().setUri("https://x.example/a.m3u8").build(), ByteArray(0),
        )
        return PlaybackException("http", cause, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
    }

    @Test
    fun httpStatusesMapToDiagnosticStates() {
        assertThat(PlayerErrorMapper.map(httpError(401)).status).isEqualTo(ChannelStatus.AUTH_REQUIRED)
        assertThat(PlayerErrorMapper.map(httpError(403)).status).isEqualTo(ChannelStatus.AUTH_REQUIRED)
        assertThat(PlayerErrorMapper.map(httpError(451)).status).isEqualTo(ChannelStatus.GEO_BLOCKED)
        val notFound = PlayerErrorMapper.map(httpError(404))
        assertThat(notFound.status).isEqualTo(ChannelStatus.UNREACHABLE)
        assertThat(notFound.retryable).isFalse()
        assertThat(PlayerErrorMapper.map(httpError(503)).retryable).isTrue()
    }

    @Test
    fun networkErrorsAreRetryableAndDecoderErrorsAreNot() {
        val net = PlayerErrorMapper.fromErrorCode(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
        assertThat(net.retryable).isTrue()
        assertThat(net.status).isEqualTo(ChannelStatus.UNREACHABLE)
        val codec = PlayerErrorMapper.fromErrorCode(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)
        assertThat(codec.retryable).isFalse()
        assertThat(codec.status).isEqualTo(ChannelStatus.UNSUPPORTED)
        val drm = PlayerErrorMapper.fromErrorCode(PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED)
        assertThat(drm.status).isEqualTo(ChannelStatus.UNSUPPORTED)
        assertThat(drm.title).contains("protegido")
    }

    @Test
    fun messagesAreUserFriendlySpanish() {
        val info = PlayerErrorMapper.map(httpError(451))
        assertThat(info.title).isEqualTo("No disponible en tu región")
        assertThat(info.message).contains("ubicación")
    }

    @Test
    fun retryPolicyIsLimitedWithBackoff() {
        val p = RetryPolicy(maxRetries = 3, baseDelayMillis = 1_000)
        assertThat(listOf(p.next(), p.next(), p.next(), p.next())).containsExactly(1_000L, 2_000L, 4_000L, null).inOrder()
        p.reset()
        assertThat(p.next()).isEqualTo(1_000L)
    }

    @Test
    fun playbackQueueWrapsAround() {
        val q = PlaybackQueue().apply { set(listOf("a", "b", "c")) }
        assertThat(q.neighbor("a", -1)).isEqualTo("c")
        assertThat(q.neighbor("c", 1)).isEqualTo("a")
        assertThat(q.neighbor("zz", 1)).isEqualTo("a")
        assertThat(PlaybackQueue().neighbor("a", 1)).isNull()
    }
}
