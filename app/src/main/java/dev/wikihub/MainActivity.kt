package dev.wikihub

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Incoming(
    val text: String,
    val token: Long = System.nanoTime(),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private var incoming by mutableStateOf<Incoming?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = Store(this)
        handleIntent(intent)
        setContent {
            val dark = isSystemInDarkTheme()
            val colors =
                when {
                    Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(this)
                    Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(this)
                    dark -> DarkColors
                    else -> LightColors
                }
            MaterialExpressiveTheme(colorScheme = colors) {
                App(
                    store = store,
                    incoming = incoming,
                    onIncomingDone = { incoming = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val text = intent?.getStringExtra(EXTRA_TEXT)?.trim().orEmpty()
        if (text.isNotEmpty()) incoming = Incoming(text)
    }

    companion object {
        const val EXTRA_TEXT = "text"
    }
}

private val LightColors =
    lightColorScheme(
        primary = Color(0xFF3366CC),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE6FA),
        onPrimaryContainer = Color(0xFF0B2A55),
        secondary = Color(0xFF5C6B7F),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE4E9F1),
        onSecondaryContainer = Color(0xFF17212E),
        background = Color.White,
        onBackground = Color(0xFF202122),
        surface = Color.White,
        onSurface = Color(0xFF202122),
        surfaceVariant = Color(0xFFF1F3F6),
        onSurfaceVariant = Color(0xFF54595D),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF7F8FA),
        surfaceContainer = Color(0xFFF1F3F6),
        surfaceContainerHigh = Color(0xFFEAEDF1),
        surfaceContainerHighest = Color(0xFFE3E7EC),
        surfaceTint = Color(0xFF3366CC),
        outline = Color(0xFF8A919A),
        outlineVariant = Color(0xFFDDE1E6),
    )

private val DarkColors =
    darkColorScheme(
        primary = Color(0xFF8AB4F8),
        onPrimary = Color(0xFF0B2545),
        primaryContainer = Color(0xFF1E3A5F),
        onPrimaryContainer = Color(0xFFD6E4FF),
        secondary = Color(0xFF9EAFC4),
        onSecondary = Color(0xFF10202F),
        secondaryContainer = Color(0xFF263243),
        onSecondaryContainer = Color(0xFFD6E4FF),
        background = Color(0xFF101418),
        onBackground = Color(0xFFE6E8EB),
        surface = Color(0xFF101418),
        onSurface = Color(0xFFE6E8EB),
        surfaceVariant = Color(0xFF1A1F26),
        onSurfaceVariant = Color(0xFFB6BCC4),
        surfaceContainerLowest = Color(0xFF0B0E11),
        surfaceContainerLow = Color(0xFF14181D),
        surfaceContainer = Color(0xFF191E24),
        surfaceContainerHigh = Color(0xFF1F252C),
        surfaceContainerHighest = Color(0xFF262D35),
        surfaceTint = Color(0xFF8AB4F8),
        outline = Color(0xFF7A828C),
        outlineVariant = Color(0xFF2A2F36),
    )

