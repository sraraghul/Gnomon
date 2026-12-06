package com.example.gnomon.platform

import androidx.room3.RoomDatabase
import com.example.gnomon.data.local.GnomonDatabase

data class ActionResult(
    val success: Boolean,
    val message: String
)

expect class PlatformActionBridge {
    fun getModelsDirectoryPath(): String
    fun getDatabaseBuilder(): RoomDatabase.Builder<GnomonDatabase>
    suspend fun readClipboardText(): String?
    suspend fun openEmailComposer(to: String, subject: String, body: String): ActionResult
    suspend fun createCalendarReminder(title: String, isoDateTime: String, notes: String): ActionResult
}