package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.ChatMessage
import com.example.data.ImageAspectOption
import com.example.data.ImageGenUiState
import com.example.data.ImageStylePreset
import com.example.data.LanguageCatalog
import com.example.ui.components.LanguagePickerBottomSheet
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ImageGeneratorScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.WaqarAiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WaqarRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appMetadataAndFirebaseResources_areConfigured() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Waqar AI", context.getString(R.string.app_name))
        val dbId = context.getString(R.string.firestore_database_id)
        assertTrue("Expected non-blank firestore_database_id", dbId.isNotBlank())
        val recaptcha = context.getString(R.string.recaptcha_site_key)
        assertTrue("Expected non-blank recaptcha_site_key", recaptcha.isNotBlank())
        val clientId = context.getString(R.string.default_web_client_id)
        assertTrue("Expected generated default_web_client_id", clientId.isNotBlank())
    }

    @Test
    fun chatScreen_rendersEmptyStateAndSendsMessage() {
        var sentMessage: String? = null
        composeRule.setContent {
            WaqarAiTheme {
                ChatScreen(
                    messages = emptyList(),
                    streamingReplyText = "",
                    isGenerating = false,
                    chatError = null,
                    selectedLanguage = LanguageCatalog.defaultLanguage,
                    attachedImage = null,
                    isListening = false,
                    isSpeaking = false,
                    onSendMessage = { sentMessage = it },
                    onAttachImage = {},
                    onStartVoiceInput = {},
                    onStopVoiceInput = {},
                    onSpeakText = {},
                    onStopSpeaking = {},
                    onDismissError = {},
                    voiceInputDraft = null,
                    onVoiceDraftConsumed = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("How can I assist you?").assertExists()
        composeRule.onNodeWithTag("send_chat_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("chat_message_input").performTextInput("Assalam-o-Alaikum")
        composeRule.onNodeWithTag("send_chat_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("Assalam-o-Alaikum", sentMessage)
    }

    @Test
    fun chatScreen_handlesDuplicateLocalMessagesWithoutCrash() {
        val messages = listOf(
            ChatMessage(id = "", role = "user", text = "Hello"),
            ChatMessage(id = "", role = "user", text = "Hello"),
        )
        composeRule.setContent {
            WaqarAiTheme {
                ChatScreen(
                    messages = messages,
                    streamingReplyText = "",
                    isGenerating = false,
                    chatError = null,
                    selectedLanguage = LanguageCatalog.byCode("en"),
                    attachedImage = null,
                    isListening = false,
                    isSpeaking = false,
                    onSendMessage = {},
                    onAttachImage = {},
                    onStartVoiceInput = {},
                    onStopVoiceInput = {},
                    onSpeakText = {},
                    onStopSpeaking = {},
                    onDismissError = {},
                    voiceInputDraft = null,
                    onVoiceDraftConsumed = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_message_input").assertExists()
    }

    @Test
    fun imageGeneratorScreen_validatesPromptAndTriggersGenerate() {
        var capturedPrompt: String? = null
        var capturedStyle: ImageStylePreset? = null
        var capturedAspect: ImageAspectOption? = null

        composeRule.setContent {
            WaqarAiTheme {
                ImageGeneratorScreen(
                    imageGenState = ImageGenUiState.Idle,
                    sessionGallery = emptyList(),
                    promptHistory = emptyList(),
                    onGenerateImage = { prompt, style, aspect ->
                        capturedPrompt = prompt
                        capturedStyle = style
                        capturedAspect = aspect
                    },
                    onSelectGalleryItem = {},
                    onDeletePromptRecord = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("generate_image_button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("image_prompt_input").performScrollTo().performTextInput("Emerald star over Lahore")
        composeRule.onNodeWithTag("style_chip_CALLIGRAPHY").performScrollTo().performClick()
        composeRule.onNodeWithTag("aspect_chip_LANDSCAPE").performScrollTo().performClick()
        composeRule.onNodeWithTag("generate_image_button").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("Emerald star over Lahore", capturedPrompt)
        assertEquals(ImageStylePreset.CALLIGRAPHY, capturedStyle)
        assertEquals(ImageAspectOption.LANDSCAPE, capturedAspect)
    }

    @Test
    fun voiceAssistantScreen_togglesAutoSpeak() {
        var toggled = false
        composeRule.setContent {
            WaqarAiTheme {
                VoiceAssistantScreen(
                    selectedLanguage = LanguageCatalog.byCode("ur"),
                    isListening = false,
                    isThinking = false,
                    isSpeaking = false,
                    rmsLevel = 0f,
                    liveTranscript = "",
                    streamingReply = "",
                    turns = emptyList(),
                    autoSpeak = true,
                    voiceError = null,
                    onStartListening = {},
                    onStopListening = {},
                    onToggleAutoSpeak = { toggled = true },
                    onReplayText = {},
                    onStopSpeaking = {},
                    onClearHistory = {},
                    onDismissError = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_mic_fab").assertExists()
        composeRule.onNodeWithTag("toggle_auto_speak_button").performClick()
        assertTrue(toggled)
    }

    @Test
    fun languagePicker_filtersAndSelectsUrdu() {
        var pickedCode: String? = null
        composeRule.setContent {
            WaqarAiTheme {
                LanguagePickerBottomSheet(
                    selectedLanguage = LanguageCatalog.defaultLanguage,
                    onSelect = { pickedCode = it.code },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("language_search_input").performTextInput("Urdu")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_item_ur").performClick()
        assertEquals("ur", pickedCode)
    }
}