@Composable
private fun App(
    store: Store,
    incoming: Incoming?,
    onIncomingDone: () -> Unit,
) {
    val context = LocalContext.current
    val pageHistory = remember { mutableStateMapOf<String, List<Target>>() }
    val tabHistory = remember { mutableStateListOf<String>() }

    LaunchedEffect(incoming) {
        val inc = incoming ?: return@LaunchedEffect
        tabHistory.add(store.activeId)
        store.add(
            store.freshTab(
                kind = TabKind.SEARCH,
                language = store.effectiveSearchLang(),
                query = inc.text,
            ),
        )
        onIncomingDone()
    }

    val active = store.tabs.firstOrNull { it.id == store.activeId } ?: store.tabs.first()
    var drawerOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    val openDrawer = { drawerOpen = true }
    val closeDrawer = { drawerOpen = false }

    val openPageTab: (Target) -> Unit = { target ->
        tabHistory.add(store.activeId)
        store.add(store.freshTab(TabKind.PAGE, target.service, target.language, target.title))
    }
    val navigateTab: (Tab, Target) -> Unit = { tab, target ->
        val current = Target(tab.service, tab.language, tab.title.orEmpty())
        if (current != target) {
            pageHistory[tab.id] = pageHistory[tab.id].orEmpty() + current
            store.update(
                tab.copy(
                    service = target.service,
                    language = target.language,
                    title = target.title,
                ),
            )
        }
    }
    val changeLanguage: (Tab, String) -> Unit = { tab, lang ->
        if (lang != tab.language) {
            val current = Target(tab.service, tab.language, tab.title.orEmpty())
            pageHistory[tab.id] = pageHistory[tab.id].orEmpty() + current
            store.update(tab.copy(language = lang))
        }
    }

    Box(Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            when (active.kind) {
                TabKind.SEARCH ->
                    SearchTab(
                        store = store,
                        tab = active,
                        onMenu = openDrawer,
                        onOpenPage = openPageTab,
                    )
                TabKind.PAGE ->
                    ReaderTab(
                        store = store,
                        tab = active,
                        onMenu = openDrawer,
                        onNavigate = { target -> navigateTab(active, target) },
                        onLanguageChange = { lang -> changeLanguage(active, lang) },
                        onNewTab = openPageTab,
                    )
            }
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            val scrimInteraction = remember { MutableInteractionSource() }
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                        .clickable(
                            interactionSource = scrimInteraction,
                            indication = null,
                        ) { closeDrawer() },
            )
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInHorizontally(tween(220), initialOffsetX = { -it }),
            exit = slideOutHorizontally(tween(180), targetOffsetX = { -it }),
            modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight(),
        ) {
            Surface(
                modifier = Modifier.fillMaxHeight().width(304.dp),
                shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                DrawerContent(
                    store = store,
                    activeId = store.activeId,
                    onSelect = { id ->
                        if (id != store.activeId) {
                            tabHistory.add(store.activeId)
                            store.activate(id)
                        }
                        closeDrawer()
                    },
                    onClose = { id ->
                        store.close(id)
                        pageHistory.remove(id)
                        tabHistory.removeAll { it == id }
                    },
                    onNew = {
                        tabHistory.add(store.activeId)
                        store.add(store.newSearchTab())
                        closeDrawer()
                    },
                    onSettings = {
                        settingsOpen = true
                        closeDrawer()
                    },
                )
            }
        }
    }

    val canGoBack =
        pageHistory[active.id].orEmpty().isNotEmpty() ||
            tabHistory.any { id -> store.tabs.any { it.id == id } }
    BackHandler(enabled = drawerOpen || canGoBack) {
        if (drawerOpen) {
            closeDrawer()
        } else {
            val stack = pageHistory[active.id].orEmpty()
            if (stack.isNotEmpty()) {
                val previous = stack.last()
                pageHistory[active.id] = stack.dropLast(1)
                store.update(
                    active.copy(
                        service = previous.service,
                        language = previous.language,
                        title = previous.title,
                    ),
                )
            } else {
                var target: String? = null
                while (tabHistory.isNotEmpty()) {
                    val id = tabHistory.removeAt(tabHistory.lastIndex)
                    if (id != store.activeId && store.tabs.any { it.id == id }) {
                        target = id
                        break
                    }
                }
                target?.let(store::activate)
            }
        }
    }

    if (settingsOpen) {
        SettingsDialog(store = store, onDismiss = { settingsOpen = false })
    }
}

@Composable
private fun SearchTab(
    store: Store,
    tab: Tab,
    onMenu: () -> Unit,
    onOpenPage: (Target) -> Unit,
) {
    val homeItems =
        if (store.homeList == HomeList.RECENTS) {
            store.recents
        } else {
            (store.bookmarks + store.offlinePages).distinctBy {
                Triple(it.service, it.language, it.title)
            }
        }
    SearchScreen(
        tab = tab,
        fontScale = store.fontSize / 17f,
        homeItems = homeItems,
        onMenu = onMenu,
        onQueryChange = { store.update(tab.copy(query = it)) },
        onFilterChange = { store.update(tab.copy(filter = it)) },
        onLanguageChange = { lang ->
            store.updateSearchLang(lang)
            store.update(tab.copy(language = lang))
        },
        onOpen = { result ->
            onOpenPage(Target(result.service, result.language, result.title))
        },
        onOpenHome = onOpenPage,
    )
}

