package com.jhaiian.clint.browser.miniprograms

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.jsoup.nodes.Element
import java.net.URI
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit

/** One category from a rule's `class_name` / `class_url` pair. */
data class MiniProgramCategory(val name: String, val value: String)

/** One article/content entry parsed from a rule's list page. */
data class MiniProgramItem(
    val title: String,
    val imageUrl: String,
    val desc: String,
    val url: String
)

/**
 * A parsed 海阔视界-style mini-program rule.
 *
 * Supported fields: `title`, `url` (with `fyclass` / `fypage` placeholders),
 * `class_name` / `class_url`, `find_rule` (selector chain or `js:` script),
 * `preRule`, `headers`, `ua`. JS rules run in [MiniProgramJsRuntime] with a
 * compatibility API; selector rules are fetched and parsed natively.
 */
class MiniProgramRule private constructor(
    val title: String,
    private val urlTemplate: String,
    val categories: List<MiniProgramCategory>,
    internal val findRule: String,
    internal val preRule: String,
    internal val headers: Map<String, String>,
    internal val userAgent: String?,
    internal val sourceJson: String,
    private val defaultPlaceholders: Map<String, String> = emptyMap(),
    private val searchUrlTemplate: String = "",
    internal val searchFindRule: String = ""
) {
    val hasSearch: Boolean get() = searchUrlTemplate.isNotBlank()

    val searchHasPaging: Boolean
        get() = searchUrlTemplate.contains("fypage", ignoreCase = true)

    fun searchUrl(keyword: String, page: Int): String {
        var url = searchUrlTemplate
        val firstPage = Regex("""\[firstPage=([^\]]+)]""", RegexOption.IGNORE_CASE)
            .find(url)
        if (firstPage != null) {
            url = if (page <= 1) firstPage.groupValues[1]
            else url.removeRange(firstPage.range)
        }
        val encoded = java.net.URLEncoder.encode(keyword, "UTF-8")
            .replace("+", "%20")
        url = url.replace("**", encoded)
        url = url.replace("fypage", page.toString(), ignoreCase = true)
        return url.replace(" ", "%20")
    }

    /** True when the rule URL has a page placeholder, so more pages may exist. */
    val hasPaging: Boolean get() = urlTemplate.contains("fypage", ignoreCase = true)

    val isJsRule: Boolean get() = findRule.startsWith("js:", ignoreCase = true)

    fun pageUrl(category: MiniProgramCategory?, page: Int): String {
        var url = urlTemplate
        // 海阔 firstPage option: url/page/fypage/[firstPage=url/] means
        // page 1 lives at the bracketed address instead of .../page/1/.
        val firstPage = Regex("""\[firstPage=([^\]]+)]""", RegexOption.IGNORE_CASE)
            .find(url)
        if (firstPage != null) {
            url = if (page <= 1) {
                firstPage.groupValues[1]
            } else {
                url.removeRange(firstPage.range)
            }
        }
        url = url.replace("fyclass", category?.value.orEmpty(), ignoreCase = true)
        url = url.replace("fypage", page.toString(), ignoreCase = true)
        // fyarea / fysort / fyyear default to the first declared value.
        defaultPlaceholders.forEach { (placeholder, value) ->
            url = url.replace(placeholder, value, ignoreCase = true)
        }
        return url.replace(" ", "%20")
    }

    suspend fun fetchItems(
        context: Context,
        program: MiniProgram,
        category: MiniProgramCategory?,
        page: Int
    ): List<MiniProgramItem> {
        val url = pageUrl(category, page)
        if (isJsRule) {
            return withContext(Dispatchers.Default) {
                MiniProgramJsRuntime(context, program, this@MiniProgramRule)
                    .runHome(url, category, page)
            }
        }
        val html = withContext(Dispatchers.IO) {
            MiniProgramHttp.fetch(url, headers, userAgent)
        }
        return withContext(Dispatchers.Default) { parseItems(html, url, findRule) }
    }

    suspend fun fetchSearchItems(
        context: Context,
        program: MiniProgram,
        keyword: String,
        page: Int
    ): List<MiniProgramItem> {
        val url = searchUrl(keyword, page)
        val find = searchFindRule.ifBlank { findRule }
        if (find.startsWith("js:", ignoreCase = true)) {
            return withContext(Dispatchers.Default) {
                MiniProgramJsRuntime(context, program, this@MiniProgramRule)
                    .runSearch(url, keyword, page, find.substring(3))
            }
        }
        if (find == "*") {
            throw IllegalArgumentException("这条规则的搜索没有解析方式，搜不了")
        }
        val html = withContext(Dispatchers.IO) {
            MiniProgramHttp.fetch(url, headers, userAgent)
        }
        return withContext(Dispatchers.Default) { parseItems(html, url, find) }
    }

    suspend fun resolveLazyUrl(
        context: Context,
        program: MiniProgram,
        baseUrl: String,
        script: String
    ): String = withContext(Dispatchers.Default) {
        MiniProgramJsRuntime(context, program, this@MiniProgramRule)
            .runLazy(baseUrl, script)
    }

    private fun parseItems(html: String, baseUrl: String, ruleText: String): List<MiniProgramItem> {
        val document = MiniProgramSelectors.parseDocument(html, baseUrl)
        val segments = ruleText.split(';').map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.isEmpty()) return emptyList()
        val elements = MiniProgramSelectors.selectChain(document, segments.first())
        val fieldRules = segments.drop(1)
        return elements.mapNotNull { element -> parseItem(element, fieldRules, baseUrl) }
    }

    private fun parseItem(
        element: Element,
        fieldRules: List<String>,
        baseUrl: String
    ): MiniProgramItem? {
        var title = ""
        var desc = ""
        var image = ""
        var link = ""
        fieldRules.forEach { rule ->
            val value = MiniProgramSelectors.fieldValue(element, rule)
            when {
                MiniProgramSelectors.isImageRule(rule) -> if (image.isEmpty()) image = value
                MiniProgramSelectors.isLinkRule(rule) -> if (link.isEmpty()) link = value
                title.isEmpty() -> title = value
                desc.isEmpty() -> desc = value
            }
        }
        if (link.isEmpty()) {
            link = element.selectFirst("a[href]")?.absUrl("href").orEmpty()
                .ifEmpty { element.attr("abs:href") }
        }
        if (image.isEmpty()) {
            val img = element.selectFirst("img")
            image = listOf("abs:data-src", "abs:data-original", "abs:data-lazy-src", "abs:src")
                .firstNotNullOfOrNull { attr -> img?.attr(attr)?.takeIf { it.isNotBlank() } }
                .orEmpty()
        }
        if (title.isEmpty()) {
            title = element.selectFirst("a[title]")?.attr("title").orEmpty()
                .ifEmpty { element.selectFirst("img[alt]")?.attr("alt").orEmpty() }
                .ifEmpty { element.text() }
        }
        title = title.replace(Regex("\\s+"), " ").trim()
        desc = desc.replace(Regex("\\s+"), " ").trim()
        link = MiniProgramSelectors.cleanUrl(link, baseUrl)
        image = MiniProgramSelectors.cleanUrl(image, baseUrl)
        if (title.isEmpty() && link.isEmpty()) return null
        return MiniProgramItem(title = title, imageUrl = image, desc = desc, url = link)
    }

    companion object {
        /** Parses [source], throwing [IllegalArgumentException] with a readable reason. */
        fun parse(source: String): MiniProgramRule {
            val json = runCatching { JSONObject(source) }.getOrNull()
                ?: throw IllegalArgumentException("这条规则不是 JSON，运行不了")
            val url = json.optString("url").trim()
            if (url.isEmpty()) throw IllegalArgumentException("规则里没有 url，找不到要打开的网站")
            if (url.startsWith("js:", ignoreCase = true)) {
                throw IllegalArgumentException("这条规则的地址是 JS 写的，还不支持")
            }
            val findRule = json.optString("find_rule").trim()
                .ifEmpty { json.optString("findRule").trim() }
            if (findRule.isEmpty()) {
                throw IllegalArgumentException("规则里没有 find_rule，不知道怎么抓列表")
            }
            val names = json.optString("class_name").split('&').map { it.trim() }
                .filter { it.isNotEmpty() }
            val values = json.optString("class_url").split('&').map { it.trim() }
            val categories = names.mapIndexed { index, name ->
                MiniProgramCategory(name, values.getOrNull(index).orEmpty())
            }
            // Address options: https://site/list;{"headers":{...}}
            var urlTemplate = url
            val headers = parseHeaders(json).toMutableMap()
            val optionsAt = url.indexOf(";{")
            if (optionsAt > 0) {
                val options = runCatching {
                    JSONObject(url.substring(optionsAt + 1))
                }.getOrNull()
                options?.optJSONObject("headers")?.let { obj ->
                    obj.keys().forEach { key -> headers[key] = obj.optString(key) }
                }
                urlTemplate = url.substring(0, optionsAt)
            }
            fun firstValue(field: String): String =
                json.optString(field).split('&').firstOrNull()?.trim().orEmpty()
            return MiniProgramRule(
                title = json.optString("title").trim(),
                urlTemplate = urlTemplate,
                categories = categories,
                findRule = findRule,
                preRule = json.optString("preRule").trim(),
                headers = headers,
                userAgent = resolveUserAgent(json.optString("ua").trim()),
                sourceJson = source,
                defaultPlaceholders = mapOf(
                    "fyarea" to firstValue("area_url"),
                    "fysort" to firstValue("sort_url"),
                    "fyyear" to firstValue("year_url")
                ),
                searchUrlTemplate = json.optString("search_url").trim()
                    .substringBefore(";{"),
                searchFindRule = json.optString("searchFind").trim()
                    .ifEmpty { json.optString("search_find_rule").trim() }
            )
        }

        private fun resolveUserAgent(raw: String): String? = when {
            raw.isEmpty() || raw.equals("auto", ignoreCase = true) -> null
            raw.equals("mobile", ignoreCase = true) -> MiniProgramHttp.MOBILE_USER_AGENT
            raw.equals("pc", ignoreCase = true) -> MiniProgramHttp.PC_USER_AGENT
            else -> raw
        }

        private fun parseHeaders(json: JSONObject): Map<String, String> {
            val raw = json.opt("headers") ?: json.opt("header") ?: return emptyMap()
            val obj = when (raw) {
                is JSONObject -> raw
                is String -> runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
                else -> return emptyMap()
            }
            return buildMap {
                obj.keys().forEach { key ->
                    val value = obj.optString(key).trim()
                    if (value.isNotEmpty()) put(key, value)
                }
            }
        }
    }
}

