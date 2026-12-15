package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.VoiceStatus
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaBackdrop
import com.example.ui.components.NovaOrb
import com.example.ui.theme.LocalNovaColors

@Composable
fun VoiceChatScreen(
    status: VoiceStatus,
    displayText: String,
    voiceLang: String,
    onToggleLang: () -> Unit,
    onStartRecording: () -> Unit,
    onStopRecordingAndSend: () -> Unit,
    onStopAll: () -> Unit,
    onSendTyped: (String) -> Unit,
    onPermissionDenied: () -> Unit,
    onBack: () -> Unit
) {
    val nova = LocalNovaColors.current
    val context = LocalContext.current
    var typedText by rememberSaveable { mutableStateOf("") }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartRecording()
        } else {
            onPermissionDenied()
        }
    }

    BackHandler { onBack() }

    val isLive = status is VoiceStatus.Listening || status is VoiceStatus.Speaking
    val statusLabel = when (status) {
        VoiceStatus.Idle -> "Tap the mic or type below"
        VoiceStatus.Listening -> "Listening… tap mic to send"
        VoiceStatus.Thinking -> "Thinking…"
        VoiceStatus.Speaking -> "Speaking…"
        is VoiceStatus.Error -> status.message
    }

    NovaBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(nova.glass)
                        .border(1.dp, nova.glassBorder, CircleShape)
                        .testTag("voice_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = nova.ink
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.voice_chat_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = nova.ink
                )
            }

            // Center Orb & Transcript
            Column(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                NovaOrb(size = 220.dp, isLive = isLive)
                Spacer(modifier = Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = nova.ink,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (status is VoiceStatus.Error) nova.bad else nova.accent,
                    textAlign = TextAlign.Center
                )
            }

            // Optional typing / keyboard mic bar
            GlassCard(
                cornerRadius = 24.dp,
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (typedText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.voice_type_hint),
                                style = MaterialTheme.typography.bodyLarge,
                                color = nova.muted
                            )
                        }
                        BasicTextField(
                            value = typedText,
                            onValueChange = { typedText = it },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = nova.ink),
                            cursorBrush = SolidColor(nova.accent),
                            maxLines = 3,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    val msg = typedText.trim()
                                    if (msg.isNotEmpty() && status !is VoiceStatus.Thinking) {
                                        typedText = ""
                                        onSendTyped(msg)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voice_text_input")
                        )
                    }

                    val canSend = typedText.isNotBlank() && status !is VoiceStatus.Thinking
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(nova.accent, nova.accent2)))
                            .alpha(if (canSend) 1f else 0.45f)
                            .clickable(enabled = canSend) {
                                val msg = typedText.trim()
                                if (msg.isNotEmpty()) {
                                    typedText = ""
                                    onSendTyped(msg)
                                }
                            }
                            .testTag("voice_send_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = nova.onAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Bottom voice buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Language toggle chip
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(nova.glass)
                        .border(1.dp, nova.glassBorder, CircleShape)
                        .clickable(onClick = onToggleLang)
                        .testTag("voice_lang_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (voiceLang == "hi-IN") "हिं" else "EN",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = nova.accent
                    )
                }

                // Large mic button
                val isListening = status is VoiceStatus.Listening
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            if (isListening) {
                                Brush.linearGradient(listOf(nova.bad, nova.accent))
                            } else {
                                Brush.linearGradient(listOf(nova.accent, nova.accent2))
                            }
                        )
                        .clickable(enabled = status !is VoiceStatus.Thinking) {
                            if (isListening) {
                                onStopRecordingAndSend()
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    onStartRecording()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        }
                        .testTag("voice_mic_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (isListening) "Stop and send voice" else "Talk",
                        tint = nova.onAccent,
                        modifier = Modifier.size(32.dp)
                    )
                }

                // Stop button
                IconButton(
                    onClick = onStopAll,
                    modifier = Modifier
                        .size(50.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(nova.glass)
                        .border(1.dp, nova.glassBorder, CircleShape)
                        .testTag("voice_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Stop voice",
                        tint = nova.accent
                    )
                }
            }
        }
    }
}
