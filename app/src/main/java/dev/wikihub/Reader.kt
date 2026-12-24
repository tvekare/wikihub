package dev.wikihub

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val VIDEO_SOURCE_JS =
    """
(function () {
  var fe = document.fullscreenElement || document.webkitCurrentFullScreenElement;
  var v = fe && fe.tagName === 'VIDEO' ? fe : (fe ? fe.querySelector('video') : null);
  if (!v) {
    var all = document.querySelectorAll('video');
    for (var i = 0; i < all.length; i++) {
      if (all[i].webkitDisplayingFullscreen) { v = all[i]; break; }
    }
  }
  if (!v) v = document.querySelector('video');
  if (!v) return '';
  function usable(u) {
    return !!u && u.indexOf('blob:') !== 0 && !/\.(mpd|m3u8)(\?|$)/i.test(u);
  }
  var sources = Array.prototype.slice.call(v.querySelectorAll('source'));
  function score(s) {
    var type = s.type || '';
    var src = s.src || '';
    var supported = /video\/(webm|mp4)/i.test(type) || /\.(webm|mp4)(\?|$)/i.test(src);
    if (!supported) return 1e9;
    var w = parseInt(s.getAttribute('data-width') || '0', 10);
    return Math.abs(w - 720);
  }
  var candidates = sources.filter(function (s) { return usable(s.src) && score(s) < 1e9; });
  if (!candidates.length) {
    candidates = sources.filter(function (s) { return usable(s.src); });
  }
  candidates.sort(function (a, b) { return score(a) - score(b); });
  var url = candidates.length ? candidates[0].src : '';
  if (!url) {
    var cur = v.currentSrc || v.src || '';
    url = usable(cur) ? cur : '';
  }
  if (!url) return '';
  try { v.pause(); } catch (e) {}
  window.__wikihubLastVideo = v;
  return JSON.stringify({ url: url, time: v.currentTime || 0 });
})()
    """

class MediaBridge(
    private val view: WikiWebView,
) {
    @JavascriptInterface
    fun open(
        type: String,
        url: String,
        title: String,
        time: Double,
        syncInline: Boolean,
    ) {
        view.post { view.onMedia?.invoke(type, url, title, time, syncInline) }
    }
}

