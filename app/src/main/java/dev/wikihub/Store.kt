package dev.wikihub

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

class Store(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("wikihub", Context.MODE_PRIVATE)

    var tabs by mutableStateOf<List<Tab>>(emptyList())
    var activeId by mutableStateOf("")
    var fontSize by mutableStateOf(prefs.getInt("font", 17))
    var searchLang by mutableStateOf(prefs.getString("search_lang", null))
    var selectionAction by mutableStateOf(prefs.getBoolean("selection_action", false))
    var autoSaveBookmarks by mutableStateOf(prefs.getBoolean("auto_save_bookmarks", false))
    var rememberRecents by mutableStateOf(prefs.getBoolean("remember_recents", true))
    var homeList by mutableStateOf(
        runCatching { HomeList.valueOf(prefs.getString("home_list", null) ?: "BOOKMARKS") }
            .getOrDefault(HomeList.BOOKMARKS),
    )
    var bookmarks by mutableStateOf(loadPages("bookmarks"))
    var offlinePages by mutableStateOf(loadPages("offline_pages"))
    var recents by mutableStateOf(loadPages("recents"))
    private val offlineDir = File(appContext.filesDir, "offline")
    private val defaults = mutableStateMapOf<Service, String>()

    init {
        val sys = systemLanguage()
        for (service in Service.entries) {
            defaults[service] = prefs.getString("lang_${service.name.lowercase()}", null) ?: sys
        }
        val loaded = loadTabs()
        tabs =
            loaded.ifEmpty {
                listOf(Tab(UUID.randomUUID().toString(), TabKind.SEARCH, language = effectiveSearchLang()))
            }
        activeId =
            prefs.getString("active", null)?.takeIf { id -> tabs.any { it.id == id } }
                ?: tabs.first().id
        applySelectionAction()
        save()
    }

    fun updateAutoSaveBookmarks(enabled: Boolean) {
        autoSaveBookmarks = enabled
        prefs.edit().putBoolean("auto_save_bookmarks", enabled).apply()
    }

    fun updateRememberRecents(enabled: Boolean) {
        rememberRecents = enabled
        prefs.edit().putBoolean("remember_recents", enabled).apply()
    }

    fun clearRecents() {
        recents = emptyList()
        persistPages("recents", recents)
    }

    fun isOfflineSaved(target: Target): Boolean = offlinePages.any { samePage(it, target) }

    suspend fun saveOffline(
        target: Target,
        page: Wiki.Page,
    ) {
        withContext(Dispatchers.IO) {
            runCatching {
                offlineDir.mkdirs()
                val obj =
                    JSONObject().apply {
                        put("title", page.title)
                        put("html", page.html)
                        page.media?.let { media ->
                            put(
                                "media",
                                JSONObject().apply {
                                    put("type", media.type)
                                    put("src", media.src)
                                    put("full", media.full)
                                    put("title", media.title)
                                },
                            )
                        }
                    }
                offlineFile(target).writeText(obj.toString())
            }
        }
        offlinePages = listOf(target) + offlinePages.filterNot { samePage(it, target) }
        persistPages("offline_pages", offlinePages)
    }

    fun loadOffline(
        service: Service,
        language: String?,
        title: String,
    ): Wiki.Page? {
        val file = offlineFile(Target(service, language, title))
        if (!file.isFile) return null
        return runCatching {
            val obj = JSONObject(file.readText())
            val media =
                obj.optJSONObject("media")?.let {
                    Wiki.Media(
                        it.optString("type"),
                        it.optString("src"),
                        it.optString("full"),
                        it.optString("title"),
                    )
                }
            Wiki.Page(obj.optString("title", title), obj.optString("html"), media)
        }.getOrNull()
    }

    fun deleteOffline(target: Target) {
        offlineFile(target).delete()
        offlinePages = offlinePages.filterNot { samePage(it, target) }
        persistPages("offline_pages", offlinePages)
    }

    private fun offlineFile(target: Target): File {
        val key = "${target.service.name}|${target.language ?: ""}|${target.title}"
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(offlineDir, "$name.json")
    }

    fun updateSelectionAction(enabled: Boolean) {
        selectionAction = enabled
        prefs.edit().putBoolean("selection_action", enabled).apply()
        applySelectionAction()
    }

    private fun applySelectionAction() {
        val state =
            if (selectionAction) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
        runCatching {
            appContext.packageManager.setComponentEnabledSetting(
                ComponentName(appContext, ProcessText::class.java),
                state,
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    fun defaultLang(service: Service): String = if (service == Service.COMMONS) "en" else defaults[service] ?: systemLanguage()

    fun setDefaultLang(
        service: Service,
        code: String,
    ) {
        defaults[service] = code
        prefs.edit().putString("lang_${service.name.lowercase()}", code).apply()
        // Until the search language is picked by hand, search follows the default language.
        if (service == Service.WIKIPEDIA && searchLang == null) {
            tabs = tabs.map { if (it.kind == TabKind.SEARCH) it.copy(language = code) else it }
            save()
        }
    }

    fun effectiveSearchLang(): String = searchLang ?: defaultLang(Service.WIKIPEDIA)

    fun updateSearchLang(code: String) {
        searchLang = code
        prefs.edit().putString("search_lang", code).apply()
    }

    fun updateFontSize(size: Int) {
        fontSize = size.coerceIn(13, 26)
        prefs.edit().putInt("font", fontSize).apply()
    }

    fun updateHomeList(value: HomeList) {
        homeList = value
        prefs.edit().putString("home_list", value.name).apply()
    }

    fun isBookmarked(target: Target): Boolean = bookmarks.any { samePage(it, target) }

    fun toggleBookmark(target: Target) {
        bookmarks =
            if (isBookmarked(target)) {
                bookmarks.filterNot { samePage(it, target) }
            } else {
                listOf(target) + bookmarks
            }
        persistPages("bookmarks", bookmarks)
    }

    fun recordRecent(target: Target) {
        if (!rememberRecents) return
        recents = (listOf(target) + recents.filterNot { samePage(it, target) }).take(60)
        persistPages("recents", recents)
    }

    private fun samePage(
        a: Target,
        b: Target,
    ): Boolean = a.service == b.service && a.language == b.language && a.title == b.title

    private fun persistPages(
        key: String,
        pages: List<Target>,
    ) {
        val array = JSONArray()
        for (page in pages) array.put(page.toJson())
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun loadPages(key: String): List<Target> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let(Target::fromJson)?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun freshTab(
        kind: TabKind,
        service: Service = Service.WIKIPEDIA,
        language: String? = null,
        title: String? = null,
        query: String = "",
        filter: Service? = null,
    ): Tab =
        Tab(
            id = UUID.randomUUID().toString(),
            kind = kind,
            service = service,
            language = language,
            title = title,
            query = query,
            filter = filter,
        )

    fun update(tab: Tab) {
        val index = tabs.indexOfFirst { it.id == tab.id }
        if (index < 0) return
        tabs = tabs.toMutableList().also { it[index] = tab }
        save()
    }

    fun add(
        tab: Tab,
        activate: Boolean = true,
    ) {
        tabs = tabs + tab
        if (activate) activeId = tab.id
        save()
    }

    fun activate(id: String) {
        if (activeId == id || tabs.none { it.id == id }) return
        activeId = id
        save()
    }

    fun close(id: String) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        val left = tabs.toMutableList().also { it.removeAt(index) }
        if (left.isEmpty()) {
            val fresh = freshTab(TabKind.SEARCH)
            tabs = listOf(fresh)
            activeId = fresh.id
        } else {
            tabs = left
            if (activeId == id) activeId = left[index.coerceAtMost(left.lastIndex)].id
        }
        save()
    }

    fun newSearchTab(): Tab = freshTab(TabKind.SEARCH, language = effectiveSearchLang())

    private fun save() {
        val array = JSONArray()
        for (tab in tabs) array.put(tab.toJson())
        prefs
            .edit()
            .putString("tabs", array.toString())
            .putString("active", activeId)
            .apply()
    }

    private fun loadTabs(): List<Tab> {
        val raw = prefs.getString("tabs", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let(Tab::fromJson)?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }
}
