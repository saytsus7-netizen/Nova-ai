package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChatMessage
import com.example.data.MessageRole
import com.example.data.NovaDepartment
import com.example.ui.components.AssistantStationDots
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaBackdrop
import com.example.ui.components.NovaInputBar
import com.example.ui.theme.LocalNovaColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun DepartmentChatScreen(
    department: NovaDepartment,
    messages: List<ChatMessage>,
    isBusy: Boolean,
    autoRead: Boolean,
    speakingId: String?,
    attachedImage: Bitmap?,
    onAttachImage: (android.net.Uri) -> Unit,
    onClearImage: () -> Unit,
    onToggleAutoRead: () -> Unit,
    onToggleSpeak: (messageId: String, text: String) -> Unit,
    onSend: (String) -> Unit,
    onOpenVoice: () -> Unit,
    onLaunchStudio: (title: String, html: String) -> Unit,
    onSaveImage: (Bitmap) -> Unit,
    onBack: () -> Unit
) {
    val nova = LocalNovaColors.current
    val context = LocalContext.current
    var inputText by rememberSaveable(department.id) { mutableStateOf("") }
    val listState = rememberLazyListState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAttachImage(uri)
        }
    }

    BackHandler { onBack() }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    NovaBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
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
                        .testTag("chat_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = nova.ink
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = department.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = nova.ink
                    )
                    Text(
                        text = department.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = nova.muted
                    )
                }

                IconButton(
                    onClick = onToggleAutoRead,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (autoRead) nova.accent else nova.glass)
                        .border(
                            1.dp,
                            if (autoRead) nova.accent else nova.glassBorder,
                            CircleShape
                        )
                        .testTag("auto_read_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.auto_read_label),
                        tint = if (autoRead) nova.onAccent else nova.ink
                    )
                }
            }

            // Messages feed
            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.empty_chat_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = nova.ink
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = department.hint.ifEmpty { stringResource(R.string.empty_chat_subtitle) },
                            style = MaterialTheme.typography.bodyLarge,
                            color = nova.muted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        MessageBubble(
                            message = msg,
                            isSpeaking = speakingId == msg.id,
                            onToggleSpeak = { onToggleSpeak(msg.id, msg.text) },
                            onLaunchStudio = onLaunchStudio,
                            onSaveImage = onSaveImage
                        )
                    }
                }
            }

            // Bottom Input Bar
            Box(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                NovaInputBar(
                    text = inputText,
                    onTextChange = { inputText = it },
                    placeholder = department.hint,
                    isBusy = isBusy,
                    showAttachButton = department == NovaDepartment.IMAGE,
                    attachedImage = attachedImage,
                    onAttachClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onClearImage = onClearImage,
                    onVoiceClick = onOpenVoice,
                    onSendClick = {
                        val toSend = inputText.trim()
                        if (toSend.isNotEmpty() || (department == NovaDepartment.IMAGE && attachedImage != null)) {
                            inputText = ""
                            onSend(toSend)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    isSpeaking: Boolean,
    onToggleSpeak: () -> Unit,
    onLaunchStudio: (title: String, html: String) -> Unit,
    onSaveImage: (Bitmap) -> Unit
) {
    val nova = LocalNovaColors.current

    val resolvedBitmap by produceState<Bitmap?>(
        initialValue = message.bitmap,
        key1 = message.bitmap,
        key2 = message.localImagePath
    ) {
        if (message.bitmap != null) {
            value = message.bitmap
        } else if (!message.localImagePath.isNullOrBlank()) {
            value = withContext(Dispatchers.IO) {
                val file = File(message.localImagePath)
                if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
            }
        }
    }

    if (message.role == MessageRole.USER) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 310.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = 18.dp,
                            bottomEnd = 5.dp
                        )
                    )
                    .background(nova.tint)
                    .border(
                        1.dp,
                        nova.glassBorder,
                        RoundedCornerShape(18.dp, 18.dp, 5.dp, 18.dp)
                    )
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (resolvedBitmap != null) {
                    Image(
                        bitmap = resolvedBitmap!!.asImageBitmap(),
                        contentDescription = "Attached user photo",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = nova.ink
                )
            }
        }
    } else {
        var showExtra by remember { mutableStateOf(false) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start
        ) {
            GlassCard(
                cornerRadius = 18.dp,
                modifier = Modifier.widthIn(max = 340.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (message.text.isNotBlank()) {
                        SelectionContainer {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (message.isError) nova.bad else nova.ink
                            )
                        }
                    }

                    if (!message.isError) {
                        AssistantStationDots(
                            count = message.stationCount,
                            lit = message.litStations,
                            isWorking = message.isWorking,
                            fixIndex = message.fixStationIndex
                        )
                    }

                    if (!message.statusLabel.isNullOrBlank()) {
                        Text(
                            text = message.statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = nova.muted
                        )
                    }

                    if (resolvedBitmap != null) {
                        Image(
                            bitmap = resolvedBitmap!!.asImageBitmap(),
                            contentDescription = "Generated AI image",
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, nova.glassBorder, RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.FillWidth
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(nova.tint)
                                .clickable { onSaveImage(resolvedBitmap!!) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                .testTag("save_image_button"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Save image",
                                tint = nova.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Save to Gallery",
                                style = MaterialTheme.typography.labelLarge,
                                color = nova.accent
                            )
                        }
                    }

                    if (!message.artifactHtml.isNullOrBlank()) {
                        val buttonLabel = when (message.department) {
                            NovaDepartment.GAME -> "Play the game"
                            NovaDepartment.VIDEO -> "Play the video"
                            else -> "Open the app"
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.linearGradient(colors = listOf(nova.accent, nova.accent2))
                                )
                                .clickable {
                                    onLaunchStudio(
                                        message.artifactTitle ?: message.department.title,
                                        message.artifactHtml
                                    )
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("launch_artifact_button")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = buttonLabel,
                                    tint = nova.onAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = buttonLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = nova.onAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (!message.artifactExtra.isNullOrBlank()) {
                        TextButton(
                            onClick = { showExtra = !showExtra },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = if (showExtra) "Hide details" else "View prompt & details",
                                style = MaterialTheme.typography.labelSmall,
                                color = nova.accent
                            )
                        }
                        if (showExtra) {
                            SelectionContainer {
                                Text(
                                    text = message.artifactExtra,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = nova.muted
                                )
                            }
                        }
                    }

                    if (!message.warningText.isNullOrBlank()) {
                        Text(
                            text = message.warningText,
                            style = MaterialTheme.typography.labelSmall,
                            color = nova.bad
                        )
                    }

                    if (!message.isWorking && !message.isError && message.text.isNotBlank()) {
                        IconButton(
                            onClick = onToggleSpeak,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (isSpeaking) nova.accent else nova.tint)
                                .testTag("speak_button_${message.id}")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = stringResource(R.string.read_aloud),
                                tint = if (isSpeaking) nova.onAccent else nova.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
