package com.example.verify1

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Data Models
data class HistoryRecord(val id: String, val isSuccess: Boolean, val timestamp: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Login) }
            val validRegistrations = remember { 
                mutableStateListOf("REG-2026-001", "REG-2026-002", "CERT-12345", "12345") 
            }
            val historyLogs = remember { mutableStateListOf<HistoryRecord>() }

            Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0F172A)) {
                Box(modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))
                )) {
                    Crossfade(targetState = currentScreen, label = "") { screen ->
                        when (screen) {
                            is AppScreen.Login -> LoginScreen { currentScreen = AppScreen.MainPortal }
                            is AppScreen.MainPortal -> MainPortal(
                                validRegistrations, 
                                historyLogs, 
                                onLogout = { currentScreen = AppScreen.Login }
                            )
                        }
                    }
                }
            }
        }
    }
}

sealed class AppScreen {
    data object Login : AppScreen()
    data object MainPortal : AppScreen()
}

@Composable
fun MainPortal(
    registrations: MutableList<String>,
    history: MutableList<HistoryRecord>,
    onLogout: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    
    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF1E293B),
                contentColor = Color.White,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Verified, null) },
                    label = { Text("Verify") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Color(0xFF38BDF8), unselectedIconColor = Color(0xFF64748B))
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.History, null) },
                    label = { Text("Logs") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Color(0xFF38BDF8), unselectedIconColor = Color(0xFF64748B))
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Settings, null) },
                    label = { Text("Manage") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Color(0xFF38BDF8), unselectedIconColor = Color(0xFF64748B))
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            when (selectedTab) {
                0 -> VerificationTab(registrations, history, onLogout)
                1 -> HistoryTab(history)
                2 -> ManagementTab(registrations)
            }
        }
    }
}

@Composable
fun VerificationTab(registrations: List<String>, history: MutableList<HistoryRecord>, onLogout: () -> Unit) {
    var regNumber by remember { mutableStateOf("") }
    var resultState by remember { mutableStateOf<ResultState>(ResultState.Idle) }
    var isProcessing by remember { mutableStateOf(false) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current

    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    val launcher = rememberLauncherForActivityResult<String, Uri?>(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        selectedImageUri = uri
        uri?.let {
            isProcessing = true
            val bitmap = loadBitmap(context, it)
            if (bitmap != null) {
                val image = InputImage.fromBitmap(bitmap, 0)
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        val detectedText = visionText.text
                        val lines = detectedText.split("\n")
                        var foundId: String? = null
                        
                        for (line in lines) {
                            val trimmed = line.trim()
                            if (registrations.any { reg -> reg.equals(trimmed, ignoreCase = true) }) {
                                foundId = trimmed
                                break
                            }
                        }
                        
                        if (foundId == null && lines.isNotEmpty()) {
                            foundId = lines.firstOrNull { l -> l.length > 4 }?.trim()
                        }

                        if (foundId != null) {
                            regNumber = foundId
                            val success = registrations.any { reg -> reg.equals(foundId, ignoreCase = true) }
                            resultState = if (success) ResultState.Success(foundId) else ResultState.Error(foundId)
                            history.add(0, HistoryRecord(foundId, success, getCurrentTime()))
                        } else {
                            resultState = ResultState.Error("No ID Detected")
                        }
                        isProcessing = false
                    }
                    .addOnFailureListener {
                        resultState = ResultState.Error("Scan Failed")
                        isProcessing = false
                    }
            } else {
                isProcessing = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onLogout) { Icon(Icons.AutoMirrored.Filled.ExitToApp, null, tint = Color(0xFF64748B)) }
        }

        Text("Secure Verifier", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)

        Card(
            modifier = Modifier.size(220.dp),
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(2.dp, Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF10B981)))),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.4f))
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (selectedImageUri == null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.AddPhotoAlternate, null, modifier = Modifier.size(48.dp), tint = Color(0xFF64748B))
                        Text("Pick ID to Scan", color = Color(0xFF64748B), fontSize = 12.sp)
                    }
                } else {
                    val bitmap = remember(selectedImageUri) { loadBitmap(context, selectedImageUri!!) }
                    bitmap?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }
        }
        
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.6f))
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = regNumber,
                    onValueChange = { regNumber = it; resultState = ResultState.Idle },
                    label = { Text("Registration Number") },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = Color.White),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFF38BDF8),
                        unfocusedLabelColor = Color(0xFF94A3B8),
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color(0xFF334155)
                    )
                )
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val input = regNumber.trim()
                            if (input.isNotEmpty()) {
                                val success = registrations.any { reg -> reg.equals(input, ignoreCase = true) }
                                resultState = if (success) ResultState.Success(input) else ResultState.Error(input)
                                history.add(0, HistoryRecord(input, success, getCurrentTime()))
                            }
                        },
                        modifier = Modifier.weight(1f).height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8))
                    ) {
                        Text("Verify", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { launcher.launch("image/*") },
                        modifier = Modifier.height(56.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF10B981))))
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = Color(0xFF38BDF8))
                        } else {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color(0xFF38BDF8))
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = resultState !is ResultState.Idle) {
            val state = resultState
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (state is ResultState.Success) "✅ AUTHENTIC" else "❌ INVALID RECORD",
                    color = if (state is ResultState.Success) Color(0xFF10B981) else Color(0xFFEF4444),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp
                )
                if (state is ResultState.Error && state.regNum == "No ID Detected") {
                    Text("Could not find a valid ID in the image.", color = Color.Gray, fontSize = 12.sp)
                }
            }
        }
    }
}

