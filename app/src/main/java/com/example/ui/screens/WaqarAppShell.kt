package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.signOut
import com.example.data.AppTab
import com.example.ui.components.LanguagePickerBottomSheet
import com.example.ui.components.LanguageSelectorPill
import com.example.ui.components.WaqarLogoMark
import com.example.ui.state.WaqarViewModel
import com.example.ui.voice.SpeechHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaqarAppShell(
    viewModel: WaqarViewModel,
    userEmail: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val speechHelper = remember { SpeechHelper(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(Unit) {
        onDispose { speechHelper.release() }
    }

    var currentTab by remember { mutableStateOf(AppTab.CHAT) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var chatVoiceDraft by remember { mutableStateOf<String?>(null) }

    // Return to Chat tab on back press from secondary tabs
    BackHandler(enabled = currentTab != AppTab.CHAT) {
        currentTab = AppTab.CHAT
    }

    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConvId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReplyText.collectAsStateWithLifecycle()
    val isChatGenerating by viewModel.isChatGenerating.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val attachedImage by viewModel.attachedImage.collectAsStateWithLifecycle()
    val imageGenState by viewModel.imageGenState.collectAsStateWithLifecycle()
    val sessionGallery by viewModel.generatedGallery.collectAsStateWithLifecycle()
    val imagePromptHistory by viewModel.imagePromptHistory.collectAsStateWithLifecycle()
    val voiceTurns by viewModel.voiceTurns.collectAsStateWithLifecycle()
    val voiceStreamingReply by viewModel.voiceStreamingReply.collectAsStateWithLifecycle()
    val isVoiceThinking by viewModel.isVoiceThinking.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val autoSpeakVoice by viewModel.autoSpeakVoice.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val isListening by speechHelper.isListening.collectAsStateWithLifecycle()
    val isSpeaking by speechHelper.isSpeaking.collectAsStateWithLifecycle()
    val rmsLevel by speechHelper.rmsLevel.collectAsStateWithLifecycle()
    val liveTranscript by speechHelper.partialText.collectAsStateWithLifecycle()

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            WaqarLogoMark(size = 34.dp, showGlowRing = true)
                            Text(
                                text = "Waqar AI",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    },
                    actions = {
                        LanguageSelectorPill(
                            language = selectedLanguage,
                            onClick = { showLanguageSheet = true },
                        )
                        if (currentTab == AppTab.CHAT) {
                            IconButton(
                                onClick = { showHistorySheet = true },
                                modifier = Modifier.testTag("chat_history_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = "Chat history",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { viewModel.startNewChat() },
                                modifier = Modifier.testTag("new_chat_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "New chat",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Box {
                            IconButton(
                                onClick = { showAccountMenu = true },
                                modifier = Modifier.testTag("account_menu_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = "Account menu",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            DropdownMenu(
                                expanded = showAccountMenu,
                                onDismissRequest = { showAccountMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = viewModel.userDisplayName.ifBlank { "Waqar User" },
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                    },
                                    enabled = false,
                                    onClick = {},
                                )
                                if (!userEmail.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = userEmail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        },
                                        enabled = false,
                                        onClick = {},
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Sign Out") },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                                    },
                                    onClick = {
                                        showAccountMenu = false
                                        speechHelper.stopListening()
                                        speechHelper.stopSpeaking()
                                        signOut(credentialManager, scope)
                                    },
                                    modifier = Modifier.testTag("sign_out_menu_item"),
                                )
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 0.dp,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    speechHelper.stopListening()
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = when (tab) {
                                            AppTab.CHAT -> if (selected) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline
                                            AppTab.IMAGE -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
                                            AppTab.VOICE -> if (selected) Icons.Rounded.GraphicEq else Icons.Outlined.GraphicEq
                                        },
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(modifier = Modifier.width(8.dp))
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    speechHelper.stopListening()
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = when (tab) {
                                            AppTab.CHAT -> if (selected) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline
                                            AppTab.IMAGE -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
                                            AppTab.VOICE -> if (selected) Icons.Rounded.GraphicEq else Icons.Outlined.GraphicEq
                                        },
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    when (currentTab) {
                        AppTab.CHAT -> {
                            ChatScreen(
                                messages = messages,
                                streamingReplyText = streamingReply,
                                isGenerating = isChatGenerating,
                                chatError = chatError,
                                selectedLanguage = selectedLanguage,
                                attachedImage = attachedImage,
                                isListening = isListening,
                                isSpeaking = isSpeaking,
                                onSendMessage = { prompt -> viewModel.sendChatMessage(prompt) },
                                onAttachImage = { bmp -> viewModel.setAttachedImage(bmp) },
                                onStartVoiceInput = {
                                    speechHelper.startListening(
                                        language = selectedLanguage,
                                        onFinalResult = { text -> chatVoiceDraft = text },
                                        onError = { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        },
                                    )
                                },
                                onStopVoiceInput = { speechHelper.stopListening() },
                                onSpeakText = { text -> speechHelper.speak(text, selectedLanguage) },
                                onStopSpeaking = { speechHelper.stopSpeaking() },
                                onDismissError = { viewModel.clearChatError() },
                                voiceInputDraft = chatVoiceDraft,
                                onVoiceDraftConsumed = { chatVoiceDraft = null },
                            )
                        }

                        AppTab.IMAGE -> {
                            ImageGeneratorScreen(
                                imageGenState = imageGenState,
                                sessionGallery = sessionGallery,
                                promptHistory = imagePromptHistory,
                                onGenerateImage = { prompt, style, aspect ->
                                    viewModel.generateImage(prompt, style, aspect)
                                },
                                onSelectGalleryItem = { viewModel.showGalleryImage(it) },
                                onDeletePromptRecord = { viewModel.deleteImagePromptRecord(it) },
                            )
                        }

                        AppTab.VOICE -> {
                            VoiceAssistantScreen(
                                selectedLanguage = selectedLanguage,
                                isListening = isListening,
                                isThinking = isVoiceThinking,
                                isSpeaking = isSpeaking,
                                rmsLevel = rmsLevel,
                                liveTranscript = liveTranscript,
                                streamingReply = voiceStreamingReply,
                                turns = voiceTurns,
                                autoSpeak = autoSpeakVoice,
                                voiceError = voiceError,
                                onStartListening = {
                                    speechHelper.startListening(
                                        language = selectedLanguage,
                                        onFinalResult = { transcript ->
                                            viewModel.processVoiceTranscript(transcript) { reply ->
                                                speechHelper.speak(reply, selectedLanguage)
                                            }
                                        },
                                        onError = { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        },
                                    )
                                },
                                onStopListening = { speechHelper.stopListening() },
                                onToggleAutoSpeak = { viewModel.setAutoSpeakVoice(!autoSpeakVoice) },
                                onReplayText = { reply -> speechHelper.speak(reply, selectedLanguage) },
                                onStopSpeaking = { speechHelper.stopSpeaking() },
                                onClearHistory = { viewModel.clearVoiceHistory() },
                                onDismissError = { viewModel.clearVoiceError() },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLanguageSheet) {
        LanguagePickerBottomSheet(
            selectedLanguage = selectedLanguage,
            onSelect = { lang -> viewModel.selectLanguage(lang) },
            onDismiss = { showLanguageSheet = false },
        )
    }

    if (showHistorySheet) {
        ChatHistoryBottomSheet(
            conversations = conversations,
            activeConversationId = activeConvId,
            onNewChat = { viewModel.startNewChat() },
            onSelectConversation = { id -> viewModel.selectConversation(id) },
            onDeleteConversation = { id -> viewModel.deleteConversation(id) },
            onDismiss = { showHistorySheet = false },
        )
    }
}
