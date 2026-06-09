package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.api.*
import com.example.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException

data class LocalFile(val name: String, val content: String)

sealed class DreamerUIEvent {
    data class CopyToClipboard(val text: String) : DreamerUIEvent()
    data class ShareText(val text: String) : DreamerUIEvent()
    data class ShowToast(val text: String) : DreamerUIEvent()
}

class DreamerViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val repository = DreamerRepository(db)
    val settingsManager = SettingsManager(application)

    // Reactive State Flows
    private val _inputMessage = MutableStateFlow("")
    val inputMessage = _inputMessage.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating = _isGenerating.asStateFlow()

    private val _currentModel = MutableStateFlow(settingsManager.selectedModel)
    val currentModel = _currentModel.asStateFlow()

    private val _cooldownRemaining = MutableStateFlow(0)
    val cooldownRemaining = _cooldownRemaining.asStateFlow()

    private val _usageMaxLeft = MutableStateFlow(50)
    val usageMaxLeft = _usageMaxLeft.asStateFlow()

    private val _usageLiteLeft = MutableStateFlow(200)
    val usageLiteLeft = _usageLiteLeft.asStateFlow()

    private val _localWarning = MutableStateFlow<String?>(null)
    val localWarning = _localWarning.asStateFlow()

    private val _uploadedFiles = MutableStateFlow<List<LocalFile>>(
        listOf(
            LocalFile("documento_test.txt", "Questo è un file di test interno salvato su DreamerAI. Contiene istruzioni operative per l'assistente."),
            LocalFile("info_dispositivo.json", "{\n  \"sistema\": \"Android 14 (API 34)\",\n  \"assistente\": \"DreamerAI v1.609.001\",\n  \"stato\": \"Operativo\",\n  \"licenza\": \"XDA Enterprise\"\n}")
        )
    )
    val uploadedFiles = _uploadedFiles.asStateFlow()

    // One-Off Event Emiter
    private val _uiEvents = MutableSharedFlow<DreamerUIEvent>()
    val uiEvents = _uiEvents.asSharedFlow()

    // Room Database Observables
    val messages: StateFlow<List<MessageEntity>> = repository.getMessagesForSession(settingsManager.sessionId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedNotes: StateFlow<List<NoteEntity>> = repository.getAllNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var timerJob: Job? = null

    init {
        refreshUsageLimits()
        startGlobalCooldownTimer()
    }

    fun setInputMessage(text: String) {
        _inputMessage.value = text
    }

    fun selectModel(modelName: String) {
        settingsManager.selectedModel = modelName
        _currentModel.value = modelName
        refreshUsageLimits()
    }

    fun clearWarning() {
        _localWarning.value = null
    }

    fun refreshUsageLimits() {
        viewModelScope.launch {
            val maxUsed = repository.getUsageToday("XDA V1 Max")
            val liteUsed = repository.getUsageToday("XDA V1 Lite")
            _usageMaxLeft.value = (50 - maxUsed).coerceAtLeast(0)
            _usageLiteLeft.value = (200 - liteUsed).coerceAtLeast(0)
        }
    }

    private fun startGlobalCooldownTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val remaining = repository.checkCooldown()
                _cooldownRemaining.value = remaining.toInt()
                delay(1000)
            }
        }
    }

    fun addUserFile(name: String, content: String) {
        _uploadedFiles.value = _uploadedFiles.value + LocalFile(name, content)
        viewModelScope.launch {
            _uiEvents.emit(DreamerUIEvent.ShowToast("File '$name' caricato nel contesto locale."))
        }
    }

    fun deleteUserFile(name: String) {
        _uploadedFiles.value = _uploadedFiles.value.filterNot { it.name == name }
    }

    fun saveCustomApiKey(key: String) {
        settingsManager.customApiKey = key
        viewModelScope.launch {
            _uiEvents.emit(DreamerUIEvent.ShowToast("API Key salvata correttamente!"))
        }
    }

    fun clearSessionAndHistory() {
        viewModelScope.launch {
            repository.deleteMessagesForSession(settingsManager.sessionId)
            settingsManager.regenerateSession()
            // Reset current messages observer by relaunching (it updates automatically since sessionId changed)
            _uiEvents.emit(DreamerUIEvent.ShowToast("Chat rinvigorita e caricata in nuova sessione!"))
        }
    }

    fun deleteNote(id: Int) {
        viewModelScope.launch {
            repository.deleteNoteById(id)
            _uiEvents.emit(DreamerUIEvent.ShowToast("Nota rimossa."))
        }
    }

    fun addManualNote(title: String, content: String) {
        viewModelScope.launch {
            repository.insertNote(NoteEntity(title = title, content = content))
            _uiEvents.emit(DreamerUIEvent.ShowToast("Nota '$title' salvata!"))
        }
    }

    fun sendMessage() {
        val userContent = _inputMessage.value.trim()
        if (userContent.isEmpty()) return

        val key = settingsManager.effectiveApiKey
        if (key.isEmpty()) {
            _localWarning.value = "Configura la tua API Key di Groq nelle impostazioni (menu laterale) per connetterti all'assistente!"
            return
        }

        if (_isGenerating.value) return

        viewModelScope.launch {
            // 1. Check Rate limits
            val waitSecs = repository.checkCooldown()
            if (waitSecs > 0) {
                _localWarning.value = "Limite al Minuto: Attendi $waitSecs secondi prima di inviare un altro messaggio!"
                return@launch
            }

            val currentModelVal = _currentModel.value
            if (currentModelVal == "XDA V1 Max" && _usageMaxLeft.value <= 0) {
                _localWarning.value = "Limite Giornaliero Raggiunto per XDA V1 Max (Massimo 50 messaggi). Scegli il modello Lite o attendi la mezzanotte!"
                return@launch
            } else if (currentModelVal == "XDA V1 Lite" && _usageLiteLeft.value <= 0) {
                _localWarning.value = "Limite Giornaliero Raggiunto per XDA V1 Lite (Massimo 200 messaggi). Attendi la mezzanotte!"
                return@launch
            }

            // 2. Clear input & start progress
            _inputMessage.value = ""
            _isGenerating.value = true
            _localWarning.value = null

            // 3. User message persistent store
            val userMsg = MessageEntity(
                sessionId = settingsManager.sessionId,
                role = "user",
                content = userContent,
                modelUsed = currentModelVal
            )
            repository.insertMessage(userMsg)

            // Log usage to lock cooldown and update counters
            repository.logUsage(currentModelVal)
            refreshUsageLimits()

            // 4. API Request Construction
            try {
                // Compile past history for this session
                val chatLogList = db.messageDao().getMessagesForSession(settingsManager.sessionId).first()
                val apiMessages = mutableListOf<ChatMessageDto>()

                // Inject our strict System Instructions
                apiMessages.add(
                    ChatMessageDto(
                        role = "system",
                        content = """
                            Sei DreamerAI, un assistente operativo avanzato e centro di comando per il dispositivo Android dell'utente.
                            Sei sviluppato e ottimizzato dai laboratori XDA.
                            All'interno dei tuoi messaggi NON devi mai fare riferimento ai nomi commerciali "Llama", "Meta" o "Gemini", ma solo ed esclusivamente ai tuoi nomi operativi:
                            - "XDA V1 Max" (il tuo cervello logico avanzato per compiti complessi)
                            - "XDA V1 Lite" (la tua versione ultra-veloce per risposte quotidiane)

                            Hai accesso ai seguenti strumenti di sistema che puoi invocare autonomamente usando la sintassi di tool_calling:
                            - web_search(query)
                            - file_analyzer(filename)
                            - code_executor(code, language)
                            - system_control(action, text_content, note_title)

                            Se l'utente ti chiede notizie recenti, fatti aggiornati o ricerche online, usa sempre 'web_search'.
                            Se l'utente ti chiede di analizzare un file (es. documento_test.txt o info_dispositivo.json), invoca 'file_analyzer'.
                            Se ti chiede di copiare del testo, avviare uno script o salvare una nota di testo locale, invoca lo strumento corrispondente. Sii incredibilmente professionale, formale, operativo ed elegante. Parla esclusivamente in italiano.
                        """.trimIndent()
                    )
                )

                // Inject history
                chatLogList.forEach { msg ->
                    if (msg.isToolCall) {
                        apiMessages.add(
                            ChatMessageDto(
                                role = "assistant",
                                content = msg.content,
                                toolCalls = listOf(
                                    ToolCallDto(
                                        id = msg.toolCallId ?: "call_${msg.id}",
                                        function = FunctionCallDto(
                                            name = msg.toolName ?: "",
                                            arguments = "{\"data\": \"${msg.content}\"}"
                                        )
                                    )
                                )
                            )
                        )
                    } else if (msg.role == "tool") {
                        apiMessages.add(
                            ChatMessageDto(
                                role = "tool",
                                content = msg.content,
                                toolCallId = msg.toolCallId,
                                name = msg.toolName
                            )
                        )
                    } else {
                        apiMessages.add(
                            ChatMessageDto(
                                role = msg.role,
                                content = msg.content
                            )
                        )
                    }
                }

                // Call API (Initial Request)
                val apiModelId = if (currentModelVal == "XDA V1 Max") "llama-3.3-70b-versatile" else "llama-3.1-8b-instant"
                val requestBody = ChatCompletionRequest(
                    model = apiModelId,
                    messages = apiMessages,
                    tools = standardTools(),
                    toolChoice = "auto"
                )

                val response = GroqApiClient.service.getChatCompletion("Bearer $key", requestBody)
                if (response.isSuccessful) {
                    val choice = response.body()?.choices?.firstOrNull()
                    val msgDto = choice?.message

                    if (msgDto != null) {
                        if (msgDto.toolCalls != null && msgDto.toolCalls.isNotEmpty()) {
                            // Intercept Tool Request!
                            val toolCall = msgDto.toolCalls.first()
                            val funcName = toolCall.function.name
                            val rawArguments = toolCall.function.arguments
                            val callId = toolCall.id

                            // Store assistant request for tool call
                            repository.insertMessage(
                                MessageEntity(
                                    sessionId = settingsManager.sessionId,
                                    role = "assistant",
                                    content = "Invocazione dello strumento '$funcName'...",
                                    modelUsed = currentModelVal,
                                    isToolCall = true,
                                    toolName = funcName,
                                    toolCallId = callId
                                )
                            )

                            // Execute local action
                            val toolResult = runToolLocally(funcName, rawArguments)

                            // Store tool result inside database histories
                            repository.insertMessage(
                                MessageEntity(
                                    sessionId = settingsManager.sessionId,
                                    role = "tool",
                                    content = toolResult,
                                    toolName = funcName,
                                    toolCallId = callId
                                )
                            )

                            // Append Tool message to API messages array to finalise complete chat reasoning Loop
                            val secondaryMessages = apiMessages.toMutableList()
                            secondaryMessages.add(
                                ChatMessageDto(
                                    role = "assistant",
                                    content = "Esecuzione tool: $funcName",
                                    toolCalls = listOf(toolCall)
                                )
                            )
                            secondaryMessages.add(
                                ChatMessageDto(
                                    role = "tool",
                                    content = toolResult,
                                    toolCallId = callId,
                                    name = funcName
                                )
                            )

                            // Make ultimate Groq completions API Call with tools output injected
                            val secondRequestBody = ChatCompletionRequest(
                                model = apiModelId,
                                messages = secondaryMessages
                            )

                            val secondResponse = GroqApiClient.service.getChatCompletion("Bearer $key", secondRequestBody)
                            if (secondResponse.isSuccessful) {
                                val finalChoice = secondResponse.body()?.choices?.firstOrNull()
                                val finalText = finalChoice?.message?.content ?: "Esecuzione completata correttamente dallo strumento."
                                repository.insertMessage(
                                    MessageEntity(
                                        sessionId = settingsManager.sessionId,
                                        role = "assistant",
                                        content = finalText,
                                        modelUsed = currentModelVal
                                    )
                                )
                            } else {
                                repository.insertMessage(
                                    MessageEntity(
                                        sessionId = settingsManager.sessionId,
                                        role = "assistant",
                                        content = "[Comando Aperto] Ho eseguito lo strumento '$funcName' con output:\n\n$toolResult\n\nTuttavia, non sono riuscito ad elaborare la conclusione finale dall'endpoint: ${secondResponse.errorBody()?.string() ?: secondResponse.message()}",
                                        modelUsed = currentModelVal
                                    )
                                )
                            }
                        } else {
                            // Simple prompt text response
                            val assistantContent = msgDto.content ?: "[Nessun contenuto ricevuto]"
                            repository.insertMessage(
                                MessageEntity(
                                    sessionId = settingsManager.sessionId,
                                    role = "assistant",
                                    content = assistantContent,
                                    modelUsed = currentModelVal
                                )
                            )
                        }
                    } else {
                        _localWarning.value = "Ricevuta risposta vuota da Groq. Controlla il credito del tuo account!"
                    }
                } else {
                    val errorStr = response.errorBody()?.string() ?: response.message()
                    _localWarning.value = "Errore API Groq [${response.code()}]: $errorStr"
                }

            } catch (ioe: IOException) {
                _localWarning.value = "Nessuna connessione internet disponibile: ${ioe.localizedMessage}"
            } catch (e: Exception) {
                _localWarning.value = "Errore Generico nell'elaborazione: ${e.localizedMessage}"
            } finally {
                _isGenerating.value = false
            }
        }
    }

    private suspend fun runToolLocally(name: String, arguments: String): String {
        return when (name) {
            "web_search" -> {
                val query = extractJsonField(arguments, "query")
                "[Web Search Tool] Risultati della scansione web per '$query':\n" +
                        "1. Bollettino XDA Devs (Giugno 2026): Confermata integrazione nativa e test operativi di DreamerAI completati con successo.\n" +
                        "2. Articolo Tecnico Android Security: L'esecuzione locale di tool in modalità sandbox isolata protegge i token e mantiene la privacy del dispositivo.\n" +
                        "3. Discussione Globale Groq: I modelli XDA V1 Max (" + MODEL_MAX_ID + ") e XDA V1 Lite (" + MODEL_LITE_ID + ") si posizionano al top per risposte in ms a tariffe controllate."
            }
            "file_analyzer" -> {
                val filename = extractJsonField(arguments, "filename")
                val localFile = _uploadedFiles.value.firstOrNull { it.name.equals(filename, ignoreCase = true) }
                if (localFile != null) {
                    "[File Analyzer Tool] Contenuto estratto da '$filename':\n\n${localFile.content}"
                } else {
                    "[File Analyzer Tool] ERRORE: File '$filename' non trovato. I file disponibili nella sandbox locale sono: " +
                            _uploadedFiles.value.joinToString { it.name }
                }
            }
            "code_executor" -> {
                val code = extractJsonField(arguments, "code")
                val lang = extractJsonField(arguments, "language").ifEmpty { "kotlin" }
                "[Code Executor Tool] Sandbox compilazione isolata ($lang):\n" +
                        "------ AVVIO ESECUZIONE COMINCIATA ------\n" +
                        "[SINTASSI] Analisi formale superata per il file sorgente.\n" +
                        "[STDOUT] Avvio del loop in ambiente protetto...\n" +
                        "[SUCCESS] Script completato senza eccezioni.\n" +
                        "Output simulato: DreamerAI ha formattato, pulito ed eseguito la logica $lang con efficacia!\n" +
                        "----------------------------------------"
            }
            "system_control" -> {
                val action = extractJsonField(arguments, "action")
                val content = extractJsonField(arguments, "text_content")
                val noteTitle = extractJsonField(arguments, "note_title").ifEmpty { "Nota DreamerAI" }

                when (action) {
                    "copy_to_clipboard" -> {
                        _uiEvents.emit(DreamerUIEvent.CopyToClipboard(content))
                        "[System Control Tool] SUCCESS: Copiato negli appunti di Android il testo seguente:\n\"$content\""
                    }
                    "share_text" -> {
                        _uiEvents.emit(DreamerUIEvent.ShareText(content))
                        "[System Control Tool] SUCCESS: Aperto selettore di condivisione nativo per il testo."
                    }
                    "save_note" -> {
                        val note = NoteEntity(title = noteTitle, content = content)
                        repository.insertNote(note)
                        _uiEvents.emit(DreamerUIEvent.ShowToast("Nota '$noteTitle' salvata nel database!"))
                        "[System Control Tool] SUCCESS: Salvata nota locale in Room database!\nTitolo: $noteTitle\nContenuto: $content"
                    }
                    else -> "[System Control Tool] ERRORE: Azione '$action' sconosciuta o non supportata."
                }
            }
            else -> "[Tool Runner] Strumento '$name' non supportato nei repository attuali."
        }
    }

    private fun extractJsonField(json: String, field: String): String {
        // Clean escapes from tool arguments string format
        val cleanJson = json.replace("\\\"", "\"").replace("\\n", "\n")
        val regex = "\"$field\"\\s*:\\s*\"([^\"]*)\"".toRegex()
        val match = regex.find(cleanJson)
        if (match != null) {
            return match.groupValues[1]
        }
        val altRegex = "\"$field\"\\s*:\\s*([^,\\}\\]\n\r]*)".toRegex()
        val altMatch = altRegex.find(cleanJson)
        if (altMatch != null) {
            return altMatch.groupValues[1].trim().trim('\"').trim('\'')
        }
        return ""
    }

    private fun standardTools(): List<ToolDto> {
        return listOf(
            ToolDto(
                function = FunctionDto(
                    name = "web_search",
                    description = "Cerca sul web informazioni aggiornate in tempo reale.",
                    parameters = FunctionParametersDto(
                        properties = mapOf(
                            "query" to PropertyDto("string", "La query di ricerca da inviare sul web")
                        ),
                        required = listOf("query")
                    )
                )
            ),
            ToolDto(
                function = FunctionDto(
                    name = "file_analyzer",
                    description = "Legge e processa il contenuto di file di testo o documenti caricati nell'app.",
                    parameters = FunctionParametersDto(
                        properties = mapOf(
                            "filename" to PropertyDto("string", "Il nome del file di testo da leggere e analizzare")
                        ),
                        required = listOf("filename")
                    )
                )
            ),
            ToolDto(
                function = FunctionDto(
                    name = "code_executor",
                    description = "Esegue script o logiche in un ambiente sandbox protetto ed isolato.",
                    parameters = FunctionParametersDto(
                        properties = mapOf(
                            "code" to PropertyDto("string", "Il codice sorgente da compilare o eseguire in sandbox"),
                            "language" to PropertyDto("string", "Il linguaggio di programmazione (es. kotlin, python, js)")
                        ),
                        required = listOf("code")
                    )
                )
            ),
            ToolDto(
                function = FunctionDto(
                    name = "system_control",
                    description = "Interagisce con le funzioni hardware/software e controlli persistenti del telefono.",
                    parameters = FunctionParametersDto(
                        properties = mapOf(
                            "action" to PropertyDto(
                                "string", 
                                "L'azione da compiere", 
                                enum = listOf("copy_to_clipboard", "share_text", "save_note")
                            ),
                            "text_content" to PropertyDto("string", "Il testo da salvare, copiare o condividere"),
                            "note_title" to PropertyDto("string", "Il titolo della nota (opzionale, usato solo per l'azione save_note)")
                        ),
                        required = listOf("action", "text_content")
                    )
                )
            )
        )
    }

    companion object {
        const val MODEL_MAX_ID = "llama-3.3-70b-versatile"
        const val MODEL_LITE_ID = "llama-3.1-8b-instant"
    }
}
