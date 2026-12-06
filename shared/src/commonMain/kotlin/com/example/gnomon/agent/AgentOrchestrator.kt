package com.example.gnomon.agent

import com.example.gnomon.agent.model.ActionRisk
import com.example.gnomon.agent.model.AgentMessage
import com.example.gnomon.agent.model.GnomonToolCall
import com.example.gnomon.agent.model.PendingAction
import com.example.gnomon.data.local.ContextVaultDao
import com.example.gnomon.platform.PlatformActionBridge
import com.example.gnomon.util.GnomonLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.random.Random

/**
 * Envelope JSON every model turn must return.
 * Either `toolCall` is populated (to invoke an action) OR `reply` is populated (final answer).
 */
@Serializable
data class AgentEnvelope(
    val thought: String = "",
    val toolCall: GnomonToolCall? = null,
    val reply: String? = null
)

class AgentOrchestrator(
    private val llmEngine: LlmEngine,
    private val vaultDao: ContextVaultDao,
    private val platformBridge: PlatformActionBridge
) {
    private val _messages = MutableStateFlow(
        listOf(
            AgentMessage(
                id = "welcome",
                role = AgentMessage.Role.ASSISTANT,
                text = "Hi! I'm Gnomon, your local first personal agent. Ask me to summarize your clipboard, draft an email using your local Context Vault, or schedule a reminder."
            )
        )
    )
    val messages: StateFlow<List<AgentMessage>> = _messages.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val conversationHistory = mutableListOf<ChatTurn>()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        classDiscriminator = "type"
    }

    private suspend fun buildSystemPrompt(): String {
        val contacts = vaultDao.searchContacts("")
        val notes = vaultDao.searchNotes("")

        val vaultBlock = buildString {
            appendLine("LOCAL CONTEXT VAULT (use ONLY these real contacts/notes):")
            if (contacts.isEmpty()) appendLine("- Contacts: None saved yet.")
            else contacts.forEach { appendLine("- Contact: ${it.name} | Email: ${it.email} | Role: ${it.relationship}") }

            if (notes.isEmpty()) appendLine("- Notes: None saved yet.")
            else notes.forEach { appendLine("- Note: ${it.title} -> ${it.content}") }
        }

        return """
            You are Gnomon, a privacy-first personal assistant.
            Respond ONLY with a single JSON object. Focus strictly on the user's LATEST request.

            $vaultBlock

            Available toolCall objects (set "toolCall" to null if you are answering directly):
            1. {"type": "summarize_clipboard", "focus": "summary"}
            2. {"type": "draft_and_send_email", "toEmail": "<exact email from vault>", "recipientName": "<name>", "subject": "<subject>", "body": "<body>"}
            3. {"type": "schedule_reminder", "title": "<title>", "isoDateTime": "YYYY-MM-DDTHH:MM:SS", "notes": "<notes>"}

            Rules:
            - When drafting an email, ALWAYS use the exact email address from LOCAL CONTEXT VAULT above. Never invent @uni.edu or example addresses.
            - After receiving [Tool Observation], set "toolCall": null and write your final answer inside "reply".
            - Never repeat a tool that was already executed in this turn.
        """.trimIndent()
    }

    suspend fun sendUserMessage(userText: String) {
        if (userText.isBlank() || _isThinking.value) return

        appendMessage(
            AgentMessage(
                id = nextId(),
                role = AgentMessage.Role.USER,
                text = userText
            )
        )
        conversationHistory.add(ChatTurn("user", userText))
        runAgentLoop()
    }

    private suspend fun runAgentLoop() {
        _isThinking.value = true
        val executedReadTools = mutableSetOf<String>()
        var producedFinalOutput = false

        try {
            repeat(3) { _ ->
                val systemPrompt = buildSystemPrompt()
                // Keep only the most recent 4 turns so 1B local models stay focused on the latest command
                val recentTurns = conversationHistory.takeLast(4)
                val promptMessages = buildList {
                    add(ChatTurn("system", systemPrompt))
                    addAll(recentTurns)
                }

                val rawOutput = llmEngine.complete(promptMessages).getOrElse { err ->
                    appendMessage(
                        AgentMessage(
                            id = nextId(),
                            role = AgentMessage.Role.ASSISTANT,
                            text = "Model error: ${err.message}",
                            isOfflineInference = llmEngine.isOffline
                        )
                    )
                    producedFinalOutput = true
                    return
                }

                conversationHistory.add(ChatTurn("assistant", rawOutput))
                val envelope = parseEnvelope(rawOutput)
                val tool = envelope.toolCall

                if (tool == null) {
                    val finalReply = envelope.reply?.takeIf { it.isNotBlank() }
                        ?: "Done, though the model returned an empty reply. Please try rephrasing."
                    appendMessage(
                        AgentMessage(
                            id = nextId(),
                            role = AgentMessage.Role.ASSISTANT,
                            text = finalReply,
                            isOfflineInference = llmEngine.isOffline
                        )
                    )
                    producedFinalOutput = true
                    return
                }

                // Prevent infinite repeat of the same read tool (e.g., summarize_clipboard x3)
                val toolKey = tool::class.simpleName.orEmpty()
                if (tool.risk == ActionRisk.SAFE_READ && toolKey in executedReadTools) {
                    GnomonLogger.d("Orchestrator", "Blocked duplicate SAFE_READ tool: $toolKey")
                    val fallbackText = envelope.reply?.takeIf { it.isNotBlank() }
                        ?: "I checked your clipboard/context, but the model couldn't summarize further."
                    appendMessage(
                        AgentMessage(
                            id = nextId(),
                            role = AgentMessage.Role.ASSISTANT,
                            text = fallbackText,
                            isOfflineInference = llmEngine.isOffline
                        )
                    )
                    producedFinalOutput = true
                    return
                }

                if (tool.risk == ActionRisk.REQUIRES_APPROVAL) {
                    val pending = PendingAction(
                        id = nextId(),
                        toolCall = tool,
                        summaryLabel = describeAction(tool)
                    )
                    appendMessage(
                        AgentMessage(
                            id = nextId(),
                            role = AgentMessage.Role.ASSISTANT,
                            text = envelope.reply?.takeIf { it.isNotBlank() }
                                ?: "I've prepared this action for your approval:",
                            pendingAction = pending,
                            actionStatus = AgentMessage.ActionStatus.PENDING,
                            isOfflineInference = llmEngine.isOffline
                        )
                    )
                    producedFinalOutput = true
                    return
                } else {
                    executedReadTools.add(toolKey)
                    val observation = executeSafeReadTool(tool)
                    conversationHistory.add(
                        ChatTurn("user", "[Tool Observation]: $observation\nNow set toolCall to null and answer the user in \"reply\".")
                    )
                }
            }
        } finally {
            if (!producedFinalOutput) {
                appendMessage(
                    AgentMessage(
                        id = nextId(),
                        role = AgentMessage.Role.ASSISTANT,
                        text = "I completed the lookup step, but reached the reasoning limit. Please try again.",
                        isOfflineInference = llmEngine.isOffline
                    )
                )
            }
            _isThinking.value = false
        }
    }

    private suspend fun executeSafeReadTool(tool: GnomonToolCall): String {
        return when (tool) {
            is GnomonToolCall.LookupLocalContext -> {
                GnomonLogger.d("Orchestrator", "executeSafeReadTool -> $tool")
                val contacts = vaultDao.searchContacts(tool.query)
                val notes = vaultDao.searchNotes(tool.query)
                buildString {
                    appendLine("Contacts found (${contacts.size}):")
                    contacts.forEach { appendLine("- ${it.name} <${it.email}> (${it.relationship})") }
                    appendLine("Notes found (${notes.size}):")
                    notes.forEach { appendLine("- ${it.title}:${it.content}") }
                }
            }
            is GnomonToolCall.SummarizeClipboard -> {
                GnomonLogger.d("Orchestrator", "executeSafeReadTool -> $tool")
                val clip = platformBridge.readClipboardText()
                if (clip.isNullOrBlank()) {
                    "Clipboard is currently empty."
                } else {
                    "Clipboard content (focus on ${tool.focus}):\n\"\"\"\n$clip\n\"\"\""
                }
            }
            else -> "Unsupported read tool."
        }
    }

    suspend fun approveAction(messageId: String) {
        val targetMsg = _messages.value.find { it.id == messageId } ?: return
        val pending = targetMsg.pendingAction ?: return
        if (targetMsg.actionStatus != AgentMessage.ActionStatus.PENDING) return

        val result = when (val tool = pending.toolCall) {
            is GnomonToolCall.DraftAndSendEmail -> {
                GnomonLogger.d(
                    "Orchestrator",
                    "approveAction($messageId) executing tool=${pending.toolCall}"
                )
                platformBridge.openEmailComposer(tool.toEmail, tool.subject, tool.body)
            }
            is GnomonToolCall.ScheduleReminder -> {
                GnomonLogger.d(
                    "Orchestrator",
                    "approveAction($messageId) executing tool=${pending.toolCall}"
                )
                platformBridge.createCalendarReminder(tool.title, tool.isoDateTime, tool.notes)
            }
            else -> return
        }

        val newStatus = if (result.success) {
            AgentMessage.ActionStatus.EXECUTED
        } else {
            AgentMessage.ActionStatus.FAILED
        }

        updateMessage(messageId) {
            it.copy(actionStatus = newStatus)
        }
        appendMessage(
            AgentMessage(
                id = nextId(),
                role = AgentMessage.Role.SYSTEM_TOOL,
                text = result.message
            )
        )
        conversationHistory.add(ChatTurn("user", "[Action Executed]: ${result.message}"))
    }

    fun rejectAction(messageId: String) {
        updateMessage(messageId) {
            if (it.actionStatus == AgentMessage.ActionStatus.PENDING) {
                it.copy(actionStatus = AgentMessage.ActionStatus.REJECTED)
            } else it
        }
        conversationHistory.add(ChatTurn("user", "[Action Rejected by User]"))
    }

    private fun parseEnvelope(raw: String): AgentEnvelope {
        GnomonLogger.d("Orchestrator", "Parsing raw LLM output: $raw")

        // Extract JSON substring between first '{' and last '}'
        val startIdx = raw.indexOf('{')
        val endIdx = raw.lastIndexOf('}')
        val cleaned = if (startIdx != -1 && endIdx > startIdx) {
            raw.substring(startIdx, endIdx + 1)
        } else {
            raw.trim()
        }

        // 1. Try strict deserialization first
        runCatching {
            val parsed = json.decodeFromString<AgentEnvelope>(cleaned)
            GnomonLogger.d("Orchestrator", "Strict parse succeeded -> toolCall=${parsed.toolCall}")
            return parsed
        }.onFailure {
            GnomonLogger.d("Orchestrator", "Strict parse failed (${it.message}), trying tolerant fallback...")
        }

        // 2. Tolerant fallback for 1B-3B models
        return runCatching {
            val obj = json.parseToJsonElement(cleaned).jsonObject
            val thought = obj["thought"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val reply = obj["reply"]?.jsonPrimitive?.contentOrNull
            val coercedTool: GnomonToolCall? = when (val toolEl = obj["toolCall"]) {
                null, is JsonNull -> null
                is JsonPrimitive if toolEl.isString -> {
                    val lastUserMsg = conversationHistory.lastOrNull { it.role == "user" }?.content.orEmpty()
                    when (toolEl.content) {
                        "lookup_local_context" -> GnomonToolCall.LookupLocalContext(query = lastUserMsg)
                        "summarize_clipboard" -> GnomonToolCall.SummarizeClipboard()
                        else -> null
                    }
                }

                else -> runCatching { json.decodeFromJsonElement<GnomonToolCall>(toolEl) }.getOrNull()
            }

            GnomonLogger.d("Orchestrator", "Fallback parse -> coercedTool=$coercedTool, reply=$reply")
            AgentEnvelope(
                thought = thought,
                toolCall = coercedTool,
                reply = reply ?: if (coercedTool == null) cleaned else null
            )
        }.getOrElse { err ->
            GnomonLogger.e("Orchestrator", "Total JSON parse failure, treating as plain reply", err)
            AgentEnvelope(reply = raw)
        }
    }

    fun clearChat() {
        conversationHistory.clear()
        _messages.value = listOf(
            AgentMessage(
                id = nextId(),
                role = AgentMessage.Role.ASSISTANT,
                text = "Chat cleared. Ready for your next task!"
            )
        )
    }

    private fun describeAction(tool: GnomonToolCall): String = when (tool) {
        is GnomonToolCall.DraftAndSendEmail -> "Send Email to ${tool.toEmail} — \"${tool.subject}\""
        is GnomonToolCall.ScheduleReminder -> "Create Reminder: \"${tool.title}\" at ${tool.isoDateTime}"
        is GnomonToolCall.LookupLocalContext -> "Search Local Context: ${tool.query}"
        is GnomonToolCall.SummarizeClipboard -> "Read OS Clipboard"
    }

    private fun appendMessage(msg: AgentMessage) {
        _messages.update { it + msg }
    }

    private fun updateMessage(id: String, transform: (AgentMessage) -> AgentMessage) {
        _messages.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    private fun nextId(): String = "${Random.nextLong(100_000, 999_999)}"
}