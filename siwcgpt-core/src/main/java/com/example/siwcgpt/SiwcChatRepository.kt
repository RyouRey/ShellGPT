package com.example.siwcgpt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** ChatGPT plan inference through the public Responses API. Never logs credentials. */
class SiwcChatRepository(private val secure: SiwcTokenStore, private val refresh: suspend () -> Boolean = { false }) {
    data class Model(val slug: String, val displayName: String)
    private val refreshMutex = Mutex()
    private suspend fun refreshOnce(): Boolean = refreshMutex.withLock { refresh() }

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    suspend fun listModels(): List<Model> = withContext(Dispatchers.IO) {
        requirePlanPermission()
        val req = Request.Builder().url("https://api.openai.com/v1/models")
            .header("Authorization", "Bearer ${secure.siwcAccessToken()}").get().build()
        var call = http.newCall(req).execute()
        if (call.code == 401) {
            call.close()
            if (refreshOnce()) {
                val retry = req.newBuilder().header("Authorization", "Bearer ${secure.siwcAccessToken()}").build()
                call = http.newCall(retry).execute()
            }
        }
        call.use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw apiError(response.code, body)
            val arr = JSONObject(body).optJSONArray("models") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    if (item.optString("visibility") == "list") {
                        val slug = item.optString("slug")
                        if (slug.isNotBlank()) add(Model(slug, item.optString("display_name", slug)))
                    }
                }
            }
        }
    }


    suspend fun send(model: String, history: List<Pair<String, String>>, onDelta: (String) -> Unit): String {
        requirePlanPermission()
        require(model.isNotBlank()) { "Model belum dipilih" }
        val input = JSONArray()
        history.forEach { (role, text) ->
            if (role == "user" || role == "assistant" || role == "system" || role == "developer") {
                input.put(JSONObject().put("role", role).put("content", text))
            }
        }
        val payload = JSONObject().put("model", model).put("input", input)
            .put("store", false).put("stream", true)
        var response = postStreaming(payload)
        if (response.first == 401 && refreshOnce()) response = postStreaming(payload)
        if (response.first !in 200..299) throw apiError(response.first, response.second)
        return parseTextStream(response.second, onDelta)
    }

    private suspend fun postStreaming(payload: JSONObject): Pair<Int, String> = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.openai.com/v1/responses")
            .header("Authorization", "Bearer ${secure.siwcAccessToken()}")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        http.newCall(request).execute().use { res -> res.code to (res.body?.string().orEmpty()) }
    }

    private fun parseTextStream(raw: String, onDelta: (String) -> Unit): String {
        val result = StringBuilder()
        var completed = false
        raw.lineSequence().forEach { line ->
            if (!line.startsWith("data:")) return@forEach
            val data = line.removePrefix("data:").trim()
            if (data.isBlank() || data == "[DONE]") return@forEach
            val event = try { JSONObject(data) } catch (_: Exception) { return@forEach }
            when (event.optString("type")) {
                "response.output_text.delta" -> {
                    val delta = event.optString("delta")
                    if (delta.isNotEmpty()) { result.append(delta); onDelta(delta) }
                }
                "response.failed" -> {
                    val err = event.optJSONObject("response")?.optJSONObject("error")
                    throw IllegalStateException(err?.optString("message") ?: "Respons AI gagal")
                }
                "error" -> throw IllegalStateException(event.optJSONObject("error")?.optString("message") ?: "Stream API error")
                "response.completed" -> completed = true
            }
        }
        if (!completed) throw IllegalStateException("Stream berakhir sebelum response.completed")
        return result.toString()
    }

    private fun requirePlanPermission() {
        if ("chatgpt.tokens.use.direct" !in secure.siwcScopes())
            throw IllegalStateException("Izin penggunaan paket ChatGPT tidak tersedia. Silakan login ulang dan setujui izin yang diminta.")
        if (secure.siwcAccessToken().isBlank()) throw IllegalStateException("Belum login SIWC")
    }


    /**
     * Send a Responses API request with a real function tool. The caller appends
     * response.output items and function_call_output items to the next input turn.
     */
    /**
     * Stream a Responses API function-tool turn and return the completed response object.
     * The gateway requires stream=true; parsing the SSE response as one JSON object is invalid.
     */
    suspend fun sendWithShellTool(model: String, input: JSONArray): JSONObject = withContext(Dispatchers.IO) {
        requirePlanPermission()
        require(model.isNotBlank()) { "Model belum dipilih" }

        val parameters = JSONObject()
            .put("type", "object")
            .put("properties", JSONObject().put("command",
                JSONObject().put("type", "string").put("description", "Shell command to execute")))
            .put("required", JSONArray().put("command"))
            .put("additionalProperties", false)
        val tool = JSONObject()
            .put("type", "function")
            .put("name", "run_shell")
            .put("description", "Execute a non-interactive command in ShellGPT's one persistent app-private Termux-compatible shell session.")
            .put("parameters", parameters)
            .put("strict", true)
        val payload = JSONObject()
            .put("model", model)
            .put("input", input)
            .put("tools", JSONArray().put(tool))
            .put("tool_choice", "auto")
            .put("store", false)
            .put("stream", true)

        suspend fun execute(): Pair<Int, String> = withContext(Dispatchers.IO) {
            val request = Request.Builder().url("https://api.openai.com/v1/responses")
                .header("Authorization", "Bearer ${secure.siwcAccessToken()}")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            http.newCall(request).execute().use { res -> res.code to (res.body?.string().orEmpty()) }
        }

        var result = execute()
        if (result.first == 401 && refreshOnce()) result = execute()
        if (result.first !in 200..299) throw apiError(result.first, result.second)

        var completedResponse: JSONObject? = null
        var streamError: String? = null
        result.second.lineSequence().forEach { line ->
            if (!line.startsWith("data:")) return@forEach
            val data = line.removePrefix("data:").trim()
            if (data.isBlank() || data == "[DONE]") return@forEach
            val event = try { JSONObject(data) } catch (_: Exception) { return@forEach }
            when (event.optString("type")) {
                "response.completed" -> completedResponse = event.optJSONObject("response")
                "response.failed" -> {
                    val response = event.optJSONObject("response")
                    streamError = response?.optJSONObject("error")?.optString("message") ?: "Respons AI gagal"
                }
                "error" -> streamError = event.optJSONObject("error")?.optString("message") ?: "Stream API error"
            }
        }
        if (streamError != null) throw IllegalStateException(streamError!!)
        completedResponse ?: throw IllegalStateException("Stream berakhir tanpa event response.completed")
    }

    private fun apiError(code: Int, body: String): Exception {
        val message = try {
            val root = JSONObject(body)
            root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: root.optString("message", "Permintaan API gagal")
        } catch (_: Exception) { "Permintaan API gagal" }
        val hint = when (code) {
            401 -> "Token tidak valid atau kedaluwarsa. Login SIWC ulang."
            403 -> "Akses ChatGPT plan ditolak untuk akun/sesi ini."
            429 -> "Batas penggunaan atau rate limit tercapai. Coba lagi nanti."
            else -> message
        }
        val diagnostic = body.trim().take(1200).ifBlank { "(server tidak mengirim detail error)" }
        return IllegalStateException("HTTP $code: $hint | Detail server: $diagnostic")
    }
}
