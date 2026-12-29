package com.novagpt.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Bg = Color(0xFF101018)
private val Panel = Color(0xFF1B1B28)
private val Accent = Color(0xFF9B8CFF)
private val Muted = Color(0xFFAAA9BC)

data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NovaApp() }
    }
}

@Composable
fun NovaApp() {
    var page by remember { mutableStateOf("Chat") }
    var draft by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf("") }
    var serverName by remember { mutableStateOf("") }
    val messages = remember { mutableStateListOf<ChatMessage>() }
    val servers = remember { mutableStateListOf<Pair<String, String>>() }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Accent,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Column(Modifier.fillMaxSize().background(Bg)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("NOVA GPT", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text("Your independent AI workspace", color = Muted, fontSize = 12.sp)
                }
                Icon(if (page == "Chat") Icons.Default.Memory else Icons.Default.Settings,
                    contentDescription = null, tint = Accent)
            }
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selected = page == "Chat", onClick = { page = "Chat" },
                    icon = { Icon(Icons.Default.Memory, null) }, label = { Text("Chat") })
                NavigationBarItem(selected = page == "MCP", onClick = { page = "MCP" },
                    icon = { Icon(Icons.Default.Add, null) }, label = { Text("MCP") })
                NavigationBarItem(selected = page == "Settings", onClick = { page = "Settings" },
                    icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Settings") })
            }
            when (page) {
                "Chat" -> ChatPage(messages, draft, { draft = it }) {
                    val prompt = draft.trim()
                    if (prompt.isNotEmpty()) {
                        messages.add(ChatMessage(prompt, true))
                        messages.add(ChatMessage(
                            "Nova's chat interface is ready. The local model engine is the next integration milestone; no model is connected yet, so I won't pretend to generate an AI answer.",
                            false
                        ))
                        draft = ""
                    }
                }
                "MCP" -> McpPage(serverName, { serverName = it }, serverUrl, { serverUrl = it }, servers) {
                    if (serverName.isNotBlank() && serverUrl.startsWith("http")) {
                        servers.add(serverName.trim() to serverUrl.trim())
                        serverName = ""; serverUrl = ""
                    }
                }
                else -> SettingsPage(servers.size)
            }
        }
    }
}

@Composable
private fun ChatPage(
    messages: List<ChatMessage>, draft: String, onDraft: (String) -> Unit, onSend: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp)
                .background(Panel, RoundedCornerShape(14.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.WifiOff, null, tint = Accent)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Local-first mode", fontWeight = FontWeight.SemiBold, color = Color.White)
                Text("Offline model integration is not connected yet", color = Muted, fontSize = 11.sp)
            }
        }
        if (messages.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Memory, null, tint = Accent, modifier = Modifier.size(54.dp))
                Spacer(Modifier.height(14.dp))
                Text("Hello, I'm Nova.", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("Your private, local-first AI assistant.", color = Muted)
                Spacer(Modifier.height(8.dp))
                Text("The chat UI is in place. Next: connect the local model.", color = Muted, fontSize = 12.sp)
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 12.dp)) {
                items(messages) { message ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement =
                        if (message.fromUser) Arrangement.End else Arrangement.Start) {
                        Surface(color = if (message.fromUser) Color(0xFF393252) else Panel,
                            shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(vertical = 5.dp).widthIn(max = 310.dp)) {
                            Text(message.text, Modifier.padding(13.dp), color = Color.White)
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp).background(Panel, RoundedCornerShape(24.dp)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(value = draft, onValueChange = onDraft,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp),
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                decorationBox = { inner ->
                    if (draft.isEmpty()) Text("Message Nova...", color = Muted)
                    inner()
                })
            IconButton(onClick = onSend, enabled = draft.isNotBlank()) {
                Icon(Icons.Default.ArrowUpward, "Send", tint = Accent)
            }
        }
    }
}

@Composable
private fun McpPage(
    name: String, onName: (String) -> Unit, url: String, onUrl: (String) -> Unit,
    servers: List<Pair<String, String>>, onAdd: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text("MCP integrations", fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("Connect tools hosted on your phone, computer, or network.", color = Muted)
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(value = name, onValueChange = onName, label = { Text("Server name") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = url, onValueChange = onUrl, label = { Text("MCP server URL") },
            placeholder = { Text("http://192.168.1.10:3000/mcp") },
            modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(10.dp))
        Button(onClick = onAdd, enabled = name.isNotBlank() && url.startsWith("http"),
            modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Add server") }
        Spacer(Modifier.height(20.dp))
        Text("Configured servers (${servers.size})", fontWeight = FontWeight.SemiBold)
        if (servers.isEmpty()) Text("No MCP servers added yet.", color = Muted, modifier = Modifier.padding(top = 12.dp))
        servers.forEach { (serverName, serverAddress) ->
            Surface(color = Panel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(13.dp)) {
                    Text(serverName, fontWeight = FontWeight.SemiBold)
                    Text(serverAddress, color = Muted, fontSize = 12.sp)
                    Text("Saved locally • Connection and tool discovery not implemented yet", color = Accent, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(serverCount: Int) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text("Settings", fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        SettingRow("AI engine", "Not connected — local runtime is next")
        SettingRow("Model", "Not downloaded")
        SettingRow("MCP servers", "$serverCount configured in this session")
        SettingRow("Privacy", "Designed for local-first operation")
        Spacer(Modifier.height(16.dp))
        Text("Development build 0.1.0", color = Muted, fontSize = 12.sp)
        Text("This starter does not yet contain model weights, persistent storage, live MCP transport, or web search.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun SettingRow(title: String, value: String) {
    Surface(color = Panel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(value, color = Muted, fontSize = 12.sp)
        }
    }
}
