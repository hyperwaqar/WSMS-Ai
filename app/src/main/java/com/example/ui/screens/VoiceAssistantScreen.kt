package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppLanguage
import com.example.data.LanguageCatalog
import com.example.data.VoiceTurn

@Composable
fun VoiceAssistantScreen(
    selectedLanguage: AppLanguage,
    isListening: Boolean,
    isThinking: Boolean,
    isSpeaking: Boolean,
    rmsLevel: Float,
    liveTranscript: String,
    streamingReply: String,
    turns: List<VoiceTurn>,
    autoSpeak: Boolean,
    voiceError: String?,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onToggleAutoSpeak: () -> Unit,
    onReplayText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onClearHistory: () -> Unit,
    onDismissError: () -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartListening()
        } else {
            Toast.makeText(
                context,
                "Microphone permission is required for the Voice Assistant.",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    LaunchedEffect(turns.size, streamingReply.length) {
        if (turns.isNotEmpty()) {
            listState.animateScrollToItem(turns.size - 1)
        }
    }

    val auraPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_voice_aura_1798779525271)
    } else null

    val infiniteTransition = rememberInfiniteTransition(label = "voice_pulse")
    val ambientPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ambient_ring",
    )

    val animatedRms by animateFloatAsState(
        targetValue = if (isListening) (1f + rmsLevel * 0.24f) else if (isSpeaking) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 260f),
        label = "orb_scale",
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val statusText = when {
        isListening -> "Listening in ${if (selectedLanguage.code == "auto") "your language" else selectedLanguage.englishName}..."
        isThinking -> "Waqar AI is thinking..."
        isSpeaking -> "Speaking response..."
        else -> "Tap the mic to speak with Waqar AI"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Error banner
        AnimatedVisibility(visible = voiceError != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = voiceError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismissError) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss voice error",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Animated Voice Orb Centerpiece
        Box(
            modifier = Modifier
                .size(210.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val maxRadius = size.minDimension / 2f
                val active = isListening || isSpeaking || isThinking
                val ringColor = when {
                    isListening -> primaryColor
                    isSpeaking -> secondaryColor
                    isThinking -> tertiaryColor
                    else -> primaryColor.copy(alpha = 0.25f)
                }
                if (active) {
                    val r1 = maxRadius * (0.62f + ambientPulse * 0.36f)
                    val a1 = (1f - ambientPulse) * 0.55f
                    drawCircle(
                        color = ringColor.copy(alpha = a1),
                        radius = r1,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    val p2 = (ambientPulse + 0.5f) % 1f
                    val r2 = maxRadius * (0.62f + p2 * 0.36f)
                    val a2 = (1f - p2) * 0.35f
                    drawCircle(
                        color = secondaryColor.copy(alpha = a2),
                        radius = r2,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                } else {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(
                                primaryColor.copy(alpha = 0.18f),
                                secondaryColor.copy(alpha = 0.04f),
                            )
                        ),
                        radius = maxRadius * 0.92f,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(144.dp)
                    .scale(animatedRms)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = R.drawable.img_voice_aura_1798779525271,
                    contentDescription = "Waqar AI voice aura orb",
                    placeholder = auraPainter,
                    error = auraPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = statusText,
            style = MaterialTheme.typography.titleMedium,
            color = if (isListening || isSpeaking) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        if (liveTranscript.isNotBlank() && isListening) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val isRtl = LanguageCatalog.isRtlText(liveTranscript)
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Text(
                        text = liveTranscript,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(14.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Transcript History
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (turns.isEmpty() && streamingReply.isBlank()) {
                item(key = "voice_empty") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "Live Multilingual Voice",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Speak in Urdu (اردو), Punjabi (ਪੰਜਾਬੀ / پنجابی), English, Arabic, Hindi, or any language. Waqar AI listens, replies, and speaks back aloud.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = turns,
                    key = { index, turn -> "turn_${index}_${turn.userTranscript.hashCode()}" },
                ) { _, turn ->
                    VoiceTurnCard(
                        turn = turn,
                        isSpeaking = isSpeaking,
                        onSpeak = {
                            if (isSpeaking) onStopSpeaking() else onReplayText(turn.assistantReply)
                        },
                    )
                }
                if (streamingReply.isNotBlank()) {
                    item(key = "voice_streaming") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            val isRtl = LanguageCatalog.isRtlText(streamingReply)
                            CompositionLocalProvider(
                                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                            ) {
                                Text(
                                    text = "$streamingReply▌",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                IconButton(
                    onClick = onToggleAutoSpeak,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("toggle_auto_speak_button"),
                ) {
                    Icon(
                        imageVector = if (autoSpeak) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = if (autoSpeak) "Disable auto speech" else "Enable auto speech",
                        tint = if (autoSpeak) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FloatingActionButton(
                onClick = {
                    if (isListening) {
                        onStopListening()
                    } else if (isSpeaking) {
                        onStopSpeaking()
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            onStartListening()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
                shape = CircleShape,
                containerColor = if (isListening) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
                contentColor = if (isListening) MaterialTheme.colorScheme.onError
                else MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .size(72.dp)
                    .testTag("voice_mic_fab"),
            ) {
                if (isThinking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 3.dp,
                    )
                } else {
                    Icon(
                        imageVector = if (isListening || isSpeaking) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = when {
                            isListening -> "Stop listening"
                            isSpeaking -> "Stop speaking"
                            else -> "Start speaking"
                        },
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                IconButton(
                    onClick = onClearHistory,
                    enabled = turns.isNotEmpty(),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("clear_voice_history_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear voice transcript",
                        tint = if (turns.isNotEmpty()) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceTurnCard(
    turn: VoiceTurn,
    isSpeaking: Boolean,
    onSpeak: () -> Unit,
) {
    val userRtl = remember(turn.userTranscript) { LanguageCatalog.isRtlText(turn.userTranscript) }
    val aiRtl = remember(turn.assistantReply) { LanguageCatalog.isRtlText(turn.assistantReply) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "YOU",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            CompositionLocalProvider(
                LocalLayoutDirection provides if (userRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Text(
                    text = turn.userTranscript,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WAQAR AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    CompositionLocalProvider(
                        LocalLayoutDirection provides if (aiRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                    ) {
                        Text(
                            text = turn.assistantReply,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(onClick = onSpeak) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (isSpeaking) "Stop playback" else "Replay response",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
