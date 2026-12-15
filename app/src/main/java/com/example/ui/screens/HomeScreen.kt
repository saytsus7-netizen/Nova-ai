package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.NovaDepartment
import com.example.data.NovaRecord
import com.example.data.UserProfile
import com.example.ui.RecordsUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.NovaBackdrop
import com.example.ui.components.NovaInputBar
import com.example.ui.components.departmentIcon
import com.example.ui.theme.LocalNovaColors
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    displayName: String,
    email: String?,
    userProfile: UserProfile?,
    recordsState: RecordsUiState,
    historyFilter: NovaDepartment?,
    onFilterChange: (NovaDepartment?) -> Unit,
    onOpenDepartment: (NovaDepartment) -> Unit,
    onOpenRecord: (NovaRecord) -> Unit,
    onDeleteRecord: (String) -> Unit,
    onQuickSendChat: (String) -> Unit,
    onToggleAutoRead: () -> Unit,
    onToggleVoiceLang: () -> Unit,
    onSignOut: () -> Unit
) {
    val nova = LocalNovaColors.current
    var quickInput by rememberSaveable { mutableStateOf("") }
    var showAccountSheet by remember { mutableStateOf(false) }

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val prefix = when {
            hour < 12 -> "Good Morning"
            hour < 17 -> "Good Afternoon"
            else -> "Good Evening"
        }
        "$prefix, how may I assist you today?"
    }

    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "N"

    NovaBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(colors = listOf(nova.accent, nova.accent2))
                                )
                                .clickable { showAccountSheet = true }
                                .testTag("account_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = nova.onAccent
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hello",
                                style = MaterialTheme.typography.labelSmall,
                                color = nova.muted
                            )
                            Text(
                                text = displayName.ifBlank { "Welcome Back" },
                                style = MaterialTheme.typography.titleMedium,
                                color = nova.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(nova.tint)
                                .border(1.dp, nova.glassBorder, RoundedCornerShape(999.dp))
                                .clickable { showAccountSheet = true }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "23 Assistants",
                                style = MaterialTheme.typography.labelSmall,
                                color = nova.accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineMedium,
                        color = nova.ink,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                    )
                }

                item {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val columns = if (maxWidth > 540.dp) 3 else 2
                        val rows = NovaDepartment.entries.chunked(columns)
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            rows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    rowItems.forEach { dept ->
                                        DepartmentCard(
                                            department = dept,
                                            onClick = { onOpenDepartment(dept) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("dept_${dept.id}")
                                        )
                                    }
                                    repeat(columns - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        Text(
                            text = "Recent Creations",
                            style = MaterialTheme.typography.titleMedium,
                            color = nova.ink
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChipPill(
                                label = "All",
                                selected = historyFilter == null,
                                onClick = { onFilterChange(null) }
                            )
                            NovaDepartment.entries.forEach { dept ->
                                FilterChipPill(
                                    label = dept.title,
                                    selected = historyFilter == dept,
                                    onClick = { onFilterChange(dept) }
                                )
                            }
                        }
                    }
                }

                when (recordsState) {
                    is RecordsUiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = nova.accent)
                            }
                        }
                    }

                    is RecordsUiState.Error -> {
                        item {
                            GlassCard(cornerRadius = 16.dp) {
                                Text(
                                    text = recordsState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = nova.bad,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    is RecordsUiState.Success -> {
                        val filtered = if (historyFilter == null) {
                            recordsState.records
                        } else {
                            recordsState.records.filter { it.department == historyFilter.id }
                        }.take(20)

                        if (filtered.isEmpty()) {
                            item {
                                GlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "No saved creations yet",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = nova.ink
                                        )
                                        Text(
                                            text = "Pick any studio above or ask Nova a question below to get started.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = nova.muted
                                        )
                                    }
                                }
                            }
                        } else {
                            items(filtered, key = { it.id }) { record ->
                                HistoryRecordCard(
                                    record = record,
                                    onOpen = { onOpenRecord(record) },
                                    onDelete = { onDeleteRecord(record.id) }
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                NovaInputBar(
                    text = quickInput,
                    onTextChange = { quickInput = it },
                    placeholder = stringResource(R.string.ask_anything_hint),
                    isBusy = false,
                    showAttachButton = false,
                    attachedImage = null,
                    onAttachClick = {},
                    onClearImage = {},
                    onVoiceClick = { onOpenDepartment(NovaDepartment.VOICE) },
                    onSendClick = {
                        val msg = quickInput.trim()
                        if (msg.isNotEmpty()) {
                            quickInput = ""
                            onQuickSendChat(msg)
                        }
                    }
                )
            }
        }
    }

    if (showAccountSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAccountSheet = false },
            containerColor = nova.bgTop
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = displayName.ifBlank { "Nova Creator" },
                    style = MaterialTheme.typography.titleLarge,
                    color = nova.ink
                )
                if (!email.isNullOrBlank()) {
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodyMedium,
                        color = nova.muted
                    )
                }
                HorizontalDivider(color = nova.glassBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.auto_read_label),
                            style = MaterialTheme.typography.bodyLarge,
                            color = nova.ink
                        )
                        Text(
                            text = "Speak new replies aloud automatically",
                            style = MaterialTheme.typography.bodyMedium,
                            color = nova.muted
                        )
                    }
                    Switch(
                        checked = userProfile?.autoRead == true,
                        onCheckedChange = { onToggleAutoRead() }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Voice Language",
                            style = MaterialTheme.typography.bodyLarge,
                            color = nova.ink
                        )
                        Text(
                            text = if (userProfile?.voiceLang == "hi-IN") "Hindi (हिन्दी)" else "English (US)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = nova.muted
                        )
                    }
                    TextButton(onClick = onToggleVoiceLang) {
                        Text(
                            text = if (userProfile?.voiceLang == "hi-IN") "Switch to EN" else "Switch to हिं",
                            color = nova.accent
                        )
                    }
                }
                HorizontalDivider(color = nova.glassBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            showAccountSheet = false
                            onSignOut()
                        }
                        .padding(vertical = 12.dp, horizontal = 8.dp)
                        .testTag("sign_out_button"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = stringResource(R.string.sign_out),
                        tint = nova.bad
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.sign_out),
                        style = MaterialTheme.typography.titleMedium,
                        color = nova.bad
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun DepartmentCard(
    department: NovaDepartment,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nova = LocalNovaColors.current
    GlassCard(
        modifier = modifier,
        cornerRadius = 22.dp,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(nova.tint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = departmentIcon(department),
                    contentDescription = department.title,
                    tint = nova.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column {
                Text(
                    text = department.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = nova.ink
                )
                Text(
                    text = department.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = nova.muted
                )
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val nova = LocalNovaColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .then(
                if (selected) {
                    Modifier.background(Brush.linearGradient(listOf(nova.accent, nova.accent2)))
                } else {
                    Modifier
                        .background(nova.glass)
                        .border(1.dp, nova.glassBorder, RoundedCornerShape(999.dp))
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) nova.onAccent else nova.muted
        )
    }
}

@Composable
private fun HistoryRecordCard(
    record: NovaRecord,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val nova = LocalNovaColors.current
    val dept = NovaDepartment.fromId(record.department)
    val hasPlayable = !record.artifactHtml.isNullOrBlank()

    GlassCard(
        cornerRadius = 16.dp,
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(nova.tint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = departmentIcon(dept),
                    contentDescription = dept.title,
                    tint = nova.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.artifactTitle ?: record.prompt,
                    style = MaterialTheme.typography.bodyLarge,
                    color = nova.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${dept.title} • ${record.answer.replace('\n', ' ')}",
                    style = MaterialTheme.typography.labelSmall,
                    color = nova.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (hasPlayable) {
                Box(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(nova.tint)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Launch",
                            tint = nova.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = "Open",
                            style = MaterialTheme.typography.labelSmall,
                            color = nova.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete item",
                    tint = nova.muted
                )
            }
        }
    }
}