/**
 * Shared HTTP fetching for selector rules and the JS runtime's request API.
 * Only http/https, with timeouts and a response size cap.
 */
internal object MiniProgramHttp {
    const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    const val PC_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private const val MAX_BYTES = 8L * 1024 * 1024

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    fun fetch(
        url: String,
        headers: Map<String, String> = emptyMap(),
        userAgent: String? = null,
        method: String = "GET",
        body: String? = null,
        bodyContentType: String? = null,
        charsetName: String? = null,
        timeoutMs: Long? = null
    ): String {
        val uri = runCatching { URI(url) }.getOrNull()
        require(uri != null && (uri.scheme == "http" || uri.scheme == "https")) {
            "只允许请求 http/https 地址"
        }
        // Block SSRF into loopback / private networks.
        val host = uri.host ?: throw IllegalStateException("地址不对")
        val addresses = runCatching {
            java.net.InetAddress.getAllByName(host).toList()
        }.getOrDefault(emptyList())
        require(addresses.isNotEmpty() && addresses.none {
            it.isLoopbackAddress || it.isSiteLocalAddress ||
                it.isLinkLocalAddress || it.isAnyLocalAddress
        }) { "不允许请求局域网地址" }
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent ?: MOBILE_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/json,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        if (uri.host != null) {
            builder.header("Referer", "${uri.scheme}://${uri.host}/")
        }
        headers.forEach { (name, value) ->
            runCatching { builder.header(name, value) }
        }
        if (method.equals("POST", ignoreCase = true)) {
            val mediaType = (bodyContentType ?: "application/x-www-form-urlencoded")
                .toMediaTypeOrNull()
            builder.post((body ?: "").toRequestBody(mediaType))
        }
        val callClient = if (timeoutMs != null) {
            require(timeoutMs > 0) { "规则运行超时了" }
            client.newBuilder()
                .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .build()
        } else {
            client
        }
        callClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("网站返回了 ${response.code}，打不开这个分类")
            }
            val bytes = readLimited(response.body.byteStream())
            val charset = charsetName?.let { runCatching { Charset.forName(it) }.getOrNull() }
                ?: response.body.contentType()?.charset()
                ?: detectMetaCharset(bytes)
                ?: Charsets.UTF_8
            return String(bytes, charset)
        }
    }

    /** Streams the body and aborts as soon as it exceeds the size cap. */
    fun readLimited(stream: java.io.InputStream, maxBytes: Long = MAX_BYTES): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        stream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                require(total <= maxBytes) { "网站返回的内容太大了" }
                output.write(buffer, 0, read)
            }
        }
        return output.toByteArray()
    }

    private fun detectMetaCharset(bytes: ByteArray): Charset? {
        val head = String(bytes.copyOf(minOf(bytes.size, 4096)), Charsets.ISO_8859_1)
        val name = Regex("""charset\s*=\s*["']?\s*([\w-]+)""", RegexOption.IGNORE_CASE)
            .find(head)?.groupValues?.getOrNull(1) ?: return null
        val normalized = if (name.equals("gb2312", ignoreCase = true)) "GBK" else name
        return runCatching { Charset.forName(normalized) }.getOrNull()
    }
}
