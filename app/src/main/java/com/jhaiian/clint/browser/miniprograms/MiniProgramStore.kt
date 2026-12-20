package com.jhaiian.clint.browser.miniprograms

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Local storage for imported mini-program definitions.
 *
 * The source is stored as text; [MiniProgramRule] parses and runs selector
 * rules, and JavaScript rules are not executed.
 */
data class MiniProgram(
    val id: String,
    val name: String,
    val source: String,
    val enabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

/** Global on/off switch for the mini-programs feature, toggled from the browser menu. */
object MiniProgramSettings {
    private const val PREFS_NAME = "clint_mini_programs"
    private const val KEY_ENABLED = "mini_programs_enabled"

    fun isEnabled(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    /**
     * Calls [onChange] whenever the master switch or the stored programs
     * change, so the home page can refresh itself. Returns a function that
     * stops observing; keep it referenced while observing.
     */
    fun observeChanges(context: Context, onChange: () -> Unit): () -> Unit {
        val preferences = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val listener = android.content.SharedPreferences
            .OnSharedPreferenceChangeListener { _, _ -> onChange() }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        return { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
}

class MiniProgramStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    fun getAll(): List<MiniProgram> {
        val raw = preferences.getString(KEY_PROGRAMS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id").takeIf(String::isNotBlank) ?: continue
                    val source = item.optString("source")
                    if (source.isBlank()) continue
                    add(
                        MiniProgram(
                            id = id,
                            name = item.optString("name").ifBlank { "未命名小程序" },
                            source = source,
                            enabled = item.optBoolean("enabled", true),
                            updatedAt = item.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun importSource(source: String, displayName: String? = null): MiniProgram {
        require(source.isNotBlank()) { "小程序内容不能为空" }
        val name = displayName?.trim().takeUnless { it.isNullOrEmpty() }
            ?: detectName(source)
        val program = MiniProgram(
            id = UUID.randomUUID().toString(),
            name = name,
            source = source.trim(),
            enabled = true
        )
        save(getAll() + program)
        return program
    }

    @Synchronized
    fun setEnabled(id: String, enabled: Boolean): Boolean {
        val current = getAll()
        if (current.none { it.id == id }) return false
        save(current.map { if (it.id == id) it.copy(enabled = enabled) else it })
        return true
    }

    @Synchronized
    fun rename(id: String, name: String): Boolean {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return false
        val current = getAll()
        if (current.none { it.id == id }) return false
        save(current.map {
            if (it.id == id) it.copy(name = cleaned, updatedAt = System.currentTimeMillis()) else it
        })
        return true
    }

    @Synchronized
    fun update(id: String, name: String?, source: String): Boolean {
        val cleanedSource = source.trim()
        if (cleanedSource.isEmpty()) return false
        val current = getAll()
        if (current.none { it.id == id }) return false
        val cleanedName = name?.trim().takeUnless { it.isNullOrEmpty() }
            ?: detectName(cleanedSource)
        save(current.map {
            if (it.id == id) {
                it.copy(
                    name = cleanedName,
                    source = cleanedSource,
                    updatedAt = System.currentTimeMillis()
                )
            } else it
        })
        return true
    }

    @Synchronized
    fun delete(id: String): Boolean {
        val current = getAll()
        val remaining = current.filterNot { it.id == id }
        if (remaining.size == current.size) return false
        save(remaining)
        return true
    }

    @Synchronized
    fun find(id: String): MiniProgram? = getAll().firstOrNull { it.id == id }

    private fun save(programs: List<MiniProgram>) {
        val array = JSONArray()
        programs.forEach { program ->
            array.put(
                JSONObject()
                    .put("id", program.id)
                    .put("name", program.name)
                    .put("source", program.source)
                    .put("enabled", program.enabled)
                    .put("updatedAt", program.updatedAt)
            )
        }
        check(preferences.edit().putString(KEY_PROGRAMS, array.toString()).commit()) {
            "无法保存小程序"
        }
    }

    private fun detectName(source: String): String {
        return try {
            val json = JSONObject(source)
            sequenceOf("name", "title", "作者")
                .mapNotNull { key -> json.optString(key).trim().takeIf(String::isNotEmpty) }
                .firstOrNull()
                ?: "未命名小程序"
        } catch (_: Exception) {
            Regex("""(?m)^\s*//\s*(?:name|title)\s*:\s*(.+?)\s*$""", RegexOption.IGNORE_CASE)
                .find(source)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf(String::isNotEmpty)
                ?: "未命名小程序"
        }
    }

    private companion object {
        const val PREFS_NAME = "clint_mini_programs"
        const val KEY_PROGRAMS = "programs"
    }
}
