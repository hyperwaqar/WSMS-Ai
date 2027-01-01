package com.example.ui.state

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppLanguage
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.ImageAspectOption
import com.example.data.ImageGenUiState
import com.example.data.ImagePromptRecord
import com.example.data.ImageStylePreset
import com.example.data.LanguageCatalog
import com.example.data.VoiceTurn
import com.example.data.WaqarAiService
import com.example.data.WaqarFirestoreRepository
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "WaqarViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
class WaqarViewModel(
    private val repository: WaqarFirestoreRepository,
    private val aiService: WaqarAiService,
    val currentUserId: String,
    val userDisplayName: String,
) : ViewModel() {

    private val _selectedLanguage = MutableStateFlow(LanguageCatalog.defaultLanguage)
    val selectedLanguage: StateFlow<AppLanguage> = _selectedLanguage.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _isChatGenerating = MutableStateFlow(false)
    val isChatGenerating: StateFlow<Boolean> = _isChatGenerating.asStateFlow()

    private val _streamingReplyText = MutableStateFlow("")
    val streamingReplyText: StateFlow<String> = _streamingReplyText.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _attachedImage = MutableStateFlow<Bitmap?>(null)
    val attachedImage: StateFlow<Bitmap?> = _attachedImage.asStateFlow()

    private val _imageGenState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val imageGenState: StateFlow<ImageGenUiState> = _imageGenState.asStateFlow()

    private val _generatedGallery = MutableStateFlow<List<ImageGenUiState.Success>>(emptyList())
    val generatedGallery: StateFlow<List<ImageGenUiState.Success>> = _generatedGallery.asStateFlow()

    private val _voiceTurns = MutableStateFlow<List<VoiceTurn>>(emptyList())
    val voiceTurns: StateFlow<List<VoiceTurn>> = _voiceTurns.asStateFlow()

    private val _voiceStreamingReply = MutableStateFlow("")
    val voiceStreamingReply: StateFlow<String> = _voiceStreamingReply.asStateFlow()

    private val _isVoiceThinking = MutableStateFlow(false)
    val isVoiceThinking: StateFlow<Boolean> = _isVoiceThinking.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _autoSpeakVoice = MutableStateFlow(true)
    val autoSpeakVoice: StateFlow<Boolean> = _autoSpeakVoice.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val conversations: StateFlow<List<Conversation>> = repository.observeConversations(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing conversations", fsError ?: error)
            _chatError.value = (fsError ?: error).message ?: "Could not load chat history."
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    val activeMessages: StateFlow<List<ChatMessage>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                repository.observeMessages(currentUserId, convId)
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing messages", fsError ?: error)
                        _chatError.value = (fsError ?: error).message ?: "Could not load messages."
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    val imagePromptHistory: StateFlow<List<ImagePromptRecord>> = repository.observeImagePrompts(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing image history", fsError ?: error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, userDisplayName, _selectedLanguage.value.code)
        }
        viewModelScope.launch {
            repository.observeUserProfile(currentUserId)
                .map { profile -> profile?.preferredLanguage }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(null)
                }
                .collect { langCode ->
                    if (!langCode.isNullOrBlank()) {
                        _selectedLanguage.value = LanguageCatalog.byCode(langCode)
                    }
                }
        }
    }

    fun selectLanguage(language: AppLanguage) {
        _selectedLanguage.value = language
        viewModelScope.launch {
            repository.updatePreferredLanguage(currentUserId, userDisplayName, language.code)
        }
    }

    fun setAttachedImage(bitmap: Bitmap?) {
        _attachedImage.value = bitmap
    }

    fun clearChatError() {
        _chatError.value = null
    }

    fun clearVoiceError() {
        _voiceError.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun setAutoSpeakVoice(enabled: Boolean) {
        _autoSpeakVoice.value = enabled
    }

    fun startNewChat() {
        _activeConversationId.value = null
        _streamingReplyText.value = ""
        _chatError.value = null
        _attachedImage.value = null
    }

    fun selectConversation(conversationId: String) {
        _activeConversationId.value = conversationId
        _streamingReplyText.value = ""
        _chatError.value = null
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            val result = repository.deleteConversation(currentUserId, conversationId)
            if (result.isSuccess) {
                if (_activeConversationId.value == conversationId) {
                    _activeConversationId.value = null
                }
                _statusMessage.value = "Conversation deleted"
            } else {
                _chatError.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to delete conversation."
            }
        }
    }

    fun sendChatMessage(rawPrompt: String, source: String = "chat", onReplyReady: ((String) -> Unit)? = null) {
        val imageToSend = _attachedImage.value
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty() && imageToSend == null) return
        val prompt = trimmed.ifEmpty { "Please analyze this image and describe what you see." }
        if (_isChatGenerating.value) return

        val language = _selectedLanguage.value
        val historySnapshot = activeMessages.value

        _isChatGenerating.value = true
        _streamingReplyText.value = ""
        _chatError.value = null
        _attachedImage.value = null

        viewModelScope.launch {
            var convId = _activeConversationId.value
            try {
                if (convId.isNullOrBlank()) {
                    val title = prompt.replace('\n', ' ').take(48)
                    val createResult = repository.createConversation(
                        userId = currentUserId,
                        title = title,
                        languageCode = language.code,
                        initialPreview = prompt.take(160),
                    )
                    convId = createResult.getOrElse { err ->
                        throw err
                    }
                    _activeConversationId.value = convId
                }

                repository.saveMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    role = "user",
                    text = prompt,
                    languageCode = language.code,
                    hasAttachment = imageToSend != null,
                    source = source,
                )

                val fullReply = aiService.streamChatReply(
                    historyMessages = historySnapshot,
                    userText = prompt,
                    attachedImage = imageToSend,
                    selectedLanguage = language,
                    voiceMode = false,
                    onPartialText = { partial ->
                        _streamingReplyText.value = partial
                    },
                )

                if (fullReply.isNotBlank()) {
                    repository.saveMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "model",
                        text = fullReply,
                        languageCode = language.code,
                        hasAttachment = false,
                        source = source,
                    )
                    onReplyReady?.invoke(fullReply)
                } else {
                    _chatError.value = "Waqar AI returned an empty response. Please try again."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat generation timed out", e)
                _chatError.value = "Request timed out. Please check your connection and try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat generation failed", e)
                _chatError.value = e.localizedMessage ?: "Failed to generate response."
            } finally {
                _streamingReplyText.value = ""
                _isChatGenerating.value = false
            }
        }
    }

    fun generateImage(prompt: String, style: ImageStylePreset, aspectRatio: ImageAspectOption) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            _imageGenState.value = ImageGenUiState.Error("Please enter a prompt to generate an image.")
            return
        }
        if (_imageGenState.value is ImageGenUiState.Loading) return

        _imageGenState.value = ImageGenUiState.Loading
        viewModelScope.launch {
            try {
                val bitmap = aiService.generateImage(cleanPrompt, style, aspectRatio)
                val success = ImageGenUiState.Success(
                    bitmap = bitmap,
                    prompt = cleanPrompt,
                    style = style.label,
                    aspectRatio = aspectRatio.label,
                )
                _imageGenState.value = success
                _generatedGallery.value = (listOf(success) + _generatedGallery.value).take(10)
                repository.saveImagePromptRecord(currentUserId, cleanPrompt, style.label, aspectRatio.label)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _imageGenState.value = ImageGenUiState.Error("Image generation timed out after 60 seconds. Try again.")
            } catch (e: QuotaExceededException) {
                Log.e(TAG, "Image generation quota exceeded", e)
                _imageGenState.value = ImageGenUiState.Error("Rate limit or quota reached. Please try again later.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _imageGenState.value = ImageGenUiState.Error(e.localizedMessage ?: "Image generation failed.")
            }
        }
    }

    fun deleteImagePromptRecord(promptId: String) {
        viewModelScope.launch {
            repository.deleteImagePromptRecord(currentUserId, promptId)
        }
    }

    fun showGalleryImage(item: ImageGenUiState.Success) {
        _imageGenState.value = item
    }

    fun processVoiceTranscript(transcript: String, onSpeakReply: (String) -> Unit) {
        val clean = transcript.trim()
        if (clean.isEmpty() || _isVoiceThinking.value) return
        val language = _selectedLanguage.value

        _isVoiceThinking.value = true
        _voiceStreamingReply.value = ""
        _voiceError.value = null

        viewModelScope.launch {
            try {
                val historyAsMessages = _voiceTurns.value.flatMap { turn ->
                    listOf(
                        ChatMessage(role = "user", text = turn.userTranscript, languageCode = turn.languageCode, source = "voice"),
                        ChatMessage(role = "model", text = turn.assistantReply, languageCode = turn.languageCode, source = "voice"),
                    )
                }

                val reply = aiService.streamChatReply(
                    historyMessages = historyAsMessages,
                    userText = clean,
                    attachedImage = null,
                    selectedLanguage = language,
                    voiceMode = true,
                    onPartialText = { partial ->
                        _voiceStreamingReply.value = partial
                    },
                )

                if (reply.isNotBlank()) {
                    _voiceTurns.value = _voiceTurns.value + VoiceTurn(
                        userTranscript = clean,
                        assistantReply = reply,
                        languageCode = language.code,
                    )
                    if (_autoSpeakVoice.value) {
                        onSpeakReply(reply)
                    }
                    // Save voice turn to cloud chat history too when a conversation is active or create one
                    var convId = _activeConversationId.value
                    if (convId.isNullOrBlank()) {
                        convId = repository.createConversation(
                            userId = currentUserId,
                            title = "Voice: ${clean.take(36)}",
                            languageCode = language.code,
                            initialPreview = clean.take(160),
                        ).getOrNull()
                        if (!convId.isNullOrBlank()) {
                            _activeConversationId.value = convId
                        }
                    }
                    if (!convId.isNullOrBlank()) {
                        repository.saveMessage(currentUserId, convId, "user", clean, language.code, false, "voice")
                        repository.saveMessage(currentUserId, convId, "model", reply, language.code, false, "voice")
                    }
                } else {
                    _voiceError.value = "No response received. Please try again."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice reply timed out", e)
                _voiceError.value = "Voice response timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice reply failed", e)
                _voiceError.value = e.localizedMessage ?: "Voice assistant failed."
            } finally {
                _voiceStreamingReply.value = ""
                _isVoiceThinking.value = false
            }
        }
    }

    fun clearVoiceHistory() {
        _voiceTurns.value = emptyList()
        _voiceStreamingReply.value = ""
        _voiceError.value = null
    }
}
