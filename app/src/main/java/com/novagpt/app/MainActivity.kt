package com.novagpt.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tensai.llamakt.ChatMessage as ModelMessage
import com.tensai.llamakt.LlamaEngine
import com.tensai.llamakt.SamplingParams
import com.tensai.llamakt.chat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

private const val MODEL_FILE_NAME = "qwen2.5-0.5b-instruct-q4_k_m.gguf"
private const val MODEL_URL = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf?download=true"
private const val SYSTEM_PROMPT = "You are Nova, a helpful, honest AI assistant. Be clear and practical. If you are unsure, say so. Never claim to have used tools or searched the web unless that actually happened."

private val NovaBackground = Color(0xFF101018)
private val NovaPanel = Color(0xFF1B1B28)
private val NovaAccent = Color(0xFF9B8CFF)
private val NovaMuted = Color(0xFFAAA9BC)

data class NovaMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String,
    val content: String
)

data class NovaUiState(
    val messages: List<NovaMessage> = emptyList(),
    val modelInstalled: Boolean = false,
    val modelLoaded: Boolean = false,
    val downloading: Boolean = false,
    val loadingModel: Boolean = false,
    val generating: Boolean = false,
    val downloadProgress: Float = 0f,
    val status: String = "Checking local model…"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val viewModel = ViewModelProvider(this)[NovaViewModel::class.java]
        setContent { NovaApp(viewModel) }
    }
}

class NovaViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("nova_gpt", 0)
    private val modelDirectory = File(application.filesDir, "models")
    private val modelFile = File(modelDirectory, MODEL_FILE_NAME)
    private val partialModelFile = File(modelDirectory, MODEL_FILE_NAME + ".part")
    private val engineMutex = Mutex()
    private val http = OkHttpClient.Builder()
        .callTimeout(45, TimeUnit.MINUTES)
        .readTimeout(2, TimeUnit.MINUTES)
        .build()

    private val _state = MutableStateFlow(NovaUiState(messages = readSavedMessages()))
    val state = _state.asStateFlow()
    private var engine: LlamaEngine? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val metadata = if (modelFile.exists()) {
                runCatching { LlamaEngine.readMetadata(modelFile.absolutePath) }.getOrNull()
            } else null
            _state.update {
                it.copy(
                    modelInstalled = metadata != null,
                    status = if (metadata != null) {
                        "Local model installed. Load it to start chatting."
                    } else {
                        "Download the local model once over Wi-Fi. Chat then works offline."
                    }
                )
            }
        }
    }

    fun downloadModel() {
        if (_state.value.downloading || _state.value.modelInstalled) return
        viewModelScope.launch {
            _state.update {
                it.copy(downloading = true, downloadProgress = 0f,
                    status = "Downloading Qwen 0.5B. Keep Nova open until the download finishes.")
            }
            try {
                withContext(Dispatchers.IO) { downloadModelFile() }
                _state.update {
                    it.copy(modelInstalled = true, downloading = false, downloadProgress = 1f,
                        status = "Model downloaded and verified. Load it to start offline chat.")
                }
            } catch (cancelled: CancellationException) {
                _state.update { it.copy(downloading = false, status = "Download paused. Tap download to resume.") }
                throw cancelled
            } catch (error: Exception) {
                _state.update {
                    it.copy(downloading = false,
                        status = "Model download failed: " + (error.message ?: "unknown error"))
                }
            }
        }
    }

    private suspend fun downloadModelFile() {
        if (!modelDirectory.exists() && !modelDirectory.mkdirs()) {
            throw IOException("Could not create the private model folder.")
        }

        val existingBytes = partialModelFile.length()
        val requestBuilder = Request.Builder().url(MODEL_URL)
        if (existingBytes > 0L) requestBuilder.header("Range", "bytes=" + existingBytes + "-")

        http.newCall(requestBuilder.build()).execute().use { response ->
            if (response.code == 416) {
                partialModelFile.delete()
                throw IOException("The saved partial download expired. Tap download again to restart.")
            }
            if (!response.isSuccessful) throw IOException("Download server returned HTTP " + response.code)

            val append = existingBytes > 0L && response.code == 206
            if (existingBytes > 0L && !append) partialModelFile.delete()

            val startBytes = if (append) existingBytes else 0L
            val body = response.body ?: throw IOException("The download server returned an empty response.")
            val contentRange = response.header("Content-Range").orEmpty()
            val totalFromRange = Regex("/(\\d+)$").find(contentRange)?.groupValues?.get(1)?.toLongOrNull()
            val bodyLength = body.contentLength()
            val totalBytes = totalFromRange ?: if (bodyLength > 0L) startBytes + bodyLength else -1L

            FileOutputStream(partialModelFile, append).use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var written = startBytes
                    var lastReported = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        written += count
                        if (written - lastReported >= 1024L * 1024L) {
                            lastReported = written
                            val fraction = if (totalBytes > 0L) {
                                (written.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            _state.update { it.copy(downloadProgress = fraction) }
                        }
                    }
                    output.fd.sync()
                }
            }
        }

        if (partialModelFile.length() < 300L * 1024L * 1024L) {
            throw IOException("The downloaded file is too small to be the selected GGUF model.")
        }

        val metadata = runCatching {
            LlamaEngine.readMetadata(partialModelFile.absolutePath)
        }.getOrNull() ?: throw IOException("The downloaded file did not pass GGUF metadata validation.")

        if (metadata.architecture != "qwen2") {
            throw IOException("Unexpected model architecture: " + metadata.architecture)
        }

        if (modelFile.exists() && !modelFile.delete()) throw IOException("Could not replace the previous model file.")
        if (!partialModelFile.renameTo(modelFile)) throw IOException("Could not finalize the model file.")
    }

    fun loadModel() {
        if (_state.value.loadingModel || _state.value.modelLoaded) return
        viewModelScope.launch {
            _state.update { it.copy(loadingModel = true, status = "Loading the local model into memory…") }
            try {
                ensureEngine()
                _state.update {
                    it.copy(loadingModel = false, modelLoaded = true,
                        status = "Nova is ready. Chat runs locally without internet.")
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(loadingModel = false, modelLoaded = false,
                        status = "Could not load the model: " + (error.message ?: "unknown error"))
                }
            }
        }
    }

    private suspend fun ensureEngine(): LlamaEngine = engineMutex.withLock {
        engine?.let { return@withLock it }
        if (!modelFile.exists()) throw IOException("Download the local model before loading it.")

        val created = withContext(Dispatchers.IO) {
            LlamaEngine().also {
                it.load(path = modelFile.absolutePath, nGpuLayers = 0, nCtx = 2048, nThreads = 0)
            }
        }
        engine = created
        created
    }

    fun sendMessage(rawText: String) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() || _state.value.generating) return
        if (!_state.value.modelInstalled) {
            _state.update { it.copy(status = "Download the local model before sending a message.") }
            return
        }

        val previous = _state.value.messages
        val userMessage = NovaMessage(role = "user", content = prompt)
        val assistantMessage = NovaMessage(role = "assistant", content = "")
        val conversation = (previous + userMessage)
            .filter { it.content.isNotBlank() }
            .takeLast(16)
            .map { ModelMessage(it.role, it.content) }

        _state.update {
            it.copy(messages = it.messages + userMessage + assistantMessage,
                generating = true, status = "Generating on this device…")
        }

        viewModelScope.launch {
            try {
                val activeEngine = ensureEngine()
                val modelMessages = listOf(ModelMessage("system", SYSTEM_PROMPT)) + conversation
                activeEngine.chat(
                    messages = modelMessages,
                    params = SamplingParams(nPredict = 256, temperature = 0.7f, topP = 0.9f),
                    enableThinking = false
                ).collect { token ->
                    _state.update { current ->
                        current.copy(messages = current.messages.map { message ->
                            if (message.id == assistantMessage.id) message.copy(content = message.content + token)
                            else message
                        })
                    }
                }
                saveMessages()
                _state.update {
                    it.copy(generating = false, modelLoaded = true,
                        status = "Local AI ready. No internet connection is needed for chat.")
                }
            } catch (cancelled: CancellationException) {
                _state.update { it.copy(generating = false, status = "Generation stopped.") }
                throw cancelled
            } catch (error: Exception) {
                _state.update { current ->
                    current.copy(
                        messages = current.messages.map { message ->
                            if (message.id == assistantMessage.id && message.content.isBlank()) {
                                message.copy(content = "Generation failed: " + (error.message ?: "unknown error"))
                            } else message
                        },
                        generating = false,
                        status = "Local generation failed."
                    )
                }
                saveMessages()
            }
        }
    }

    fun newChat() {
        if (_state.value.generating) return
        _state.update { it.copy(messages = emptyList(), status = "New chat. Your local model is ready.") }
        preferences.edit().remove("messages").apply()
    }

    private fun readSavedMessages(): List<NovaMessage> = runCatching {
        val array = JSONArray(preferences.getString("messages", "[]") ?: "[]")
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val role = item.optString("role")
            if (role != "user" && role != "assistant") return@mapNotNull null
            NovaMessage(
                id = item.optString("id", UUID.randomUUID().toString()),
                role = role,
                content = item.optString("content")
            )
        }
    }.getOrDefault(emptyList())

    private fun saveMessages() {
        val array = JSONArray()
        _state.value.messages.takeLast(80).forEach { message ->
            array.put(JSONObject().put("id", message.id).put("role", message.role).put("content", message.content))
        }
        preferences.edit().putString("messages", array.toString()).apply()
    }

    override fun onCleared() {
        engine?.free()
        engine = null
        http.dispatcher.cancelAll()
        http.connectionPool.evictAll()
        super.onCleared()
    }
}

