package dev.wikihub

import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private fun attr(value: String): String =
    value
        .replace("&", "&amp;")
        .replace("\"", "&quot;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

@Composable
fun MediaViewerDialog(
    item: MediaItem,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val configuration = LocalConfiguration.current
        val width = configuration.screenWidthDp
        val height = configuration.screenHeightDp
        val body =
            when (item.type) {
                "video" -> """<video src="${attr(item.url)}" controls controlsList="nofullscreen" autoplay playsinline></video>"""
                "audio" -> """<audio src="${attr(item.url)}" controls autoplay></audio>"""
                else -> """<img src="${attr(item.url)}" alt="${attr(item.title)}">"""
            }
        BackHandler(onBack = onDismiss)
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
                    }
                },
            )
            IconButton(
                onClick = onDismiss,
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
