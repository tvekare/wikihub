package dev.wikihub

import android.net.Uri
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

    data class Media(
        val type: String,
        val src: String,
        val full: String,
        val title: String,
    )

    data class Page(
        val title: String,
        val html: String,
        val media: Media? = null,
    )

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

    private val commonsFallbackCache =
        object : LinkedHashMap<String, List<Result>>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Result>>?): Boolean = size > 8
        }

    data class ResultPage(
        val results: List<Result>,
        val nextOffset: Int?,
        val failed: Boolean = false,
    )

    suspend fun searchPage(
        query: String,
        language: String,
        offsets: Map<Service, Int>,
        services: List<Service>,
        limit: Int = SEARCH_LIMIT,
    ): Map<Service, ResultPage> =
        coroutineScope {
            services
                .map { service ->
                    async(Dispatchers.IO) {
                        val offset = offsets[service] ?: 0
                        val page =
                            runCatching {
                                search(
                                    service,
                                    if (service.hasLanguages) language else null,
                                    query,
                                    offset,
                                    limit,
                                )
                            }.getOrDefault(ResultPage(emptyList(), null, failed = true))
                        service to page
                    }
                }.awaitAll()
                .toMap()
        }

    fun interleave(batch: Map<Service, ResultPage>): List<Result> {
        val lists = Service.entries.mapNotNull { batch[it]?.results }.filter { it.isNotEmpty() }
        val out = ArrayList<Result>()
        val max = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until max) {
            for (list in lists) {
                list.getOrNull(i)?.let(out::add)
            }
        }
        return out
    }

    private suspend fun search(
        service: Service,
        language: String?,
        query: String,
        offset: Int,
        limit: Int,
    ): ResultPage =
        if (service == Service.COMMONS) {
            searchCommons(query, offset, limit)
        } else {
            searchText(service, language, query, offset, limit)
        }

    private const val SEARCH_LIMIT = 20

    private fun searchText(
        service: Service,
        language: String?,
        query: String,
        offset: Int,
        limit: Int,
    ): ResultPage {
        val encoded = encode(query)
        val url =
            "https://${service.host(language)}/w/api.php?action=query&format=json&formatversion=2" +
                "&generator=search&gsrsearch=$encoded&gsrnamespace=0%7C14&gsrlimit=$limit&gsroffset=$offset" +
                "&prop=pageimages%7Cdescription&piprop=thumbnail&pithumbsize=160" +
                "&list=search&srsearch=$encoded&srnamespace=0%7C14&srlimit=$limit&sroffset=$offset"
        val json = httpGet(url) ?: return ResultPage(emptyList(), null, failed = true)
        val root =
            runCatching { JSONObject(json) }.getOrNull()
                ?: return ResultPage(emptyList(), null, failed = true)
        if (root.has("error")) return ResultPage(emptyList(), null, failed = true)
        val queryObj = root.optJSONObject("query") ?: return ResultPage(emptyList(), null)
        val search =
            queryObj.optJSONArray("search")?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }
            } ?: emptyList()
        val pages =
            queryObj.optJSONArray("pages")?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }
            } ?: emptyList()
        val byTitle = pages.associateBy { it.optString("title") }
        val out = ArrayList<Result>()
        for (item in search) {
            val title = item.optString("title").trim()
            if (title.isEmpty()) continue
            val page = byTitle[title]
            val excerpt =
                runCatching {
                    Html.fromHtml(item.optString("snippet"), Html.FROM_HTML_MODE_LEGACY).toString()
                }.getOrDefault("")
            val description =
                page?.optString("description")?.takeIf { it.isNotBlank() && it != "null" }
            val snippet = (description ?: excerpt).replace(whitespace, " ").trim()
            val thumbnail =
                page
                    ?.optJSONObject("thumbnail")
                    ?.optString("source")
                    ?.let { if (it.startsWith("//")) "https:$it" else it }
                    ?.takeIf { it.isNotBlank() }
            out += Result(service, language, title, snippet, thumbnail)
        }
        val next =
            root
                .optJSONObject("continue")
                ?.let { cont ->
                    when {
                        cont.has("sroffset") -> cont.optInt("sroffset")
                        cont.has("gsroffset") -> cont.optInt("gsroffset")
                        else -> null
                    }
                }?.takeIf { out.isNotEmpty() && it > offset }
        return ResultPage(out, next)
    }

    private suspend fun searchCommons(
        query: String,
        offset: Int,
        limit: Int,
    ): ResultPage {
        val url =
            "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2" +
                "&generator=search&gsrsearch=${encode(query)}&gsrnamespace=6%7C14&gsrlimit=$limit&gsroffset=$offset" +
                "&prop=imageinfo&iiprop=url&iiurlwidth=160"
        // CirrusSearch on Commons intermittently answers "too busy"; back off
        // and retry, then fall back to the regular page search if needed.
        repeat(3) { attempt ->
            val json = httpGet(url)
            val root = if (json != null) runCatching { JSONObject(json) }.getOrNull() else null
            if (root != null && !root.has("error")) {
                val pages =
                    root.optJSONObject("query")?.optJSONArray("pages")
                        ?: return ResultPage(emptyList(), null)
                val sorted =
                    (0 until pages.length())
                        .mapNotNull { pages.optJSONObject(it) }
                        .sortedBy { it.optInt("index", Int.MAX_VALUE) }
                val results =
                    sorted.mapNotNull { page ->
                        val title = page.optString("title").trim()
                        if (title.isEmpty()) return@mapNotNull null
                        val thumb =
                            page
                                .optJSONArray("imageinfo")
                                ?.optJSONObject(0)
                                ?.optString("thumburl")
                                ?.let { if (it.startsWith("//")) "https:$it" else it }
                                ?.takeIf { it.isNotBlank() }
                        val snippet =
                            if (title.startsWith("Category:", ignoreCase = true)) "Category" else ""
                        Result(Service.COMMONS, null, title, snippet, thumb)
                    }
                val next =
                    root
                        .optJSONObject("continue")
                        ?.optInt("gsroffset", -1)
                        ?.takeIf { results.isNotEmpty() && it > offset }
                return ResultPage(results, next)
            }
            if (attempt < 2) delay(400L * (attempt + 1))
        }
        val fallback =
            commonsFallbackResults(query)
                ?: return ResultPage(emptyList(), null, failed = true)
        val slice = fallback.drop(offset).take(limit)
        val next =
            if (slice.isNotEmpty() && offset + slice.size < fallback.size) {
                offset + slice.size
            } else {
                null
            }
        return ResultPage(slice, next)
    }

    private fun commonsFallbackResults(query: String): List<Result>? {
        synchronized(commonsFallbackCache) {
            commonsFallbackCache[query]?.let { return it }
        }
        val url =
            "https://commons.wikimedia.org/w/rest.php/v1/search/page" +
                "?q=${encode(query)}&limit=100"
        val json = httpGet(url) ?: return null
        val pages =
            runCatching { JSONObject(json).optJSONArray("pages") }.getOrNull()
                ?: return null
        val parsed = parseRestPages(Service.COMMONS, null, pages)
        synchronized(commonsFallbackCache) {
            commonsFallbackCache[query] = parsed
        }
        return parsed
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

    fun page(
        service: Service,
        language: String?,
        title: String,
    ): Page? {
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
                val categoryHtml =
                    if (resolvedTitle.contains(":")) {
                        categoryMembersHtml(service, language, resolvedTitle)
                    } else {
                        ""
                    }
                Page(resolvedTitle, parse.optString("text") + categoryHtml, media)
            }.getOrNull() ?: return null
        synchronized(pageCache) { pageCache[key] = page }
        return page
    }

    private fun escapeHtml(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    private fun categoryMembersHtml(
        service: Service,
        language: String?,
        title: String,
    ): String {
        val url =
            "https://${service.host(language)}/w/api.php?action=query&format=json&formatversion=2" +
                "&list=categorymembers&cmtitle=${encode(title)}&cmlimit=max&cmprop=title%7Ctype"
        val json = httpGet(url) ?: return ""
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return ""
        if (root.has("error")) return ""
        val members = root.optJSONObject("query")?.optJSONArray("categorymembers") ?: return ""
        if (members.length() == 0) return ""
        val items = (0 until members.length()).mapNotNull { members.optJSONObject(it) }
        val fileTitles =
            items
                .map { it.optString("title").trim() }
                .filter { it.startsWith("File:", ignoreCase = true) }
        val thumbs = fileThumbnails(service, language, fileTitles)
        val out = StringBuilder()
        out.append("""<div class="category-page"><div class="category-list">""")
        for (member in items) {
            val memberTitle = member.optString("title").trim()
            if (memberTitle.isEmpty()) continue
            val encoded = Uri.encode(memberTitle.replace(' ', '_'), "/:")
            val label =
                memberTitle
                    .removePrefix("Category:")
                    .removePrefix("File:")
            val kind =
                when {
                    memberTitle.startsWith("Category:", ignoreCase = true) -> "Subcategory"
                    memberTitle.startsWith("File:", ignoreCase = true) -> "File"
                    else -> ""
                }
            val thumb = thumbs[memberTitle]
            out.append("<a class=\"category-member\" href=\"/wiki/")
            out.append(encoded)
            out.append("\"><span class=\"category-member-main\">")
            if (!thumb.isNullOrBlank()) {
                out.append("<img class=\"category-thumb\" src=\"")
                out.append(escapeHtml(thumb))
                out.append("\" alt=\"\" loading=\"lazy\">")
            }
            out.append("<span class=\"category-member-title\">")
            out.append(escapeHtml(label))
            out.append("</span></span>")
            if (kind.isNotEmpty()) {
                out.append("<span class=\"category-member-kind\">")
                out.append(kind)
                out.append("</span>")
            }
            out.append("</a>")
        }
        out.append("</div></div>")
        return out.toString()
    }

    private fun fileThumbnails(
        service: Service,
        language: String?,
        titles: List<String>,
    ): Map<String, String> {
        if (titles.isEmpty()) return emptyMap()
        val result = HashMap<String, String>()
        for (chunk in titles.distinct().chunked(40)) {
            val joined = chunk.joinToString("|")
            val url =
                "https://${service.host(language)}/w/api.php?action=query&format=json&formatversion=2" +
                    "&titles=${encode(joined)}&prop=imageinfo&iiprop=url&iiurlwidth=160"
            val json = httpGet(url) ?: continue
            val pages =
                runCatching { JSONObject(json).optJSONObject("query")?.optJSONArray("pages") }
                    .getOrNull() ?: continue
            for (i in 0 until pages.length()) {
                val page = pages.optJSONObject(i) ?: continue
                val title = page.optString("title")
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val thumb =
                    info
                        .optString("thumburl")
                        .ifBlank { info.optString("url") }
                        .let { if (it.startsWith("//")) "https:$it" else it }
                if (title.isNotBlank() && thumb.isNotBlank()) result[title] = thumb
            }
        }
        return result
    }

    private fun commonsMedia(fileTitle: String): Media? {
        val url =
            "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2" +
                "&titles=${encode(fileTitle)}&prop=imageinfo&iiprop=url%7Cmime%7Csize&iiurlwidth=1400"
        val json = httpGet(url) ?: return null
        return runCatching {
            val pages =
                JSONObject(json).optJSONObject("query")?.optJSONArray("pages")
                    ?: return@runCatching null
            val info =
                pages.optJSONObject(0)?.optJSONArray("imageinfo")?.optJSONObject(0)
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

    fun resolve(
        service: Service,
        language: String?,
        text: String,
    ): String? {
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

    suspend fun wikisourceBookTitles(
        language: String?,
        currentTitle: String,
    ): List<String> =
        withContext(Dispatchers.IO) {
            val title = currentTitle.trim()
            if (title.isEmpty()) return@withContext emptyList()
            val root = title.substringBefore("/")
            val out = LinkedHashSet<String>()
            out.add(title)
            out.add(root)
            var cont: String? = null
            var batches = 0
            while (batches < 10 && out.size < 600) {
                val url =
                    "https://${Service.WIKISOURCE.host(language)}/w/api.php?action=query&format=json&formatversion=2" +
                        "&list=allpages&apnamespace=0&apprefix=${encode("$root/")}&aplimit=max" +
                        (cont?.let { "&apcontinue=${encode(it)}" } ?: "")
                val json = httpGet(url) ?: break
                val obj = runCatching { JSONObject(json) }.getOrNull() ?: break
                val pages = obj.optJSONObject("query")?.optJSONArray("allpages")
                if (pages != null) {
                    for (i in 0 until pages.length()) {
                        val pageTitle =
                            pages
                                .optJSONObject(i)
                                ?.optString("title")
                                ?.trim()
                                .orEmpty()
                        if (pageTitle.isNotEmpty() && !pageTitle.endsWith(".css") && !pageTitle.endsWith(".js")) {
                            out.add(pageTitle)
                        }
                    }
                }
                val next = obj.optJSONObject("continue")?.optString("apcontinue")?.takeIf { it.isNotBlank() }
                if (next == null) break
                cont = next
                batches += 1
            }
            out.toList()
        }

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
}