class WikiWebView(
    context: Context,
) : WebView(context) {
    var onNavigate: ((String) -> Boolean)? = null
    var onLinkLongPress: ((String) -> Unit)? = null
    var onRendered: (() -> Unit)? = null
    var onMedia: ((String, String, String, Double, Boolean) -> Unit)? = null
    var onShowFullscreen: ((View, WebChromeClient.CustomViewCallback) -> Unit)? = null
    var onHideFullscreen: (() -> Unit)? = null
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

    data class Ready(
        val page: Wiki.Page,
    ) : PageState
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ReaderScreen(
    tab: Tab,
    fontSize: Int,
    onNavigate: (Target) -> Unit,
    onOpenExternal: (String) -> Unit,
    onLongPressLink: (String) -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    loadPage: (Service, String?, String) -> Wiki.Page? = { service, language, title ->
        Wiki.page(service, language, title)
    },
    resumeVideo: VideoResume? = null,
    onResumeApplied: () -> Unit = {},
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
    var rendered by remember(tab.id, service, language, title) { mutableStateOf(false) }
    var readerWebView by remember { mutableStateOf<WikiWebView?>(null) }
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var scrollBeforeFullscreen by remember { mutableStateOf(0) }

    LaunchedEffect(resumeVideo) {
        val resume = resumeVideo ?: return@LaunchedEffect
        val webView = readerWebView
        if (webView != null) {
            val time = resume.time.coerceAtLeast(0.0)
            val play = resume.playing
            webView.evaluateJavascript(
                """
(function () {
  var v = window.__wikihubLastVideo || document.querySelector('.mw-parser-output video');
  if (!v) return;
  var target = $time;
  var done = false;
  function finish() {
    if (done) return;
    done = true;
    if (${if (play) "true" else "false"}) {
      var p = v.play();
      if (p && p.catch) p.catch(function () {});
    } else {
      try { v.pause(); } catch (e) {}
    }
  }
  function applyTime() {
    try { v.currentTime = target; } catch (e) {}
    if (v.seeking) {
      v.addEventListener('seeked', finish, { once: true });
      setTimeout(finish, 400);
    } else {
      finish();
    }
  }
  try {
    if (v.readyState >= 1) applyTime();
    else v.addEventListener('loadedmetadata', applyTime, { once: true });
  } catch (e) {
    finish();
  }
})()
                """.trimIndent(),
                null,
            )
        }
        onResumeApplied()
    }

    LaunchedEffect(tab.id, service, language, title) {
        state = PageState.Loading
        val page = withContext(Dispatchers.IO) { loadPage(service, language, title) }
        state = if (page != null) PageState.Ready(page) else PageState.Missing
    }

    val page = (state as? PageState.Ready)?.page
    val showSpinner = state is PageState.Loading || (page != null && !rendered)
    val spinnerAlpha by animateFloatAsState(
        targetValue = if (showSpinner) 1f else 0f,
        animationSpec = tween(200),
        label = "readerSpinner",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (page != null && rendered) 1f else 0f,
        animationSpec = tween(260),
        label = "readerContent",
    )

    Box(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        if (page != null) {
            val html = remember(page.html, colors, page.media) { ReaderHtml.build(page.html, colors, page.media) }
            val baseUrl = "https://${service.host(language)}/wiki/"
            AndroidView(
                modifier = Modifier.fillMaxSize().alpha(contentAlpha),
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
                        addJavascriptInterface(MediaBridge(this), "WikiHubMedia")
                        val sheetView = this
                        webChromeClient =
                            object : WebChromeClient() {
                                override fun onShowCustomView(
                                    view: View?,
                                    callback: CustomViewCallback?,
                                ) {
                                    if (view != null && callback != null) {
                                        sheetView.onShowFullscreen?.invoke(view, callback)
                                    } else {
                                        callback?.onCustomViewHidden()
                                    }
                                }

                                override fun onHideCustomView() {
                                    sheetView.onHideFullscreen?.invoke()
                                }
                            }
                        webViewClient =
                            object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val url = request.url.toString()
                                    return (view as WikiWebView).onNavigate?.invoke(url) ?: false
                                }

                                override fun onPageFinished(
                                    view: WebView,
                                    url: String,
                                ) {
                                    view.post { (view as WikiWebView).onRendered?.invoke() }
                                }
                            }
                    }
                },
                update = { webView ->
                    readerWebView = webView
                    webView.setBackgroundColor(colors.background.toArgb())
                    webView.settings.textZoom = (fontSize * 100f / 16f).roundToInt()
                    webView.onLinkLongPress = onLongPressLink
                    webView.onMedia = { type, url, title, time, syncInline ->
                        onOpenMedia(MediaItem(type, url, title, time, syncInline))
                    }
                    webView.onShowFullscreen = { view, callback ->
                        scrollBeforeFullscreen = webView.scrollY
                        fullscreenView = view
                        fullscreenCallback = callback
                    }
                    webView.onHideFullscreen = {
                        fullscreenView = null
                        fullscreenCallback = null
                        webView.postDelayed({ webView.scrollTo(0, scrollBeforeFullscreen) }, 200)
                    }
                    webView.onRendered = { rendered = true }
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

        if (spinnerAlpha > 0.001f) {
            Box(
                modifier = Modifier.fillMaxSize().alpha(spinnerAlpha),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator(
                    modifier = Modifier.size(40.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        AnimatedVisibility(
            visible = state is PageState.Missing,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No page",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    val customView = fullscreenView
    if (customView != null) {
        FullscreenVideoView(
            view = customView,
            onExit = {
                val callback = fullscreenCallback
                fullscreenView = null
                fullscreenCallback = null
                callback?.onCustomViewHidden()
                readerWebView?.postDelayed({ readerWebView?.scrollTo(0, scrollBeforeFullscreen) }, 200)
            },
        )
    }
}
