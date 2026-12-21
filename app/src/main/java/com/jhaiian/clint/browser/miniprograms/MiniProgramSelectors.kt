package com.jhaiian.clint.browser.miniprograms

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URI

/**
 * 海阔视界-style selector chains such as `body&&.item` for lists and
 * `a&&title` / `img&&src` / `.desc&&Text` for fields. Shared by selector
 * rules and the JS runtime's pdfh/pdfa/pd functions.
 */
internal object MiniProgramSelectors {

    private val IMAGE_ATTRS = setOf(
        "src", "data-src", "data-original", "data-lazy-src", "poster"
    )
    private val KNOWN_ATTRS = IMAGE_ATTRS + setOf(
        "href", "title", "alt", "content", "value", "data-url"
    )

    fun parseDocument(html: String, baseUrl: String): Element =
        Jsoup.parse(html, baseUrl)

    /** Selects elements matching a `a&&b&&c` chain starting from [root]. */
    fun selectChain(root: Element, rule: String): List<Element> =
        selectChain(root, rule.split("&&").map { it.trim() }.filter { it.isNotEmpty() })

    fun selectChain(root: Element, steps: List<String>): List<Element> {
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

    /** Extracts one field value from [element] using a `a&&b&&attr` chain. */
    fun fieldValue(element: Element, rule: String): String {
        val steps = rule.split("&&").map { it.trim() }.filter { it.isNotEmpty() }
        if (steps.isEmpty()) return ""
        val lastLower = steps.last().lowercase()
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

    fun isImageRule(rule: String): Boolean {
        val lower = rule.lowercase()
        val last = lower.substringAfterLast("&&").trim()
        return lower.contains("img") || last in IMAGE_ATTRS
    }

    fun isLinkRule(rule: String): Boolean =
        rule.lowercase().substringAfterLast("&&").trim() == "href"

    /** Resolves [raw] against [baseUrl] and drops 海阔 `@option=` suffixes. */
    fun cleanUrl(raw: String, baseUrl: String): String {
        var value = raw.trim()
        // Drop known 海阔 options but keep @lazyRule= for click-time parsing.
        listOf("@Headers=", "@header=").forEach { option ->
            val at = value.indexOf(option, ignoreCase = true)
            if (at > 0) value = value.substring(0, at)
        }
        value = value.substringBefore(' ').trim()
        if (value.isEmpty()) return ""
        if (value.startsWith("//")) return "https:$value"
        if (value.startsWith("http://") || value.startsWith("https://")) return value
        return runCatching { URI(baseUrl).resolve(value).toString() }.getOrDefault(value)
    }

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
}
