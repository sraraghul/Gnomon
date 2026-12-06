package com.example.gnomon.agent

import com.example.gnomon.util.GnomonLogger
import com.llamatik.core.platform.LlamaBridge
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class LocalModelPreset(
    val id: String,
    val displayName: String,
    val fileName: String,
    val downloadUrl: String,
    val approxSizeLabel: String
)

sealed interface ModelLoadState {
    data object NotDownloaded : ModelLoadState
    data class Downloading(val progress: Float) : ModelLoadState
    data object ReadyToLoad : ModelLoadState
    data object LoadingIntoRam : ModelLoadState
    data class Loaded(val modelName: String) : ModelLoadState
    data class Error(val message: String) : ModelLoadState
}

class EmbeddedGgufEngine(
    private val modelsDirPath: String
) : LlmEngine {

    companion object {
        // Lightweight quantized models ideal for mobile & desktop
        val PRESETS = listOf(
            LocalModelPreset(
                id = "qwen2.5-1.5b",
                displayName = "Qwen 2.5 1.5B Instruct (Q4_K_M)",
                fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
                downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
                approxSizeLabel = "~1.1 GB"
            ),
            LocalModelPreset(
                id = "llama3.2-1b",
                displayName = "Llama 3.2 1B Instruct (Q4_K_M)",
                fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                approxSizeLabel = "~808 MB"
            )
        )
    }

    private val _state = MutableStateFlow<ModelLoadState>(ModelLoadState.NotDownloaded)
    val state: StateFlow<ModelLoadState> = _state.asStateFlow()

    private val inferenceMutex = Mutex()
    private val httpClient = HttpClient()

    override val isOffline: Boolean = true

    fun modelFilePath(preset: LocalModelPreset): String = "$modelsDirPath/${preset.fileName}"

    fun refreshState(preset: LocalModelPreset) {
        if (_state.value is ModelLoadState.Loaded) return
        val exists = SystemFileSystem.exists(Path(modelFilePath(preset)))
        _state.value = if (exists) ModelLoadState.ReadyToLoad else ModelLoadState.NotDownloaded
    }

    suspend fun downloadAndLoad(preset: LocalModelPreset) = withContext(Dispatchers.Default) {
        val targetPath = Path(modelFilePath(preset))
        val tempPath = Path("$modelsDirPath/${preset.fileName}.part")

        try {
            if (!SystemFileSystem.exists(targetPath)) {
                _state.value = ModelLoadState.Downloading(0f)
                httpClient.prepareGet(preset.downloadUrl).execute { response ->
                    val totalBytes = response.contentLength() ?: -1L
                    val channel = response.bodyAsChannel()
                    var downloaded = 0L
                    val buffer = ByteArray(64 * 1024)

                    SystemFileSystem.sink(tempPath).buffered().use { sink ->
                        while (!channel.isClosedForRead) {
                            val bytesRead = channel.readAvailable(buffer, 0, buffer.size)
                            if (bytesRead <= 0) break
                            sink.write(buffer, 0, bytesRead)
                            downloaded += bytesRead
                            if (totalBytes > 0) {
                                _state.value = ModelLoadState.Downloading(
                                    (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                )
                            }
                        }
                    }
                }
                SystemFileSystem.atomicMove(tempPath, targetPath)
            }

            _state.value = ModelLoadState.LoadingIntoRam
            val ok = LlamaBridge.initGenerateModel(targetPath.toString())
            if (ok) {
                _state.value = ModelLoadState.Loaded(preset.displayName)
            } else {
                _state.value = ModelLoadState.Error("LlamaBridge failed to initialize GGUF model.")
            }
        } catch (e: Exception) {
            runCatching { SystemFileSystem.delete(tempPath, mustExist = false) }
            _state.value = ModelLoadState.Error(e.message ?: "Download or load failed")
        }
    }

    override suspend fun complete(messages: List<ChatTurn>): Result<String> = runCatching {
        val currentState = _state.value
        check(currentState is ModelLoadState.Loaded) {
            "On-device GGUF model is not loaded yet. Open the Engine tab to download/load it."
        }

        val systemPrompt = messages.firstOrNull { it.role == "system" }?.content.orEmpty()
        val userPrompt = messages.lastOrNull { it.role == "user" }?.content.orEmpty()

        val formattedPrompt = """
            <|start_header_id|>system<|end_header_id|>
            $systemPrompt<|eot_id|>
            <|start_header_id|>user<|end_header_id|>
            $userPrompt<|eot_id|>
            <|start_header_id|>assistant<|end_header_id|>
            {
        """.trimIndent()

        inferenceMutex.withLock {
            withContext(Dispatchers.Default) {
                GnomonLogger.d("EmbeddedGGUF", "Running single-purpose inference...")
                val generated = LlamaBridge.generateWithContext(
                    systemPrompt = systemPrompt,
                    contextBlock = "",
                    userPrompt = "$userPrompt\n\nRespond ONLY with valid JSON starting with {"
                )
                GnomonLogger.d("EmbeddedGGUF", "Raw GGUF output: $generated")
                generated
            }
        }
    }

}