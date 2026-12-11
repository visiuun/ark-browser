package dev.vis.ark.browser

import dev.vis.ark.data.Prefs
import dev.vis.ark.data.Secrets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * The AI behind Summarize and Browse for me. Free Pollinations by default (no account, no key); or the user's
 * own OpenAI, Gemini, Claude, OpenRouter or any OpenAI-compatible service, with their key kept encrypted on
 * the phone. Pages are only ever sent when the user asks, and never from private tabs.
 */
object Ai {
    data class Provider(val id: String, val name: String, val defaultModel: String, val needsKey: Boolean, val keyHint: String = "")

    val providers = listOf(
        Provider("pollinations", "Free (Pollinations)", "openai", needsKey = false),
        Provider("openai", "OpenAI", "gpt-5-mini", needsKey = true, keyHint = "sk-…"),
        Provider("gemini", "Google Gemini", "gemini-2.5-flash", needsKey = true, keyHint = "AIza…"),
        Provider("anthropic", "Claude (Anthropic)", "claude-opus-5-5", needsKey = true, keyHint = "sk-ant-…"),
        Provider("openrouter", "OpenRouter", "openrouter/auto", needsKey = true, keyHint = "sk-or-…"),
        Provider("custom", "Other (OpenAI-compatible)", "", needsKey = false, keyHint = "Optional"),
    )

    val provider: Provider get() = providers.firstOrNull { it.id == Prefs.aiProvider } ?: providers[0]
    val model: String get() = Prefs.aiModel.trim().ifBlank { provider.defaultModel }
    val isFree get() = provider.id == "pollinations"

    /** Whether the chosen provider is set up enough to be called. */
    fun ready(): Boolean = when (provider.id) {
        "pollinations" -> true
        "custom" -> Prefs.aiBaseUrl.startsWith("http") && model.isNotBlank()
        else -> Secrets.has(keyName())
    }

    /** Each provider has its own saved key, so one is never sent to another. */
    fun keyName(id: String = provider.id) = "aiKey.$id"

    data class ValidationResult(
        val endpointOk: Boolean,
        val endpointMessage: String,
        val keyOk: Boolean,
        val keyMessage: String,
        val overallOk: Boolean,
        val summary: String,
    )

    /** Tests whether [apiKey] and endpoint work for [providerId] and [testModel]. */
    suspend fun validateKey(providerId: String, apiKey: String, baseUrl: String, testModel: String): ValidationResult = withContext(Dispatchers.IO) {
        if (providerId == "pollinations") {
            return@withContext ValidationResult(
                endpointOk = true,
                endpointMessage = "Pollinations server ready",
                keyOk = true,
                keyMessage = "Free tier (no key needed)",
                overallOk = true,
                summary = "Pollinations free service is ready",
            )
        }
        if (apiKey.isBlank() && providerId != "custom") {
            return@withContext ValidationResult(
                endpointOk = false,
                endpointMessage = "Provider selected: ${(providers.firstOrNull { it.id == providerId } ?: providers[0]).name}",
                keyOk = false,
                keyMessage = "API key is required",
                overallOk = false,
                summary = "Please enter your API key",
            )
        }

        val (ok, msg) = testApiKey(providerId, apiKey, baseUrl, testModel)
        if (ok) {
            ValidationResult(
                endpointOk = true, endpointMessage = "Endpoint connected",
                keyOk = true, keyMessage = msg,
                overallOk = true, summary = msg,
            )
        } else {
            ValidationResult(
                endpointOk = !msg.startsWith("Connection error"),
                endpointMessage = if (msg.startsWith("Connection error")) "Endpoint unreachable" else "Endpoint connected",
                keyOk = false,
                keyMessage = msg,
                overallOk = false,
                summary = msg,
            )
        }
    }