private fun loadBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT < 28) {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        } else {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = true
            }
        }
    } catch (e: Exception) {
        null
    }
}

private fun getCurrentTime() = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

@Composable
fun HistoryTab(history: List<HistoryRecord>) {
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text("Verification Logs", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(history) { log ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(log.id, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(log.timestamp, color = Color(0xFF64748B), fontSize = 12.sp)
                        }
                        Icon(
                            imageVector = if (log.isSuccess) Icons.Default.CheckCircle else Icons.Default.Cancel,
                            contentDescription = null,
                            tint = if (log.isSuccess) Color(0xFF10B981) else Color(0xFFEF4444)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ManagementTab(registrations: MutableList<String>) {
    var newId by remember { mutableStateOf("") }
    
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text("Manage Database", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newId,
                onValueChange = { newId = it },
                label = { Text("New ID") },
                modifier = Modifier.weight(1f),
                textStyle = TextStyle(color = Color.White),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedLabelColor = Color(0xFF38BDF8),
                    unfocusedLabelColor = Color(0xFF94A3B8),
                    focusedBorderColor = Color(0xFF38BDF8),
                    unfocusedBorderColor = Color(0xFF334155)
                )
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { if (newId.isNotEmpty()) { registrations.add(newId.uppercase()); newId = "" } },
                shape = RoundedCornerShape(12.dp)
            ) { Text("Add") }
        }
        
        Spacer(Modifier.height(24.dp))
        Text("Active Credentials", color = Color(0xFF94A3B8), fontSize = 14.sp)
        
        LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
            items(registrations) { id ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(id, color = Color.White)
                    IconButton(onClick = { registrations.remove(id) }) {
                        Icon(Icons.Default.Delete, null, tint = Color(0xFFEF4444))
                    }
                }
                HorizontalDivider(color = Color(0xFF334155))
            }
        }
    }
}

@Composable
fun LoginScreen(onLoginSuccess: () -> Unit) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp).statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(modifier = Modifier.size(100.dp).clip(CircleShape).background(Color(0xFF1E293B)).padding(4.dp)) {
            Image(painter = painterResource(id = R.drawable.verification_logo), contentDescription = "Logo", modifier = Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(text = "Admin Login", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(modifier = Modifier.height(32.dp))
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.6f))) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; errorMessage = null },
                    label = { Text("Username") },
                    leadingIcon = { Icon(Icons.Default.Person, null, tint = Color(0xFF38BDF8)) },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = Color.White),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFF38BDF8),
                        unfocusedLabelColor = Color(0xFF94A3B8),
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color(0xFF334155)
                    )
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; errorMessage = null },
                    label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Default.Lock, null, tint = Color(0xFF38BDF8)) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = Color.White),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFF38BDF8),
                        unfocusedLabelColor = Color(0xFF94A3B8),
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color(0xFF334155)
                    )
                )
                if (errorMessage != null) Text(text = errorMessage!!, color = Color(0xFFEF4444), fontSize = 12.sp)
                Button(onClick = { if (username == "admin" && password == "password") onLoginSuccess() else errorMessage = "Invalid credentials" }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)), modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Login", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

sealed class ResultState {
    data object Idle : ResultState()
    data class Success(val regNum: String) : ResultState()
    data class Error(val regNum: String) : ResultState()
}
