package com.example

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.DreamerViewModel
import com.example.ui.DreamerUIEvent
import com.example.ui.LocalFile
import com.example.data.MessageEntity
import com.example.data.NoteEntity
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF07070A)
                ) {
                    DreamerAppScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DreamerAppScreen() {
    val viewModel: DreamerViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    // UI States
    val messages by viewModel.messages.collectAsState()
    val savedNotes by viewModel.savedNotes.collectAsState()
    val uploadedFiles by viewModel.uploadedFiles.collectAsState()
    val inputMessage by viewModel.inputMessage.collectAsState()
    val isGenerating by viewModel.isGenerating.collectAsState()
    val currentModel by viewModel.currentModel.collectAsState()
    val cooldownRemaining by viewModel.cooldownRemaining.collectAsState()
    val usageMaxLeft by viewModel.usageMaxLeft.collectAsState()
    val usageLiteLeft by viewModel.usageLiteLeft.collectAsState()
    val localWarning by viewModel.localWarning.collectAsState()

    // Dialog sheets visible controllers
    var showAddFileDialog by remember { mutableStateOf(false) }
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var showSelectedNoteDialog by remember { mutableStateOf<NoteEntity?>(null) }

    // LazyColumn scroll state lock
    val listState = rememberLazyListState()

    // Observe System Events sent from ViewModel
    LaunchedEffect(key1 = true) {
        viewModel.uiEvents.collectLatest { event ->
            when (event) {
                is DreamerUIEvent.CopyToClipboard -> {
                    clipboardManager.setText(AnnotatedString(event.text))
                    Toast.makeText(context, "Testo copiato negli appunti!", Toast.LENGTH_SHORT).show()
                }
                is DreamerUIEvent.ShareText -> {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, event.text)
                    }
                    context.startActivity(Intent.createChooser(intent, "Condividi con DreamerAI"))
                }
                is DreamerUIEvent.ShowToast -> {
                    Toast.makeText(context, event.text, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Scroll automatically when list size changes or generation is in progress
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color(0xFF0A0A0A),
                modifier = Modifier
                    .width(320.dp)
                    .fillMaxHeight()
            ) {
                // Sidebar Content Layout
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    // Header Brand info
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF1E40AF),
                                            Color(0xFF60A5FA)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Logo",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "DreamerAI",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = Color.White
                            )
                            Text(
                                text = "Centro Comando v1.609.001",
                                fontSize = 11.sp,
                                color = Color(0xFF60A5FA),
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Divider(color = Color(0xFF1E1E24), modifier = Modifier.padding(vertical = 12.dp))

                    // API KEYS SETTINGS
                    Text(
                        text = "IMPOSTAZIONI API",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    var keyInput by remember { mutableStateOf(viewModel.settingsManager.customApiKey) }
                    var isKeyVisible by remember { mutableStateOf(false) }

                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_field"),
                        label = { Text("Groq API Key", color = Color.LightGray) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF60A5FA),
                            unfocusedBorderColor = Color(0xFF2E2E38),
                            focusedLabelColor = Color(0xFF60A5FA),
                            cursorColor = Color(0xFF60A5FA),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                                Icon(
                                    imageVector = if (isKeyVisible) Icons.Default.Close else Icons.Default.Info,
                                    contentDescription = "Show Key",
                                    tint = Color.LightGray
                                )
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = { viewModel.saveCustomApiKey(keyInput) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("save_api_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16161F)),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFF2E2E38))
                    ) {
                        Text("Salva API Key", color = Color(0xFF60A5FA), fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = { viewModel.clearSessionAndHistory() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("clear_chat_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFFF5252))
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Clear", tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Nuova Sessione", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                    }

                    Divider(color = Color(0xFF1E1E24), modifier = Modifier.padding(vertical = 12.dp))

                    // SECTION: MESSAGES LIMITS TRACKING
                    Text(
                        text = "MONITOR LIMITI",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    // Card XDA V1 Max
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF111116), RoundedCornerShape(8.dp))
                            .border(BorderStroke(1.dp, Color(0xFF1B1B22)), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("XDA V1 Max", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("$usageMaxLeft / 50 msg", color = Color(0xFF60A5FA), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { usageMaxLeft.toFloat() / 50f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = Color(0xFF2563EB),
                            trackColor = Color(0xFF22222B)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Modulo logico di profondo ragionamento XDA.",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            lineHeight = 14.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Card XDA V1 Lite
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF111116), RoundedCornerShape(8.dp))
                            .border(BorderStroke(1.dp, Color(0xFF1B1B22)), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("XDA V1 Lite", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("$usageLiteLeft / 200 msg", color = Color(0xFF34D399), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { usageLiteLeft.toFloat() / 200f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = Color(0xFF10B981),
                            trackColor = Color(0xFF22222B)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Modulo super-veloce per risposte istantanee XDA.",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            lineHeight = 14.sp
                        )
                    }

                    Divider(color = Color(0xFF1E1E24), modifier = Modifier.padding(vertical = 12.dp))

                    // SECTION: ROOM DATABASE SAVED NOTES
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "NOTE CRUST ROOM (${savedNotes.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray
                        )
                        IconButton(
                            onClick = { showAddNoteDialog = true },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Note", tint = Color(0xFF60A5FA), modifier = Modifier.size(16.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (savedNotes.isEmpty()) {
                        Text(
                            text = "Nessuna nota salvata localmente. Avvia il tool di sistema o fai clic sul '+' in alto per crearne una.",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        )
                    } else {
                        savedNotes.forEach { note ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .background(Color(0xFF111116), RoundedCornerShape(6.dp))
                                    .border(BorderStroke(1.dp, Color(0xFF1F1F26)), RoundedCornerShape(6.dp))
                                    .clickable { showSelectedNoteDialog = note }
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = note.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = note.content,
                                        color = Color.LightGray,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deleteNote(note.id) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete note", tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Divider(color = Color(0xFF1E1E24), modifier = Modifier.padding(vertical = 12.dp))

                    // SECTION: SANDBOX LOADED FILES
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "SANDBOX FILES (${uploadedFiles.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray
                        )
                        IconButton(
                            onClick = { showAddFileDialog = true },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Local File", tint = Color(0xFF60A5FA), modifier = Modifier.size(16.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    uploadedFiles.forEach { file ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .background(Color(0xFF111116), RoundedCornerShape(6.dp))
                                .border(BorderStroke(1.dp, Color(0xFF1F1F26)), RoundedCornerShape(6.dp))
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Info, contentDescription = "File", tint = Color.LightGray, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = file.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            IconButton(
                                onClick = { viewModel.deleteUserFile(file.name) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Remove File", tint = Color.Gray, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    ) {
        // Main Screen Interface
        Scaffold(
            topBar = {
                Column {
                    CenterAlignedTopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Color(0xFF1E40AF),
                                                    Color(0xFF60A5FA)
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = "Logo",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "DreamerAI",
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.5).sp,
                                        fontSize = 14.sp,
                                        color = Color(0xFFF0F0F0)
                                    )
                                    Text(
                                        text = "v1.609.001 • COM.XDUSTATOM",
                                        fontSize = 8.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFF666666)
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.testTag("menu_button")
                            ) {
                                Icon(Icons.Default.Menu, contentDescription = "Menu Lateral", tint = Color(0xFFF0F0F0))
                            }
                        },
                        actions = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(0xFF10B981))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "SYSTEM READY",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF10B981)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                IconButton(onClick = { viewModel.clearSessionAndHistory() }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Clear Live", tint = Color(0xFF666666))
                                }
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = Color(0xFF050505),
                            scrolledContainerColor = Color(0xFF050505)
                        )
                    )
                    Divider(color = Color(0xFF222222))
                }
            },
            bottomBar = {
                // Command Input Area + Quick Tools Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A0A0A))
                        .border(BorderStroke(1.dp, Color(0xFF222222)))
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showAddFileDialog = true },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1A1A1A))
                                .border(BorderStroke(1.dp, Color(0xFF333333)), RoundedCornerShape(12.dp)),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Carica File Sandbox", tint = Color(0xFF888888))
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        val placeholderColor = Color(0xFF444444)
                        OutlinedTextField(
                            value = inputMessage,
                            onValueChange = { viewModel.setInputMessage(it) },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("chat_input"),
                            placeholder = { Text("Enter command...", color = placeholderColor, fontSize = 13.sp) },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF2563EB),
                                unfocusedBorderColor = Color(0xFF333333),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = Color(0xFF1A1A1A),
                                unfocusedContainerColor = Color(0xFF1A1A1A)
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        val canSend = !isGenerating && inputMessage.trim().isNotEmpty() && cooldownRemaining == 0
                        IconButton(
                            onClick = { viewModel.sendMessage() },
                            enabled = canSend,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (canSend) Color(0xFF2563EB) else Color(0xFF111111))
                                .border(BorderStroke(1.dp, if (canSend) Color(0xFF2563EB) else Color(0xFF222222)), RoundedCornerShape(12.dp))
                                .testTag("send_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Send,
                                contentDescription = "Invia Comando",
                                tint = if (canSend) Color.White else Color(0xFF444444)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Quick Tools Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuickToolButton(
                            label = "Web Search",
                            icon = Icons.Default.Search,
                            tint = Color(0xFF60A5FA).copy(alpha = 0.7f),
                            onClick = {
                                viewModel.setInputMessage("Esegui sul web_search notizie sulla stabilità dei modelli Groq.")
                            }
                        )
                        QuickToolButton(
                            label = "Code Exec",
                            icon = Icons.Default.PlayArrow,
                            tint = Color(0xFF34D399).copy(alpha = 0.7f),
                            onClick = {
                                viewModel.setInputMessage("Genera ed esegui un codice Kotlin per ordinare un set di ID numerici.")
                            }
                        )
                        QuickToolButton(
                            label = "Analysis",
                            icon = Icons.Default.List,
                            tint = Color(0xFFC084FC).copy(alpha = 0.7f),
                            onClick = {
                                viewModel.setInputMessage("Analizza il file di configurazione 'info_dispositivo.json' e dimmi cosa vedi.")
                            }
                        )
                        QuickToolButton(
                            label = "System",
                            icon = Icons.Default.Settings,
                            tint = Color(0xFFFB923C).copy(alpha = 0.7f),
                            onClick = {
                                scope.launch { drawerState.open() }
                            }
                        )
                    }
                }
            },
            containerColor = Color(0xFF050505),
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Command Dashboard (Operational Status)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0A0A0A))
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // XDA V1 MAX Card
                        val isMaxSelected = currentModel == "XDA V1 Max"
                        val maxBorderColor = if (isMaxSelected) Color(0xFF3B82F6) else Color(0xFF222222)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF111111))
                                .border(BorderStroke(1.dp, maxBorderColor), RoundedCornerShape(12.dp))
                                .clickable { viewModel.selectModel("XDA V1 Max") }
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "XDA V1 MAX",
                                    color = Color(0xFF60A5FA),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                                Text(
                                    text = "$usageMaxLeft/50",
                                    color = Color(0xFF555555),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { usageMaxLeft.toFloat() / 50f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = Color(0xFF2563EB),
                                trackColor = Color(0xFF222222)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Advanced logic & deep XDA reasoning.",
                                fontSize = 9.sp,
                                color = Color(0xFF888888),
                                lineHeight = 12.sp
                            )
                        }

                        // XDA V1 LITE Card
                        val isLiteSelected = currentModel == "XDA V1 Lite"
                        val liteBorderColor = if (isLiteSelected) Color(0xFF10B981) else Color(0xFF222222)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF111111))
                                .border(BorderStroke(1.dp, liteBorderColor), RoundedCornerShape(12.dp))
                                .clickable { viewModel.selectModel("XDA V1 Lite") }
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "XDA V1 LITE",
                                    color = Color(0xFF34D399),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                                Text(
                                    text = "$usageLiteLeft/200",
                                    color = Color(0xFF555555),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { usageLiteLeft.toFloat() / 200f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = Color(0xFF10B981),
                                trackColor = Color(0xFF222222)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Ultra-fast daily tasks and automation.",
                                fontSize = 9.sp,
                                color = Color(0xFF888888),
                                lineHeight = 12.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Global System Monitor Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF111111).copy(alpha = 0.5f))
                            .border(BorderStroke(1.dp, Color(0xFF222222)), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "RATE LIMIT COOLDOWN: ",
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFF777777)
                            )
                            val cooldownText = if (cooldownRemaining > 0) "00:${String.format("%02d", cooldownRemaining)}s" else "STABLE (00:00s)"
                            val cooldownColor = if (cooldownRemaining > 0) Color(0xFFF97316) else Color(0xFF10B981)
                            Text(
                                text = cooldownText,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = cooldownColor
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0xFF2563EB).copy(alpha = 0.2f))
                                    .border(1.dp, Color(0xFF2563EB).copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0xFF2563EB).copy(alpha = 0.2f))
                                    .border(1.dp, Color(0xFF2563EB).copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (cooldownRemaining > 0) Color(0xFFF97316) else Color(0xFF2563EB))
                            )
                        }
                    }
                }

                Divider(color = Color(0xFF222222))

                // System/Local Warnings
                AnimatedVisibility(
                    visible = localWarning != null,
                    enter = slideInVertically() + fadeIn(),
                    exit = slideOutVertically() + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .background(Color(0xFF1C1311), RoundedCornerShape(8.dp))
                            .border(BorderStroke(1.dp, Color(0xFFFF3D00)), RoundedCornerShape(8.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = "Alert", tint = Color(0xFFFF3D00), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = localWarning ?: "",
                            fontSize = 12.sp,
                            color = Color(0xFFFF3D00),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.clearWarning() },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close Warning", tint = Color.LightGray, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Messages Log Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (messages.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF111111))
                                    .border(BorderStroke(1.dp, Color(0xFF222222)), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Console",
                                    tint = Color(0xFF60A5FA),
                                    modifier = Modifier.size(36.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = "Nessuna attività registrata",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = Color(0xFFF0F0F0),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "L'ambiente di comando è pronto. Seleziona uno dei modelli operativi o usa un modello predefinito in basso:",
                                fontSize = 12.sp,
                                color = Color(0xFF666666),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )

                            Spacer(modifier = Modifier.height(24.dp))

                            val templates = listOf(
                                "Analizza il file di configurazione 'info_dispositivo.json' e dimmi cosa vedi." to "Analizza il file info_dispositivo.json",
                                "Esegui sul web_search notizie sulla stabilità dei modelli Groq." to "Cerca aggiornamenti XDA",
                                "Genera ed esegui un codice Kotlin per ordinare un set di ID numerici." to "Esegui script Kotlin sandbox",
                                "Salva nota dispositivo intitolata 'Stato Connessione' che conferma il ping operativo." to "Salva una nota locale"
                            )

                            templates.forEach { (prompt, label) ->
                                Button(
                                    onClick = { viewModel.setInputMessage(prompt) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111111)),
                                    border = BorderStroke(1.dp, Color(0xFF222222)),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Info, contentDescription = "Template", tint = Color(0xFF60A5FA), modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFF0F0F0),
                                            textAlign = TextAlign.Start
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            contentPadding = PaddingValues(vertical = 12.dp)
                        ) {
                            items(messages) { msg ->
                                MessageItem(msg)
                            }

                            if (isGenerating) {
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.Start
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .background(Color(0xFF111111), RoundedCornerShape(12.dp))
                                                .border(BorderStroke(1.dp, Color(0xFF222222)), RoundedCornerShape(12.dp))
                                                .padding(12.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = Color(0xFF60A5FA)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(
                                                    text = "In attesa di DreamerAI (calcolo)...",
                                                    color = Color(0xFF60A5FA),
                                                    fontSize = 12.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }  }

    // DIALOGS MANAGEMENT
    if (showAddFileDialog) {
        var filename by remember { mutableStateOf("") }
        var fileContent by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddFileDialog = false },
            title = { Text("Carica File Sandbox", color = Color.White) },
            text = {
                Column {
                    Text("Crea un documento di testo virtuale che DreamerAI sarà in grado di processare e analizzare nel suo ambiente tramite lo strumento file_analyzer.", fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = filename,
                        onValueChange = { filename = it },
                        label = { Text("Nome File (es. report.txt)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = fileContent,
                        onValueChange = { fileContent = it },
                        label = { Text("Contenuto del file") },
                        minLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (filename.trim().isNotEmpty() && fileContent.trim().isNotEmpty()) {
                            viewModel.addUserFile(filename.trim(), fileContent.trim())
                            showAddFileDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text("Carica", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFileDialog = false }) {
                    Text("Annulla", color = Color.White)
                }
            },
            containerColor = Color(0xFF121216)
        )
    }

    if (showAddNoteDialog) {
        var title by remember { mutableStateOf("") }
        var info by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            title = { Text("Crea Nota Locale", color = Color.White) },
            text = {
                Column {
                    Text("Aggiungi una nota nel database Room integrato di DreamerAI.", fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Titolo Nota") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = info,
                        onValueChange = { info = it },
                        label = { Text("Contenuto") },
                        minLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.trim().isNotEmpty() && info.trim().isNotEmpty()) {
                            viewModel.addManualNote(title.trim(), info.trim())
                            showAddNoteDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text("Inserisci", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddNoteDialog = false }) {
                    Text("Annulla", color = Color.White)
                }
            },
            containerColor = Color(0xFF121216)
        )
    }

    showSelectedNoteDialog?.let { note ->
        AlertDialog(
            onDismissRequest = { showSelectedNoteDialog = null },
            title = { Text(note.title, color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(note.content, color = Color.White, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Identificativo Room ID: ${note.id}\nSalvata il: ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").format(java.util.Date(note.timestamp))}",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showSelectedNoteDialog = null },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text("Chiudi", color = Color.White)
                }
            },
            containerColor = Color(0xFF121216)
        )
    }
}

@Composable
fun MessageItem(msg: MessageEntity) {
    val isUser = msg.role == "user"
    val isSystemOrTool = msg.role == "tool" || msg.isToolCall

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 2.dp,
                        bottomEnd = if (isUser) 2.dp else 16.dp
                    )
                )
                .background(
                    when {
                        isUser -> Color(0xFF2563EB)
                        isSystemOrTool -> Color(0xFF000000)
                        else -> Color(0xFF1A1A1A)
                    }
                )
                .border(
                    BorderStroke(
                        width = 1.dp,
                        color = when {
                            isUser -> Color(0xFF2563EB)
                            isSystemOrTool -> Color(0xFF333333)
                            else -> Color(0xFF222222)
                        }
                    ),
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isUser) 16.dp else 2.dp,
                        bottomEnd = if (isUser) 2.dp else 16.dp
                    )
                )
                .padding(12.dp)
        ) {
            Column {
                // Header tag (model used or tool alert label)
                if (!isUser) {
                    val label = when {
                        msg.isToolCall -> "INVOCAZIONE: ${msg.toolName}"
                        msg.role == "tool" -> "RISULTATO TOOL: ${msg.toolName}"
                        else -> msg.modelUsed ?: "DreamerAI"
                    }
                    val labelColor = when {
                        msg.isToolCall -> Color(0xFFFB923C)
                        msg.role == "tool" -> Color(0xFF34D399)
                        else -> Color(0xFF60A5FA)
                    }
                    Text(
                        text = label.uppercase(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        color = labelColor,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                // Body content with parsed Code Sandbox blocks!
                FormattedMessageContent(content = msg.content)

                // Timestamp ticker at bottom of block
                val timeString = java.text.SimpleDateFormat("HH:mm").format(java.util.Date(msg.timestamp))
                Text(
                    text = timeString,
                    color = Color.DarkGray,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
fun FormattedMessageContent(content: String) {
    // If it contains triple backticks, parse into styled console components
    if (content.contains("```")) {
        val parts = content.split("```")
        Column {
            parts.forEachIndexed { index, part ->
                if (index % 2 == 1) {
                    val lines = part.trim().lines()
                    // Determine syntax language or tag name
                    val possibleLang = if (lines.isNotEmpty() && !lines.first().contains(" ") && lines.first().length < 15) lines.first() else "logic"
                    val codeContent = if (possibleLang != "logic" && lines.size > 1) {
                        lines.drop(1).joinToString("\n")
                    } else {
                        part
                    }
                    CodeConsoleBox(code = codeContent.trim(), language = possibleLang)
                } else {
                    if (part.trim().isNotEmpty()) {
                        Text(
                            text = part.trim(),
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    } else {
        // Plain text block
        Text(
            text = content,
            color = Color.White,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
    }
}

@Composable
fun CodeConsoleBox(code: String, language: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF000000))
            .border(BorderStroke(1.dp, Color(0xFF333333)), RoundedCornerShape(8.dp))
    ) {
        // Top console bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0A0A))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFFF5252)))
                Spacer(modifier = Modifier.width(4.dp))
                Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFFFD740)))
                Spacer(modifier = Modifier.width(4.dp))
                Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF69F0AE)))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "SANDBOX CONSOLE // $language",
                    color = Color.Gray,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        // Readable source body
        Text(
            text = code,
            color = Color(0xFF93C5FD),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 15.sp,
            modifier = Modifier
                .padding(8.dp)
                .horizontalScroll(rememberScrollState())
        )
    }
}

@Composable
fun QuickToolButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF111111))
                .border(BorderStroke(1.dp, Color(0xFF222222)), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label.uppercase(),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF666666),
            letterSpacing = 0.5.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
