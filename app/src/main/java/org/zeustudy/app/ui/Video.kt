package org.zeustudy.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.zeustudy.app.data.Video

fun isOnline(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

fun openInYouTube(context: Context, id: String) {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/**
 * The official YouTube IFrame player inside a WebView. Only the player page is allowed to load; any link the
 * player opens goes to the YouTube app instead. [onPlaying] reports play/pause so study time counts only while playing.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayer(video: Video, hindi: Boolean, onPlaying: (Boolean) -> Unit, onError: () -> Unit) {
    val context = LocalContext.current
    val main = remember { Handler(Looper.getMainLooper()) }
    var web by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(video.id) {
        onDispose { onPlaying(false); web?.apply { loadUrl("about:blank"); destroy() }; web = null }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
        AndroidView(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f), factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                setBackgroundColor(android.graphics.Color.BLACK)
                addJavascriptInterface(object {
                    @JavascriptInterface fun state(s: Int) { main.post { onPlaying(s == 1) } }
                    @JavascriptInterface fun error(code: Int) { main.post { onPlaying(false); onError() } }
                }, "Zeu")
                if (org.zeustudy.app.BuildConfig.DEBUG) {
                    WebView.setWebContentsDebuggingEnabled(true)
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                            android.util.Log.d("ZeuPlayer", "${m.messageLevel()} ${m.message()} @${m.sourceId()}:${m.lineNumber()}"); return true
                        }
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                        if (org.zeustudy.app.BuildConfig.DEBUG) android.util.Log.d("ZeuPlayer", "load error ${error.errorCode} ${error.description} ${request.url}")
                    }
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (request.isForMainFrame) { openInYouTube(context, video.id); return true }
                        return false
                    }
                }
                // A fixed https origin is required by the player; the page itself is generated here, never fetched.
                val html = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                    <style>html,body{margin:0;height:100%;background:#000}#p{position:absolute;inset:0}</style></head><body><div id="p"></div>
                    <script src="https://www.youtube.com/iframe_api"></script><script>
                    // Percentage heights resolve to 0 inside this WebView, which left the player invisible. Size it in pixels.
                    function fit(){var f=document.querySelector('iframe');if(!f)return;
                      [['position','fixed'],['top','0'],['left','0'],['border','0'],['width',innerWidth+'px'],['height',innerHeight+'px']]
                        .forEach(function(p){f.style.setProperty(p[0],p[1],'important')});}
                    addEventListener('resize',fit);
                    function onYouTubeIframeAPIReady(){new YT.Player('p',{width:'100%',height:'100%',videoId:'${video.id}',
                      host:'https://www.youtube-nocookie.com',playerVars:{playsinline:1,rel:0,hl:'${if (hindi) "hi" else "en"}',
                      origin:'https://app.zeustudy.org'},events:{onReady:fit,onStateChange:function(e){Zeu.state(e.data)},onError:function(e){Zeu.error(e.data)}}});fit();}
                    </script></body></html>"""
                loadDataWithBaseURL("https://app.zeustudy.org/", html, "text/html", "utf-8", null)
                web = this
            }
        })
    }
}

