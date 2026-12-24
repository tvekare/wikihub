package dev.wikihub

import android.net.Uri
import org.json.JSONObject

enum class Service(
    val label: String,
    val domain: String,
) {
    WIKIPEDIA("Wikipedia", "wikipedia.org"),
    WIKTIONARY("Wiktionary", "wiktionary.org"),
    WIKISOURCE("Wikisource", "wikisource.org"),
    COMMONS("Commons", "wikimedia.org"),
    ;

    val hasLanguages: Boolean get() = this != COMMONS

    fun host(language: String?): String =
        when (this) {
            COMMONS -> "commons.wikimedia.org"
            else -> "${language ?: "en"}.$domain"
        }
}

data class Language(
    val code: String,
    val name: String,
)

val Languages =
    listOf(
        Language("en", "English"),
        Language("sv", "Swedish"),
        Language("de", "German"),
        Language("fr", "French"),
        Language("es", "Spanish"),
        Language("it", "Italian"),
        Language("pt", "Portuguese"),
        Language("nl", "Dutch"),
        Language("ru", "Russian"),
        Language("pl", "Polish"),
        Language("ja", "Japanese"),
        Language("zh", "Chinese"),
        Language("ar", "Arabic"),
        Language("fa", "Persian"),
        Language("he", "Hebrew"),
        Language("ko", "Korean"),
        Language("tr", "Turkish"),
        Language("uk", "Ukrainian"),
        Language("cs", "Czech"),
        Language("fi", "Finnish"),
        Language("no", "Norwegian"),
        Language("da", "Danish"),
        Language("el", "Greek"),
        Language("hu", "Hungarian"),
        Language("ro", "Romanian"),
        Language("id", "Indonesian"),
        Language("hi", "Hindi"),
        Language("vi", "Vietnamese"),
        Language("th", "Thai"),
        Language("bn", "Bengali"),
        Language("ca", "Catalan"),
        Language("la", "Latin"),
    )

fun languageName(code: String): String = Languages.firstOrNull { it.code == code }?.name ?: code

fun systemLanguage(): String {
    val lang =
        java.util.Locale
            .getDefault()
            .language
            .lowercase()
    return if (Languages.any { it.code == lang }) lang else "en"
}

enum class TabKind { SEARCH, PAGE }

enum class HomeList { BOOKMARKS, RECENTS }

data class Tab(
    val id: String,
    val kind: TabKind,
    val service: Service = Service.WIKIPEDIA,
    val language: String? = "en",
    val title: String? = null,
    val query: String = "",
    val filter: Service? = null,
) {
    val displayTitle: String
        get() =
            when (kind) {
                TabKind.SEARCH -> query.ifBlank { "Search" }
                TabKind.PAGE -> title.orEmpty().removePrefix("File:")
            }

    fun toJson(): JSONObject =
        JSONObject().apply {
            put("id", id)
            put("kind", kind.name)
            put("service", service.name)
            put("language", language ?: JSONObject.NULL)
            put("title", title ?: JSONObject.NULL)
            put("query", query)
            put("filter", filter?.name ?: JSONObject.NULL)
        }

    companion object {
        fun fromJson(obj: JSONObject): Tab? {
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
            val kind = runCatching { TabKind.valueOf(obj.optString("kind")) }.getOrDefault(TabKind.SEARCH)
            val service = runCatching { Service.valueOf(obj.optString("service")) }.getOrDefault(Service.WIKIPEDIA)
            val filter =
                if (obj.isNull("filter")) {
                    null
                } else {
                    runCatching { Service.valueOf(obj.optString("filter")) }.getOrNull()
                }
            return Tab(
                id = id,
                kind = kind,
                service = service,
                language = if (obj.isNull("language")) null else obj.optString("language"),
                title = if (obj.isNull("title")) null else obj.optString("title"),
                query = obj.optString("query"),
                filter = filter,
            )
        }
    }
}

data class MediaItem(
    val type: String,
    val url: String,
    val title: String,
    val startTime: Double = 0.0,
    val syncInline: Boolean = false,
)

data class VideoResume(
    val time: Double,
    val playing: Boolean,
    val token: Long = System.nanoTime(),
)

data class Target(
    val service: Service,
    val language: String?,
    val title: String,
) {
    fun toJson(): JSONObject =
        JSONObject().apply {
            put("service", service.name)
            put("language", language ?: JSONObject.NULL)
            put("title", title)
        }

    companion object {
        fun fromJson(obj: JSONObject): Target? {
            val service =
                runCatching { Service.valueOf(obj.optString("service")) }.getOrNull() ?: return null
            val title = obj.optString("title").takeIf { it.isNotBlank() } ?: return null
            return Target(
                service = service,
                language = if (obj.isNull("language")) null else obj.optString("language"),
                title = title,
            )
        }
    }
}

object WikiUrls {
    /**
     * Turns a link into a wiki target when it points at one of the supported projects.
     * Returns null for anything else (external sites, upload hosts, special pages).
     */
    fun parse(
        url: String,
        fallbackService: Service,
        fallbackLanguage: String?,
    ): Target? {
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase()
        val path = uri.path.orEmpty()
        val title =
            when {
                path.startsWith("/wiki/") -> path.removePrefix("/wiki/")
                path == "/w/index.php" -> uri.getQueryParameter("title")
                else -> null
            } ?: return null

        val cleanTitle = Uri.decode(title).replace('_', ' ').trim()
        if (cleanTitle.isEmpty() || cleanTitle.startsWith("Special:")) return null

        if (host == null) {
            if (url.startsWith("/wiki/")) return Target(fallbackService, fallbackLanguage, cleanTitle)
            return null
        }

        val (service, language) = projectOf(host, fallbackLanguage) ?: return null
        return Target(service, language, cleanTitle)
    }

    private fun projectOf(
        host: String,
        fallbackLanguage: String?,
    ): Pair<Service, String?>? {
        if (host == "commons.wikimedia.org" || host == "commons.m.wikimedia.org") {
            return Service.COMMONS to null
        }
        for (service in listOf(Service.WIKIPEDIA, Service.WIKTIONARY, Service.WIKISOURCE)) {
            if (host == service.domain || host.endsWith(".${service.domain}")) {
                val prefix = host.removeSuffix(service.domain).removeSuffix(".")
                val parts = prefix.split('.').filter { it.isNotEmpty() && it != "www" && it != "m" }
                val lang = parts.firstOrNull() ?: fallbackLanguage ?: "en"
                return service to lang
            }
        }
        return null
    }
}
