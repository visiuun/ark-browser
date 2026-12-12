package dev.vis.ark.browser

import android.net.Uri
import android.util.Patterns
import androidx.compose.runtime.mutableStateListOf
import dev.vis.ark.data.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.UUID

object Search {
    data class EngineDef(
        val id: String,
        val name: String,
        val template: String,
        val suggestionUrl: String = "",
        val isCustom: Boolean = false,
    ) {
        val host: String
            get() = runCatching {
                Uri.parse(template.replace("%s", "ark")).host?.removePrefix("www.")
            }.getOrNull().orEmpty()
    }

    val builtInEngines = listOf(
        EngineDef("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s"),
        EngineDef("google", "Google", "https://www.google.com/search?q=%s"),
        EngineDef("brave", "Brave Search", "https://search.brave.com/search?q=%s"),
        EngineDef("startpage", "Startpage", "https://www.startpage.com/do/search?q=%s"),
        EngineDef("bing", "Bing", "https://www.bing.com/search?q=%s"),
        EngineDef("ecosia", "Ecosia", "https://www.ecosia.org/search?q=%s"),
        EngineDef("kagi", "Kagi", "https://kagi.com/search?q=%s"),
        EngineDef("qwant", "Qwant", "https://www.qwant.com/?q=%s"),
        EngineDef("wikipedia", "Wikipedia", "https://en.wikipedia.org/wiki/Special:Search?search=%s"),
    )

    val customEngines = mutableStateListOf<EngineDef>()
    private var loadedCustom = false

