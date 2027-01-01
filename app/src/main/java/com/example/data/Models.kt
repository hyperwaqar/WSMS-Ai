package com.example.data

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppTab(val label: String, val route: String) {
    CHAT("Chat", "route_chat"),
    IMAGE("Imagine", "route_image"),
    VOICE("Voice", "route_voice"),
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val preferredLanguage: String = "auto",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val title: String = "",
    val languageCode: String = "auto",
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val role: String = "user",
    val text: String = "",
    val languageCode: String = "auto",
    val hasAttachment: Boolean = false,
    val source: String = "chat",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ImagePromptRecord(
    @DocumentId val id: String = "",
    val prompt: String = "",
    val style: String = "Cinematic",
    val aspectRatio: String = "1:1",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

enum class ImageStylePreset(val label: String, val promptModifier: String) {
    CINEMATIC("Cinematic", "cinematic lighting, dramatic composition, 8k film still, rich atmosphere"),
    PHOTOREALISTIC("Photoreal", "photorealistic photography, natural lens bokeh, crisp authentic detail"),
    RENDER_3D("3D Render", "octane 3D render, sculptural lighting, ultra-polished materials"),
    DIGITAL_ART("Digital Art", "vibrant modern digital painting, expressive brushwork, gallery quality"),
    CALLIGRAPHY("Calligraphy", "ornate luminous Islamic geometric art with gold leaf accents on obsidian dark background"),
    MINIMALIST("Minimal", "clean luxury minimalist aesthetic, balanced negative space, refined palette"),
    ANIME("Anime", "high-detail Japanese anime illustration, luminous sky, crisp cel shading"),
}

enum class ImageAspectOption(val label: String, val apiRatio: String) {
    SQUARE("1:1", "1:1"),
    LANDSCAPE("16:9", "16:9"),
    PORTRAIT("9:16", "9:16"),
    CLASSIC("4:3", "4:3"),
    TALL("3:4", "3:4"),
}

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(
        val bitmap: Bitmap,
        val prompt: String,
        val style: String,
        val aspectRatio: String,
    ) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

data class VoiceTurn(
    val userTranscript: String,
    val assistantReply: String,
    val languageCode: String,
)
