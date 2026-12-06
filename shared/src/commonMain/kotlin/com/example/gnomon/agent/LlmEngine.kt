package com.example.gnomon.agent

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class LlmConfig(
    val baseUrl: String = "http://localhost:11434/v1", // Default: Local Ollama
    val apiKey: String = "ollama",                     // Ollama ignores key; required for cloud
    val modelName: String = "qwen2.5:3b",              // Great 3B quantized model for JSON tools
    val isLocalOffline: Boolean = true
)

@Serializable
data class ChatTurn(
    val role: String,
    val content: String
)

interface LlmEngine {
    val isOffline: Boolean
    suspend fun complete(messages: List<ChatTurn>): Result<String>
}

// OpenAI compatible Chat Completions DTOs (works for Ollama, LM Studio, Groq, OpenAI)
@Serializable
private data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatTurn>,
    val temperature: Double = 0.1,
    @SerialName("response_format") val responseFormat: ResponseFormat? = ResponseFormat("json_object")
)

@Serializable
private data class ResponseFormat(val type: String)

@Serializable
private data class ChatCompletionResponse(
    val choices: List<Choice> = emptyList()
)

@Serializable
private data class Choice(
    val message: Message? = null
)

@Serializable
private data class Message(
    val role: String = "",
    val content: String? = null,
    val reasoning: String? = null
)


class OpenAiCompatibleEngine(
    private val configProvider: () -> LlmConfig
) : LlmEngine {

    private val jsonFormat = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val client = HttpClient {
        install(ContentNegotiation) {
            json(jsonFormat)
        }
    }

    override val isOffline: Boolean
        get() = configProvider().isLocalOffline

    override suspend fun complete(messages: List<ChatTurn>): Result<String> = runCatching {
        val config = configProvider()
        val endpoint = "${config.baseUrl.trimEnd('/')}/chat/completions"

        val response: ChatCompletionResponse = client.post(endpoint) {
            contentType(ContentType.Application.Json)
            if (config.apiKey.isNotBlank()) {
                header(HttpHeaders.Authorization, "Bearer ${config.apiKey}")
            }
            setBody(
                ChatCompletionRequest(
                    model = config.modelName,
                    messages = messages
                )
            )
        }.body()

        val msg = response.choices.firstOrNull()?.message
        val text = msg?.content?.takeIf { it.isNotBlank() } ?: msg?.reasoning

        text?.takeIf { it.isNotBlank() }
            ?: error("Empty response from LLM endpoint: $endpoint")
    }

}