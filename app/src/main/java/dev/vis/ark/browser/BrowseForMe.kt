package dev.vis.ark.browser

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * "Browse for me": the question goes to a search engine, Ark quietly opens the top results in the
 * background, reads them, and one cited answer comes back. The background tabs are closed again.
 *
 * Only runs when the user asks for it, never in private mode.
 */
object BrowseForMe {
    data class Source(val title: String, val url: String) {
        val host: String get() = runCatching { Uri.parse(url).host.orEmpty().removePrefix("www.") }.getOrDefault(url)
    }

    sealed interface State {
        data object Idle : State
        data class Working(val step: String, val progress: Int) : State
        data class Done(val answer: String, val sources: List<Source>, val model: String) : State
        data class Failed(val message: String) : State
    }

    var state by mutableStateOf<State>(State.Idle)
        private set
    var query by mutableStateOf("")
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun start(q: String) {
        if (q.isBlank()) return
        if (state is State.Working) return
        query = q.trim()
        state = State.Working("Searching the web…", 4)
        scope.launch {
            try {
                val results = withContext(Dispatchers.IO) { search(query) }.take(5)
                if (results.isEmpty()) {
                    state = State.Failed("The search engine returned nothing useful.")
                    return@launch
                }
                val pages = ArrayList<Pair<Source, String>>()
                results.forEachIndexed { i, src ->
                    state = State.Working("Reading ${i + 1} of ${results.size} · ${src.host}", 8 + (i + 1) * 70 / results.size)
                    val tab = withContext(Dispatchers.Main) { Browser.newTab(src.url, select = false, space = 0L) }
                    val text = readTab(tab)
                    withContext(Dispatchers.Main) { runCatching { Browser.close(tab, undoable = false, wake = false) } }
                    if (!text.isNullOrBlank() && text.length > 250) pages += src to text
                }
                if (pages.isEmpty()) {
                    state = State.Failed("Ark couldn't read those pages. Try a different question.")
                    return@launch
                }
                state = State.Working("Writing the answer…", 92)
                val a = withContext(Dispatchers.IO) { AiSummary.browse(query, pages) }
                state = State.Done(a.first, pages.map { it.first }, a.second)
            } catch (t: Throwable) {
                state = State.Failed(t.message ?: "Something went wrong")
            }
        }
    }

    fun close() {
        state = State.Idle
    }

    // ------------------------------------------------------------------ reading

    private suspend fun readTab(tab: Tab): String? = withTimeoutOrNull(22_000) {
        while (true) {
            val text = withContext(Dispatchers.Main) { requestText(tab) }
            if (text != null && text.length > 250) return@withTimeoutOrNull text
            delay(500)
        }
        @Suppress("UNREACHABLE_CODE") null
    }

    private suspend fun requestText(tab: Tab): String? = suspendCancellableCoroutine { cont ->
        val started = runCatching { tab.requestText { o -> cont.resume(o.optString("text").orEmpty()) } }.getOrDefault(false)
        if (!started) cont.resume(null)
    }

    // ------------------------------------------------------------------ search

    private fun search(q: String): List<Source> {
        val enc = URLEncoder.encode(q, "UTF-8")
        val html = httpGet("https://html.duckduckgo.com/html/?q=$enc")
            ?: httpGet("https://lite.duckduckgo.com/lite/?q=$enc")
            ?: return emptyList()
        val out = LinkedHashMap<String, Source>()
        val anchors = Regex("""<a\s+([^>]*class="result__a"[^>]*)>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
        for (m in anchors.findAll(html)) {
            val attrs = m.groupValues[1]
            val href = Regex("""href="([^"]+)"""").find(attrs)?.groupValues?.get(1) ?: continue
            val url = unwrap(href) ?: continue
            val title = clean(m.groupValues[2])
            if (title.isBlank()) continue
            val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
            if (host.isBlank()) continue
            if (out.values.count { it.host == host } >= 2) continue
            out[url] = Source(title, url)
            if (out.size >= 8) break
        }
        if (out.isEmpty()) {
            val lite = Regex("""<a\s+[^>]*class="result-link"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
            for (m in lite.findAll(html)) {
                val url = unwrap(m.groupValues[1]) ?: continue
                out[url] = Source(clean(m.groupValues[2]), url)
                if (out.size >= 8) break
            }
        }
        return out.values.toList()
    }

    private fun unwrap(href: String): String? {
        var h = href.trim()
        if (h.startsWith("//")) h = "https:$h"
        if (h.contains("duckduckgo.com/l/") || h.contains("duckduckgo.com/y.js")) {
            return runCatching { Uri.parse(h).getQueryParameter("uddg") }.getOrNull()?.takeIf { it.startsWith("http") }
        }
        if (!h.startsWith("http://") && !h.startsWith("https://")) return null
        if (h.contains("duckduckgo.com")) return null
        return h
    }

    private fun clean(s: String): String = s
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ").trim()

    private fun httpGet(url: String): String? = runCatching {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000; readTimeout = 20_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126 Mobile Safari/537.36")
            setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        }
        try {
            if (c.responseCode !in 200..299) null
            else c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }.getOrNull()
}
