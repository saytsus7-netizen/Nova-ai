package com.example.data

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class NovaDepartment(
    val id: String,
    val title: String,
    val subtitle: String,
    val hint: String,
    val assistantCount: Int
) {
    CHAT("chat", "Chat", "5 assistants", "Type your message", 5),
    IMAGE("image", "Images", "3 assistants", "Describe an image, or attach one to enhance", 3),
    VIDEO("video", "Video", "5 assistants", "Describe the video you want", 5),
    APP("app", "Apps", "5 assistants", "Describe the app you want", 5),
    GAME("game", "Games", "5 assistants", "Describe the game you want", 5),
    VOICE("voice", "Voice Chat", "Talk to Nova", "", 1);

    companion object {
        fun fromId(id: String?): NovaDepartment =
            entries.firstOrNull { it.id == id } ?: CHAT
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val autoRead: Boolean = false,
    val voiceLang: String = "en-US",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NovaRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val department: String = "chat",
    val prompt: String = "",
    val answer: String = "",
    val trace: List<String> = emptyList(),
    val hasWarning: Boolean = false,
    val artifactTitle: String? = null,
    val artifactHtml: String? = null,
    val artifactExtra: String? = null,
    val localImagePath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class MessageRole { USER, NOVA }

data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val department: NovaDepartment,
    val text: String,
    val trace: List<String> = emptyList(),
    val stationCount: Int = 5,
    val litStations: Set<Int> = emptySet(),
    val fixStationIndex: Int = -1,
    val isWorking: Boolean = false,
    val statusLabel: String? = null,
    val warningText: String? = null,
    val isError: Boolean = false,
    val bitmap: Bitmap? = null,
    val localImagePath: String? = null,
    val artifactTitle: String? = null,
    val artifactHtml: String? = null,
    val artifactExtra: String? = null
)
