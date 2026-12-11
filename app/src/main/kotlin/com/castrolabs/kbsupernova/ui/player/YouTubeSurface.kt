package com.castrolabs.kbsupernova.ui.player

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import com.castrolabs.kbsupernova.BuildConfig
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.YouTubeSource

/**
 * Muestra el vivo oficial de un canal con el reproductor insertado de YouTube (IFrame API).
 * No se extrae ni se descarga el video: YouTube sirve la transmisión, su publicidad y sus
 * controles de derechos. El estado se informa por un puente JavaScript mínimo.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeSurface(
    live: YouTubeLive,
    paused: Boolean,
    onPlaying: () -> Unit,
    onError: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playing by rememberUpdatedState(onPlaying)
    val failed by rememberUpdatedState(onError)
    Box(modifier.testTag("youtube-surface")) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    keepScreenOn = true
                    // Las teclas del control remoto las maneja la app (cambiar de canal, grilla…).
                    isFocusable = false
                    isFocusableInTouchMode = false
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        // Los enlaces que el reproductor quiera abrir van a la app/navegador, no a esta vista.
                        override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                            if (!request.isForMainFrame) return false
                            openExternal(view.context, request.url.toString())
                            return true
                        }
                    }
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onState(state: Int) {
                                if (state == 1) post { playing() }
                            }

                            @JavascriptInterface
                            fun onError(code: Int) {
                                post { failed(code) }
                            }
                        },
                        "KbBridge",
                    )
                }
            },
            update = { view ->
                if (view.tag != live) {
                    view.tag = live
                    view.loadDataWithBaseURL(ORIGIN + "/", embedHtml(live.channelId), "text/html", "utf-8", null)
                }
                view.evaluateJavascript(if (paused) "kbPause()" else "kbPlay()", null)
            },
            onRelease = { view ->
                view.stopLoading()
                view.loadUrl("about:blank")
                view.destroy()
            },
            modifier = Modifier.fillMaxSize(),
        )
        // Capa transparente: los toques llegan a la app (mostrar barra/grilla) y no al reproductor.
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
    }
}

/** Origen declarado ante YouTube: identifica a la app (requisito de la API de inserción). */
private val ORIGIN = "https://" + BuildConfig.APPLICATION_ID

internal fun embedHtml(channelId: String): String {
    val src = "https://www.youtube.com/embed/live_stream?channel=$channelId" +
        "&autoplay=1&playsinline=1&enablejsapi=1&rel=0&iv_load_policy=3&fs=0&controls=0&origin=" + Uri.encode(ORIGIN)
    return """
<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}iframe{position:absolute;inset:0;width:100%;height:100%;border:0}</style>
</head><body>
<iframe id="yt" src="$src" allow="autoplay; encrypted-media; picture-in-picture" referrerpolicy="strict-origin-when-cross-origin"></iframe>
<script>
var kbPlayer=null, kbWantPause=false;
function kbPlay(){kbWantPause=false; if(kbPlayer&&kbPlayer.playVideo) kbPlayer.playVideo();}
function kbPause(){kbWantPause=true; if(kbPlayer&&kbPlayer.pauseVideo) kbPlayer.pauseVideo();}
function onYouTubeIframeAPIReady(){
  kbPlayer=new YT.Player('yt',{events:{
    onReady:function(e){ if(!kbWantPause) e.target.playVideo(); },
    onStateChange:function(e){ KbBridge.onState(e.data); },
    onError:function(e){ KbBridge.onError(e.data); }
  }});
}
</script>
<script src="https://www.youtube.com/iframe_api"></script>
</body></html>
""".trimIndent()
}

/** Canal de YouTube oficial del canal, si alguna de sus señales es un vivo de YouTube. */
fun Channel.youTubeChannelId(): String? =
    (listOf(streamUrl) + alternateUrls).firstNotNullOfOrNull { YouTubeSource.channelId(it) }

fun openExternal(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // Sin app ni navegador para abrirlo (algunos televisores): no se hace nada.
    }
}
