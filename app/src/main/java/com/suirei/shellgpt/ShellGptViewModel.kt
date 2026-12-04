package com.suirei.shellgpt

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.siwcgpt.EncryptedSiwcTokenStore
import com.example.siwcgpt.SiwcAuthRepository
import com.example.siwcgpt.SiwcChatRepository
import com.suirei.shellgpt.ui.TranscriptItem
import com.suirei.shellgpt.ui.TranscriptRole
import com.suirei.shellgpt.terminal.TermuxTerminalController
import com.suirei.shellgpt.terminal.TermuxEnvironmentManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ShellGptState(
    val messages: List<TranscriptItem> = listOf(
        TranscriptItem(
            role = TranscriptRole.ASSISTANT,
            text = "Selamat datang di ShellGPT. Hubungkan akun ChatGPT untuk memulai."
        )
    ),
    val connected: Boolean = false,
    val accountLabel: String = "",
    val models: List<SiwcChatRepository.Model> = emptyList(),
    val selectedModel: String = "",
    val busy: Boolean = false,
    val status: String = "Belum terhubung",
    val termuxReady: Boolean = false,
    val termuxStatus: String = "Menyiapkan lingkungan Termux..."
)

class ShellGptViewModel(application: Application) : AndroidViewModel(application) {
    private val tokenStore = EncryptedSiwcTokenStore(application)
    // Non-secret UI cache: model catalog and last selection survive process recreation.
    // Credentials remain exclusively in EncryptedSiwcTokenStore.
    private val modelPrefs = application.getSharedPreferences("shellgpt_model_cache", Application.MODE_PRIVATE)
    private val auth = SiwcAuthRepository(tokenStore, appName = "ShellGPT")
    private val chat = SiwcChatRepository(tokenStore) { auth.refreshSession() }
    private val termuxEnvironment = TermuxEnvironmentManager(application)
    val terminalController = TermuxTerminalController(application, termuxEnvironment)

