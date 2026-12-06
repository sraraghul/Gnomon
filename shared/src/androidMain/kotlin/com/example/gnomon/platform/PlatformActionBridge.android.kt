package com.example.gnomon.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.example.gnomon.data.local.GnomonDatabase
import java.time.LocalDateTime
import java.time.ZoneId
import androidx.core.net.toUri

actual class PlatformActionBridge(
    private val context: Context
) {
    actual fun getModelsDirectoryPath(): String {
        return java.io.File(context.filesDir, "gnomon_models").apply { mkdirs() }.absolutePath
    }
    actual fun getDatabaseBuilder(): RoomDatabase.Builder<GnomonDatabase> {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath("gnomon_vault.db")
        return Room.databaseBuilder<GnomonDatabase>(
            context = appContext,
            name = dbFile.absolutePath
        )
    }

    actual suspend fun readClipboardText(): String? {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip: ClipData = clipboard?.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(context)?.toString()
    }

    actual suspend fun openEmailComposer(
        to: String,
        subject: String,
        body: String
    ): ActionResult {
        return try {
            val mailtoUri =
                "mailto:${Uri.encode(to)}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}".toUri()
            val intent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionResult(true, "Opened Android mail composer for $to.")
        } catch (e: Exception) {
            ActionResult(false, "No email app found or failed to launch: ${e.message}")
        }
    }

    actual suspend fun createCalendarReminder(
        title: String,
        isoDateTime: String,
        notes: String
    ): ActionResult {
        return try {
            val startMillis = runCatching {
                LocalDateTime.parse(isoDateTime)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            }.getOrElse { System.currentTimeMillis() + 3_600_000L }

            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, title)
                putExtra(CalendarContract.Events.DESCRIPTION, notes)
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMillis + 1_800_000L) // +30 mins
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ActionResult(true, "Opened Android Calendar to save '$title'.")
        } catch (e: Exception) {
            ActionResult(false, "Failed to open Calendar: ${e.message}")
        }
    }
}