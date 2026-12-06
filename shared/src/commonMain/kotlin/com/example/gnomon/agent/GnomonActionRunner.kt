package com.example.gnomon.agent

import com.example.gnomon.data.local.ContextVaultDao
import com.example.gnomon.platform.ActionResult
import com.example.gnomon.platform.PlatformActionBridge
import com.example.gnomon.util.GnomonLogger
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class EmailDraft(
    val toEmail: String = "",
    val recipientName: String = "",
    val subject: String = "",
    val body: String = ""
)

@Serializable
data class ClipboardSummary(
    val rawClipboard: String = "",
    val tldr: String = "",
    val actionItems: List<String> = emptyList()
)

@Serializable
data class ReminderDraft(
    val title: String = "",
    val isoDateTime: String = "2026-12-06T20:00:00",
    val notes: String = ""
)

data class SecretDuelTurn(
    val userQuestion: String,
    val gnomonReply: String
)


class GnomonActionRunner(
    private val llmEngine: LlmEngine,
    private val vaultDao: ContextVaultDao,
    private val platformBridge: PlatformActionBridge
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }


    // 1. SMART EMAIL DRAFTER (Grounded strictly in Room Context Vault)
    suspend fun generateEmailDraft(instruction: String): Result<EmailDraft> = runCatching {
        val contacts = vaultDao.searchContacts("")
        val notes = vaultDao.searchNotes("")

        val vaultContext = buildString {
            appendLine("CONTACTS:")
            contacts.forEach { appendLine("- ${it.name} <${it.email}> (${it.relationship})") }
            appendLine("NOTES:")
            notes.forEach { appendLine("- ${it.title}: ${it.content}") }
        }

        val systemPrompt = """
            You are an email drafting assistant.
            Use ONLY the exact email address from CONTACTS below that matches the recipient.
            Respond ONLY with valid JSON:
            {"toEmail": "exact@email.com", "recipientName": "Name", "subject": "Clear subject", "body": "Polite concise email body"}

            $vaultContext
        """.trimIndent()

        GnomonLogger.d("EmailWorkspace", "Generating email draft for: $instruction")
        val raw = llmEngine.complete(
            listOf(
                ChatTurn("system", systemPrompt),
                ChatTurn("user", instruction)
            )
        ).getOrThrow()

        GnomonLogger.d("EmailWorkspace", "Raw output: $raw")
        val parsed = json.decodeFromString<EmailDraft>(extractJsonObject(raw))

        // Safety check: if model left toEmail blank or hallucinated @uni.edu when a real match exists in vault
        val matchedContact = contacts.firstOrNull { c ->
            instruction.contains(c.name, ignoreCase = true) ||
                    c.name.split(" ").any { part -> part.length > 2 && instruction.contains(part, ignoreCase = true) }
        }
        if (matchedContact != null && !parsed.toEmail.equals(matchedContact.email, ignoreCase = true)) {
            GnomonLogger.d("EmailWorkspace", "Grounded toEmail to verified vault contact: ${matchedContact.email}")
            parsed.copy(toEmail = matchedContact.email, recipientName = matchedContact.name)
        } else {
            parsed
        }
    }

    suspend fun executeEmail(draft: EmailDraft): ActionResult {
        GnomonLogger.d("EmailWorkspace", "Executing OS mail composer -> ${draft.toEmail}")
        return platformBridge.openEmailComposer(draft.toEmail, draft.subject, draft.body)
    }

    // 2. CLIPBOARD BRIEF (Reads native OS clipboard + summarizes offline)
    suspend fun summarizeCurrentClipboard(focus: String = "key points and action items"): Result<ClipboardSummary> = runCatching {
        val clipText = platformBridge.readClipboardText()?.trim().orEmpty()
        GnomonLogger.d("ClipboardWorkspace", "Read OS clipboard (${clipText.length} chars)")
        check(clipText.isNotBlank()) { "Your OS clipboard is currently empty. Copy some text first!" }

        val systemPrompt = """
            Summarize the user's clipboard text concisely. Focus on: $focus.
            Respond ONLY with valid JSON:
            {"tldr": "1-2 sentence summary", "actionItems": ["bullet 1", "bullet 2"]}
        """.trimIndent()

        val raw = llmEngine.complete(
            listOf(
                ChatTurn("system", systemPrompt),
                ChatTurn("user", clipText)
            )
        ).getOrThrow()

        GnomonLogger.d("ClipboardWorkspace", "Raw summary output: $raw")
        val parsed = json.decodeFromString<ClipboardSummary>(extractJsonObject(raw))
        parsed.copy(rawClipboard = clipText)
    }

    // 3. CALENDAR REMINDER EXTRACTOR (Converts natural language -> ISO 8601 + OS Calendar)
    suspend fun generateReminderDraft(instruction: String): Result<ReminderDraft> = runCatching {
        val systemPrompt = """
            Extract a calendar reminder from the user's request. Today's date is 2026-12-01.
            Respond ONLY with valid JSON:
            {"title": "Short event title", "isoDateTime": "YYYY-MM-DDTHH:MM:SS", "notes": "Optional details"}
        """.trimIndent()

        GnomonLogger.d("ReminderWorkspace", "Extracting reminder for: $instruction")
        val raw = llmEngine.complete(
            listOf(
                ChatTurn("system", systemPrompt),
                ChatTurn("user", instruction)
            )
        ).getOrThrow()

        GnomonLogger.d("ReminderWorkspace", "Raw reminder output: $raw")
        json.decodeFromString<ReminderDraft>(extractJsonObject(raw))
    }

    // 4. PLAY WITH GNOMON
    companion object {
        private val SECRET_WORDS = listOf(
            "Telescope", "Submarine", "Penguin", "Cactus", "Guitar",
            "Volcano", "Compass", "Lighthouse", "Hourglass", "Satellite",
            "Pyramid", "Bicycle", "Camera", "Microphone", "Astronaut"
        )
    }

    fun pickRandomSecret(): String = SECRET_WORDS.random()

    suspend fun respondToSecretWordQuestion(
        secretWord: String,
        history: List<SecretDuelTurn>,
        userQuestion: String
    ): Result<String> = runCatching {
        val recent = history.takeLast(4).joinToString("\n") {
            "Player asked: \"${it.userQuestion}\" -> Gnomon answered: \"${it.gnomonReply}\""
        }

        val systemPrompt = """
            You are Gnomon, a witty on-device AI playing a guessing game.
            Your secret word is: "$secretWord".
            Rules:
            - Answer the player's Yes/No question or clue request truthfully in ONE short playful sentence (max 15 words).
            - NEVER say or reveal the secret word "$secretWord" unless the player guessed it!
            - Respond ONLY with valid JSON: {"reply": "Your short playful answer here"}
        """.trimIndent()

        GnomonLogger.d("SecretDuel", "Answering question for secret='$secretWord': $userQuestion")
        val raw = llmEngine.complete(
            listOf(
                ChatTurn("system", systemPrompt),
                ChatTurn("user", "Recent turns:\n$recent\n\nPlayer asks: $userQuestion")
            )
        ).getOrThrow()

        GnomonLogger.d("SecretDuel", "Raw game output: $raw")
        extractCleanReply(raw)
    }

    private fun extractCleanReply(raw: String): String {
        val cleaned = extractJsonObject(raw)
        // Trying parsing {"reply": "..."} or {"answer": "..."} via JsonObject
        val parsedValue = runCatching {
            val obj = json.parseToJsonElement(cleaned) as? kotlinx.serialization.json.JsonObject
            obj?.values?.firstOrNull()?.let { el ->
                (el as? kotlinx.serialization.json.JsonPrimitive)?.content
            }
        }.getOrNull()

        if (!parsedValue.isNullOrBlank()) return parsedValue.trim()

        // Fallback: strip any stray JSON key prefixes/braces if truncated
        return raw.trim()
            .removePrefix("{")
            .removeSuffix("}")
            .substringAfter(":", raw)
            .trim()
            .removePrefix("\"")
            .removeSuffix("\"")
            .trim()
    }

    suspend fun executeReminder(draft: ReminderDraft): ActionResult {
        GnomonLogger.d("ReminderWorkspace", "Executing OS calendar reminder -> ${draft.title} @ ${draft.isoDateTime}")
        return platformBridge.createCalendarReminder(draft.title, draft.isoDateTime, draft.notes)
    }

    private fun extractJsonObject(raw: String): String {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        return if (start != -1 && end > start) raw.substring(start, end + 1) else raw.trim()
    }
}