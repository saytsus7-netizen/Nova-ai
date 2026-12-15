package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.NovaDepartment
import com.example.ui.theme.LocalNovaColors

@Composable
fun NovaBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val nova = LocalNovaColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(nova.bgTop, nova.bgBottom),
                    start = Offset.Zero,
                    end = Offset(800f, 1600f)
                )
            )
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x55A78BFA),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.15f, size.height * 0.10f),
                        radius = size.width * 0.7f
                    ),
                    radius = size.width * 0.7f,
                    center = Offset(size.width * 0.15f, size.height * 0.10f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x4478AAFF),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.88f, size.height * 0.85f),
                        radius = size.width * 0.65f
                    ),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.88f, size.height * 0.85f)
                )
            },
        content = content
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val nova = LocalNovaColors.current
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .clip(shape)
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            ),
        shape = shape,
        color = nova.glass,
        border = BorderStroke(1.dp, nova.glassBorder),
        shadowElevation = 0.dp
    ) {
        content()
    }
}

fun departmentIcon(department: NovaDepartment): ImageVector = when (department) {
    NovaDepartment.CHAT -> Icons.Filled.ChatBubbleOutline
    NovaDepartment.IMAGE -> Icons.Filled.Image
    NovaDepartment.VIDEO -> Icons.Filled.Videocam
    NovaDepartment.APP -> Icons.Filled.Code
    NovaDepartment.GAME -> Icons.Filled.SportsEsports
    NovaDepartment.VOICE -> Icons.Filled.Mic
}

@Composable
fun AssistantStationDots(
    count: Int,
    lit: Set<Int>,
    isWorking: Boolean,
    fixIndex: Int,
    modifier: Modifier = Modifier
) {
    val nova = LocalNovaColors.current
    val pulseTransition = rememberInfiniteTransition(label = "dots_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until count) {
            val isLit = i in lit
            val isFixed = i == fixIndex
            val bgColor = when {
                isFixed -> nova.amber
                isLit -> nova.accent
                else -> Color.Transparent
            }
            val borderColor = when {
                isFixed -> nova.amber
                isLit -> nova.accent
                else -> nova.glassBorder
            }
            val textColor = when {
                isFixed -> Color(0xFF2A2147)
                isLit -> nova.onAccent
                else -> nova.muted
            }

            Box(
                modifier = Modifier
                    .size(22.dp)
                    .alpha(if (isWorking && !isLit) pulseAlpha else 1f)
                    .clip(CircleShape)
                    .background(bgColor)
                    .border(1.5.dp, borderColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${i + 1}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                )
            }
        }
    }
}

@Composable
fun NovaInputBar(
    text: String,
    onTextChange: (String) -> Unit,
    placeholder: String,
    isBusy: Boolean,
    showAttachButton: Boolean,
    attachedImage: Bitmap?,
    onAttachClick: () -> Unit,
    onClearImage: () -> Unit,
    onVoiceClick: (() -> Unit)?,
    onSendClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nova = LocalNovaColors.current
    val canSend = !isBusy && (text.isNotBlank() || attachedImage != null)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        if (attachedImage != null) {
            Row(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(nova.glass)
                    .border(1.dp, nova.glassBorder, RoundedCornerShape(14.dp))
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    bitmap = attachedImage.asImageBitmap(),
                    contentDescription = "Attached image preview",
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Image attached",
                    style = MaterialTheme.typography.bodyMedium,
                    color = nova.ink
                )
                IconButton(
                    onClick = onClearImage,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Remove attached image",
                        tint = nova.muted
                    )
                }
            }
        }

        GlassCard(cornerRadius = 26.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                if (showAttachButton) {
                    IconButton(
                        onClick = onAttachClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("attach_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = "Attach an image",
                            tint = if (attachedImage != null) nova.accent else nova.muted
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = nova.muted
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = nova.ink),
                        cursorBrush = SolidColor(nova.accent),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = { if (canSend) onSendClick() }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("prompt_input")
                    )
                }

                if (onVoiceClick != null) {
                    IconButton(
                        onClick = onVoiceClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = "Voice chat",
                            tint = nova.accent
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(nova.accent, nova.accent2)
                            )
                        )
                        .alpha(if (canSend) 1f else 0.45f)
                        .clickable(enabled = canSend, onClick = onSendClick)
                        .testTag("send_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = nova.onAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