@Composable
private fun ReaderTab(
    store: Store,
    tab: Tab,
    onMenu: () -> Unit,
    onNavigate: (Target) -> Unit,
    onLanguageChange: (String) -> Unit,
    onNewTab: (Target) -> Unit,
) {
    val context = LocalContext.current
    var linkTarget by remember(tab.id) { mutableStateOf<Target?>(null) }
    var externalLink by remember(tab.id) { mutableStateOf<String?>(null) }
    var mediaItem by remember(tab.id) { mutableStateOf<MediaItem?>(null) }
    var resumeVideo by remember(tab.id) { mutableStateOf<VideoResume?>(null) }
    var askSaveBook by remember(tab.id) { mutableStateOf(false) }
    var askDeleteDownload by remember(tab.id) { mutableStateOf(false) }
    var saving by remember(tab.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pageTarget = Target(tab.service, tab.language, tab.title.orEmpty())
    val bookmarked = store.isBookmarked(pageTarget)
    val saved = store.isOfflineSaved(pageTarget)

    val saveTargets: (List<Target>) -> Unit = { targets ->
        if (!saving) {
            saving = true
            scope.launch {
                for (target in targets) {
                    if (!store.isOfflineSaved(target)) {
                        val page =
                            withContext(Dispatchers.IO) {
                                Wiki.page(target.service, target.language, target.title)
                            }
                        if (page != null) store.saveOffline(target, page)
                    }
                }
                saving = false
            }
        }
    }

    val saveWholeBook: () -> Unit = {
        askSaveBook = false
        if (!saving) {
            saving = true
            scope.launch {
                val titles =
                    withContext(Dispatchers.IO) {
                        Wiki.wikisourceBookTitles(tab.language, tab.title.orEmpty())
                    }
                val targets =
                    (listOf(pageTarget) + titles.map { Target(Service.WIKISOURCE, tab.language, it) })
                        .distinctBy { it.title }
                for (target in targets) {
                    if (!store.isOfflineSaved(target)) {
                        val page =
                            withContext(Dispatchers.IO) {
                                Wiki.page(target.service, target.language, target.title)
                            }
                        if (page != null) store.saveOffline(target, page)
                    }
                }
                saving = false
            }
        }
    }

    LaunchedEffect(tab.id, tab.service, tab.language, tab.title) {
        if (!tab.title.isNullOrBlank()) store.recordRecent(pageTarget)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MenuButton(onMenu)
            Text(
                tab.title.orEmpty().removePrefix("File:"),
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
            )
            IconButton(
                onClick = {
                    val wasBookmarked = bookmarked
                    store.toggleBookmark(pageTarget)
                    if (!wasBookmarked && store.autoSaveBookmarks && !store.isOfflineSaved(pageTarget)) {
                        saveTargets(listOf(pageTarget))
                    }
                },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter =
                        painterResource(
                            if (bookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline,
                        ),
                    contentDescription = if (bookmarked) "Remove bookmark" else "Bookmark",
                    tint =
                        if (bookmarked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = {
                    when {
                        saved -> askDeleteDownload = true
                        tab.service == Service.WIKISOURCE -> askSaveBook = true
                        else -> saveTargets(listOf(pageTarget))
                    }
                },
                enabled = !saving,
                modifier = Modifier.size(40.dp),
            ) {
                when {
                    saving ->
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    saved ->
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Remove download",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    else ->
                        Icon(
                            painter = painterResource(R.drawable.ic_download),
                            contentDescription = "Download",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                }
            }
            if (tab.service.hasLanguages) {
                LanguageButton(
                    code = tab.language ?: "en",
                    onPick = onLanguageChange,
                )
            }
        }
        ReaderScreen(
            tab = tab,
            fontSize = store.fontSize,
            onNavigate = onNavigate,
            onOpenExternal = { url -> openExternal(context, url) },
            onOpenMedia = { mediaItem = it },
            loadPage = { service, language, title ->
                store.loadOffline(service, language, title) ?: Wiki.page(service, language, title)
            },
            resumeVideo = resumeVideo,
            onResumeApplied = { resumeVideo = null },
            onLongPressLink = { url ->
                val target = WikiUrls.parse(url, tab.service, tab.language)
                if (target != null) {
                    linkTarget = target
                    externalLink = null
                } else {
                    val scheme = Uri.parse(url).scheme
                    if (scheme == "http" || scheme == "https") {
                        externalLink = url
                        linkTarget = null
                    }
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(),
        )
    }

    if (linkTarget != null || externalLink != null) {
        LinkDialog(
            target = linkTarget,
            external = externalLink,
            onNewTab = onNewTab,
            onOpenExternal = { url -> openExternal(context, url) },
            onDismiss = {
                linkTarget = null
                externalLink = null
            },
        )
    }

    if (askSaveBook) {
        AlertDialog(
            onDismissRequest = { askSaveBook = false },
            title = { Text("Save Wikisource page") },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            askSaveBook = false
                            saveTargets(listOf(pageTarget))
                        },
                    ) { Text("Just this page") }
                    TextButton(onClick = saveWholeBook) { Text("Whole book") }
                }
            },
            confirmButton = {
                TextButton(onClick = { askSaveBook = false }) { Text("Cancel") }
            },
        )
    }

    if (askDeleteDownload) {
        AlertDialog(
            onDismissRequest = { askDeleteDownload = false },
            title = { Text("Remove download?") },
            text = { Text("Delete the offline copy of this page?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        askDeleteDownload = false
                        store.deleteOffline(pageTarget)
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { askDeleteDownload = false }) { Text("Cancel") }
            },
        )
    }

    mediaItem?.let { item ->
        MediaViewerDialog(
            item = item,
            onDismiss = { time, playing ->
                if (item.type == "video" && item.syncInline) {
                    resumeVideo = VideoResume(time, playing)
                }
                mediaItem = null
            },
        )
    }
}

@Composable
private fun DrawerContent(
    store: Store,
    activeId: String,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            "WikiHub",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp),
        )
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
        ) {
            for (tab in store.tabs) {
                val active = tab.id == activeId
                Surface(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.dp)
                            .clickable { onSelect(tab.id) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    contentColor =
                        if (active) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                tab.displayTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                tabSubtitle(tab),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { onClose(tab.id) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close tab",
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNew)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("New tab", style = MaterialTheme.typography.bodyLarge)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .clickable(onClick = onSettings)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Settings", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun tabSubtitle(tab: Tab): String =
    when (tab.kind) {
        TabKind.SEARCH ->
            listOfNotNull("Search", tab.language?.uppercase()).joinToString(" · ")
        TabKind.PAGE ->
            listOfNotNull(tab.service.label, tab.language?.uppercase()).joinToString(" · ")
    }

private fun openExternal(
    context: Context,
    url: String,
) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
    }
}
