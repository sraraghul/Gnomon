package com.example.gnomon.agent.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class ActionRisk {
    SAFE_READ,         // Clipboard read, local Room search -> executes immediately
    REQUIRES_APPROVAL  // Email send, Calendar insert -> pauses for Human-in-the-Loop confirmation
}

/**
 * Structured tool calls emitted by our LLM (local quantized or cloud fallback).
 */
@Serializable
sealed interface GnomonToolCall {
    val risk: ActionRisk

    @Serializable
    @SerialName("lookup_local_context")
    data class LookupLocalContext(
        val query: String
    ) : GnomonToolCall {
        override val risk: ActionRisk = ActionRisk.SAFE_READ
    }

    @Serializable
    @SerialName("summarize_clipboard")
    data class SummarizeClipboard(
        val focus: String = "key points and action items"
    ) : GnomonToolCall {
        override val risk: ActionRisk = ActionRisk.SAFE_READ
    }

    @Serializable
    @SerialName("draft_and_send_email")
    data class DraftAndSendEmail(
        val toEmail: String,
        val recipientName: String = "",
        val subject: String,
        val body: String
    ) : GnomonToolCall {
        override val risk: ActionRisk = ActionRisk.REQUIRES_APPROVAL
    }

    @Serializable
    @SerialName("schedule_reminder")
    data class ScheduleReminder(
        val title: String,
        val isoDateTime: String, // e.g. "2026-12-06T20:00:00"
        val notes: String = ""
    ) : GnomonToolCall {
        override val risk: ActionRisk = ActionRisk.REQUIRES_APPROVAL
    }
}

/**
 * Represents a pending high-stakes action waiting for user confirmation in the UI.
 */
data class PendingAction(
    val id: String,
    val toolCall: GnomonToolCall,
    val summaryLabel: String
)

/**
 * Chat message model for Gnomon's Compose Multiplatform UI.
 */
data class AgentMessage(
    val id: String,
    val role: Role,
    val text: String,
    val pendingAction: PendingAction? = null,
    val actionStatus: ActionStatus? = null,
    val isOfflineInference: Boolean = false
) {
    enum class Role { USER, ASSISTANT, SYSTEM_TOOL }
    enum class ActionStatus { PENDING, APPROVED, REJECTED, EXECUTED, FAILED }
}