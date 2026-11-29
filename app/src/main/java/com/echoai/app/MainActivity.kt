package com.echoai.app

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { EchoApp() }
    }
}

private enum class AiMode { ONLINE, OFFLINE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EchoApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("echo_prefs", Context.MODE_PRIVATE) }
    val gson = remember { Gson() }
    val saved = remember {
        runCatching {
            val type = object : TypeToken<MutableList<ChatLine>>() {}.type
            gson.fromJson<MutableList<ChatLine>>(prefs.getString("history", "[]"), type) ?: mutableListOf()
        }.getOrDefault(mutableListOf())
    }
    val messages = remember { mutableStateListOf<ChatLine>().also { it.addAll(saved) } }
    var draft by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(if (prefs.getString("mode", "ONLINE") == "OFFLINE") AiMode.OFFLINE else AiMode.ONLINE) }
    var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "https://api.openai.com/v1") ?: "") }
    var apiKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
    var model by remember { mutableStateOf(prefs.getString("model", "gpt-4o-mini") ?: "") }
    var character by remember { mutableStateOf(prefs.getString("character", "Aster") ?: "Aster") }
    var persona by remember { mutableStateOf(prefs.getString("persona", "A thoughtful, imaginative companion and collaborative roleplay partner.") ?: "") }
    var backgroundHex by remember { mutableStateOf(prefs.getString("bg", "#10101A") ?: "#10101A") }
    var accentHex by remember { mutableStateOf(prefs.getString("accent", "#A78BFA") ?: "#A78BFA") }
    var showSettings by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val modelFile = remember { File(context.filesDir, "offline-model.task") }
    var modelReady by remember { mutableStateOf(modelFile.exists()) }

    val bg = remember(backgroundHex) { parseColor(backgroundHex, Color(0xFF10101A)) }
    val accent = remember(accentHex) { parseColor(accentHex, Color(0xFFA78BFA)) }
    val scheme = darkColorScheme(
        primary = accent,
        secondary = Color(0xFF67E8F9),
        background = bg,
        surface = bg.copy(red = (bg.red * 0.88f).coerceIn(0f, 1f), green = (bg.green * 0.88f).coerceIn(0f, 1f), blue = (bg.blue * 0.88f).coerceIn(0f, 1f)),
        onPrimary = Color(0xFF171321),
        onBackground = Color(0xFFF4F1FA),
        onSurface = Color(0xFFF4F1FA)
    )

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    modelFile.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Could not open selected file.")
                modelReady = modelFile.exists() && modelFile.length() > 0
            }.onFailure { errorText = it.message ?: "Model import failed." }
        }
    }

    MaterialTheme(colorScheme = scheme) {
        Scaffold(
            containerColor = bg,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("ECHO AI", fontWeight = FontWeight.Black)
                            Text("Your AI universe", style = MaterialTheme.typography.labelSmall, color = accent)
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Tune, contentDescription = "Settings")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = bg)
                )
            },
            bottomBar = {
                Surface(color = scheme.surface, tonalElevation = 4.dp) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AssistChip(
                                onClick = { mode = if (mode == AiMode.ONLINE) AiMode.OFFLINE else AiMode.ONLINE },
                                label = { Text(if (mode == AiMode.ONLINE) "ONLINE · $model" else "OFFLINE · LOCAL MODEL") },
                                leadingIcon = { Icon(if (mode == AiMode.ONLINE) Icons.Default.Cloud else Icons.Default.PhoneAndroid, null) }
                            )
                            Spacer(Modifier.weight(1f))
                            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("Message $character…") },
                                maxLines = 4,
                                shape = RoundedCornerShape(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledIconButton(
                                enabled = draft.isNotBlank() && !busy,
                                onClick = {
                                    val text = draft.trim()
                                    draft = ""
                                    messages.add(ChatLine("user", text))
                                    persist(messages, prefs, gson)
                                    busy = true
                                    errorText = ""
                                    scope.launch {
                                        try {
                                            val system = "You are $character. Persona: $persona. Be expressive, immersive, and collaborative. Follow the user's creative direction while respecting applicable model and provider requirements."
                                            val answer = if (mode == AiMode.ONLINE) {
                                                AiEngine.online(endpoint, apiKey, model, system, messages.toList())
                                            } else {
                                                val transcript = buildString {
                                                    appendLine("System: $system")
                                                    messages.takeLast(24).forEach { appendLine("${it.role}: ${it.content}") }
                                                    append("assistant:")
                                                }
                                                AiEngine.offline(context, modelFile, transcript)
                                            }
                                            messages.add(ChatLine("assistant", answer.trim()))
                                            persist(messages, prefs, gson)
                                        } catch (t: Throwable) {
                                            errorText = t.message ?: "Something went wrong."
                                        } finally { busy = false }
                                    }
                                }
                            ) { Icon(Icons.Default.Send, contentDescription = "Send") }
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = .15f)) {
                        Text(character.take(1).uppercase(), Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = accent, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(character, fontWeight = FontWeight.SemiBold)
                        Text(if (mode == AiMode.ONLINE) "Cloud model" else if (modelReady) "On-device model ready" else "Offline model not imported", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        messages.clear()
                        persist(messages, prefs, gson)
                    }) { Text("New chat") }
                }
                if (errorText.isNotBlank()) {
                    Text(errorText, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (messages.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
                            Text("✦", color = accent, style = MaterialTheme.typography.displayLarge)
                            Text("A world of your own", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("Create a character, choose a model, and start a conversation.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messages) { item ->
                            val mine = item.role == "user"
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                                Surface(
                                    color = if (mine) accent.copy(alpha = .22f) else scheme.surface,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.widthIn(max = 320.dp)
                                ) {
                                    Text(item.content, Modifier.padding(13.dp), color = scheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showSettings) {
            ModalBottomSheet(onDismissRequest = { showSettings = false }, containerColor = scheme.surface) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("ECHO settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("AI provider", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(endpoint, { endpoint = it }, label = { Text("OpenAI-compatible API base URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(apiKey, { apiKey = it }, label = { Text("API key") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(model, { model = it }, label = { Text("Model name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Character studio", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(character, { character = it }, label = { Text("Character name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(persona, { persona = it }, label = { Text("Personality and backstory") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Text("Visual design", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(backgroundHex, { backgroundHex = it }, label = { Text("Background hex") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(accentHex, { accentHex = it }, label = { Text("Accent hex") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Text("Offline model", fontWeight = FontWeight.SemiBold)
                    Text(if (modelReady) "A local model file is imported." else "Import a compatible MediaPipe .task model. Model files are large and are not bundled in the app.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.FolderOpen, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Import offline model")
                    }
                    Button(onClick = {
                        prefs.edit()
                            .putString("endpoint", endpoint)
                            .putString("api_key", apiKey)
                            .putString("model", model)
                            .putString("character", character)
                            .putString("persona", persona)
                            .putString("bg", backgroundHex)
                            .putString("accent", accentHex)
                            .putString("mode", mode.name)
                            .apply()
                        showSettings = false
                    }, modifier = Modifier.fillMaxWidth()) { Text("Save settings") }
                    Text("No ads or ad SDKs are included. Online model providers may apply their own terms, limits, and content policies.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun persist(messages: List<ChatLine>, prefs: android.content.SharedPreferences, gson: Gson) {
    prefs.edit().putString("history", gson.toJson(messages.takeLast(250))).apply()
}

private fun parseColor(value: String, fallback: Color): Color {
    return try {
        val clean = value.trim().removePrefix("#")
        val parsed = clean.toLong(16)
        when (clean.length) {
            6 -> Color(0xFF000000L or parsed)
            8 -> Color(parsed)
            else -> fallback
        }
    } catch (_: Exception) { fallback }
}
