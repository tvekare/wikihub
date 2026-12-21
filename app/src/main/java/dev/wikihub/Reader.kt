package dev.wikihub

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class WikiWebView(context: Context) : WebView(context) {
    var onNavigate: ((String) -> Boolean)? = null
    var onLinkLongPress: ((String) -> Unit)? = null
    var loadedKey: String? = null

    private fun linkAtPress(): String? {
        val result = hitTestResult
        return when (result.type) {
            HitTestResult.SRC_ANCHOR_TYPE, HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> result.extra
            else -> null
        }
    }

    fun attachLongPress() {
        setOnLongClickListener {
            val url = linkAtPress()
            if (!url.isNullOrBlank()) {
                onLinkLongPress?.invoke(url)
                true
            } else {
                false
            }
        }
    }

    override fun performLongClick(): Boolean {
        val url = linkAtPress()
        if (!url.isNullOrBlank()) {
            onLinkLongPress?.invoke(url)
            return true
        }
        return super.performLongClick()
    }
}

private sealed interface PageState {
    data object Loading : PageState

    data object Missing : PageState

    data class Ready(val page: Wiki.Page) : PageState
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ReaderScreen(
    tab: Tab,
    fontSize: Int,
    onNavigate: (Target) -> Unit,
    onOpenExternal: (String) -> Unit,
    onLongPressLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = tab.title.orEmpty()
    val service = tab.service
    val language = tab.language
    val scheme = MaterialTheme.colorScheme
    val colors =
        ReaderColors(
            background = scheme.background,
            foreground = scheme.onBackground,
            muted = scheme.onSurfaceVariant,
            link = scheme.primary,
            border = scheme.outlineVariant,
            surface = scheme.surfaceContainerLow,
            surfaceHigh = scheme.surfaceContainerHigh,
            surfaceLowest = scheme.surfaceContainerLowest,
        )
    var state by remember(tab.id, service, language, title) { mutableStateOf<PageState>(PageState.Loading) }

    LaunchedEffect(tab.id, service, language, title) {
        state = PageState.Loading
        val page = withContext(Dispatchers.IO) { Wiki.page(service, language, title) }
        state = if (page != null) PageState.Ready(page) else PageState.Missing
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val current = state) {
            PageState.Loading -> Unit
            PageState.Missing ->
                Text(
                    "No page",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            is PageState.Ready -> {
                val html = remember(current.page.html, colors) { ReaderHtml.build(current.page.html, colors) }
                val baseUrl = "https://${service.host(language)}/wiki/"
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WikiWebView(context).apply {
                            setBackgroundColor(colors.background.toArgb())
                            overScrollMode = View.OVER_SCROLL_NEVER
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = false
                            settings.setSupportZoom(false)
                            settings.builtInZoomControls = false
                            settings.displayZoomControls = false
                            settings.loadsImagesAutomatically = true
                            settings.mediaPlaybackRequiresUserGesture = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            attachLongPress()
                            webViewClient =
                                object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest,
                                    ): Boolean {
                                        val url = request.url.toString()
                                        return (view as WikiWebView).onNavigate?.invoke(url) ?: false
                                    }
                                }
                        }
                    },
                    update = { webView ->
                        webView.setBackgroundColor(colors.background.toArgb())
                        webView.settings.textZoom = (fontSize * 100f / 16f).roundToInt()
                        webView.onLinkLongPress = onLongPressLink
                        webView.onNavigate = { url ->
                            val target = WikiUrls.parse(url, service, language)
                            if (target != null) {
                                val fragmentOnly =
                                    url.contains("#") &&
                                        target.service == service &&
                                        target.language == language &&
                                        target.title == title
                                if (fragmentOnly) {
                                    false
                                } else {
                                    onNavigate(target)
                                    true
                                }
                            } else {
                                val scheme = Uri.parse(url).scheme
                                if (scheme == "http" || scheme == "https") {
                                    onOpenExternal(url)
                                }
                                true
                            }
                        }
                        val key = baseUrl + "\n" + html
                        if (webView.loadedKey != key) {
                            webView.loadedKey = key
                            webView.loadDataWithBaseURL(baseUrl, html, "text/html", "utf-8", null)
                        }
                    },
                )
            }
        }
    }
}