    fun loadCustom() {
        if (loadedCustom) return
        loadedCustom = true
        customEngines.clear()
        val arr = runCatching { JSONArray(Prefs.customSearchEngines) }.getOrDefault(JSONArray())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim()
            val name = o.optString("name").trim()
            val template = o.optString("template").trim()
            val suggestion = o.optString("suggestionUrl").trim()
            if (id.isNotBlank() && name.isNotBlank() && isValidTemplateUrl(template)) {
                customEngines += EngineDef(id, name, template, suggestion.takeIf { isValidTemplateUrl(it) }.orEmpty(), isCustom = true)
            }
        }
    }

    private fun saveCustom() {
        val arr = JSONArray()
        customEngines.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("name", e.name)
                    .put("template", e.template)
                    .put("suggestionUrl", e.suggestionUrl),
            )
        }
        Prefs.customSearchEngines = arr.toString()
    }

    val engines: List<EngineDef>
        get() {
            loadCustom()
            return builtInEngines + customEngines
        }

    val engine: EngineDef
        get() = engines.firstOrNull { it.id == Prefs.searchEngine } ?: builtInEngines[0]

    fun searchUrl(q: String): String = engine.template.replace("%s", URLEncoder.encode(q, "UTF-8"))

    private val localHosts = setOf("localhost", "127.0.0.1", "::1")

    /** Validates that [raw] is a safe http(s) URL template containing `%s`. */
    fun isValidTemplateUrl(raw: String): Boolean {
        val t = raw.trim()
        if (!t.contains("%s")) return false
        val sample = t.replace("%s", "test")
        val uri = runCatching { URI(sample) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return false
        val isLocal = host in localHosts || host.endsWith(".local") || host.startsWith("192.168.") || host.startsWith("10.")
        if (scheme == "http" && !isLocal) return false
        if (scheme != "https" && scheme != "http") return false
        if (!isLocal && !host.contains('.')) return false
        return true
    }

    /** Returns a human-readable validation error, or null if valid. */
    fun validateCustom(
        name: String,
        template: String,
        suggestionUrl: String = "",
        editingId: String? = null,
    ): String? {
        loadCustom()
        val n = name.trim()
        val t = template.trim()
        val s = suggestionUrl.trim()
        if (n.isBlank()) return "Enter a name for the search engine"
        if (n.length > 40) return "Name must be 40 characters or fewer"
        val others = engines.filterNot { it.id == editingId }
        if (others.any { it.name.equals(n, ignoreCase = true) }) return "A search engine named \"$n\" already exists"

        if (t.isBlank()) return "Enter a search URL template"
        val lower = t.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("file:")) {
            return "Only https:// search URLs are allowed"
        }
        if (!t.contains("%s")) return "URL template must include %s where the search query goes"
        if (!isValidTemplateUrl(t)) {
            return if (lower.startsWith("http://")) "Use https:// for search URLs (http:// is only allowed for local servers)"
            else "Enter a valid https:// URL with a domain and %s placeholder"
        }
        val norm = t.trimEnd('/').lowercase()
        if (others.any { it.template.trimEnd('/').lowercase() == norm }) {
            return "A search engine with this URL template already exists"
        }

        if (s.isNotEmpty()) {
            if (!s.contains("%s")) return "Suggestion URL must include %s where the query goes"
            if (!isValidTemplateUrl(s)) return "Enter a valid https:// suggestion URL with %s"
        }
        return null
    }

    fun addCustom(name: String, template: String, suggestionUrl: String = ""): Result<EngineDef> {
        validateCustom(name, template, suggestionUrl)?.let { return Result.failure(IllegalArgumentException(it)) }
        val def = EngineDef(
            id = "custom_" + UUID.randomUUID().toString().take(8),
            name = name.trim(),
            template = template.trim(),
            suggestionUrl = suggestionUrl.trim(),
            isCustom = true,
        )
        customEngines.add(def)
        saveCustom()
        return Result.success(def)
    }

    fun updateCustom(id: String, name: String, template: String, suggestionUrl: String = ""): Result<EngineDef> {
        validateCustom(name, template, suggestionUrl, editingId = id)?.let { return Result.failure(IllegalArgumentException(it)) }
        val idx = customEngines.indexOfFirst { it.id == id }
        if (idx < 0) return Result.failure(IllegalArgumentException("Search engine not found"))
        val updated = EngineDef(id, name.trim(), template.trim(), suggestionUrl.trim(), isCustom = true)
        customEngines[idx] = updated
        saveCustom()
        return Result.success(updated)
    }

    fun deleteCustom(id: String) {
        loadCustom()
        if (customEngines.removeAll { it.id == id }) {
            saveCustom()
            if (Prefs.searchEngine == id) Prefs.searchEngine = builtInEngines[0].id
        }
    }

    fun restoreDefaults() {
        loadCustom()
        customEngines.clear()
        saveCustom()
        Prefs.searchEngine = builtInEngines[0].id
    }

    private val passthrough = listOf("http:", "https:", "about:", "file:", "data:", "view-source:", "moz-extension:", "resource:", "javascript:", "blob:")

    fun isUrlLike(input: String): Boolean {
        val t = input.trim()
        if (t.contains(' ')) return false
        if (passthrough.any { t.startsWith(it, ignoreCase = true) }) return true
        if (t.startsWith("localhost")) return true
        return Patterns.WEB_URL.matcher(t).matches() && t.contains('.')
    }

    /** Turns whatever the user typed into a loadable URL. */
    fun resolve(input: String): String {
        val t = input.trim()
        if (passthrough.any { t.startsWith(it, ignoreCase = true) } && !t.contains(' ')) return t
        if (isUrlLike(t)) return if (t.startsWith("localhost") || Regex("""^\d+\.\d+\.\d+\.\d+""").containsMatchIn(t)) "http://$t" else "https://$t"
        return searchUrl(t)
    }

    private val disallowedHomepageSchemes = listOf("javascript:", "data:", "file:", "blob:", "content:", "intent:")

    /**
     * Validates a custom homepage URL entered in Settings › Home › A page.
     * Returns [Result.success] with the normalized URL (or empty string if cleared),
     * or [Result.failure] with a user-facing error message.
     */
    fun validateHomepageUrl(raw: String): Result<String> {
        val t = raw.trim()
        if (t.isEmpty()) return Result.success("")
        if (t.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("Homepage address cannot contain spaces"))
        }
        val lower = t.lowercase()
        if (disallowedHomepageSchemes.any { lower.startsWith(it) }) {
            return Result.failure(IllegalArgumentException("Only http:// and https:// website addresses are allowed"))
        }
        if (lower.contains("://") && !lower.startsWith("http://") && !lower.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Only http:// and https:// website addresses are allowed"))
        }
        val candidate = if (lower.startsWith("http://") || lower.startsWith("https://")) {
            t
        } else if (t.startsWith("localhost") || Regex("""^\d+\.\d+\.\d+\.\d+(:\d+)?(/.*)?$""").matches(t)) {
            "http://$t"
        } else {
            "https://$t"
        }
        val uri = runCatching { URI(candidate) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Enter a valid website address (e.g. duckduckgo.com)"))
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() }
        if ((scheme != "https" && scheme != "http") || host == null) {
            return Result.failure(IllegalArgumentException("Enter a valid website address (e.g. duckduckgo.com)"))
        }
        val isLocal = host in localHosts || host.endsWith(".local") ||
            Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(host)
        if (!isLocal && (!host.contains('.') || host.startsWith('.') || host.endsWith('.'))) {
            return Result.failure(IllegalArgumentException("Enter a valid website address with a domain (e.g. duckduckgo.com)"))
        }
        return Result.success(t)
    }

    private val trackers = setOf(
        "fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "mc_cid", "mc_eid", "igshid", "igsh", "yclid", "twclid", "ttclid",
        "li_fat_id", "_hsenc", "_hsmi", "hsctatracking", "vero_id", "vero_conv", "oly_anon_id", "oly_enc_id", "s_cid", "mkt_tok", "ref_src", "ref_url", "si", "spm", "srsltid",
    )

    /** [url] without the parameters that only exist to track who shared it. */
    fun cleanLink(url: String): String = runCatching {
        val u = Uri.parse(url)
        if (u.isOpaque || u.query.isNullOrEmpty()) return url
        val b = u.buildUpon().clearQuery()
        // Kept exactly as written (encoding included), minus the tags.
        val kept = u.encodedQuery.orEmpty().split('&').filter { part ->
            val name = Uri.decode(part.substringBefore('=')).lowercase()
            name.isNotEmpty() && !name.startsWith("utm_") && name !in trackers
        }
        b.encodedQuery(kept.joinToString("&").ifEmpty { null }).build().toString()
    }.getOrDefault(url)

    /** If url is a search results page of the current engine, returns the query. */
    fun queryOf(url: String): String? = runCatching {
        val u = Uri.parse(url)
        val tpl = engine.template
        val prefix = tpl.substringBefore("%s").substringBefore("?")
        if (!url.startsWith(prefix)) return null
        val paramName = Regex("""[?&]([^=&]+)=%s""").find(tpl)?.groupValues?.getOrNull(1)
        (paramName?.let { u.getQueryParameter(it) }) ?: u.getQueryParameter("q") ?: u.getQueryParameter("search")
    }.getOrNull()
}
