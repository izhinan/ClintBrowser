package com.jhaiian.clint.browser.miniprograms

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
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
 * A parsed 海阔视界-style mini-program rule (selector rules only for now).
 *
 * Supported fields: `title`, `url` (with `fyclass` / `fypage` placeholders),
 * `class_name` / `class_url`, `find_rule` (selector chain), `headers`, `ua`.
 * `js:` rules are reported as unsupported instead of being executed.
 */
class MiniProgramRule private constructor(
    val title: String,
    private val urlTemplate: String,
    val categories: List<MiniProgramCategory>,
    private val findRule: String,
    private val headers: Map<String, String>,
    private val userAgent: String?
) {
    /** True when the rule URL has a page placeholder, so more pages may exist. */
    val hasPaging: Boolean get() = urlTemplate.contains("fypage", ignoreCase = true)

    fun pageUrl(category: MiniProgramCategory?, page: Int): String {
        var url = urlTemplate
        url = url.replace("fyclass", category?.value.orEmpty(), ignoreCase = true)
        url = url.replace("fypage", page.toString(), ignoreCase = true)
        return url.replace(" ", "%20")
    }

    suspend fun fetchItems(category: MiniProgramCategory?, page: Int): List<MiniProgramItem> {
        val url = pageUrl(category, page)
        val html = withContext(Dispatchers.IO) { fetchHtml(url) }
        return withContext(Dispatchers.Default) { parseItems(html, url) }
    }

    private fun fetchHtml(url: String): String {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent ?: DEFAULT_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        runCatching { URI(url) }.getOrNull()?.let { uri ->
            if (uri.scheme != null && uri.host != null) {
                builder.header("Referer", "${uri.scheme}://${uri.host}/")
            }
        }
        headers.forEach { (name, value) ->
            runCatching { builder.header(name, value) }
        }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("网站返回了 ${response.code}，打不开这个分类")
            }
            val bytes = response.body.bytes()
            val charset = response.body.contentType()?.charset()
                ?: detectMetaCharset(bytes)
                ?: Charsets.UTF_8
            return String(bytes, charset)
        }
    }

    private fun detectMetaCharset(bytes: ByteArray): Charset? {
        val head = String(bytes.copyOf(minOf(bytes.size, 4096)), Charsets.ISO_8859_1)
        val name = Regex("""charset\s*=\s*["']?\s*([\w-]+)""", RegexOption.IGNORE_CASE)
            .find(head)?.groupValues?.getOrNull(1) ?: return null
        val normalized = if (name.equals("gb2312", ignoreCase = true)) "GBK" else name
        return runCatching { Charset.forName(normalized) }.getOrNull()
    }

    private fun parseItems(html: String, baseUrl: String): List<MiniProgramItem> {
        val document = Jsoup.parse(html, baseUrl)
        val segments = findRule.split(';').map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.isEmpty()) return emptyList()
        val elements = selectChain(document, segments.first())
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
            val value = fieldValue(element, rule)
            when {
                isImageRule(rule) -> if (image.isEmpty()) image = value
                isLinkRule(rule) -> if (link.isEmpty()) link = value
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
        link = cleanUrl(link, baseUrl)
        image = cleanUrl(image, baseUrl)
        if (title.isEmpty() && link.isEmpty()) return null
        return MiniProgramItem(title = title, imageUrl = image, desc = desc, url = link)
    }

    private fun isImageRule(rule: String): Boolean {
        val lower = rule.lowercase()
        val last = lower.substringAfterLast("&&").trim()
        return lower.contains("img") || last in IMAGE_ATTRS
    }

    private fun isLinkRule(rule: String): Boolean {
        val last = rule.lowercase().substringAfterLast("&&").trim()
        return last == "href"
    }

    /** Extracts one field value from a list element using a `a&&b&&attr` chain. */
    private fun fieldValue(element: Element, rule: String): String {
        val steps = rule.split("&&").map { it.trim() }.filter { it.isNotEmpty() }
        if (steps.isEmpty()) return ""
        val last = steps.last()
        val lastLower = last.lowercase()
        return when {
            lastLower == "text" -> selectChain(element, steps.dropLast(1)).firstOrNull()
                ?.text().orEmpty()
            lastLower == "owntext" -> selectChain(element, steps.dropLast(1)).firstOrNull()
                ?.ownText().orEmpty()
            lastLower == "html" -> selectChain(element, steps.dropLast(1)).firstOrNull()
                ?.html().orEmpty()
            lastLower in KNOWN_ATTRS -> {
                val target = selectChain(element, steps.dropLast(1)).firstOrNull() ?: return ""
                val absolute = target.attr("abs:$lastLower")
                absolute.ifBlank { target.attr(lastLower) }
            }
            else -> selectChain(element, steps).firstOrNull()?.text().orEmpty()
        }.trim()
    }

    /**
     * Applies a selector chain like `body&&.list&&li` starting from [root].
     * A step may end with `,index` or `:eq(index)` to pick one match.
     */
    private fun selectChain(root: Element, steps: List<String>): List<Element> {
        var current = listOf(root)
        steps.forEach { rawStep ->
            val (selector, index) = parseStep(rawStep)
            if (selector.isEmpty()) return@forEach
            val matched = current.flatMap { element ->
                runCatching { element.select(selector) }.getOrDefault(emptyList())
            }
            current = if (index == null) {
                matched
            } else {
                val picked = if (index >= 0) matched.getOrNull(index)
                else matched.getOrNull(matched.size + index)
                listOfNotNull(picked)
            }
            if (current.isEmpty()) return emptyList()
        }
        return current
    }

    private fun selectChain(root: Document, rule: String): List<Element> =
        selectChain(root as Element, rule.split("&&").map { it.trim() }.filter { it.isNotEmpty() })

    private fun parseStep(step: String): Pair<String, Int?> {
        val eq = Regex("""^(.*?):eq\((-?\d+)\)$""").find(step)
        if (eq != null) {
            return eq.groupValues[1].trim() to eq.groupValues[2].toIntOrNull()
        }
        val comma = Regex("""^(.*),(-?\d+)$""").find(step)
        if (comma != null && !comma.groupValues[1].contains('(')) {
            return comma.groupValues[1].trim() to comma.groupValues[2].toIntOrNull()
        }
        return step to null
    }

    private fun cleanUrl(raw: String, baseUrl: String): String {
        var value = raw.trim()
        // Drop 海阔 options such as @lazyRule=... / @Headers=... after the address.
        val at = value.indexOf('@')
        if (at > 0 && value.substring(at).contains('=')) value = value.substring(0, at)
        value = value.substringBefore(' ').trim()
        if (value.isEmpty()) return ""
        if (value.startsWith("//")) return "https:$value"
        if (value.startsWith("http://") || value.startsWith("https://")) return value
        return runCatching { URI(baseUrl).resolve(value).toString() }.getOrDefault(value)
    }

    companion object {
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val IMAGE_ATTRS = setOf(
            "src", "data-src", "data-original", "data-lazy-src", "poster"
        )
        private val KNOWN_ATTRS = IMAGE_ATTRS + setOf(
            "href", "title", "alt", "content", "value", "data-url"
        )

        private val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        /** Parses [source], throwing [IllegalArgumentException] with a readable reason. */
        fun parse(source: String): MiniProgramRule {
            val json = runCatching { JSONObject(source) }.getOrNull()
                ?: throw IllegalArgumentException("这条规则不是 JSON，第一版还运行不了")
            val url = json.optString("url").trim()
            if (url.isEmpty()) throw IllegalArgumentException("规则里没有 url，找不到要打开的网站")
            if (url.startsWith("js:", ignoreCase = true)) {
                throw IllegalArgumentException("这条规则的地址是 JS 写的，第一版还不支持")
            }
            val findRule = json.optString("find_rule").trim()
                .ifEmpty { json.optString("findRule").trim() }
            if (findRule.isEmpty()) {
                throw IllegalArgumentException("规则里没有 find_rule，不知道怎么抓列表")
            }
            if (findRule.startsWith("js:", ignoreCase = true)) {
                throw IllegalArgumentException("这条规则是 JS 规则，第一版还不支持，先支持选择器规则")
            }
            val names = json.optString("class_name").split('&').map { it.trim() }
                .filter { it.isNotEmpty() }
            val values = json.optString("class_url").split('&').map { it.trim() }
            val categories = names.mapIndexed { index, name ->
                MiniProgramCategory(name, values.getOrNull(index).orEmpty())
            }
            return MiniProgramRule(
                title = json.optString("title").trim(),
                urlTemplate = url,
                categories = categories,
                findRule = findRule,
                headers = parseHeaders(json),
                userAgent = json.optString("ua").trim().takeIf { it.isNotEmpty() }
            )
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
