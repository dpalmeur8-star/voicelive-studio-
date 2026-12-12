package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.audio.TtsLanguageStatus
import com.example.domain.model.QuickPhraseCatalog
import com.example.ui.components.LanguagePairBar
import com.example.ui.components.LanguagePickerSheet
import com.example.ui.components.LiveAcousticWaveform
import com.example.ui.components.LiveMicButton
import com.example.ui.theme.LocalVocaLiveColors
import com.example.ui.viewmodel.LiveTranslationUiState
import com.example.ui.viewmodel.VocaLiveUiState
import com.example.ui.viewmodel.VocaLiveViewModel
import kotlinx.coroutines.launch

private enum class ActiveLanguagePicker {
    NONE, SOURCE, TARGET
}

@Composable
fun LiveTranslatorScreen(
    uiState: VocaLiveUiState,
    viewModel: VocaLiveViewModel,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extended = LocalVocaLiveColors.current

    var activePicker by remember { mutableStateOf(ActiveLanguagePicker.NONE) }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            viewModel.startLiveMic()
        }
    }

    val copiedMsg = stringResource(R.string.msg_copied_clipboard)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LanguagePairBar(
                sourceLanguage = uiState.sourceLanguage,
                targetLanguage = uiState.targetLanguage,
                onSourceClick = { activePicker = ActiveLanguagePicker.SOURCE },
                onTargetClick = { activePicker = ActiveLanguagePicker.TARGET },
                onSwapClick = { viewModel.swapLanguages() }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!hasMicPermission) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = extended.sourceContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, extended.sourceAccent.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.label_mic_permission_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.label_mic_permission_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("grant_mic_button")
                            ) {
                                Text(text = stringResource(R.string.action_grant_mic))
                            }
                        }
                    }
                }

                if (uiState.speechErrorBanner != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.speechErrorBanner,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                // --- Source Speech / Input Card ---
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    border = BorderStroke(
                        1.dp,
                        if (uiState.speechState.isListening) extended.sourceAccent else extended.cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = uiState.sourceLanguage.flagEmoji,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = uiState.sourceLanguage.frenchName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extended.sourceAccent
                                )
                                if (uiState.speechState.isListening) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = extended.sourceContainer
                                    ) {
                                        Text(
                                            text = stringResource(R.string.label_listening_now),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extended.sourceAccent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (uiState.sourceInputText.isNotEmpty() || uiState.translationState != LiveTranslationUiState.Idle) {
                                    IconButton(
                                        onClick = { viewModel.clearLiveSession() },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("clear_live_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Clear,
                                            contentDescription = stringResource(R.string.action_clear),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { viewModel.toggleKeyboardMode() },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("toggle_keyboard_button")
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isKeyboardInputMode) Icons.Rounded.Mic else Icons.Rounded.Keyboard,
                                        contentDescription = stringResource(R.string.cd_toggle_keyboard),
                                        tint = if (uiState.isKeyboardInputMode) extended.sourceAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (uiState.isKeyboardInputMode) {
                            OutlinedTextField(
                                value = uiState.sourceInputText,
                                onValueChange = { viewModel.onSourceTextChanged(it) },
                                placeholder = {
                                    Text(text = stringResource(R.string.hint_type_text))
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { viewModel.submitTypedTranslation() }),
                                minLines = 2,
                                maxLines = 5,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = extended.sourceAccent,
                                    unfocusedBorderColor = extended.cardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("source_text_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Button(
                                    onClick = { viewModel.submitTypedTranslation() },
                                    enabled = uiState.sourceInputText.isNotBlank(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = extended.sourceAccent,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.testTag("submit_translation_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = stringResource(R.string.action_translate))
                                }
                            }
                        } else {
                            val displaySource = when {
                                uiState.speechState.isListening && uiState.speechState.partialTranscript.isNotBlank() ->
                                    uiState.speechState.partialTranscript
                                uiState.sourceInputText.isNotBlank() -> uiState.sourceInputText
                                else -> null
                            }
                            Text(
                                text = displaySource ?: stringResource(R.string.placeholder_source_speech),
                                style = if (displaySource != null) {
                                    MaterialTheme.typography.headlineSmall
                                } else {
                                    MaterialTheme.typography.bodyLarge
                                },
                                color = if (displaySource != null) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }

                // --- Quick Phrases Strip ---
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.label_quick_phrases),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 8.dp)
                    ) {
                        items(QuickPhraseCatalog.phrases, key = { it.id }) { phrase ->
                            val label = phrase.textFor(uiState.sourceLanguage)
                            SuggestionChip(
                                onClick = { viewModel.selectQuickPhrase(phrase) },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 220.dp)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                ),
                                border = BorderStroke(1.dp, extended.cardBorder),
                                modifier = Modifier.testTag("quick_phrase_${phrase.id}")
                            )
                        }
                    }
                }

                // --- Target Gemini Translation + Native TTS Card ---
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = extended.targetContainer.copy(alpha = 0.35f),
                    border = BorderStroke(
                        1.dp,
                        if (uiState.ttsState.isSpeaking) extended.targetAccent else extended.cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = uiState.targetLanguage.flagEmoji,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = uiState.targetLanguage.frenchName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extended.targetAccent
                                )
                                when (val state = uiState.translationState) {
                                    is LiveTranslationUiState.Translating,
                                    is LiveTranslationUiState.Streaming -> {
                                        Text(
                                            text = stringResource(R.string.label_translating_now),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extended.targetAccent
                                        )
                                    }
                                    is LiveTranslationUiState.Ready -> {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                                        ) {
                                            Text(
                                                text = "${state.latencyMs} ms",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    else -> Unit
                                }
                            }

                            if (uiState.ttsState.isSpeaking) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = extended.targetContainer
                                ) {
                                    Text(
                                        text = stringResource(R.string.label_speaking_now),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extended.targetAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        when (val state = uiState.translationState) {
                            is LiveTranslationUiState.Idle -> {
                                Text(
                                    text = stringResource(R.string.placeholder_target_translation),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            is LiveTranslationUiState.Translating -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = extended.targetAccent,
                                        strokeWidth = 2.dp
                                    )
                                    Text(
                                        text = stringResource(R.string.label_translating_now),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            is LiveTranslationUiState.Streaming -> {
                                Text(
                                    text = state.partialText,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            is LiveTranslationUiState.Ready -> {
                                val spokenRange = uiState.ttsState.spokenRange
                                val annotated = buildAnnotatedString {
                                    append(state.translatedText)
                                    if (uiState.ttsState.isSpeaking &&
                                        spokenRange != null &&
                                        spokenRange.first in state.translatedText.indices &&
                                        spokenRange.last < state.translatedText.length
                                    ) {
                                        addStyle(
                                            style = SpanStyle(
                                                color = extended.targetAccent,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            start = spokenRange.first,
                                            end = (spokenRange.last + 1).coerceAtMost(state.translatedText.length)
                                        )
                                    }
                                }
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("VocaLive", state.translatedText))
                                                scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("copy_translation_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = stringResource(R.string.cd_copy_translation),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (state.savedDocId != null) {
                                            IconButton(
                                                onClick = { viewModel.toggleCurrentFavorite() },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("favorite_translation_button")
                                            ) {
                                                Icon(
                                                    imageVector = if (state.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                    contentDescription = stringResource(
                                                        if (state.favorite) R.string.cd_remove_favorite else R.string.cd_save_favorite
                                                    ),
                                                    tint = if (state.favorite) extended.targetAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            if (uiState.ttsState.isSpeaking) {
                                                viewModel.stopSpeaking()
                                            } else {
                                                viewModel.speakCurrentTranslation()
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = extended.targetAccent,
                                            contentColor = MaterialTheme.colorScheme.onSecondary
                                        ),
                                        modifier = Modifier.testTag("tts_play_stop_button")
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.ttsState.isSpeaking) {
                                                Icons.Rounded.Stop
                                            } else {
                                                Icons.AutoMirrored.Rounded.VolumeUp
                                            },
                                            contentDescription = stringResource(
                                                if (uiState.ttsState.isSpeaking) R.string.cd_stop_tts else R.string.cd_replay_tts
                                            ),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (uiState.ttsState.isSpeaking) "Stop" else "Écouter"
                                        )
                                    }
                                }
                            }
                            is LiveTranslationUiState.Error -> {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }

                        if (uiState.ttsState.languageStatus == TtsLanguageStatus.UNSUPPORTED ||
                            uiState.ttsState.languageStatus == TtsLanguageStatus.MISSING_DATA
                        ) {
                            Text(
                                text = stringResource(R.string.label_tts_unavailable),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // --- Bottom Live Voice Console ---
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LiveAcousticWaveform(
                        isListening = uiState.speechState.isListening,
                        isSpeaking = uiState.ttsState.isSpeaking,
                        rmsNormalized = uiState.speechState.rmsNormalized
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FilterChip(
                            selected = uiState.autoSpeakEnabled,
                            onClick = { viewModel.setAutoSpeak(!uiState.autoSpeakEnabled) },
                            label = { Text(stringResource(R.string.label_auto_speak), maxLines = 1) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (uiState.autoSpeakEnabled) {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeOff
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.targetContainer,
                                selectedLabelColor = extended.targetAccent,
                                selectedLeadingIconColor = extended.targetAccent
                            ),
                            modifier = Modifier.testTag("toggle_autospeak_chip")
                        )

                        LiveMicButton(
                            isListening = uiState.speechState.isListening,
                            onClick = {
                                if (hasMicPermission) {
                                    viewModel.toggleLiveMic()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        )

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            FilterChip(
                                selected = uiState.continuousListening,
                                onClick = { viewModel.setContinuousListening(!uiState.continuousListening) },
                                label = { Text(stringResource(R.string.label_continuous_mode), maxLines = 1) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = extended.sourceContainer,
                                    selectedLabelColor = extended.sourceAccent,
                                    selectedLeadingIconColor = extended.sourceAccent
                                ),
                                modifier = Modifier.testTag("toggle_continuous_chip")
                            )

                            TextButton(
                                onClick = {
                                    val nextRate = when {
                                        uiState.speechRate < 0.9f -> 1.0f
                                        uiState.speechRate < 1.15f -> 1.25f
                                        uiState.speechRate < 1.4f -> 1.5f
                                        else -> 0.8f
                                    }
                                    viewModel.setSpeechRate(nextRate)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .height(32.dp)
                                    .testTag("cycle_speech_rate_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = stringResource(R.string.label_speech_rate),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${"%.2f".format(uiState.speechRate).trimEnd('0').trimEnd('.')}x",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    when (activePicker) {
        ActiveLanguagePicker.SOURCE -> {
            LanguagePickerSheet(
                title = stringResource(R.string.label_source_language),
                selectedLanguage = uiState.sourceLanguage,
                onSelect = { viewModel.setSourceLanguage(it) },
                onDismiss = { activePicker = ActiveLanguagePicker.NONE }
            )
        }
        ActiveLanguagePicker.TARGET -> {
            LanguagePickerSheet(
                title = stringResource(R.string.label_target_language),
                selectedLanguage = uiState.targetLanguage,
                onSelect = { viewModel.setTargetLanguage(it) },
                onDismiss = { activePicker = ActiveLanguagePicker.NONE }
            )
        }
        ActiveLanguagePicker.NONE -> Unit
    }
}
