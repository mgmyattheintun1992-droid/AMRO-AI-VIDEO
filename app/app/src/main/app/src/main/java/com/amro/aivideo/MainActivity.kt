package com.amro.aivideo

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private val Ink = Color(0xFF15152B)
private val Purple = Color(0xFF7655E8)
private val Soft = Color(0xFFF3F1FB)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AmroApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmroApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("Text to Video") }
    var prompt by remember { mutableStateOf("") }
    var narration by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var ratio by remember { mutableStateOf("9:16") }
    var quality by remember { mutableStateOf("1080p") }
    var backend by remember { mutableStateOf("https://YOUR-SERVER.example.com") }
    var status by remember { mutableStateOf("Ready to create") }
    var jobId by remember { mutableStateOf("") }
    var resultUrl by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        imageUri = it
        it?.let { uri -> context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        audioUri = it
        it?.let { uri -> context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    val client = remember {
        OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS).build()
    }

    suspend fun createJob() {
        if (prompt.isBlank() && narration.isBlank()) {
            status = "Add a prompt or narration first."
            return
        }
        if (!backend.startsWith("https://") || backend.contains("YOUR-SERVER")) {
            status = "Set your HTTPS backend URL in Settings before generating."
            showSettings = true
            return
        }
        busy = true
        status = "Sending generation request…"
        resultUrl = ""
        try {
            val payload = JSONObject().apply {
                put("mode", mode.lowercase().replace(" ", "_"))
                put("prompt", prompt)
                put("narration_text", narration)
                put("aspect_ratio", ratio)
                put("quality", quality)
                put("engine", "automatic")
                put("image_uri", imageUri?.toString() ?: JSONObject.NULL)
                put("audio_uri", audioUri?.toString() ?: JSONObject.NULL)
            }
            val request = Request.Builder().url(backend.trimEnd('/') + "/api/jobs")
                .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
            val response = withContext(Dispatchers.IO) { client.newCall(request).execute() }
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Server ${response.code}: $body")
            val json = JSONObject(body)
            jobId = json.optString("job_id")
            if (jobId.isBlank()) error("Backend response did not include job_id.")
            status = "Job queued: $jobId. Check status to follow progress."
        } catch (e: Exception) {
            status = "Could not start job: ${e.message ?: "Unknown error"}"
        } finally {
            busy = false
        }
    }

    suspend fun checkJob() {
        if (jobId.isBlank()) { status = "Create a job first."; return }
        busy = true
        try {
            val request = Request.Builder().url(backend.trimEnd('/') + "/api/jobs/" + jobId).get().build()
            val response = withContext(Dispatchers.IO) { client.newCall(request).execute() }
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Server ${response.code}: $body")
            val json = JSONObject(body)
            status = json.optString("status", "Unknown status") +
                (json.optString("message").takeIf { it.isNotBlank() }?.let { " — $it" } ?: "")
            resultUrl = json.optString("video_url")
        } catch (e: Exception) {
            status = "Status check failed: ${e.message}"
        } finally { busy = false }
    }

    MaterialTheme(
        colorScheme = lightColorScheme(primary = Purple, background = Soft, surface = Color.White)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("AMRO AI VIDEO", fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                            Text("Your personal AI video studio", fontSize = 11.sp, color = Color.Gray)
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )
            },
            containerColor = Soft
        ) { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Card(colors = CardDefaults.cardColors(containerColor = Ink), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("CREATE SOMETHING AMAZING", color = Color(0xFFC9BFFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("Turn your ideas into video.", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("Text • Images • Narration • 3D animation", color = Color(0xFFD9D7EA), fontSize = 13.sp)
                    }
                }

                Text("1. Choose your creation mode", fontWeight = FontWeight.Bold, color = Ink)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Text to Video", "Image to Video", "3D Animation", "Audio Narration").chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { item ->
                                FilterChip(
                                    selected = mode == item, onClick = { mode = item },
                                    label = { Text(item, fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Text("2. Describe your video", fontWeight = FontWeight.Bold, color = Ink)
                OutlinedTextField(
                    value = prompt, onValueChange = { prompt = it },
                    modifier = Modifier.fillMaxWidth(), minLines = 4,
                    placeholder = { Text("Describe the scene, characters, action, camera movement and visual style…") },
                    shape = RoundedCornerShape(16.dp)
                )
                OutlinedTextField(
                    value = narration, onValueChange = { narration = it },
                    modifier = Modifier.fillMaxWidth(), minLines = 2,
                    placeholder = { Text("Optional narration text (Burmese or English)…") },
                    label = { Text("Narration / dialogue") },
                    shape = RoundedCornerShape(16.dp)
                )

                Text("3. Add reference media", fontWeight = FontWeight.Bold, color = Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { imagePicker.launch(arrayOf("image/*")) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Image, null); Spacer(Modifier.width(6.dp)); Text(if (imageUri == null) "Add image" else "Image added")
                    }
                    OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Mic, null); Spacer(Modifier.width(6.dp)); Text(if (audioUri == null) "Add audio" else "Audio added")
                    }
                }

                Text("4. Video settings", fontWeight = FontWeight.Bold, color = Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("9:16", "16:9", "1:1").forEach {
                        FilterChip(selected = ratio == it, onClick = { ratio = it }, label = { Text(it) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("720p", "1080p").forEach {
                        FilterChip(selected = quality == it, onClick = { quality = it }, label = { Text(it) })
                    }
                }

                Button(
                    onClick = { scope.launch { createJob() } },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    else { Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("GENERATE AI VIDEO", fontWeight = FontWeight.Bold) }
                }

                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Generation status", fontWeight = FontWeight.Bold)
                        Text(status, fontSize = 13.sp, color = Color.DarkGray)
                        if (jobId.isNotBlank()) Text("Job ID: $jobId", fontSize = 11.sp, color = Color.Gray)
                        OutlinedButton(onClick = { scope.launch { checkJob() } }, enabled = !busy && jobId.isNotBlank()) {
                            Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Check status")
                        }
                        if (resultUrl.startsWith("https://")) {
                            Button(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resultUrl)))
                            }) {
                                Icon(Icons.Default.PlayArrow, null); Text("Open / save generated video")
                            }
                        }
                    }
                }
                Text("Note: Video generation requires a connected provider backend. This app is the Android client; it does not generate video offline.", fontSize = 11.sp, color = Color.Gray)
                Spacer(Modifier.height(24.dp))
            }
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("Backend settings") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Enter your own HTTPS generation-server URL. Keep provider API keys on the server, never inside the APK.", fontSize = 12.sp)
                        OutlinedTextField(value = backend, onValueChange = { backend = it }, label = { Text("Backend HTTPS URL") }, singleLine = true)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSettings = false }) { Text("Save") }
                }
            )
        }
    }
}
