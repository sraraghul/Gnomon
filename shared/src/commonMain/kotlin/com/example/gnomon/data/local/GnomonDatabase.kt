@file:Suppress("EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA_WARNING")

package com.example.gnomon.data.local

import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Delete
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow

// 1. Entities: What Gnomon remembers locally on your device
@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val email: String,
    val relationship: String // e.g., "Thesis Advisor", "Team Lead", "Mom"
)

@Entity(tableName = "context_notes")
data class ContextNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val updatedAtMillis: Long
)

// 2. DAO: How the Agent & UI query the Context Vault
@Dao
interface ContextVaultDao {
    @Query("SELECT * FROM contacts ORDER BY name ASC")
    fun observeContacts(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts WHERE name LIKE '%' || :query || '%' OR relationship LIKE '%' || :query || '%'")
    suspend fun searchContacts(query: String): List<ContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContact(contact: ContactEntity)

    @Delete
    suspend fun deleteContact(contact: ContactEntity)

    @Query("SELECT * FROM context_notes ORDER BY updatedAtMillis DESC")
    fun observeNotes(): Flow<List<ContextNoteEntity>>

    @Query("SELECT * FROM context_notes WHERE title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%'")
    suspend fun searchNotes(query: String): List<ContextNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: ContextNoteEntity)

    @Delete
    suspend fun deleteNote(note: ContextNoteEntity)
}

// 3. Database & Room 3 Constructor
@Database(
    entities = [ContactEntity::class, ContextNoteEntity::class],
    version = 1
)
@ConstructedBy(GnomonDatabaseConstructor::class)
abstract class GnomonDatabase : RoomDatabase() {
    abstract fun contextVaultDao(): ContextVaultDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT", "KotlinNoActualForExpect")
expect object GnomonDatabaseConstructor : RoomDatabaseConstructor<GnomonDatabase> {
    override fun initialize(): GnomonDatabase
}

// 4. Shared Builder Finalizer (called from Android, iOS, and Desktop)
fun buildGnomonDatabase(
    builder: RoomDatabase.Builder<GnomonDatabase>
): GnomonDatabase {
    return builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}