package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.NovaAiEngine
import com.example.data.NovaDepartment
import com.example.data.NovaRepository
import com.example.firebase.configureAppCheck
import com.example.firebase.signOut
import com.example.ui.NovaScreen
import com.example.ui.NovaViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DepartmentChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.StudioWebViewDialog
import com.example.ui.screens.VoiceChatScreen
import com.example.ui.theme.LocalNovaColors
import com.example.ui.theme.NovaAiTheme
import com.example.voice.NovaTtsManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before rendering UI, creating ViewModels, or calling Firebase.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            NovaAiTheme {
                NovaAppRoot()
            }
        }
    }
}

@Composable
fun NovaAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            NovaAuthenticatedContent(user = user)
        }
    }
}

@Composable
private fun NovaAuthenticatedContent(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: NovaViewModel = viewModel(
        key = user.uid,
        factory = NovaViewModel.provideFactory(
            repository = NovaRepository(
                FirebaseFirestore.getInstance(
                    context.applicationContext.getString(R.string.firestore_database_id)
                )
            ),
            aiEngine = NovaAiEngine(),
            ttsManager = NovaTtsManager(context.applicationContext),
            filesDir = context.applicationContext.filesDir,
            currentUserId = user.uid,
            firebaseUser = user
        )
    )

    val screen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val recordsState by viewModel.recordsState.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val messagesByDept by viewModel.messagesByDept.collectAsStateWithLifecycle()
    val busyByDept by viewModel.isBusyByDept.collectAsStateWithLifecycle()
    val attachedImage by viewModel.attachedImage.collectAsStateWithLifecycle()
    val speakingId by viewModel.speakingId.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
    val voiceDisplayText by viewModel.voiceDisplayText.collectAsStateWithLifecycle()
    val studioPreview by viewModel.studioPreview.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val displayName = userProfile?.displayName?.takeIf { it.isNotBlank() }
        ?: user.displayName?.takeIf { it.isNotBlank() }
        ?: user.email?.substringBefore('@')
        ?: "Creator"

    Box(modifier = Modifier.fillMaxSize()) {
        when (val active = screen) {
            NovaScreen.Home -> {
                HomeScreen(
                    displayName = displayName,
                    email = user.email,
                    userProfile = userProfile,
                    recordsState = recordsState,
                    historyFilter = historyFilter,
                    onFilterChange = viewModel::setHistoryFilter,
                    onOpenDepartment = viewModel::openDepartment,
                    onOpenRecord = viewModel::openRecord,
                    onDeleteRecord = viewModel::deleteRecord,
                    onQuickSendChat = { msg ->
                        viewModel.openDepartment(NovaDepartment.CHAT)
                        viewModel.sendFromDepartment(NovaDepartment.CHAT, msg)
                    },
                    onToggleAutoRead = viewModel::toggleAutoRead,
                    onToggleVoiceLang = viewModel::toggleVoiceLang,
                    onSignOut = {
                        viewModel.stopVoiceEverything()
                        signOut(credentialManager, scope)
                    }
                )
            }

            is NovaScreen.Department -> {
                val dept = active.department
                DepartmentChatScreen(
                    department = dept,
                    messages = messagesByDept[dept].orEmpty(),
                    isBusy = busyByDept[dept] == true,
                    autoRead = userProfile?.autoRead == true,
                    speakingId = speakingId,
                    attachedImage = attachedImage,
                    onAttachImage = { uri -> viewModel.attachImageFromUri(context, uri) },
                    onClearImage = viewModel::clearAttachedImage,
                    onToggleAutoRead = viewModel::toggleAutoRead,
                    onToggleSpeak = viewModel::toggleSpeakMessage,
                    onSend = { prompt -> viewModel.sendFromDepartment(dept, prompt) },
                    onOpenVoice = { viewModel.openDepartment(NovaDepartment.VOICE) },
                    onLaunchStudio = viewModel::openStudio,
                    onSaveImage = { bmp -> viewModel.saveImageToGallery(context, bmp) },
                    onBack = viewModel::navigateHome
                )
            }

            NovaScreen.Voice -> {
                VoiceChatScreen(
                    status = voiceStatus,
                    displayText = voiceDisplayText,
                    voiceLang = userProfile?.voiceLang ?: "en-US",
                    onToggleLang = viewModel::toggleVoiceLang,
                    onStartRecording = viewModel::startVoiceRecording,
                    onStopRecordingAndSend = viewModel::stopVoiceRecordingAndProcess,
                    onStopAll = viewModel::stopVoiceEverything,
                    onSendTyped = viewModel::sendVoiceText,
                    onPermissionDenied = {
                        viewModel.showBanner(
                            "Microphone permission was denied. You can still type below.",
                            isPositive = false
                        )
                    },
                    onBack = viewModel::navigateHome
                )
            }
        }

        val activePreview = studioPreview
        if (activePreview != null) {
            StudioWebViewDialog(
                title = activePreview.title,
                html = activePreview.html,
                onClose = viewModel::closeStudio
            )
        }

        val nova = LocalNovaColors.current
        AnimatedVisibility(
            visible = bannerMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            val currentBanner = bannerMessage
            if (currentBanner != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (currentBanner.second) nova.accent else nova.bad)
                        .clickable { viewModel.dismissBanner() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = currentBanner.first,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(onClick = viewModel::dismissBanner) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss notification",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}