    private val cachedModels: List<SiwcChatRepository.Model> = readCachedModels()
    private val _state = MutableStateFlow(
        ShellGptState(
            models = cachedModels,
            selectedModel = modelPrefs.getString("selected_model", "").orEmpty()
                .ifBlank { cachedModels.firstOrNull()?.slug.orEmpty() }
        )
    )
    val state: StateFlow<ShellGptState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            update { it.copy(termuxStatus = "Memasang Termux bootstrap ARM64...") }
            try {
                withContext(Dispatchers.IO) { termuxEnvironment.installIfNeeded() }
                update { it.copy(termuxReady = true, termuxStatus = "Termux siap · PREFIX=${termuxEnvironment.getPrefix().absolutePath}") }
            } catch (e: Exception) {
                update {
                    it.copy(
                        termuxReady = false,
                        termuxStatus = "Bootstrap belum siap: ${e.message ?: "asset bootstrap-aarch64.zip tidak tersedia"}"
                    )
                }
            }
        }
        if (tokenStore.siwcAccessToken().isNotBlank()) {
            _state.value = _state.value.copy(
                connected = true,
                accountLabel = "Akun tersimpan",
                status = "Memulihkan sesi SIWC tersimpan..."
            )
            loadModels()
        }
    }

    fun signIn(activity: Activity) {
        if (_state.value.busy) return
        viewModelScope.launch {
            update { it.copy(busy = true, status = "Menunggu autentikasi SIWC...") }
            try {
                val result = auth.signIn(activity)
                update {
                    it.copy(
                        connected = true,
                        accountLabel = result.email,
                        status = if (result.planUsageAllowed) "SIWC terhubung" else "Login berhasil, izin penggunaan ChatGPT belum diberikan",
                        busy = false
                    )
                }
                appendAssistant(
                    if (result.planUsageAllowed)
                        "Berhasil terhubung sebagai ${result.email}. Aku sedang memuat model yang tersedia."
                    else
                        "Identitas berhasil diverifikasi, tetapi izin chatgpt.tokens.use.direct belum diberikan. ChatGPT plan belum bisa digunakan."
                )
                if (result.planUsageAllowed) loadModels()
            } catch (e: Exception) {
                update { it.copy(busy = false, status = "Login gagal: ${e.message ?: "Kesalahan tidak diketahui"}") }
                appendAssistant("Login SIWC gagal: ${e.message ?: "Kesalahan tidak diketahui"}")
            }
        }
    }

    fun loadModels() {
        if (_state.value.busy) return
        viewModelScope.launch {
            update { it.copy(busy = true, status = "Memuat daftar model...") }
            try {
                val models = chat.listModels()
                writeCachedModels(models)
                val chosen = _state.value.selectedModel.takeIf { selected -> models.any { it.slug == selected } }
                    ?: models.firstOrNull()?.slug.orEmpty()
                modelPrefs.edit().putString("selected_model", chosen).apply()
                update {
                    it.copy(
                        models = models,
                        selectedModel = chosen,
                        busy = false,
                        status = if (models.isEmpty()) "Katalog model kosong" else "Model siap"
                    )
                }
            } catch (e: Exception) {
                val fallbackModels = readCachedModels()
                val cachedSelection = modelPrefs.getString("selected_model", "").orEmpty()
                    .takeIf { selected -> fallbackModels.any { it.slug == selected } }
                    ?: fallbackModels.firstOrNull()?.slug.orEmpty()
                if (fallbackModels.isNotEmpty()) {
                    update {
                        it.copy(
                            models = fallbackModels,
                            selectedModel = cachedSelection,
                            busy = false,
                            status = "Katalog model gagal dimuat; memakai model tersimpan"
                        )
                    }
                } else {
                    update { it.copy(busy = false, status = "Akun tersimpan; katalog model gagal dimuat: ${e.message}") }
                    appendAssistant("Akun masih tersimpan, tetapi daftar model gagal dimuat: ${e.message ?: "Kesalahan tidak diketahui"}. Tidak perlu login ulang.")
                }
            }
        }
    }

    fun selectModel(slug: String) {
        modelPrefs.edit().putString("selected_model", slug).apply()
        update { it.copy(selectedModel = slug) }
    }

    private fun readCachedModels(): List<SiwcChatRepository.Model> {
        val raw = modelPrefs.getString("models_json", null) ?: return emptyList()
        return try {
            val array = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val slug = item.optString("slug")
                    if (slug.isNotBlank()) add(
                        SiwcChatRepository.Model(slug, item.optString("display_name", slug))
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeCachedModels(models: List<SiwcChatRepository.Model>) {
        val array = org.json.JSONArray()
        models.forEach { model ->
            array.put(org.json.JSONObject()
                .put("slug", model.slug)
                .put("display_name", model.displayName))
        }
        modelPrefs.edit().putString("models_json", array.toString()).apply()
    }

    fun sendMessage(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || _state.value.busy) return
        if (!_state.value.connected) {
            appendUser(text)
            appendAssistant("Hubungkan akun ChatGPT terlebih dahulu melalui tombol Connect.")
            return
        }
        val model = _state.value.selectedModel
        if (model.isBlank()) {
            appendUser(text)
            appendAssistant("Belum ada model yang dipilih. Muat daftar model terlebih dahulu.")
            return
        }

        appendUser(text)
        appendAssistant("")
        update { it.copy(busy = true, status = "ChatGPT sedang merespons...") }

        viewModelScope.launch {
            try {
                val history = _state.value.messages
                    .dropLast(1) // exclude the empty assistant placeholder
                    .mapNotNull {
                        when (it.role) {
                            TranscriptRole.USER -> "user" to it.text
                            TranscriptRole.ASSISTANT -> "assistant" to it.text
                        }
                    }.toMutableList()

                val systemInstruction = """
                    You are ShellGPT, an Android assistant with one persistent shell hosted inside the
                    app-private Termux-compatible prefix. This is not Android's system shell and it is
                    not the full Termux Android app.
                    You can execute commands using the run_shell function tool. Use that tool whenever
                    the user's request requires inspecting or changing this private shell environment.
                    Do not tell the user to manually type commands into Terminal. The Terminal tab is
                    display-only and shows commands and output. After a tool result, interpret it and
                    either call run_shell again or provide a concise answer.
                    The package manager commands pkg, apt, and dpkg operate only inside ${'$'}PREFIX; they
                    do not install packages into Android's system partition. Python 3.14 is bundled.
                    pip is supplied separately by python-pip; install it with "pkg install -y python-pip"
                    only when the user asks for pip or a Python package that needs it. Do not run
                    "pkg upgrade" automatically.
                    ShellGPT supports termux-wake-lock/unlock and HTTP/HTTPS URL opening through
                    termux-open and termux-open-url. Do not claim support for Termux shared-storage
                    setup, local-file sharing, interactive repository selection, theme reload, or
                    termux-reset; those commands are intentionally disabled.
                    Never run destructive commands (rm, rm -rf, wipe, format, dd, reboot, reset),
                    change security settings, install/uninstall Android apps, modify system partitions,
                    or access private user data unless the user explicitly requests that exact action.
                    Do not invoke su or request root unless the user explicitly asks for a root operation.
                    Never use interactive commands that wait for keyboard input. Do not use exit because
                    the PTY must remain persistent. Keep commands focused and non-interactive.
                """.trimIndent()

                val input = org.json.JSONArray()
                input.put(org.json.JSONObject().put("role", "developer").put("content", systemInstruction))
                history.forEach { (role, content) ->
                    input.put(org.json.JSONObject().put("role", role).put("content", content))
                }

                var finished = false
                var round = 0
                while (!finished && round < 5) {
                    round++
                    val response = try {
                        chat.sendWithShellTool(model, input)
                    } catch (toolError: Exception) {
                        // Some SIWC model routes may accept ordinary Responses requests but
                        // reject function tools. Do not break all chat for that capability gap.
                        val message = toolError.message.orEmpty()
                        if (!message.contains("HTTP 400")) throw toolError

                        update { it.copy(status = "Model belum menerima Function Calling; memakai mode chat kompatibel...") }
                        val fallbackHistory = mutableListOf(
                            "developer" to (systemInstruction + "\\n\\nThe current model route rejected function calling. Do not claim to execute shell commands. Answer normally and explain that device command execution is temporarily unavailable on this model route.")
                        )
                        fallbackHistory.addAll(history)
                        val fallbackAnswer = chat.send(model, fallbackHistory) { /* final response is set below */ }
                        setLastAssistant(
                            fallbackAnswer +
                                "\\n\\n[Info] Request Function Calling ditolak oleh server. Chat biasa tetap tersedia, tetapi eksekusi terminal belum aktif." +
                                "\\n\\n[Detail HTTP 400] " + message
                        )
                        finished = true
                        break
                    }
                    val outputItems = response.optJSONArray("output") ?: org.json.JSONArray()
                    var toolCalls = 0
                    val toolResults = StringBuilder()
                    val assistantText = StringBuilder()

                    // Preserve the model's response items in the next request as required by Responses API.
                    for (i in 0 until outputItems.length()) {
                        val item = outputItems.optJSONObject(i) ?: continue
                        input.put(item)
                        when (item.optString("type")) {
                            "function_call" -> {
                                if (item.optString("name") != "run_shell") continue
                                toolCalls++
                                val callId = item.optString("call_id")
                                val args = try { org.json.JSONObject(item.optString("arguments")) }
                                    catch (_: Exception) { org.json.JSONObject() }
                                val command = args.optString("command").trim()
                                if (command.isBlank()) {
                                    input.put(org.json.JSONObject()
                                        .put("type", "function_call_output")
                                        .put("call_id", callId)
                                        .put("output", "ERROR: run_shell received an empty command"))
                                } else {
                                    setLastAssistant("Menyiapkan lingkungan Termux dan menjalankan:\n$command")
                                    withContext(Dispatchers.IO) { termuxEnvironment.installIfNeeded() }
                                    update { it.copy(termuxReady = true, termuxStatus = "Termux siap · PREFIX=${termuxEnvironment.getPrefix().absolutePath}") }
                                    val result = executeTerminalCommand(command)
                                    val resultText = "EXIT CODE: ${result.second}\nOUTPUT:\n${result.first.ifBlank { "(tidak ada output)" }}"
                                    input.put(org.json.JSONObject()
                                        .put("type", "function_call_output")
                                        .put("call_id", callId)
                                        .put("output", resultText))
                                    toolResults.append("$command\n$resultText\n\n")
                                }
                            }
                            "message" -> {
                                val content = item.optJSONArray("content") ?: org.json.JSONArray()
                                for (j in 0 until content.length()) {
                                    val part = content.optJSONObject(j) ?: continue
                                    if (part.optString("type") == "output_text") {
                                        assistantText.append(part.optString("text"))
                                    }
                                }
                            }
                        }
                    }

                    if (toolCalls == 0) {
                        val finalText = response.optString("output_text").ifBlank { assistantText.toString() }
                        setLastAssistant(finalText.ifBlank { "Respons model kosong." })
                        finished = true
                    } else {
                        // The tool outputs have been appended; ask the model to continue.
                        update { it.copy(status = "Perintah selesai; ChatGPT menganalisis hasil...") }
                    }
                }
                if (!finished) setLastAssistant("Batas 5 putaran tool tercapai. Silakan lanjutkan dengan instruksi berikutnya.")
                update { it.copy(busy = false, status = if (finished) "Selesai" else "Perlu dilanjutkan") }
            } catch (e: Exception) {
                update { it.copy(busy = false, status = "Permintaan gagal") }
                appendToLastAssistant("\n\n[Error] ${e.message ?: "Kesalahan tidak diketahui"}")
            }
        }
    }

    fun signOutLocal() {
        tokenStore.clearSiwcSession()
        update {
            it.copy(
                connected = false,
                accountLabel = "",
                models = emptyList(),
                selectedModel = "",
                status = "Token lokal dihapus. Sesi remote belum tentu dicabut."
            )
        }
        appendAssistant("Kredensial SIWC lokal telah dihapus. Untuk pencabutan sesi di sisi OpenAI, diperlukan alur revocation endpoint yang belum termasuk tahap ini.")
    }

    private fun appendUser(text: String) {
        update { it.copy(messages = it.messages + TranscriptItem(role = TranscriptRole.USER, text = text)) }
    }

    private fun appendAssistant(text: String) {
        update { it.copy(messages = it.messages + TranscriptItem(role = TranscriptRole.ASSISTANT, text = text)) }
    }

    private suspend fun executeTerminalCommand(command: String): Pair<String, Int> =
        suspendCancellableCoroutine { continuation ->
            terminalController.executeCommand(command, object : TermuxTerminalController.CommandCallback {
                override fun onComplete(output: String, exitCode: Int) {
                    if (continuation.isActive) continuation.resume(output to exitCode)
                }
                override fun onError(message: String) {
                    if (continuation.isActive) continuation.resumeWithException(IllegalStateException(message))
                }
            })
        }

    private fun setLastAssistant(text: String) {
        update { current ->
            val index = current.messages.indexOfLast { it.role == TranscriptRole.ASSISTANT }
            if (index < 0) current
            else {
                val copy = current.messages.toMutableList()
                copy[index] = copy[index].copy(text = text)
                current.copy(messages = copy)
            }
        }
    }

    private fun appendToLastAssistant(delta: String) {
        update { current ->
            val index = current.messages.indexOfLast { it.role == TranscriptRole.ASSISTANT }
            if (index < 0) current
            else {
                val copy = current.messages.toMutableList()
                copy[index] = copy[index].copy(text = copy[index].text + delta)
                current.copy(messages = copy)
            }
        }
    }

    private inline fun update(transform: (ShellGptState) -> ShellGptState) {
        _state.value = transform(_state.value)
    }

    override fun onCleared() {
        terminalController.close()
        super.onCleared()
    }

}
}PREFIX; they
                    do not install packages into Android's system partition. Python 3.14 is bundled.
                    pip is supplied separately by python-pip; install it with "pkg install -y python-pip"
                    only when the user asks for pip or a Python package that needs it. Do not run
                    "pkg upgrade" automatically.
                    ShellGPT supports termux-wake-lock/unlock and HTTP/HTTPS URL opening through
                    termux-open and termux-open-url. Do not claim support for Termux shared-storage
                    setup, local-file sharing, interactive repository selection, theme reload, or
                    termux-reset; those commands are intentionally disabled.
                    Never run destructive commands (rm, rm -rf, wipe, format, dd, reboot, reset),
                    change security settings, install/uninstall Android apps, modify system partitions,
                    or access private user data unless the user explicitly requests that exact action.
                    Do not invoke su or request root unless the user explicitly asks for a root operation.
                    Never use interactive commands that wait for keyboard input. Do not use exit because
                    the PTY must remain persistent. Keep commands focused and non-interactive.
                """.trimIndent()

                val input = org.json.JSONArray()
                input.put(org.json.JSONObject().put("role", "developer").put("content", systemInstruction))
                history.forEach { (role, content) ->
                    input.put(org.json.JSONObject().put("role", role).put("content", content))
                }

                var finished = false
                var round = 0
                while (!finished && round < 5) {
                    round++
                    val response = try {
                        chat.sendWithShellTool(model, input)
                    } catch (toolError: Exception) {
                        // Some SIWC model routes may accept ordinary Responses requests but
                        // reject function tools. Do not break all chat for that capability gap.
                        val message = toolError.message.orEmpty()
                        if (!message.contains("HTTP 400")) throw toolError

                        update { it.copy(status = "Model belum menerima Function Calling; memakai mode chat kompatibel...") }
                        val fallbackHistory = mutableListOf(
                            "developer" to (systemInstruction + "\\n\\nThe current model route rejected function calling. Do not claim to execute shell commands. Answer normally and explain that device command execution is temporarily unavailable on this model route.")
                        )
                        fallbackHistory.addAll(history)
                        val fallbackAnswer = chat.send(model, fallbackHistory) { /* final response is set below */ }
                        setLastAssistant(
                            fallbackAnswer +
                                "\\n\\n[Info] Request Function Calling ditolak oleh server. Chat biasa tetap tersedia, tetapi eksekusi terminal belum aktif." +
                                "\\n\\n[Detail HTTP 400] " + message
                        )
                        finished = true
                        break
                    }
                    val outputItems = response.optJSONArray("output") ?: org.json.JSONArray()
                    var toolCalls = 0
                    val toolResults = StringBuilder()
                    val assistantText = StringBuilder()

                    // Preserve the model's response items in the next request as required by Responses API.
                    for (i in 0 until outputItems.length()) {
                        val item = outputItems.optJSONObject(i) ?: continue
                        input.put(item)
                        when (item.optString("type")) {
                            "function_call" -> {
                                if (item.optString("name") != "run_shell") continue
                                toolCalls++
                                val callId = item.optString("call_id")
                                val args = try { org.json.JSONObject(item.optString("arguments")) }
                                    catch (_: Exception) { org.json.JSONObject() }
                                val command = args.optString("command").trim()
                                if (command.isBlank()) {
                                    input.put(org.json.JSONObject()
                                        .put("type", "function_call_output")
                                        .put("call_id", callId)
                                        .put("output", "ERROR: run_shell received an empty command"))
                                } else {
                                    setLastAssistant("Menyiapkan lingkungan Termux dan menjalankan:\n$command")
                                    withContext(Dispatchers.IO) { termuxEnvironment.installIfNeeded() }
                                    update { it.copy(termuxReady = true, termuxStatus = "Termux siap · PREFIX=${termuxEnvironment.getPrefix().absolutePath}") }
                                    val result = executeTerminalCommand(command)
                                    val resultText = "EXIT CODE: ${result.second}\nOUTPUT:\n${result.first.ifBlank { "(tidak ada output)" }}"
                                    input.put(org.json.JSONObject()
                                        .put("type", "function_call_output")
                                        .put("call_id", callId)
                                        .put("output", resultText))
                                    toolResults.append("$command\n$resultText\n\n")
                                }
                            }
                            "message" -> {
                                val content = item.optJSONArray("content") ?: org.json.JSONArray()
                                for (j in 0 until content.length()) {
                                    val part = content.optJSONObject(j) ?: continue
                                    if (part.optString("type") == "output_text") {
                                        assistantText.append(part.optString("text"))
                                    }
                                }
                            }
                        }
                    }

                    if (toolCalls == 0) {
                        val finalText = response.optString("output_text").ifBlank { assistantText.toString() }
                        setLastAssistant(finalText.ifBlank { "Respons model kosong." })
                        finished = true
                    } else {
                        // The tool outputs have been appended; ask the model to continue.
                        update { it.copy(status = "Perintah selesai; ChatGPT menganalisis hasil...") }
                    }
                }
                if (!finished) setLastAssistant("Batas 5 putaran tool tercapai. Silakan lanjutkan dengan instruksi berikutnya.")
                update { it.copy(busy = false, status = if (finished) "Selesai" else "Perlu dilanjutkan") }
            } catch (e: Exception) {
                update { it.copy(busy = false, status = "Permintaan gagal") }
                appendToLastAssistant("\n\n[Error] ${e.message ?: "Kesalahan tidak diketahui"}")
            }
        }
    }

    fun signOutLocal() {
        tokenStore.clearSiwcSession()
        update {
            it.copy(
                connected = false,
                accountLabel = "",
                models = emptyList(),
                selectedModel = "",
                status = "Token lokal dihapus. Sesi remote belum tentu dicabut."
            )
        }
        appendAssistant("Kredensial SIWC lokal telah dihapus. Untuk pencabutan sesi di sisi OpenAI, diperlukan alur revocation endpoint yang belum termasuk tahap ini.")
    }

    private fun appendUser(text: String) {
        update { it.copy(messages = it.messages + TranscriptItem(role = TranscriptRole.USER, text = text)) }
    }

    private fun appendAssistant(text: String) {
        update { it.copy(messages = it.messages + TranscriptItem(role = TranscriptRole.ASSISTANT, text = text)) }
    }

    private suspend fun executeTerminalCommand(command: String): Pair<String, Int> =
        suspendCancellableCoroutine { continuation ->
            terminalController.executeCommand(command, object : TermuxTerminalController.CommandCallback {
                override fun onComplete(output: String, exitCode: Int) {
                    if (continuation.isActive) continuation.resume(output to exitCode)
                }
                override fun onError(message: String) {
                    if (continuation.isActive) continuation.resumeWithException(IllegalStateException(message))
                }
            })
        }

    private fun setLastAssistant(text: String) {
        update { current ->
            val index = current.messages.indexOfLast { it.role == TranscriptRole.ASSISTANT }
            if (index < 0) current
            else {
                val copy = current.messages.toMutableList()
                copy[index] = copy[index].copy(text = text)
                current.copy(messages = copy)
            }
        }
    }

    private fun appendToLastAssistant(delta: String) {
        update { current ->
            val index = current.messages.indexOfLast { it.role == TranscriptRole.ASSISTANT }
            if (index < 0) current
            else {
                val copy = current.messages.toMutableList()
                copy[index] = copy[index].copy(text = copy[index].text + delta)
                current.copy(messages = copy)
            }
        }
    }

    private inline fun update(transform: (ShellGptState) -> ShellGptState) {
        _state.value = transform(_state.value)
    }

    override fun onCleared() {
        terminalController.close()
        super.onCleared()
    }

}
