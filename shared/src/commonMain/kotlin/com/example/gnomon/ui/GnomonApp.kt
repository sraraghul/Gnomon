package com.example.gnomon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gnomon.agent.EmbeddedGgufEngine
import com.example.gnomon.agent.GnomonActionRunner
import com.example.gnomon.agent.LlmConfig
import com.example.gnomon.agent.LlmEngine
import com.example.gnomon.agent.LocalModelPreset
import com.example.gnomon.agent.ModelLoadState
import com.example.gnomon.agent.OpenAiCompatibleEngine
import com.example.gnomon.data.local.ContactEntity
import com.example.gnomon.data.local.ContextNoteEntity
import com.example.gnomon.data.local.ContextVaultDao
import com.example.gnomon.data.local.buildGnomonDatabase
import com.example.gnomon.platform.PlatformActionBridge
import kotlinx.coroutines.launch
import kotlin.time.Clock

private enum class GnomonTab(val label: String) {
    AGENT("Agent"),
    VAULT("Context Vault"),
    SETTINGS("Engine")
}

private enum class EngineMode {
    EMBEDDED_GGUF,
    CLOUD_API
}

@Composable
fun GnomonApp(platformBridge: PlatformActionBridge) {
    val database = remember { buildGnomonDatabase(platformBridge.getDatabaseBuilder()) }
    val vaultDao = remember { database.contextVaultDao() }

    var engineMode by remember { mutableStateOf(EngineMode.EMBEDDED_GGUF) }
    var llmConfig by remember {
        mutableStateOf(
            LlmConfig(
                baseUrl = "https://api.groq.com/openai/v1",
                apiKey = "",
                modelName = "openai/gpt-oss-120b",
                isLocalOffline = false
            )
        )
    }
    var selectedPreset by remember { mutableStateOf(EmbeddedGgufEngine.PRESETS.first()) }

    val embeddedEngine = remember {
        EmbeddedGgufEngine(platformBridge.getModelsDirectoryPath()).also {
            it.refreshState(selectedPreset)
        }
    }
    val remoteEngine = remember { OpenAiCompatibleEngine { llmConfig } }
    val activeEngine = remember {
        object : LlmEngine {
            override val isOffline: Boolean
                get() = engineMode != EngineMode.CLOUD_API
            override suspend fun complete(messages: List<com.example.gnomon.agent.ChatTurn>): Result<String> {
                return if (engineMode == EngineMode.EMBEDDED_GGUF) {
                    embeddedEngine.complete(messages)
                } else {
                    remoteEngine.complete(messages)
                }
            }
        }
    }
//    val orchestrator = remember { AgentOrchestrator(activeEngine, vaultDao, platformBridge) }
    val actionRunner = remember { GnomonActionRunner(activeEngine, vaultDao, platformBridge) }

    var selectedTab by remember { mutableStateOf(GnomonTab.AGENT) }

    GnomonTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Gnomon", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            AssistChip(
                                onClick = { selectedTab = GnomonTab.SETTINGS },
                                label = {
                                    Text(
                                        when (engineMode) {
                                            EngineMode.EMBEDDED_GGUF -> "ON-DEVICE • ${selectedPreset.id}"
                                            EngineMode.CLOUD_API -> "CLOUD • ${llmConfig.modelName}"
                                        },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    GnomonTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = {
                                Text(
                                    when (tab) {
                                        GnomonTab.AGENT -> "✦"
                                        GnomonTab.VAULT -> "◈"
                                        GnomonTab.SETTINGS -> "⚙"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                            },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    GnomonTab.AGENT -> GnomonHome(actionRunner)
                    GnomonTab.VAULT -> ContextVaultScreen(vaultDao)
                    GnomonTab.SETTINGS -> EngineSettingsScreen(
                        engineMode = engineMode,
                        onEngineModeChange = { engineMode = it },
                        config = llmConfig,
                        onConfigChange = { llmConfig = it },
                        embeddedEngine = embeddedEngine,
                        selectedPreset = selectedPreset,
                        onPresetChange = { selectedPreset = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextVaultScreen(vaultDao: ContextVaultDao) {
    val contacts by vaultDao.observeContacts().collectAsState(initial = emptyList())
    val notes by vaultDao.observeNotes().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }

    var noteTitle by remember { mutableStateOf("") }
    var noteContent by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Local Context Vault (Room SQLite)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Stored 100% locally on your device. Gnomon queries this privately before drafting emails or reminders.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Add Contact Form
        item {
            Card {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add Trusted Contact", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (e.g. Prof. Sharma)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email (e.g. sharma@uni.edu)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Relationship / Context") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(
                        onClick = {
                            scope.launch {
                                vaultDao.upsertContact(ContactEntity(name = name.trim(), email = email.trim(), relationship = role.trim()))
                                name = ""; email = ""; role = ""
                            }
                        },
                        enabled = name.isNotBlank() && email.isNotBlank()
                    ) { Text("Save Contact") }
                }
            }
        }

        items(contacts, key = { "c_${it.id}" }) { contact ->
            ListItem(
                headlineContent = { Text("${contact.name} (${contact.relationship})") },
                supportingContent = { Text(contact.email) },
                trailingContent = {
                    TextButton(onClick = { scope.launch { vaultDao.deleteContact(contact) } }) { Text("Delete") }
                }
            )
        }

        // Add Context Note Form
        item {
            Card {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add Local Context Note", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = noteTitle, onValueChange = { noteTitle = it }, label = { Text("Topic (e.g. KMP Contest Thesis)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = noteContent, onValueChange = { noteContent = it }, label = { Text("Details") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            scope.launch {
                                vaultDao.upsertNote(
                                    ContextNoteEntity(
                                        title = noteTitle.trim(),
                                        content = noteContent.trim(),
                                        updatedAtMillis = Clock.System.now().toEpochMilliseconds()
                                    )
                                )
                                noteTitle = ""; noteContent = ""
                            }
                        },
                        enabled = noteTitle.isNotBlank() && noteContent.isNotBlank()
                    ) { Text("Save Note") }
                }
            }
        }

        items(notes, key = { "n_${it.id}" }) { note ->
            ListItem(
                headlineContent = { Text(note.title) },
                supportingContent = { Text(note.content) },
                trailingContent = {
                    TextButton(onClick = { scope.launch { vaultDao.deleteNote(note) } }) { Text("Delete") }
                }
            )
        }
    }
}

@Composable
private fun EngineSettingsScreen(
    engineMode: EngineMode,
    onEngineModeChange: (EngineMode) -> Unit,
    config: LlmConfig,
    onConfigChange: (LlmConfig) -> Unit,
    embeddedEngine: EmbeddedGgufEngine,
    selectedPreset: LocalModelPreset,
    onPresetChange: (LocalModelPreset) -> Unit
) {
    val modelState by embeddedEngine.state.collectAsState()
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Inference Engine", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = engineMode == EngineMode.EMBEDDED_GGUF,
                    onClick = { onEngineModeChange(EngineMode.EMBEDDED_GGUF) },
                    label = { Text("On-Device GGUF (Offline)") }
                )
                FilterChip(
                    selected = engineMode == EngineMode.CLOUD_API,
                    onClick = { onEngineModeChange(EngineMode.CLOUD_API) },
                    label = { Text("Cloud API (Optional)") }
                )
            }
        }

        if (engineMode == EngineMode.EMBEDDED_GGUF) {
            item {
                Card {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Embedded Quantized Model (llama.cpp)", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Runs 100% offline inside Android, iOS, and Desktop with zero external servers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        EmbeddedGgufEngine.PRESETS.forEach { preset ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = selectedPreset.id == preset.id,
                                    onClick = {
                                        onPresetChange(preset)
                                        embeddedEngine.refreshState(preset)
                                    }
                                )
                                Column {
                                    Text(preset.displayName, fontWeight = FontWeight.Medium)
                                    Text("Quantized 4-bit GGUF • ${preset.approxSizeLabel}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        when (val st = modelState) {
                            is ModelLoadState.NotDownloaded -> {
                                Button(onClick = { scope.launch { embeddedEngine.downloadAndLoad(selectedPreset) } }) {
                                    Text("Download & Load Model (${selectedPreset.approxSizeLabel})")
                                }
                            }
                            is ModelLoadState.Downloading -> {
                                Text("Downloading model: ${(st.progress * 100).toInt()}%")
                                LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
                            }
                            is ModelLoadState.ReadyToLoad -> {
                                Button(onClick = { scope.launch { embeddedEngine.downloadAndLoad(selectedPreset) } }) {
                                    Text("Load Downloaded Model into RAM")
                                }
                            }
                            is ModelLoadState.LoadingIntoRam -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Initializing native weights...")
                                }
                            }
                            is ModelLoadState.Loaded -> {
                                Text(
                                    "✓ Active in RAM: ${st.modelName}",
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            is ModelLoadState.Error -> {
                                Text("Error: ${st.message}", color = MaterialTheme.colorScheme.error)
                                Button(onClick = { scope.launch { embeddedEngine.downloadAndLoad(selectedPreset) } }) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = config.baseUrl,
                        onValueChange = { onConfigChange(config.copy(baseUrl = it)) },
                        label = { Text("OpenAI-Compatible Base URL") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = config.modelName,
                        onValueChange = { onConfigChange(config.copy(modelName = it)) },
                        label = { Text("Model Name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = config.apiKey,
                        onValueChange = { onConfigChange(config.copy(apiKey = it)) },
                        label = { Text("API Key") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        }
    }
}