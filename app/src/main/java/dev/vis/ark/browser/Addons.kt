package dev.vis.ark.browser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Firefox add-ons from addons.mozilla.org: search, and plain-language permissions. */
object Addons {
    data class Found(
        val guid: String, val name: String, val summary: String, val icon: String?, val xpi: String,
        val users: Long, val rating: Double, val permissions: List<String>, val page: String,
        val version: String = "",
    )

    fun stripHtml(input: String): String {
        return input
            .replace(Regex("<[^>]*>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /** Parses AMO localized text objects/strings (e.g. {"en-US": "..."}), unwrapping raw JSON strings and HTML. */
    fun parseAmoText(v: Any?): String {
        if (v == null || v == JSONObject.NULL) return ""
        val jsonObj = when (v) {
            is JSONObject -> v
            is String -> if (v.trim().startsWith("{")) runCatching { JSONObject(v) }.getOrNull() else null
            else -> null
        }
        var raw = ""
        if (jsonObj != null) {
            val lang = java.util.Locale.getDefault().toLanguageTag()
            val langDash = lang.replace('_', '-')
            val langBase = lang.substringBefore('-').substringBefore('_')
            raw = jsonObj.optString(lang).ifBlank {
                jsonObj.optString(langDash).ifBlank {
                    jsonObj.optString(langBase).ifBlank {
                        jsonObj.optString("en-US").ifBlank {
                            jsonObj.optString("en").ifBlank {
                                jsonObj.keys().asSequence().map { jsonObj.optString(it) }.firstOrNull { it.isNotBlank() }.orEmpty()
                            }
                        }
                    }
                }
            }
        } else if (v is String) {
            raw = v
        }
        val cleaned = stripHtml(raw)
        if (cleaned.isNotBlank() && !cleaned.equals("null", ignoreCase = true) && !cleaned.startsWith("{")) {
            return cleaned
        }
        return ""
    }

    /** Cleans up extension display names, filtering out literal "null", "undefined", or blank strings. */
    fun cleanExtensionName(rawName: String?, extId: String): String {
        val parsed = parseAmoText(rawName)
        if (parsed.isNotBlank() && !parsed.equals("null", ignoreCase = true) && !parsed.equals("undefined", ignoreCase = true)) {
            return parsed
        }
        return when {
            extId == Engine.UBO_ID || extId.contains("ublock", ignoreCase = true) -> "uBlock Origin"
            extId == Engine.DARK_ID || extId.contains("darkreader", ignoreCase = true) -> "Dark Reader"
            extId.contains("sponsor", ignoreCase = true) -> "SponsorBlock"
            extId.contains("bitwarden", ignoreCase = true) -> "Bitwarden"
            extId.contains("privacybadger", ignoreCase = true) -> "Privacy Badger"
            extId.isNotBlank() && !extId.equals("null", ignoreCase = true) -> {
                val name = extId.substringBefore('@').replace('_', ' ').replace('-', ' ').trim()
                if (name.length > 2 && !name.startsWith("{")) {
                    name.split(' ').joinToString(" ") { word ->
                        word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.ROOT) else it.toString() }
                    }
                } else "Add-on"
            }
            else -> "Add-on"
        }
    }

    /** Cleans up summary text, returning the extension's actual work description. */
    fun cleanSummaryText(rawSummary: String?, rawDescription: String?, name: String, guid: String): String {
        var s = parseAmoText(rawSummary)
        if (s.isBlank()) {
            s = parseAmoText(rawDescription)
        }
        if (s.isNotBlank() && !s.equals("Firefox add-on", ignoreCase = true) && !s.equals("null", ignoreCase = true)) {
            return s
        }
        val lcName = name.lowercase()
        val lcGuid = guid.lowercase()
        return when {
            lcName.contains("ublock") || lcGuid.contains("ublock") -> "Finally, an efficient wide-spectrum content blocker. Easy on CPU and memory."
            lcName.contains("privacy badger") || lcGuid.contains("privacybadger") -> "You need more than an ad blocker. Stop companies from spying on your web browsing."
            lcName.contains("adguard") || lcGuid.contains("adguard") -> "Unmatched adblock extension against advertising and pop-ups."
            lcName.contains("dark reader") || lcGuid.contains("darkreader") -> "Dark mode for every website. Take care of your eyes, use dark theme for night and daily browsing."
            lcName.contains("ghostery") || lcGuid.contains("ghostery") -> "Ghostery is a powerful privacy extension. Block ads and stop trackers."
            lcName.contains("sponsorblock") || lcGuid.contains("sponsorblock") -> "Skip sponsor segments, intros, outros, and subscribe reminders on YouTube."
            lcName.contains("bitwarden") || lcGuid.contains("bitwarden") -> "Open-source password manager for all of your devices."
            lcName.contains("block") || lcName.contains("ad") -> "Content and ad blocker extension for Firefox."
            lcName.contains("dark") || lcName.contains("theme") -> "Dark mode theme for websites and pages."
            lcName.contains("tab") || lcName.contains("session") -> "Manage and organize your tabs and windows."
            lcName.contains("video") || lcName.contains("youtube") || lcName.contains("media") -> "Enhance video playback and media features."
            lcName.contains("password") || lcName.contains("auth") -> "Secure password and credentials manager."
            lcName.contains("translate") || lcName.contains("lang") -> "Translate pages and text between languages."
            lcName.contains("download") || lcName.contains("save") -> "Download manager and file downloader."
            else -> "Firefox add-on from addons.mozilla.org"
        }
    }

    /** Add-ons that work on Firefox for Android, most used first. */
    suspend fun search(q: String): List<Found> = withContext(Dispatchers.IO) {
        val lang = java.util.Locale.getDefault().toLanguageTag()
        val url = "https://addons.mozilla.org/api/v5/addons/search/?app=android&type=extension&sort=users&page_size=25&lang=$lang" +
            (if (q.isNotBlank()) "&q=" + URLEncoder.encode(q.trim(), "UTF-8") else "&promoted=recommended")
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000; readTimeout = 15_000
            setRequestProperty("User-Agent", "Ark/${dev.vis.ark.BuildConfig.VERSION_NAME}")
        }
        try {
            if (c.responseCode != 200) error("addons.mozilla.org answered ${c.responseCode}")
            val arr = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("results")
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val file = o.optJSONObject("current_version")?.optJSONObject("file") ?: return@mapNotNull null
                val rawName = parseAmoText(o.opt("name"))
                val rawSummary = parseAmoText(o.opt("summary"))
                val rawDescription = parseAmoText(o.opt("description"))
                val slug = o.optString("slug")
                val guid = o.optString("guid")
                val version = o.optJSONObject("current_version")?.optString("version").orEmpty()
                val nameText = cleanExtensionName(rawName, if (slug.isNotBlank()) slug else guid)
                val summaryText = cleanSummaryText(rawSummary, rawDescription, nameText, guid)
                val perms = file.optJSONArray("permissions")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty() +
                    file.optJSONArray("host_permissions")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
                Found(
                    guid, nameText, summaryText, o.optString("icon_url").ifBlank { null }, file.optString("url"),
                    o.optLong("average_daily_users"), o.optJSONObject("ratings")?.optDouble("average") ?: 0.0, perms.distinct(), o.optString("url"),
                    version = version,
                )
            }.filter { it.xpi.isNotBlank() }
        } finally { c.disconnect() }
    }

    /** What a permission lets an add-on do, in plain words (the ones worth a second look). Null for harmless ones. */
    fun describe(p: String): String? = when {
        p == "<all_urls>" || p == "*://*/*" || p == "http://*/*" || p == "https://*/*" -> "Read and change everything on every website"
        p.contains("://") -> "Read and change your data on " + p.substringAfter("://").substringBefore('/').removePrefix("*.")
        else -> when (p) {
            "tabs", "activeTab" -> "See your open tabs"
            "history" -> "Read and change your browsing history"
            "bookmarks" -> "Read and change bookmarks"
            "downloads", "downloads.open" -> "Download files and open them"
            "cookies" -> "Read and change cookies"
            "webRequest", "webRequestBlocking", "declarativeNetRequest", "declarativeNetRequestWithHostAccess" -> "See and block what websites load"
            "clipboardRead" -> "Read your clipboard"
            "clipboardWrite" -> "Write to your clipboard"
            "geolocation" -> "Use your location"
            "notifications" -> "Show notifications"
            "nativeMessaging" -> "Talk to other apps"
            "privacy" -> "Change privacy settings"
            "proxy" -> "Route your traffic through a proxy"
            "management" -> "Manage other add-ons"
            "browsingData" -> "Clear browsing data"
            "webNavigation" -> "See which pages you visit"
            else -> null
        }
    }

    fun plain(perms: List<String>, origins: List<String> = emptyList()): List<String> =
        (origins + perms).mapNotNull { describe(it) }.distinct().let { l ->
            if (l.any { it.startsWith("Read and change everything") }) l.filterNot { it.startsWith("Read and change your data on") } else l
        }
}
