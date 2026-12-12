package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.firebase.TranslationRecord
import com.example.domain.model.LanguageCatalog
import com.example.ui.auth.signOutUser
import com.example.ui.theme.LocalVocaLiveColors
import com.example.ui.viewmodel.FirestoreListUiState
import com.example.ui.viewmodel.VocaLiveUiState
import com.example.ui.viewmodel.VocaLiveViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun HistoryScreen(
    uiState: VocaLiveUiState,
    historyState: FirestoreListUiState<List<TranslationRecord>>,
    viewModel: VocaLiveViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val extended = LocalVocaLiveColors.current
    val currentUser = Firebase.auth.currentUser

    var showFavoritesOnly by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.title_history),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Account card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Compte Google connecté",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentUser?.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                signOutUser(
                                    credentialManager = credentialManager,
                                    scope = scope
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.action_sign_out))
                        }
                    }
                }
            }

            // Audio & Studio Engine Settings
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.label_audio_engine_settings),
                            style = MaterialTheme.typography.titleSmall,
                            color = extended.sourceAccent
                        )

                        SettingSwitchRow(
                            label = stringResource(R.string.label_auto_speak),
                            checked = uiState.autoSpeakEnabled,
                            onCheckedChange = { viewModel.setAutoSpeak(it) },
                            testTag = "settings_autospeak_switch"
                        )

                        SettingSwitchRow(
                            label = stringResource(R.string.label_continuous_mode),
                            checked = uiState.continuousListening,
                            onCheckedChange = { viewModel.setContinuousListening(it) },
                            testTag = "settings_continuous_switch"
                        )

                        SettingSwitchRow(
                            label = "Thème sombre Studio",
                            checked = uiState.darkTheme,
                            onCheckedChange = { viewModel.setDarkTheme(it) },
                            testTag = "settings_theme_switch"
                        )

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.label_speech_rate),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${"%.2f".format(uiState.speechRate).trimEnd('0').trimEnd('.')}x",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = extended.targetAccent
                                )
                            }
                            Slider(
                                value = uiState.speechRate,
                                onValueChange = { viewModel.setSpeechRate(it) },
                                valueRange = 0.7f..1.6f,
                                modifier = Modifier.testTag("settings_speech_rate_slider")
                            )
                        }
                    }
                }
            }

            // Filter tabs + Clear button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showFavoritesOnly,
                            onClick = { showFavoritesOnly = false },
                            label = { Text(stringResource(R.string.tab_all)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.sourceContainer,
                                selectedLabelColor = extended.sourceAccent
                            ),
                            modifier = Modifier.testTag("history_tab_all")
                        )
                        FilterChip(
                            selected = showFavoritesOnly,
                            onClick = { showFavoritesOnly = true },
                            label = { Text(stringResource(R.string.tab_favorites)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = extended.targetContainer,
                                selectedLabelColor = extended.targetAccent
                            ),
                            modifier = Modifier.testTag("history_tab_favorites")
                        )
                    }

                    if (historyState is FirestoreListUiState.Success && historyState.data.isNotEmpty()) {
                        TextButton(
                            onClick = { viewModel.clearHistory() },
                            modifier = Modifier.testTag("clear_history_button")
                        ) {
                            Text(text = stringResource(R.string.action_clear_history))
                        }
                    }
                }
            }

            // Synced History Records
            when (historyState) {
                is FirestoreListUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = extended.sourceAccent)
                        }
                    }
                }
                is FirestoreListUiState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = historyState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
                is FirestoreListUiState.Success -> {
                    val filtered = if (showFavoritesOnly) {
                        historyState.data.filter { it.favorite }
                    } else {
                        historyState.data
                    }

                    if (filtered.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, extended.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = extended.sourceAccent,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.empty_history_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.empty_history_body),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }) { record ->
                            val sourceLang = LanguageCatalog.findByCode(record.sourceLangCode)
                            val targetLang = LanguageCatalog.findByCode(record.targetLangCode)
                            val utteranceKey = "hist_${record.id}"
                            val isSpeakingRecord = uiState.ttsState.isSpeaking &&
                                uiState.ttsState.activeUtteranceId == utteranceKey

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSpeakingRecord) extended.targetAccent else extended.cardBorder
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = extended.sourceContainer
                                            ) {
                                                Text(
                                                    text = record.mode,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = extended.sourceAccent,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = "${sourceLang.flagEmoji} ${sourceLang.code.uppercase()} → ${targetLang.flagEmoji} ${targetLang.code.uppercase()}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        Row {
                                            IconButton(
                                                onClick = {
                                                    if (isSpeakingRecord) {
                                                        viewModel.stopSpeaking()
                                                    } else {
                                                        viewModel.speakTextInLanguage(
                                                            record.translatedText,
                                                            targetLang,
                                                            utteranceKey
                                                        )
                                                    }
                                                },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("history_tts_${record.id}")
                                            ) {
                                                Icon(
                                                    imageVector = if (isSpeakingRecord) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                                    contentDescription = stringResource(R.string.cd_replay_tts),
                                                    tint = extended.targetAccent
                                                )
                                            }
                                            IconButton(
                                                onClick = { viewModel.toggleRecordFavorite(record) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("history_fav_${record.id}")
                                            ) {
                                                Icon(
                                                    imageVector = if (record.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                    contentDescription = stringResource(
                                                        if (record.favorite) R.string.cd_remove_favorite else R.string.cd_save_favorite
                                                    ),
                                                    tint = if (record.favorite) extended.targetAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = { viewModel.deleteRecord(record) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("history_del_${record.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = stringResource(R.string.action_clear),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = record.sourceText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = record.translatedText,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
