package com.example.gnomon.platform

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.example.gnomon.data.local.GnomonDatabase
import com.example.gnomon.util.GnomonLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

actual class PlatformActionBridge {
    actual fun getModelsDirectoryPath(): String {
        return File(System.getProperty("user.home"), ".gnomon/models").apply { mkdirs() }.absolutePath
    }

    actual fun getDatabaseBuilder(): RoomDatabase.Builder<GnomonDatabase> {
        val gnomonDir = File(System.getProperty("user.home"), ".gnomon").apply { mkdirs() }
        val dbFile = File(gnomonDir, "gnomon_vault.db")
        return Room.databaseBuilder<GnomonDatabase>(
            name = dbFile.absolutePath
        )
    }

    actual suspend fun readClipboardText(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val clipboard = Toolkit.getDefaultToolkit().systemClipboard
            if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                clipboard.getData(DataFlavor.stringFlavor) as? String
            } else null
        }.getOrNull()
    }

    actual suspend fun openEmailComposer(
        to: String,
        subject: String,
        body: String
    ): ActionResult = withContext(Dispatchers.IO) {
        GnomonLogger.d("DesktopBridge", "openEmailComposer(to=$to, subject=$subject)")
        val encSubject = URLEncoder.encode(subject, StandardCharsets.UTF_8).replace("+", "%20")
        val encBody = URLEncoder.encode(body, StandardCharsets.UTF_8).replace("+", "%20")

        // Copy draft to clipboard as a safety net
        runCatching {
            val selection = java.awt.datatransfer.StringSelection("To: $to\nSubject: $subject\n\n$body")
            Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, null)
        }

        // native mailto first, fallback to browser compose URL if no local mail account is configured
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MAIL)) {
                Desktop.getDesktop().mail(URI("mailto:$to?subject=$encSubject&body=$encBody"))
                return@withContext ActionResult(true, "Opened Desktop mail composer for $to (also copied draft to clipboard).")
            }
        }

        return@withContext runCatching {
            val gmailWebUri = URI("https://mail.google.com/mail/?view=cm&fs=1&to=$to&su=$encSubject&body=$encBody")
            Desktop.getDesktop().browse(gmailWebUri)
            ActionResult(true, "Opened web mail composer for $to (and copied draft to clipboard).")
        }.getOrElse { e ->
            ActionResult(true, "Draft copied to clipboard for $to (no local mail app configured: ${e.message}).")
        }
    }

    actual suspend fun createCalendarReminder(
        title: String,
        isoDateTime: String,
        notes: String
    ): ActionResult = withContext(Dispatchers.IO) {
        try {
            val dtStart = runCatching {
                LocalDateTime.parse(isoDateTime)
                    .format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
            }.getOrElse {
                LocalDateTime.now().plusHours(1)
                    .format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
            }

            val icsContent = """
                BEGIN:VCALENDAR
                VERSION:2.0
                PRODID:-//Gnomon KMP Agent//EN
                BEGIN:VEVENT
                UID:${UUID.randomUUID()}@gnomon.local
                DTSTAMP:${dtStart}
                DTSTART:${dtStart}
                SUMMARY:$title
                DESCRIPTION:$notes
                END:VEVENT
                END:VCALENDAR
            """.trimIndent()

            val icsFile = File(System.getProperty("java.io.tmpdir"), "gnomon_reminder_${System.currentTimeMillis()}.ics")
            icsFile.writeText(icsContent)

            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(icsFile)
            }
            ActionResult(true, "Created calendar invite (.ics) and opened Calendar for '$title'.")
        } catch (e: Exception) {
            ActionResult(false, "Failed to create Desktop reminder: ${e.message}")
        }
    }
}