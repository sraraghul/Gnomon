@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.gnomon.platform

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.example.gnomon.data.local.GnomonDatabase
import com.example.gnomon.util.GnomonLogger
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.EventKit.EKEntityType
import platform.EventKit.EKEventStore
import platform.EventKit.EKReminder
import platform.Foundation.NSCharacterSet
import platform.Foundation.NSDate
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSISO8601DateFormatter
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.URLQueryAllowedCharacterSet
import platform.Foundation.create
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.stringByAddingPercentEncodingWithAllowedCharacters
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard
import kotlin.coroutines.resume

actual class PlatformActionBridge {
    actual fun getModelsDirectoryPath(): String {
        val docDir = NSFileManager.defaultManager.URLForDirectory(
            directory = NSDocumentDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = false,
            error = null
        )
        val modelsPath = requireNotNull(docDir?.path) + "/gnomon_models"
        NSFileManager.defaultManager.createDirectoryAtPath(
            path = modelsPath,
            withIntermediateDirectories = true,
            attributes = null,
            error = null
        )
        return modelsPath
    }

    actual fun getDatabaseBuilder(): RoomDatabase.Builder<GnomonDatabase> {
        val documentDirectory = NSFileManager.defaultManager.URLForDirectory(
            directory = NSDocumentDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = false,
            error = null
        )
        val dbPath = requireNotNull(documentDirectory?.path) + "/gnomon_vault.db"
        return Room.databaseBuilder<GnomonDatabase>(
            name = dbPath
        )
    }

    actual suspend fun readClipboardText(): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
        val pasteboard = UIPasteboard.generalPasteboard
        val text = pasteboard.string ?: (pasteboard.strings?.firstOrNull() as? String)
        GnomonLogger.d("IosBridge", "UIPasteboard read -> hasStrings=${pasteboard.hasStrings}, length=${text?.length ?: 0}")
        text
    }

    actual suspend fun openEmailComposer(
        to: String,
        subject: String,
        body: String
    ): ActionResult {
        val allowed = NSCharacterSet.URLQueryAllowedCharacterSet
        val encodedSubject = (subject as NSString).stringByAddingPercentEncodingWithAllowedCharacters(allowed) ?: ""
        val encodedBody = (body as NSString).stringByAddingPercentEncodingWithAllowedCharacters(allowed) ?: ""
        val mailtoUrl = NSURL.URLWithString("mailto:$to?subject=$encodedSubject&body=$encodedBody")
            ?: return ActionResult(false, "Invalid email URL format.")

        UIPasteboard.generalPasteboard.string = "To: $to\nSubject: $subject\n\n$body"

        return suspendCancellableCoroutine { cont ->
            if (UIApplication.sharedApplication.canOpenURL(mailtoUrl)) {
                UIApplication.sharedApplication.openURL(
                    url = mailtoUrl,
                    options = emptyMap<Any?, Any>(),
                    completionHandler = { success ->
                        if (success) {
                            cont.resume(ActionResult(true, "Opened iOS Mail composer for $to."))
                        } else {
                            cont.resume(ActionResult(true, "Draft copied to iOS Clipboard (Mail unavailable)."))
                        }
                    }
                )
            } else {
                // iOS Simulator does not ship with Apple Mail installed -> open web compose fallback
                val webUrl = NSURL.URLWithString(
                    "https://mail.google.com/mail/?view=cm&fs=1&to=$to&su=$encodedSubject&body=$encodedBody"
                )
                if (webUrl != null) {
                    UIApplication.sharedApplication.openURL(
                        url = webUrl,
                        options = emptyMap<Any?, Any>(),
                        completionHandler = {
                            cont.resume(ActionResult(true, "iOS Mail not installed on Simulator — opened Web Mail & copied draft to clipboard."))
                        }
                    )
                } else {
                    cont.resume(ActionResult(true, "Draft copied to iOS Clipboard for $to."))
                }
            }
        }
    }

    actual suspend fun createCalendarReminder(
        title: String,
        isoDateTime: String,
        notes: String
    ): ActionResult {
        val store = EKEventStore()
        return suspendCancellableCoroutine { cont ->
            store.requestFullAccessToRemindersWithCompletion { granted, error ->
                if (!granted || error != null) {
                    cont.resume(
                        ActionResult(
                            false,
                            "Reminders permission denied on iOS: ${error?.localizedDescription ?: "Not granted"}"
                        )
                    )
                    return@requestFullAccessToRemindersWithCompletion
                }

                val reminder = EKReminder.reminderWithEventStore(store).apply {
                    this.title = title
                    this.notes = "$notes\nScheduled for: $isoDateTime"
                    this.calendar = store.defaultCalendarForNewReminders()
                }

                val saved = store.saveReminder(reminder, commit = true, error = null)
                if (saved) {
                    cont.resume(ActionResult(true, "Saved '$title' to Apple Reminders."))
                } else {
                    cont.resume(ActionResult(false, "Failed to commit reminder to EventKit."))
                }
            }
        }
    }
}