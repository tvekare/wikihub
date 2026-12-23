package dev.wikihub

import android.view.View
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale

private fun attr(value: String): String =
    value
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

@Composable
fun FullscreenVideoView(
    view: View,
    onExit: () -> Unit,
) {
    BackHandler(onBack = onExit)
    Dialog(
        onDismissRequest = onExit,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        DisposableEffect(view) {
            onDispose { (view.parent as? ViewGroup)?.removeView(view) }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    FrameLayout(context).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        (view.parent as? ViewGroup)?.removeView(view)
                        addView(
                            view,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                },
            )
            IconButton(
                onClick = onExit,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape),
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Exit fullscreen",
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
fun MediaViewerDialog(
    item: MediaItem,
    onDismiss: (Double, Boolean) -> Unit,
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var closing by remember { mutableStateOf(false) }
    val finish: () -> Unit = {
        if (!closing) {
            closing = true
            val view = webViewRef
            if (item.type == "video" && item.syncInline && view != null) {
                view.evaluateJavascript(
                    "(function(){var v=document.querySelector('video');if(!v)return '';return JSON.stringify({t:v.currentTime||0,p:!!v.paused});})()",
                ) { raw ->
                    val json =
                        runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
                    val info = runCatching { JSONObject(json.orEmpty()) }.getOrNull()
                    val time = info?.optDouble("t", 0.0) ?: 0.0
                    val playing = !(info?.optBoolean("p", true) ?: true)
                    onDismiss(time, playing)
                }
            } else {
                onDismiss(0.0, false)
            }
        }
    }

    Dialog(
        onDismissRequest = finish,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val body =
            when (item.type) {
                "video" -> """<video src="${attr(item.url)}" controls controlsList="nofullscreen" autoplay playsinline></video>"""
                "audio" -> """<audio src="${attr(item.url)}" controls autoplay></audio>"""
                else -> """<img src="${attr(item.url)}" alt="${attr(item.title)}">"""
            }
        val configuration = LocalConfiguration.current
        val width = configuration.screenWidthDp
        val height = configuration.screenHeightDp
        val startTime =
            if (item.startTime.isFinite()) item.startTime.coerceAtLeast(0.0) else 0.0
        val startText = String.format(Locale.US, "%.3f", startTime)
        BackHandler(onBack = finish)
        val html =
            """
<!DOCTYPE html>
<html><head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0">
<style>
html, body {
  margin: 0; padding: 0; background: #000; overflow: hidden;
  width: ${width}px; height: ${height}px;
}
body { display: flex; align-items: center; justify-content: center; }
img {
  display: block; width: auto; height: auto; object-fit: contain;
  max-width: ${width}px; max-height: ${height}px;
}
video { width: ${width}px; height: ${height}px; object-fit: contain; background: #000; }
audio { width: ${(width - 48).coerceAtLeast(200)}px; }
</style>
</head><body>
$body
<script>
window.__fitMedia = function (w, h) {
  document.documentElement.style.width = w + 'px';
  document.documentElement.style.height = h + 'px';
  document.body.style.width = w + 'px';
  document.body.style.height = h + 'px';
  var img = document.querySelector('img');
  if (img) { img.style.maxWidth = w + 'px'; img.style.maxHeight = h + 'px'; }
  var video = document.querySelector('video');
  if (video) { video.style.width = w + 'px'; video.style.height = h + 'px'; }
  var audio = document.querySelector('audio');
  if (audio) { audio.style.width = Math.max(200, w - 48) + 'px'; }
};
(function () {
  window.__fitMedia($width, $height);
  var startTime = $startText;
  if (startTime > 0) {
    var v = document.querySelector('video');
    if (v) {
      var seek = function () {
        try { v.currentTime = startTime; } catch (e) {}
      };
      if (v.readyState >= 1) seek();
      else v.addEventListener('loadedmetadata', seek, { once: true });
    }
  }
})();
</script>
</body></html>
            """.trimIndent()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.loadsImagesAutomatically = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        webViewClient = WebViewClient()
                    }
                },
                update = { webView ->
                    webViewRef = webView
                    val key = item.type + "|" + item.url
                    if (webView.tag != key) {
                        webView.tag = key
                        webView.loadDataWithBaseURL(
                            "https://commons.wikimedia.org/",
                            html,
                            "text/html",
                            "utf-8",
                            null,
                        )
                    } else {
                        webView.evaluateJavascript(
                            "window.__fitMedia && window.__fitMedia($width, $height)",
                            null,
                        )
                    }
                },
            )
            IconButton(
                onClick = finish,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape),
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close",
                    tint = Color.White,
                )
            }
        }
    }
}
