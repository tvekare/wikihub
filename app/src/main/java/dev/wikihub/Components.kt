package dev.wikihub

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

object Thumbs {
    private val cache =
        object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
            override fun sizeOf(
                key: String,
                value: Bitmap,
            ): Int = value.byteCount
        }

    fun cached(url: String): Bitmap? = cache.get(url)

    suspend fun load(url: String): Bitmap? =
        withContext(Dispatchers.IO) {
            cache.get(url)?.let { return@withContext it }
            runCatching {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 8_000
                connection.readTimeout = 12_000
                connection.setRequestProperty("User-Agent", "WikiHub/0.1 (https://github.com/tvekare/wikihub)")
                try {
                    if (connection.responseCode !in 200..299) return@runCatching null
                    val bytes = connection.inputStream.use { it.readBytes() }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()?.also { cache.put(url, it) }
        }
}

@Composable
fun Thumb(
    url: String?,
    size: Dp,
) {
    if (url.isNullOrBlank()) return
    var bitmap by remember(url) { mutableStateOf(Thumbs.cached(url)) }
    LaunchedEffect(url) {
        if (bitmap == null) bitmap = Thumbs.load(url)
    }
    val imageAlpha by animateFloatAsState(
        targetValue = if (bitmap != null) 1f else 0f,
        animationSpec = tween(180),
        label = "thumbAlpha",
    )
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).alpha(imageAlpha),
            )
        }
    }
}

@Composable
fun MenuButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Default.Menu, contentDescription = "Menu")
    }
}

@Composable
fun LanguageButton(
    code: String,
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { open = true },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(40.dp),
        ) {
            Text(code.uppercase(), style = MaterialTheme.typography.labelLarge)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.heightIn(max = 360.dp),
        ) {
            for (lang in Languages) {
                DropdownMenuItem(
                    text = { Text(lang.name) },
                    onClick = {
                        open = false
                        onPick(lang.code)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsDialog(
    store: Store,
    onDismiss: () -> Unit,
) {
    var askClearRecents by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp,
        ) {
            Column(Modifier.padding(20.dp)) {
                Text("Settings", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(16.dp))
                Text("Text size", style = MaterialTheme.typography.labelLarge)
                val sliderState = rememberSliderState(store.fontSize.toFloat(), 12, 13f..26f)
                Slider(
                    state = sliderState,
                    onValueChange = { store.updateFontSize(it.roundToInt()) },
                )
                Spacer(Modifier.height(8.dp))
                Text("Search list", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val toggleColors =
                        ToggleButtonDefaults.colors(
                            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    ToggleButton(
                        checked = store.homeList == HomeList.BOOKMARKS,
                        onCheckedChange = { store.updateHomeList(HomeList.BOOKMARKS) },
                        colors = toggleColors,
                    ) { Text("Bookmarks") }
                    ToggleButton(
                        checked = store.homeList == HomeList.RECENTS,
                        onCheckedChange = { store.updateHomeList(HomeList.RECENTS) },
                        colors = toggleColors,
                    ) { Text("Recents") }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Remember recents",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = store.rememberRecents,
                        onCheckedChange = { enabled ->
                            store.updateRememberRecents(enabled)
                            if (!enabled) askClearRecents = true
                        },
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Selection menu",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = store.selectionAction,
                        onCheckedChange = { store.updateSelectionAction(it) },
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Save bookmarks offline",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = store.autoSaveBookmarks,
                        onCheckedChange = { store.updateAutoSaveBookmarks(it) },
                    )
                }
                Spacer(Modifier.height(4.dp))
                for (service in listOf(Service.WIKIPEDIA, Service.WIKTIONARY, Service.WIKISOURCE)) {
                    DefaultLanguageRow(
                        label = service.label,
                        code = store.defaultLang(service),
                        onPick = { store.setDefaultLang(service, it) },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Done") }
                }
            }
        }
    }
    if (askClearRecents) {
        AlertDialog(
            onDismissRequest = { askClearRecents = false },
            title = { Text("Stop remembering recents?") },
            text = {
                Text(
                    "WikiHub will stop keeping track of the pages you open. " +
                        "Would you like to delete the recents you already have?",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        store.clearRecents()
                        askClearRecents = false
                    },
                ) { Text("Delete recents") }
            },
            dismissButton = {
                TextButton(onClick = { askClearRecents = false }) { Text("Keep them") }
            },
        )
    }
}

@Composable
private fun DefaultLanguageRow(
    label: String,
    code: String,
    onPick: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        LanguageButton(code = code, onPick = onPick)
    }
}

@Composable
fun LinkDialog(
    target: Target?,
    external: String?,
    onNewTab: (Target) -> Unit,
    onOpenExternal: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                target?.title?.removePrefix("File:") ?: external.orEmpty(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        confirmButton = {
            if (target != null) {
                TextButton(
                    onClick = {
                        onNewTab(target)
                        onDismiss()
                    },
                ) { Text("New tab") }
            } else if (external != null) {
                TextButton(
                    onClick = {
                        onOpenExternal(external)
                        onDismiss()
                    },
                ) { Text("Open") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
