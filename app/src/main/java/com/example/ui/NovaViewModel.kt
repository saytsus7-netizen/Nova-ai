package com.example.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.NovaAiEngine
import com.example.data.ChatMessage
import com.example.data.MessageRole
import com.example.data.NovaDepartment
import com.example.data.NovaRecord
import com.example.data.NovaRepository
import com.example.data.UserProfile
import com.example.voice.AudioRecorderHelper
import com.example.voice.NovaTtsManager
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

sealed interface RecordsUiState {
    data object Loading : RecordsUiState
    data class Success(val records: List<NovaRecord>) : RecordsUiState
    data class Error(val message: String) : RecordsUiState
}

sealed interface NovaScreen {
    data object Home : NovaScreen
    data class Department(val department: NovaDepartment) : NovaScreen
    data object Voice : NovaScreen
}

sealed interface VoiceStatus {
    data object Idle : VoiceStatus
    data object Listening : VoiceStatus
    data object Thinking : VoiceStatus
    data object Speaking : VoiceStatus
    data class Error(val message: String) : VoiceStatus
}

data class StudioPreview(
    val title: String,
    val html: String
)

class NovaViewModel(
    private val repository: NovaRepository,
    private val aiEngine: NovaAiEngine,
    private val ttsManager: NovaTtsManager,
    private val filesDir: File,
    private val currentUserId: String,
    private val firebaseUser: FirebaseUser
) : ViewModel() {

    private val audioRecorder = AudioRecorderHelper()
    private var voiceTimerJob: Job? = null

    private val _currentScreen = MutableStateFlow<NovaScreen>(NovaScreen.Home)
    val currentScreen: StateFlow<NovaScreen> = _currentScreen.asStateFlow()

    private val _historyFilter = MutableStateFlow<NovaDepartment?>(null)
    val historyFilter: StateFlow<NovaDepartment?> = _historyFilter.asStateFlow()

    private val _attachedImage = MutableStateFlow<Bitmap?>(null)
    val attachedImage: StateFlow<Bitmap?> = _attachedImage.asStateFlow()

    private val _isBusyByDept = MutableStateFlow<Map<NovaDepartment, Boolean>>(emptyMap())
    val isBusyByDept: StateFlow<Map<NovaDepartment, Boolean>> = _isBusyByDept.asStateFlow()

    private val _liveMessagesByDept = MutableStateFlow<Map<NovaDepartment, List<ChatMessage>>>(emptyMap())

    private val _voiceStatus = MutableStateFlow<VoiceStatus>(VoiceStatus.Idle)
    val voiceStatus: StateFlow<VoiceStatus> = _voiceStatus.asStateFlow()

    private val _voiceDisplayText = MutableStateFlow("Tap the mic and speak.")
    val voiceDisplayText: StateFlow<String> = _voiceDisplayText.asStateFlow()

    private val _studioPreview = MutableStateFlow<StudioPreview?>(null)
    val studioPreview: StateFlow<StudioPreview?> = _studioPreview.asStateFlow()

    private val _bannerMessage = MutableStateFlow<Pair<String, Boolean>?>(null)
    val bannerMessage: StateFlow<Pair<String, Boolean>?> = _bannerMessage.asStateFlow()

    val speakingId: StateFlow<String?> = ttsManager.speakingId

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing user profile", firestoreError ?: error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    val recordsState: StateFlow<RecordsUiState> = repository.observeRecords(currentUserId)
        .map<List<NovaRecord>, RecordsUiState> { RecordsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing records", rootError)
            emit(RecordsUiState.Error(rootError.localizedMessage ?: "Failed to load history"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = RecordsUiState.Loading
        )

    val messagesByDept: StateFlow<Map<NovaDepartment, List<ChatMessage>>> = combine(
        recordsState,
        _liveMessagesByDept
    ) { recState, liveMap ->
        val persisted = if (recState is RecordsUiState.Success) {
            recState.records.reversed().groupBy { NovaDepartment.fromId(it.department) }
                .mapValues { (dept, recs) ->
                    recs.flatMap { rec -> recordToMessages(dept, rec) }
                }
        } else {
            emptyMap()
        }
        NovaDepartment.entries.associateWith { dept ->
            val base = persisted[dept].orEmpty()
            val live = liveMap[dept].orEmpty()
            base + live
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyMap()
    )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(firebaseUser).onFailure { err ->
                Log.w(TAG, "Failed to ensure user profile", err)
            }
        }
    }

    fun openDepartment(department: NovaDepartment) {
        if (department == NovaDepartment.VOICE) {
            _currentScreen.value = NovaScreen.Voice
        } else {
            _currentScreen.value = NovaScreen.Department(department)
        }
    }

    fun navigateHome() {
        stopVoiceEverything()
        _currentScreen.value = NovaScreen.Home
    }

    fun setHistoryFilter(department: NovaDepartment?) {
        _historyFilter.value = department
    }

    fun openRecord(record: NovaRecord) {
        val dept = NovaDepartment.fromId(record.department)
        if (!record.artifactHtml.isNullOrBlank()) {
            _studioPreview.value = StudioPreview(
                title = record.artifactTitle ?: dept.title,
                html = record.artifactHtml
            )
            return
        }
        openDepartment(dept)
    }

    fun openStudio(title: String, html: String) {
        _studioPreview.value = StudioPreview(title = title, html = html)
    }

    fun closeStudio() {
        _studioPreview.value = null
    }

    fun attachImageFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to decode attached image", e)
                    null
                }
            }
            if (bitmap != null) {
                _attachedImage.value = bitmap
            } else {
                showBanner("Could not load that image. Please choose another one.", isPositive = false)
            }
        }
    }

    fun clearAttachedImage() {
        _attachedImage.value = null
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    fun showBanner(message: String, isPositive: Boolean = true) {
        _bannerMessage.value = message to isPositive
    }

    fun toggleAutoRead() {
        val current = userProfile.value?.autoRead ?: false
        val next = !current
        if (!next) ttsManager.stop()
        showBanner(
            if (next) "Nova will read every answer aloud." else "Auto read is off.",
            isPositive = true
        )
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, autoRead = next)
        }
    }

    fun toggleVoiceLang() {
        val current = userProfile.value?.voiceLang ?: "en-US"
        val next = if (current == "hi-IN") "en-US" else "hi-IN"
        viewModelScope.launch {
            repository.updatePreferences(currentUserId, voiceLang = next)
        }
    }

    fun toggleSpeakMessage(messageId: String, text: String) {
        if (speakingId.value == messageId) {
            ttsManager.stop()
        } else {
            val lang = userProfile.value?.voiceLang ?: "en-US"
            ttsManager.speak(messageId, text, lang)
        }
    }

    fun sendFromDepartment(department: NovaDepartment, rawPrompt: String) {
        val text = rawPrompt.trim()
        val inputBitmap = if (department == NovaDepartment.IMAGE) _attachedImage.value else null
        if (text.isEmpty() && inputBitmap == null) return
        if (_isBusyByDept.value[department] == true) return

        if (department == NovaDepartment.IMAGE) {
            _attachedImage.value = null
        }

        val promptForDisplay = text.ifEmpty { "Enhance this image" }
        val userMsgId = "live_u_${UUID.randomUUID()}"
        val novaMsgId = "live_n_${UUID.randomUUID()}"

        val userMsg = ChatMessage(
            id = userMsgId,
            role = MessageRole.USER,
            department = department,
            text = promptForDisplay,
            bitmap = inputBitmap
        )
        val initialNova = ChatMessage(
            id = novaMsgId,
            role = MessageRole.NOVA,
            department = department,
            text = "",
            stationCount = department.assistantCount,
            isWorking = true,
            statusLabel = "Starting…"
        )

        _isBusyByDept.update { it + (department to true) }
        _liveMessagesByDept.update { map ->
            map + (department to (map[department].orEmpty() + userMsg + initialNova))
        }

        viewModelScope.launch {
            try {
                val historyPairs = getRecentHistoryPairs(department)
                val jobResult = when (department) {
                    NovaDepartment.CHAT -> aiEngine.runChatPipeline(promptForDisplay, historyPairs) { idx, label, partial ->
                        updateLiveNovaMessage(department, novaMsgId) { msg ->
                            msg.copy(
                                litStations = msg.litStations + idx,
                                statusLabel = label,
                                text = partial ?: msg.text
                            )
                        }
                    }

                    NovaDepartment.IMAGE -> aiEngine.runImagePipeline(promptForDisplay, inputBitmap) { idx, label ->
                        updateLiveNovaMessage(department, novaMsgId) { msg ->
                            msg.copy(
                                litStations = msg.litStations + idx,
                                statusLabel = label
                            )
                        }
                    }

                    NovaDepartment.VIDEO -> aiEngine.runVideoPipeline(promptForDisplay) { idx, label ->
                        updateLiveNovaMessage(department, novaMsgId) { msg ->
                            msg.copy(
                                litStations = msg.litStations + idx,
                                statusLabel = label
                            )
                        }
                    }

                    NovaDepartment.APP -> aiEngine.runAppPipeline(promptForDisplay) { idx, label ->
                        updateLiveNovaMessage(department, novaMsgId) { msg ->
                            msg.copy(
                                litStations = msg.litStations + idx,
                                statusLabel = label
                            )
                        }
                    }

                    NovaDepartment.GAME -> aiEngine.runGamePipeline(promptForDisplay) { idx, label ->
                        updateLiveNovaMessage(department, novaMsgId) { msg ->
                            msg.copy(
                                litStations = msg.litStations + idx,
                                statusLabel = label
                            )
                        }
                    }

                    NovaDepartment.VOICE -> throw IllegalStateException("Use Voice screen for voice turns")
                }

                val savedImagePath = jobResult.bitmap?.let { saveBitmapLocally(it) }

                val saveRes = repository.saveRecord(
                    department = department,
                    prompt = promptForDisplay,
                    answer = jobResult.answer,
                    trace = jobResult.trace,
                    hasWarning = jobResult.issues.isNotEmpty(),
                    artifactTitle = jobResult.artifactTitle,
                    artifactHtml = jobResult.artifactHtml,
                    artifactExtra = jobResult.artifactExtra,
                    localImagePath = savedImagePath
                )

                if (saveRes.isSuccess) {
                    removeLiveMessages(department, setOf(userMsgId, novaMsgId))
                } else {
                    updateLiveNovaMessage(department, novaMsgId) { msg ->
                        msg.copy(
                            text = jobResult.answer,
                            trace = jobResult.trace,
                            litStations = jobResult.litStations,
                            fixStationIndex = jobResult.fixStationIndex,
                            isWorking = false,
                            statusLabel = if (jobResult.fixStationIndex >= 0) "Answer corrected after check." else null,
                            warningText = jobResult.issues.takeIf { it.isNotEmpty() }?.joinToString(" • "),
                            bitmap = jobResult.bitmap,
                            localImagePath = savedImagePath,
                            artifactTitle = jobResult.artifactTitle,
                            artifactHtml = jobResult.artifactHtml,
                            artifactExtra = jobResult.artifactExtra
                        )
                    }
                }

                if (userProfile.value?.autoRead == true) {
                    val lang = userProfile.value?.voiceLang ?: "en-US"
                    ttsManager.speak(saveRes.getOrNull() ?: novaMsgId, jobResult.answer, lang)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Department $department job failed", e)
                updateLiveNovaMessage(department, novaMsgId) { msg ->
                    msg.copy(
                        text = e.localizedMessage ?: "Something went wrong. Please try again.",
                        isWorking = false,
                        isError = true,
                        statusLabel = null
                    )
                }
            } finally {
                _isBusyByDept.update { it + (department to false) }
            }
        }
    }

    fun startVoiceRecording() {
        ttsManager.stop()
        if (audioRecorder.start()) {
            _voiceStatus.value = VoiceStatus.Listening
            _voiceDisplayText.value = "Listening… tap the mic again when done."
            voiceTimerJob?.cancel()
            voiceTimerJob = viewModelScope.launch {
                kotlinx.coroutines.delay(15_000L)
                if (_voiceStatus.value == VoiceStatus.Listening) {
                    stopVoiceRecordingAndProcess()
                }
            }
        } else {
            _voiceStatus.value = VoiceStatus.Error("Could not access the microphone. Type below instead.")
        }
    }

    fun stopVoiceRecordingAndProcess() {
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        if (_voiceStatus.value != VoiceStatus.Listening) return

        _voiceStatus.value = VoiceStatus.Thinking
        _voiceDisplayText.value = "Transcribing your voice…"
        viewModelScope.launch {
            try {
                val wav = audioRecorder.stopAndGetWav()
                if (wav == null) {
                    _voiceStatus.value = VoiceStatus.Idle
                    _voiceDisplayText.value = "Didn't catch any audio. Tap the mic and speak."
                    return@launch
                }
                val transcript = aiEngine.transcribeAudio(wav)
                if (transcript.isBlank()) {
                    _voiceStatus.value = VoiceStatus.Idle
                    _voiceDisplayText.value = "No speech detected. Tap the mic and try again."
                    return@launch
                }
                processVoicePrompt(transcript)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice transcription failed", e)
                _voiceStatus.value = VoiceStatus.Error(e.localizedMessage ?: "Voice processing failed.")
            }
        }
    }

    fun sendVoiceText(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        ttsManager.stop()
        viewModelScope.launch {
            processVoicePrompt(text)
        }
    }

    fun stopVoiceEverything() {
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        audioRecorder.cancel()
        ttsManager.stop()
        _voiceStatus.value = VoiceStatus.Idle
    }

    private suspend fun processVoicePrompt(spokenText: String) {
        _voiceStatus.value = VoiceStatus.Thinking
        _voiceDisplayText.value = "“$spokenText”"
        try {
            val historyPairs = getRecentHistoryPairs(NovaDepartment.CHAT)
            val answer = aiEngine.runVoiceAnswer(spokenText, historyPairs)
            repository.saveRecord(
                department = NovaDepartment.VOICE,
                prompt = spokenText,
                answer = answer,
                trace = listOf("V1:voice"),
                hasWarning = false
            )
            _voiceStatus.value = VoiceStatus.Speaking
            _voiceDisplayText.value = answer
            val lang = userProfile.value?.voiceLang ?: "en-US"
            ttsManager.speak("voice_reply", answer, lang) {
                _voiceStatus.value = VoiceStatus.Idle
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voice response failed", e)
            _voiceStatus.value = VoiceStatus.Error(e.localizedMessage ?: "Voice response failed.")
        }
    }

    fun deleteRecord(recordId: String) {
        viewModelScope.launch {
            repository.deleteRecord(currentUserId, recordId).onFailure { err ->
                showBanner(err.localizedMessage ?: "Could not delete item", isPositive = false)
            }
        }
    }

    fun saveImageToGallery(context: Context, bitmap: Bitmap) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val filename = "NovaAI_${System.currentTimeMillis()}.png"
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/NovaAI")
                            put(MediaStore.Images.Media.IS_PENDING, 1)
                        }
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext false
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    }
                    true
                } catch (e: Exception) {
                    Log.e(TAG, "Failed saving image to gallery", e)
                    false
                }
            }
            showBanner(
                if (ok) "Saved image to Pictures/NovaAI." else "Could not save image.",
                isPositive = ok
            )
        }
    }

    private fun getRecentHistoryPairs(department: NovaDepartment): List<Pair<String, String>> {
        val state = recordsState.value as? RecordsUiState.Success ?: return emptyList()
        return state.records
            .filter { it.department == department.id }
            .take(6)
            .reversed()
            .map { it.prompt to it.answer }
    }

    private suspend fun saveBitmapLocally(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        try {
            val dir = File(filesDir, "nova_images")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "nova_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            file.absolutePath
        } catch (e: Exception) {
            Log.w(TAG, "Failed saving local image cache", e)
            null
        }
    }

    private fun updateLiveNovaMessage(
        department: NovaDepartment,
        novaMsgId: String,
        transform: (ChatMessage) -> ChatMessage
    ) {
        _liveMessagesByDept.update { map ->
            val updated = map[department].orEmpty().map { m ->
                if (m.id == novaMsgId) transform(m) else m
            }
            map + (department to updated)
        }
    }

    private fun removeLiveMessages(department: NovaDepartment, ids: Set<String>) {
        _liveMessagesByDept.update { map ->
            map + (department to map[department].orEmpty().filterNot { it.id in ids })
        }
    }

    private fun recordToMessages(dept: NovaDepartment, rec: NovaRecord): List<ChatMessage> {
        val userMsg = ChatMessage(
            id = "u_${rec.id}",
            role = MessageRole.USER,
            department = dept,
            text = rec.prompt
        )
        val lit = when {
            dept == NovaDepartment.CHAT -> {
                val base = mutableSetOf(0, 3, 4)
                if (rec.trace.any { it.startsWith("A2") }) base.add(1)
                if (rec.trace.any { it.startsWith("A3") }) base.add(2)
                base
            }
            else -> (0 until dept.assistantCount).toSet()
        }
        val fixedIdx = when {
            dept == NovaDepartment.CHAT && rec.trace.contains("A1:fix") -> 2
            rec.trace.any { it.contains("fix", ignoreCase = true) } -> dept.assistantCount - 1
            else -> -1
        }
        val novaMsg = ChatMessage(
            id = "n_${rec.id}",
            role = MessageRole.NOVA,
            department = dept,
            text = rec.answer,
            trace = rec.trace,
            stationCount = dept.assistantCount,
            litStations = lit,
            fixStationIndex = fixedIdx,
            statusLabel = if (fixedIdx >= 0) "Answer corrected after check." else null,
            warningText = if (rec.hasWarning) "The checker noted doubts. Please verify important details." else null,
            localImagePath = rec.localImagePath,
            artifactTitle = rec.artifactTitle,
            artifactHtml = rec.artifactHtml,
            artifactExtra = rec.artifactExtra
        )
        return listOf(userMsg, novaMsg)
    }

    override fun onCleared() {
        super.onCleared()
        stopVoiceEverything()
        ttsManager.shutdown()
    }

    companion object {
        private const val TAG = "NovaViewModel"

        fun provideFactory(
            repository: NovaRepository,
            aiEngine: NovaAiEngine,
            ttsManager: NovaTtsManager,
            filesDir: File,
            currentUserId: String,
            firebaseUser: FirebaseUser
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                NovaViewModel(
                    repository = repository,
                    aiEngine = aiEngine,
                    ttsManager = ttsManager,
                    filesDir = filesDir,
                    currentUserId = currentUserId,
                    firebaseUser = firebaseUser
                )
            }
        }
    }
}
