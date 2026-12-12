package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.SupportedLanguage
import com.example.ui.theme.LocalVocaLiveColors
import com.example.ui.viewmodel.DialogueTurn
import com.example.ui.viewmodel.SpeakerSide
import com.example.ui.viewmodel.VocaLiveUiState
import com.example.ui.viewmodel.VocaLiveViewModel

@Composable
fun DialogueScreen(
    uiState: VocaLiveUiState,
    viewModel: VocaLiveViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val extended = LocalVocaLiveColors.current

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var pendingSpeaker by remember { mutableStateOf<SpeakerSide?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        val speaker = pendingSpeaker
        pendingSpeaker = null
        if (granted && speaker != null) {
            viewModel.startDialogueMic(speaker)
        }
    }

    val onSpeakerMicTap: (SpeakerSide) -> Unit = { speaker ->
        if (uiState.activeDialogueSpeaker == speaker) {
            viewModel.stopDialogueMic()
        } else if (hasMicPermission) {
            viewModel.startDialogueMic(speaker)
        } else {
            pendingSpeaker = speaker
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.title_dialogue_mode),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.subtitle_dialogue_mode),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row {
                    IconButton(
                        onClick = { viewModel.toggleFlipTopPanel() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("flip_dialogue_panel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = stringResource(R.string.cd_flip_top_panel),
                            tint = if (uiState.isTopPanelFlipped) extended.targetAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (uiState.dialogueTurns.isNotEmpty()) {
                        IconButton(
                            onClick = { viewModel.clearDialogue() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_dialogue_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ClearAll,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Speaker B Top Panel (Flippable for opposite seating)
            SpeakerControlPanel(
                label = stringResource(R.string.label_speaker_b),
                language = uiState.targetLanguage,
                isListening = uiState.activeDialogueSpeaker == SpeakerSide.B && uiState.speechState.isListening,
                accent = extended.targetAccent,
                container = extended.targetContainer,
                testTag = "speaker_b_mic_button",
                onMicClick = { onSpeakerMicTap(SpeakerSide.B) },
                modifier = Modifier.graphicsLayer {
                    rotationZ = if (uiState.isTopPanelFlipped) 180f else 0f
                }
            )

            if (uiState.speechErrorBanner != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.speechErrorBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Turns Feed
            if (uiState.dialogueTurns.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = null,
                            tint = extended.sourceAccent,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.size(12.dp))
                        Text(
                            text = stringResource(R.string.empty_dialogue_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.empty_dialogue_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(uiState.dialogueTurns, key = { it.id }) { turn ->
                        DialogueTurnCard(
                            turn = turn,
                            isSpeakingThisTurn = uiState.ttsState.isSpeaking && uiState.ttsState.activeUtteranceId == turn.id,
                            onReplay = {
                                if (uiState.ttsState.isSpeaking && uiState.ttsState.activeUtteranceId == turn.id) {
                                    viewModel.stopSpeaking()
                                } else {
                                    viewModel.speakTextInLanguage(turn.translatedText, turn.targetLang, turn.id)
                                }
                            }
                        )
                    }
                }
            }

            // Speaker A Bottom Panel
            SpeakerControlPanel(
                label = stringResource(R.string.label_speaker_a),
                language = uiState.sourceLanguage,
                isListening = uiState.activeDialogueSpeaker == SpeakerSide.A && uiState.speechState.isListening,
                accent = extended.sourceAccent,
                container = extended.sourceContainer,
                testTag = "speaker_a_mic_button",
                onMicClick = { onSpeakerMicTap(SpeakerSide.A) }
            )
        }
    }
}

@Composable
private fun SpeakerControlPanel(
    label: String,
    language: SupportedLanguage,
    isListening: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    container: androidx.compose.ui.graphics.Color,
    testTag: String,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalVocaLiveColors.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = container.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, if (isListening) accent else extended.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = language.flagEmoji,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = language.frenchName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Button(
                onClick = onMicClick,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag(testTag)
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = stringResource(
                        if (isListening) R.string.cd_stop_listening else R.string.cd_start_listening
                    ),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = if (isListening) "Stop" else "Parler")
            }
        }
    }
}

@Composable
private fun DialogueTurnCard(
    turn: DialogueTurn,
    isSpeakingThisTurn: Boolean,
    onReplay: () -> Unit
) {
    val extended = LocalVocaLiveColors.current
    val accent = if (turn.speaker == SpeakerSide.A) extended.sourceAccent else extended.targetAccent

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, if (isSpeakingThisTurn) accent else extended.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${turn.sourceLang.flagEmoji} ${turn.sourceLang.frenchName} → ${turn.targetLang.flagEmoji} ${turn.targetLang.frenchName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
                if (!turn.isStreaming && turn.translatedText.isNotBlank()) {
                    IconButton(
                        onClick = onReplay,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dialogue_replay_${turn.id}")
                    ) {
                        Icon(
                            imageVector = if (isSpeakingThisTurn) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = stringResource(
                                if (isSpeakingThisTurn) R.string.cd_stop_tts else R.string.cd_replay_tts
                            ),
                            tint = accent
                        )
                    }
                }
            }

            Text(
                text = turn.sourceText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = turn.translatedText.ifBlank { stringResource(R.string.label_translating_now) },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
