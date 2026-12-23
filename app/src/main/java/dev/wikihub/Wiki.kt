package dev.wikihub

import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.zip.GZIPInputStream

object Wiki {
    private const val UA = "WikiHub/0.1 (https://github.com/tvekare/wikihub)"

    data class Media(val type: String, val src: String, val full: String, val title: String)

    data class Page(val title: String, val html: String, val media: Media? = null)

    private val pageCache =
        object : LinkedHashMap<String, Page>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Page>?): Boolean = size > 32
        }

    data class Result(
        val service: Service,
        val language: String?,
        val title: String,
        val snippet: String,
        val thumbnail: String?,
    ) {
        val label: String
            get() = title.removePrefix("File:")
    }

    private val whitespace = Regex("\\s+")

    suspend fun searchAll(query: String, language: String): List<Result> =
        coroutineScope {
            val perService =
                Service.entries
                    .map { service ->
                        async(Dispatchers.IO) {
                            runCatching {
                                search(service, if (service.hasLanguages) language else null, query)
                            }.getOrDefault(emptyList())
                        }
                    }.awaitAll()
            // Interleave so one project never owns the whole top of the list.
            val out = ArrayList<Result>()
            val max = perService.maxOfOrNull { it.size } ?: 0
            for (i in 0 until max) {
                for (list in perService) {
                    list.getOrNull(i)?.let(out::add)
                }
            }
            out
        }

    private suspend fun search(service: Service, language: String?, query: String): List<Result> =
        if (service == Service.COMMONS) searchCommons(query) else searchText(service, language, query)

    private const val SEARCH_LIMIT = 20

    private fun searchText(service: Service, language: String?, query: String): List<Result> {
        val url =
            "https://${service.host(language)}/w/rest.php/v1/search/page" +
                "?q=${encode(query)}&limit=$SEARCH_LIMIT"
        val json = httpGet(url) ?: return emptyList()
        val pages =
            runCatching { JSONObject(json).optJSONArray("pages") }.getOrNull()
                ?: return emptyList()
        return parseRestPages(service, language, pages)
    }

    private fun parseRestPages(
        service: Service,
        language: String?,
        pages: org.json.JSONArray,
    ): List<Result> {
        val out = ArrayList<Result>()
        for (i in 0 until pages.length()) {
            val page = pages.optJSONObject(i) ?: continue
            val title = page.optString("title").trim()
            if (title.isEmpty()) continue
            val excerpt =
                runCatching {
                    Html.fromHtml(page.optString("excerpt"), Html.FROM_HTML_MODE_LEGACY).toString()
                }.getOrDefault("")
            val description = page.optString("description").takeIf { it.isNotBlank() && it != "null" }
            val snippet = (description ?: excerpt).replace(whitespace, " ").trim()
            val thumbnail =
                page
                    .optJSONObject("thumbnail")
                    ?.optString("url")
                    ?.let { if (it.startsWith("//")) "https:$it" else it }
                    ?.takeIf { it.isNotBlank() }
            out += Result(service, language, title, snippet, thumbnail)
        }
        return out
    }

    private suspend fun searchCommons(query: String): List<Result> {
        val url =
            "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2" +
                "&generator=search&gsrsearch=${encode(query)}&gsrnamespace=6&gsrlimit=$SEARCH_LIMIT" +
                "&prop=imageinfo&iiprop=url&iiurlwidth=160"
        // CirrusSearch on Commons intermittently answers "too busy"; back off
        // and retry, then fall back to the regular page search if needed.
        repeat(3) { attempt ->
            val json = httpGet(url)
            val root = if (json != null) runCatching { JSONObject(json) }.getOrNull() else null
            if (root != null && !root.has("error")) {
                val pages = root.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
                val sorted =
                    (0 until pages.length())
                        .mapNotNull { pages.optJSONObject(it) }
                        .sortedBy { it.optInt("index", Int.MAX_VALUE) }
                return sorted.mapNotNull { page ->
                    val title = page.optString("title").trim()
                    if (title.isEmpty()) return@mapNotNull null
                    val thumb =
                        page
                            .optJSONArray("imageinfo")
                            ?.optJSONObject(0)
                            ?.optString("thumburl")
                            ?.let { if (it.startsWith("//")) "https:$it" else it }
                            ?.takeIf { it.isNotBlank() }
                    Result(Service.COMMONS, null, title, "", thumb)
                }
            }
            if (attempt < 2) delay(400L * (attempt + 1))
        }
        val fallback =
            "https://commons.wikimedia.org/w/rest.php/v1/search/page" +
                "?q=${encode(query)}&limit=$SEARCH_LIMIT"
        val json = httpGet(fallback) ?: return emptyList()
        val pages =
            runCatching { JSONObject(json).optJSONArray("pages") }.getOrNull()
                ?: return emptyList()
        return parseRestPages(Service.COMMONS, null, pages)
    }

    fun page(service: Service, language: String?, title: String): Page? {
        val key = "${service.name}|${language ?: ""}|$title"
        synchronized(pageCache) { pageCache[key] }?.let { return it }
        val url =
            "https://${service.host(language)}/w/api.php?action=parse&page=${encode(title)}" +
                "&prop=text&format=json&formatversion=2&redirects=1&disableeditsection=1&disabletoc=1"
        val json = httpGet(url) ?: return null
        val page =
            runCatching {
                val root = JSONObject(json)
                if (root.has("error")) return@runCatching null
                val parse = root.optJSONObject("parse") ?: return@runCatching null
                val resolvedTitle = parse.optString("title", title)
                val media =
                    if (service == Service.COMMONS && resolvedTitle.startsWith("File:", ignoreCase = true)) {
                        commonsMedia(resolvedTitle)
                    } else {
                        null
                    }
                Page(resolvedTitle, parse.optString("text"), media)
            }.getOrNull() ?: return null
        synchronized(pageCache) { pageCache[key] = page }
        return page
    }

    private fun commonsMedia(fileTitle: String): Media? {
        val url =
            "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2" +
                "&titles=${encode(fileTitle)}&prop=imageinfo&iiprop=url%7Cmime%7Csize&iiurlwidth=1400"
        val json = httpGet(url) ?: return null
        return runCatching {
            val pages = JSONObject(json).optJSONObject("query")?.optJSONArray("pages")
                ?: return@runCatching null
            val info = pages.optJSONObject(0)?.optJSONArray("imageinfo")?.optJSONObject(0)
                ?: return@runCatching null
            val original = info.optString("url").takeIf { it.isNotBlank() } ?: return@runCatching null
            val thumb = info.optString("thumburl").takeIf { it.isNotBlank() }
            val mime = info.optString("mime").lowercase()
            val type =
                when {
                    mime.startsWith("image/") -> "image"
                    mime.startsWith("video/") -> "video"
                    mime.startsWith("audio/") -> "audio"
                    else -> return@runCatching null
                }
            val directImage =
                mime in
                    setOf("image/jpeg", "image/png", "image/gif", "image/webp", "image/svg+xml")
            val full = if (type == "image" && !directImage) (thumb ?: original) else original
            val src = if (type == "audio") original else (thumb ?: original)
            Media(type, src, full, fileTitle.removePrefix("File:"))
        }.getOrNull()
    }

    fun resolve(service: Service, language: String?, text: String): String? {
        val url =
            "https://${service.host(language)}/w/api.php?action=query&format=json&formatversion=2" +
                "&redirects=1&titles=${encode(text)}"
        val json = httpGet(url) ?: return null
        return runCatching {
            val pages = JSONObject(json).optJSONObject("query")?.optJSONArray("pages") ?: return@runCatching null
            val page = pages.optJSONObject(0) ?: return@runCatching null
            if (page.optBoolean("missing", false) || page.optInt("ns", 0) < 0) return@runCatching null
            page.optString("title").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun httpGet(url: String): String? {
        repeat(2) { attempt ->
            val result =
                runCatching {
                    val connection = URL(url).openConnection() as HttpURLConnection
                    connection.connectTimeout = 10_000
                    connection.readTimeout = 15_000
                    connection.instanceFollowRedirects = true
                    connection.setRequestProperty("User-Agent", UA)
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("Accept-Encoding", "gzip")
                    connection.useCaches = true
                    try {
                        if (connection.responseCode !in 200..299) return@runCatching null
                        val raw = connection.inputStream
                        val gzip = connection.contentEncoding?.contains("gzip", ignoreCase = true) == true
                        val stream = if (gzip) GZIPInputStream(raw) else raw
                        stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    } finally {
                        connection.disconnect()
                    }
                }.getOrNull()
            if (result != null) return result
            if (attempt == 0) {
                try {
                    Thread.sleep(250)
                } catch (_: InterruptedException) {
                }
            }
        }
        return null
    }

    suspend fun searchAsync(query: String, language: String): List<Result> =
        withContext(Dispatchers.IO) { searchAll(query, language) }
}
