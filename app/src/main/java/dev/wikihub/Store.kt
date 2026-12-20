package dev.wikihub

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import java.util.UUID

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("wikihub", Context.MODE_PRIVATE)

    var tabs by mutableStateOf<List<Tab>>(emptyList())
    var activeId by mutableStateOf("")
    var fontSize by mutableStateOf(prefs.getInt("font", 17))
    var searchLang by mutableStateOf(prefs.getString("search_lang", null))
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
        save()
    }

    fun defaultLang(service: Service): String =
        if (service == Service.COMMONS) "en" else defaults[service] ?: systemLanguage()

    fun setDefaultLang(service: Service, code: String) {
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

    fun add(tab: Tab, activate: Boolean = true) {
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