    private fun testApiKey(providerId: String, apiKey: String, baseUrl: String, testModel: String): Pair<Boolean, String> {
        if (providerId == "pollinations") return true to "Pollinations free service is ready"
        if (providerId == "custom" && baseUrl.isBlank()) return false to "Server address is required"
        if (apiKey.isBlank() && providerId != "custom") return false to "API key is required"
        val p = providers.firstOrNull { it.id == providerId } ?: providers[0]
        val m = testModel.ifBlank { p.defaultModel }
        val isAnthropic = providerId == "anthropic"
        val targetUrl = if (isAnthropic) "https://api.anthropic.com/v1/messages" else when (providerId) {
            "openai" -> "https://api.openai.com/v1/chat/completions"
            "gemini" -> "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
            "openrouter" -> "https://openrouter.ai/api/v1/chat/completions"
            else -> baseUrl.trim().trimEnd('/').let { if (it.endsWith("/chat/completions")) it else "$it/chat/completions" }
        }

        if (!targetUrl.startsWith("http://") && !targetUrl.startsWith("https://")) {
            return false to "Server address must start with http:// or https://"
        }

        var conn: HttpURLConnection? = null
        try {
            val body = if (isAnthropic) {
                JSONObject().put("model", m).put("max_tokens", 1).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "hi")))
            } else {
                JSONObject().put("model", m).put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "hi"))).put("max_tokens", 1)
            }

            conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true
                connectTimeout = 10_000; readTimeout = 15_000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", "Ark/${dev.vis.ark.BuildConfig.VERSION_NAME}")
                if (isAnthropic) {
                    setRequestProperty("x-api-key", apiKey)
                    setRequestProperty("anthropic-version", "2023-06-01")
                } else {
                    if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer $apiKey")
                    if (providerId == "openrouter") {
                        setRequestProperty("HTTP-Referer", "https://github.com/visiuun/ark-browser")
                        setRequestProperty("X-Title", "Ark")
                    }
                }
            }

            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code in 200..299) {
                return true to "API key verified"
            }
            val errText = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
            val parsedMsg = runCatching { JSONObject(errText ?: "").optJSONObject("error")?.optString("message") }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: errText?.take(120) ?: "HTTP $code"
            if (code == 401 || code == 403 || parsedMsg.contains("key", ignoreCase = true) || parsedMsg.contains("auth", ignoreCase = true) || parsedMsg.contains("user", ignoreCase = true)) {
                return false to "API key rejected: $parsedMsg"
            }
            return false to "Provider error (HTTP $code): $parsedMsg"
        } catch (e: Exception) {
            return false to "Connection error: ${e.message ?: e.javaClass.simpleName}"
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    /** Fetch available models from the provider in real time. */
    suspend fun fetchModels(providerId: String, apiKey: String, baseUrl: String): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            when (providerId) {
                "openai" -> {
                    if (apiKey.isBlank()) return@runCatching emptyList()
                    val json = get("https://api.openai.com/v1/models", mapOf("Authorization" to "Bearer $apiKey"))
                    val arr = json.optJSONArray("data") ?: JSONArray()
                    (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("id") }
                        .filter { it.startsWith("gpt") || it.startsWith("o1") || it.startsWith("o3") }
                        .sorted()
                }
                "openrouter" -> {
                    if (apiKey.isBlank()) return@runCatching emptyList()
                    val json = get("https://openrouter.ai/api/v1/models", mapOf("Authorization" to "Bearer $apiKey"))
                    val arr = json.optJSONArray("data") ?: JSONArray()
                    (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("id") }.sorted()
                }
                "gemini" -> {
                    if (apiKey.isBlank()) return@runCatching emptyList()
                    val json = get("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey", emptyMap())
                    val arr = json.optJSONArray("models") ?: JSONArray()
                    (0 until arr.length()).mapNotNull {
                        arr.optJSONObject(it)?.optString("name")?.removePrefix("models/")
                    }.filter { it.contains("gemini") }.sorted()
                }
                "anthropic" -> {
                    if (apiKey.isBlank()) return@runCatching emptyList()
                    val json = get(
                        "https://api.anthropic.com/v1/models",
                        mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01")
                    )
                    val arr = json.optJSONArray("data") ?: JSONArray()
                    (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("id") }.sorted()
                }
                "custom" -> {
                    if (baseUrl.isBlank()) return@runCatching emptyList()
                    val url = baseUrl.trim().trimEnd('/').let { if (it.endsWith("/models")) it else "$it/models" }
                    val headers = if (apiKey.isNotBlank()) mapOf("Authorization" to "Bearer $apiKey") else emptyMap()
                    val json = get(url, headers)
                    val arr = json.optJSONArray("data") ?: JSONArray()
                    (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("id") }.sorted()
                }
                "pollinations" -> {
                    listOf("openai", "openai-large", "qwen-coder", "llama", "mistral")
                }
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }

    private fun get(url: String, headers: Map<String, String>): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000; readTimeout = 15_000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    /** "gpt-5-mini via OpenAI", for the small print under an answer. */
    fun label(model: String) = if (isFree) "$model via Pollinations" else "$model via ${provider.name}"

    class Reply(val text: String, val model: String)

    /** One request: a system prompt, one user message, the model's text back. Call off the main thread. */
    suspend fun chat(system: String, user: String, maxTokens: Int = 1800): Reply = withContext(Dispatchers.IO) {
        if (!ready()) error("Set up your AI provider in Settings › AI")
        // Last line of defence for the free service's size cap: cut the end of the user message rather than fail.
        val msg = if (isFree && system.length + user.length > FREE_PROMPT_CHARS) user.take((FREE_PROMPT_CHARS - system.length).coerceAtLeast(1_000)) else user
        when (provider.id) {
            "anthropic" -> anthropic(system, msg, maxTokens)
            else -> openAiStyle(system, msg, maxTokens)
        }
    }

    /**
     * How much text one request may carry, system prompt included. Pollinations' free API rejects anything
     * over 16,000 characters (HTTP 413, counting the whole request), so stay well under it; your own provider
     * gets more room.
     */
    const val FREE_PROMPT_CHARS = 13_500
    val promptChars: Int get() = if (isFree) FREE_PROMPT_CHARS else 30_000

    private fun base(): String = when (provider.id) {
        "pollinations" -> "https://text.pollinations.ai/openai"
        "openai" -> "https://api.openai.com/v1/chat/completions"
        "gemini" -> "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
        "openrouter" -> "https://openrouter.ai/api/v1/chat/completions"
        else -> Prefs.aiBaseUrl.trim().trimEnd('/').let { if (it.endsWith("/chat/completions")) it else "$it/chat/completions" }
    }

    private fun openAiStyle(system: String, user: String, maxTokens: Int): Reply {
        val body = JSONObject()
            .put("model", model)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user)))
        // Reasoning models count their thinking against the limit, so leave room for it.
        when {
            isFree -> body.put("referrer", "ark-browser").put("private", true)
            provider.id == "openai" -> body.put("max_completion_tokens", maxTokens.coerceAtLeast(8000))
            else -> body.put("max_tokens", maxTokens.coerceAtLeast(8000))
        }
        val headers = buildMap {
            val key = Secrets.get(keyName())
            if (key.isNotBlank() && !isFree) put("Authorization", "Bearer $key")
            if (provider.id == "openrouter") { put("HTTP-Referer", "https://github.com/visiuun/ark-browser"); put("X-Title", "Ark") }
        }
        val json = post(base(), body, headers)
        val msg = json.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        return Reply(msg.optString("content"), json.optString("model", model).ifBlank { model })
    }

    private fun anthropic(system: String, user: String, maxTokens: Int): Reply {
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", maxTokens.coerceAtLeast(4000))
            .put("system", system)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", user)))
            .put("fallbacks", "default")
        val json = post(
            "https://api.anthropic.com/v1/messages", body,
            mapOf(
                "x-api-key" to Secrets.get(keyName()),
                "anthropic-version" to "2026-10-21",
                "anthropic-beta" to "server-side-fallback-2026-07-01",
            ),
        )
        if (json.optString("stop_reason") == "refusal") error("The AI declined to answer this one")
        val content = json.optJSONArray("content") ?: JSONArray()
        val text = (0 until content.length()).map { content.getJSONObject(it) }
            .filter { it.optString("type") == "text" }.joinToString("") { it.optString("text") }
        return Reply(text, json.optString("model", model))
    }

    private fun post(url: String, body: JSONObject, headers: Map<String, String>): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true
            connectTimeout = 15_000; readTimeout = 90_000
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("User-Agent", "Ark/${dev.vis.ark.BuildConfig.VERSION_NAME}")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            if (code == 429) error(if (isFree) "The free AI service is busy. Try again in a few seconds" else "Rate limited by ${provider.name}. Try again shortly")
            if (code == 401 || code == 403) error("${provider.name} didn't accept your API key")
            if (code !in 200..299) {
                val detail = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                    ?.let { runCatching { JSONObject(it).optJSONObject("error")?.optString("message") }.getOrNull() }
                error("AI service error (HTTP $code)" + (detail?.takeIf { it.isNotBlank() }?.let { ": ${it.take(120)}" } ?: ""))
            }
            return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }
}
