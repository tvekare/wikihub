package dev.wikihub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val INITIAL_RESULTS_PER_SOURCE = 8
private const val FILTER_FILL_RESULTS = 20

private data class CachedSearch(
    val byService: Map<Service, List<Wiki.Result>>,
    val cursors: Map<Service, Int?>,
)

private object SearchCache {
    private val entries =
        object : LinkedHashMap<String, CachedSearch>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedSearch>?): Boolean = size > 16
        }

    @Synchronized
    fun get(key: String): CachedSearch? = entries[key]

    @Synchronized
    fun put(
        key: String,
        value: CachedSearch,
    ) {
        entries[key] = value
    }
}

@Composable
fun SearchScreen(
    tab: Tab,
    fontScale: Float,
    homeItems: List<Target>,
    onMenu: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterChange: (Service?) -> Unit,
    onLanguageChange: (String) -> Unit,
    onOpen: (Wiki.Result) -> Unit,
    onOpenHome: (Target) -> Unit,
) {
    val language = tab.language ?: "en"
    val query = tab.query
    val initialKey = "$language|$query"
    val initialCache = remember(tab.id) { SearchCache.get(initialKey) }
    var byService by remember(tab.id) {
        mutableStateOf(initialCache?.byService ?: emptyMap<Service, List<Wiki.Result>>())
    }
    var cursors by remember(tab.id) {
        mutableStateOf(initialCache?.cursors ?: emptyMap<Service, Int?>())
    }
    var loading by remember(tab.id) { mutableStateOf(false) }
    var loadingMore by remember(tab.id) { mutableStateOf(false) }
    var focused by remember(tab.id) { mutableStateOf(false) }
    var request by remember(tab.id, query, language) { mutableStateOf(0) }
    var failedServices by remember(tab.id, query, language) { mutableStateOf<Set<Service>>(emptySet()) }
    var failureCount by remember(tab.id, query, language) { mutableStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(tab.id, query, language, request) {
        val key = "$language|$query"
        if (query.isBlank()) {
            byService = emptyMap()
            cursors = emptyMap()
            failedServices = emptySet()
            failureCount = 0
            loading = false
            loadingMore = false
            return@LaunchedEffect
        }
        if (request == 0) {
            loadingMore = false
            val cached = SearchCache.get(key)
            if (cached != null) {
                byService = cached.byService
                cursors = cached.cursors
                failedServices = emptySet()
                failureCount = 0
                loading = false
                return@LaunchedEffect
            }
            byService = emptyMap()
            cursors = emptyMap()
            failedServices = emptySet()
            failureCount = 0
            loading = true
            if (listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
            delay(300)
            coroutineScope {
                Service.entries.forEach { service ->
                    launch {
                        val batch =
                            Wiki.searchPage(
                                query = query,
                                language = language,
                                offsets = mapOf(service to 0),
                                services = listOf(service),
                                limit = INITIAL_RESULTS_PER_SOURCE,
                            )
                        val page = batch[service] ?: return@launch
                        if (page.failed) {
                            failedServices = failedServices + service
                            cursors = cursors + (service to 0)
                        } else {
                            byService = byService + (service to page.results)
                            cursors = cursors + (service to page.nextOffset)
                            failedServices = failedServices - service
                        }
                    }
                }
            }
            if (failedServices.isEmpty()) {
                SearchCache.put(key, CachedSearch(byService, cursors))
            }
            loading = false
        } else {
            val filter = tab.filter
            val services = if (filter == null) Service.entries else listOf(filter)
            val offsets = services.mapNotNull { s -> cursors[s]?.let { s to it } }.toMap()
            if (offsets.isEmpty()) {
                loadingMore = false
                return@LaunchedEffect
            }
            val batch = Wiki.searchPage(query, language, offsets, offsets.keys.toList())
            val updated = byService.toMutableMap()
            val updatedCursors = cursors.toMutableMap()
            val failedNow = LinkedHashSet<Service>()
            for ((service, page) in batch) {
                if (page.failed) {
                    failedNow.add(service)
                } else {
                    updated[service] =
                        (updated[service].orEmpty() + page.results)
                            .distinctBy { Triple(it.service, it.language, it.title) }
                    updatedCursors[service] = page.nextOffset
                }
            }
            byService = updated
            cursors = updatedCursors
            if (failedNow.isEmpty()) {
                failedServices = emptySet()
                failureCount = 0
                SearchCache.put(key, CachedSearch(byService, cursors))
            } else {
                failureCount += 1
                failedServices = failedNow
            }
            loadingMore = false
        }
    }

    val results =
        remember(byService) {
            Wiki.interleave(byService.mapValues { Wiki.ResultPage(it.value, null) })
        }
    val filtered =
        remember(results, tab.filter) {
            if (tab.filter == null) results else results.filter { it.service == tab.filter }
        }
    val hasMore =
        remember(cursors, tab.filter) {
            val filter = tab.filter
            if (filter == null) Service.entries.any { cursors[it] != null } else cursors[filter] != null
        }

    LaunchedEffect(tab.id, query, tab.filter) {
        if (listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
    }

    LaunchedEffect(tab.filter) {
        failedServices = emptySet()
        failureCount = 0
    }

    // When a source is selected right after a search, top it up to a full page
    // so the filtered view isn't left with only the few streamed results.
    LaunchedEffect(tab.filter, loading, loadingMore, query, language, filtered.size, failedServices) {
        val filter = tab.filter ?: return@LaunchedEffect
        if (
            query.isNotBlank() &&
            !loading &&
            !loadingMore &&
            filtered.size < FILTER_FILL_RESULTS &&
            cursors[filter] != null &&
            filter !in failedServices
        ) {
            loadingMore = true
            request += 1
        }
    }

    // Retry failed pages with a short backoff instead of clearing the cursor
    // and stopping at the few results that did arrive.
    LaunchedEffect(failedServices, failureCount, tab.filter) {
        if (failedServices.isEmpty() || failureCount > 3) return@LaunchedEffect
        delay((1000L * failureCount).coerceAtMost(5000L))
        if (query.isBlank()) return@LaunchedEffect
        if (!loading && !loadingMore) {
            val filter = tab.filter
            val services = if (filter == null) Service.entries else listOf(filter)
            if (services.any { it in failedServices && cursors[it] != null }) {
                loadingMore = true
                request += 1
            }
        }
        failedServices = emptySet()
    }

    LaunchedEffect(listState, hasMore, loading, loadingMore, query, filtered.size, failedServices) {
        if (query.isBlank()) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to info.totalItemsCount
        }.distinctUntilChanged().collect { (lastVisible, total) ->
            if (hasMore && !loading && !loadingMore && total > 0 && lastVisible >= total - 5) {
                val filter = tab.filter
                val services = if (filter == null) Service.entries else listOf(filter)
                if (services.any { cursors[it] != null && it !in failedServices }) {
                    loadingMore = true
                    request += 1
                }
            }
        }
    }

    val showFilters = focused || query.isNotBlank()
    val loadingAlpha by animateFloatAsState(
        targetValue = if (loading) 1f else 0f,
        animationSpec = tween(160),
        label = "searchLoadingAlpha",
    )
    val moreAlpha by animateFloatAsState(
        targetValue = if (loadingMore) 1f else 0f,
        animationSpec = tween(180),
        label = "searchMoreAlpha",
    )

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 132.dp),
        ) {
            if (query.isBlank()) {
                items(homeItems, key = { "home|${it.service.name}|${it.language}|${it.title}" }) { target ->
                    ResultRow(
                        result = Wiki.Result(target.service, target.language, target.title, "", null),
                        fontScale = fontScale,
                        onClick = { onOpenHome(target) },
                        modifier = Modifier.animateItem(),
                    )
                }
            } else {
                items(filtered, key = { "${it.service.name}|${it.language}|${it.title}" }) { result ->
                    ResultRow(
                        result = result,
                        fontScale = fontScale,
                        onClick = { onOpen(result) },
                        modifier = Modifier.animateItem(),
                    )
                }
                item(key = "search_footer") {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (moreAlpha > 0.001f) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp).alpha(moreAlpha),
                                strokeWidth = 2.dp,
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                    .background(MaterialTheme.colorScheme.background),
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (loadingAlpha > 0.001f) {
                    LinearWavyProgressIndicator(
                        modifier = Modifier.fillMaxWidth().alpha(loadingAlpha),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Transparent,
                    )
                }
            }
            AnimatedVisibility(
                visible = showFilters,
                enter = fadeIn(tween(180)) + expandVertically(tween(220), expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(140)) + shrinkVertically(tween(180), shrinkTowards = Alignment.Bottom),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterPill(
                        label = "All",
                        selected = tab.filter == null,
                        onClick = { onFilterChange(null) },
                    )
                    for (service in Service.entries) {
                        FilterPill(
                            label = service.label,
                            selected = tab.filter == service,
                            onClick = { onFilterChange(service) },
                        )
                    }
                }
            }
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MenuButton(onMenu)
                Surface(
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                            if (query.isEmpty()) {
                                Text(
                                    "Search",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                textStyle =
                                    MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { focused = it.isFocused },
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Clear",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                LanguageButton(code = language, onPick = onLanguageChange)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    ToggleButton(
        checked = selected,
        onCheckedChange = { onClick() },
        colors =
            ToggleButtonDefaults.colors(
                checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ResultRow(
    result: Wiki.Result,
    fontScale: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(url = result.thumbnail, size = 60.dp)
        if (!result.thumbnail.isNullOrBlank()) Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    result.label,
                    modifier = Modifier.weight(1f),
                    style =
                        MaterialTheme.typography.bodyLarge.copy(
                            fontSize = (17f * fontScale).sp,
                            lineHeight = (22f * fontScale).sp,
                        ),
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Text(
                        result.service.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            if (result.snippet.isNotBlank()) {
                Text(
                    result.snippet,
                    style =
                        MaterialTheme.typography.bodyMedium.copy(
                            fontSize = (14f * fontScale).sp,
                            lineHeight = (19f * fontScale).sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