@Composable
private fun NovaApp(viewModel: NovaViewModel) {
    val state by viewModel.state.collectAsState()
    var selectedPage by remember { mutableStateOf("Chat") }
    var draft by remember { mutableStateOf("") }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = NovaBackground,
            surface = NovaPanel,
            primary = NovaAccent,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Scaffold(
            containerColor = NovaBackground,
            bottomBar = {
                NavigationBar(containerColor = NovaPanel) {
                    NavigationBarItem(
                        selected = selectedPage == "Chat",
                        onClick = { selectedPage = "Chat" },
                        icon = { Icon(Icons.Default.Memory, contentDescription = null) },
                        label = { Text("Chat") }
                    )
                    NavigationBarItem(
                        selected = selectedPage == "MCP",
                        onClick = { selectedPage = "MCP" },
                        icon = { Icon(Icons.Default.WifiOff, contentDescription = null) },
                        label = { Text("MCP") }
                    )
                    NavigationBarItem(
                        selected = selectedPage == "Settings",
                        onClick = { selectedPage = "Settings" },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text("Settings") }
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier.fillMaxSize().background(NovaBackground).padding(padding)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("NOVA GPT", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Private, on-device AI", color = NovaMuted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { viewModel.newChat() }, enabled = !state.generating) {
                        Text("New chat")
                    }
                }

                when (selectedPage) {
                    "Chat" -> ChatScreen(
                        state, draft, { draft = it },
                        { viewModel.downloadModel() },
                        { viewModel.loadModel() },
                        {
                            viewModel.sendMessage(draft)
                            draft = ""
                        },
                        Modifier.weight(1f)
                    )
                    "MCP" -> McpStatusScreen(Modifier.weight(1f))
                    else -> SettingsScreen(state, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ChatScreen(
    state: NovaUiState,
    draft: String,
    onDraftChange: (String) -> Unit,
    onDownload: () -> Unit,
    onLoad: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        ModelCard(state, onDownload, onLoad)

        if (state.messages.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.Memory, contentDescription = null, tint = NovaAccent, modifier = Modifier.size(54.dp))
                Spacer(Modifier.height(14.dp))
                Text("Hello, I'm Nova.", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("Your local AI assistant.", color = NovaMuted)
                Spacer(Modifier.height(8.dp))
                Text("Download the model once. Then chat offline.", color = NovaMuted, fontSize = 12.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(state.messages, key = { it.id }) { message ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (message.role == "user") Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (message.role == "user") Color(0xFF393252) else NovaPanel,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.padding(vertical = 5.dp)
                        ) {
                            Text(
                                message.content.ifBlank {
                                    if (state.generating && message.role == "assistant") "…" else ""
                                },
                                modifier = Modifier.padding(13.dp),
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message Nova…") },
                enabled = !state.generating && state.modelInstalled,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() })
            )
            IconButton(
                onClick = onSend,
                enabled = draft.isNotBlank() && !state.generating && state.modelInstalled
            ) {
                Icon(Icons.Default.ArrowUpward, contentDescription = "Send", tint = NovaAccent)
            }
        }
    }
}

@Composable
private fun ModelCard(state: NovaUiState, onDownload: () -> Unit, onLoad: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NovaPanel),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Memory, contentDescription = null, tint = NovaAccent)
                Spacer(Modifier.size(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Qwen2.5 0.5B · Q4_K_M", fontWeight = FontWeight.SemiBold)
                    Text("Approximately 491 MB · runs on this phone", color = NovaMuted, fontSize = 11.sp)
                }
                if (state.modelLoaded) {
                    Text("READY", color = Color(0xFF83D6A2), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (state.downloading) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { state.downloadProgress },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (state.downloadProgress > 0f) {
                        "Downloading " + (state.downloadProgress * 100).toInt() + "%"
                    } else "Connecting to model host…",
                    color = NovaMuted,
                    fontSize = 11.sp
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(state.status, color = NovaMuted, fontSize = 12.sp)

            if (!state.modelInstalled) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onDownload,
                    enabled = !state.downloading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.downloading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                        Text("Downloading model")
                    } else Text("Download local AI")
                }
            } else if (!state.modelLoaded) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onLoad,
                    enabled = !state.loadingModel,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.loadingModel) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                        Text("Loading model")
                    } else Text("Load local model")
                }
            }
        }
    }
}

@Composable
private fun McpStatusScreen(modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(18.dp)) {
        Text("MCP integrations", fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(
            "The native local AI engine is being integrated first. MCP server connection, discovery, tool approvals and execution are not wired up yet.",
            color = NovaMuted
        )
        Spacer(Modifier.height(14.dp))
        Text("No MCP server is connected.", color = NovaMuted)
    }
}

@Composable
private fun SettingsScreen(state: NovaUiState, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(18.dp)) {
        Text("Settings", fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        SettingRow("Inference", if (state.modelLoaded) "On-device llama.cpp" else "Not loaded")
        SettingRow("Model", if (state.modelInstalled) MODEL_FILE_NAME else "Not downloaded")
        SettingRow("Context", "2,048 tokens")
        SettingRow("Network", "Not required for local chat")
        SettingRow("Conversation history", "Saved on this device")
        Spacer(Modifier.height(12.dp))
        Text("The online fallback and MCP tool execution are still under development.", color = NovaMuted, fontSize = 12.sp)
    }
}

@Composable
private fun SettingRow(title: String, value: String) {
    Surface(
        color = NovaPanel,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(value, color = NovaMuted, fontSize = 12.sp)
        }
    }
}
